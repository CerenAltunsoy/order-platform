# Order Platform

Java 21, Spring Boot, Kafka, Redis, PostgreSQL, Docker, Kubernetes, React ve TypeScript ile yazılmış,
**öğrenme amaçlı** küçük bir microservice projesi. Amaç özellik sayısı değil; 5 yıllık bir backend
geliştiricinin her gün karşılaştığı kavramları (dağıtık transaction, olay tabanlı iletişim,
idempotency, önbellek tutarlılığı, container orkestrasyonu) az ve okunabilir kodla göstermek.

> ⚠️ Bu kodda **bilinçli olarak bırakılmış 2 hata** var. İkisi de yapay zekâyla hızlı kod
> yazarken sık görülen türden: kod derlenir, birim testleri geçer, ilk bakışta doğru görünür.
> Ama çalışan sistemde yanlış davranır.

## Mimari

```mermaid
flowchart LR
    UI[React + TS<br/>frontend] -->|/api/orders| GW[nginx / Ingress]
    UI -->|/api/products| GW
    GW --> OS[order-service<br/>:8081]
    GW --> IS[inventory-service<br/>:8082]

    OS -- order-events --> K[(Kafka)]
    K -- order-events --> IS
    IS -- inventory-events --> K
    K -- inventory-events --> OS

    OS --- R[(Redis<br/>cache)]
    OS --- PG1[(orders_db)]
    IS --- PG2[(inventory_db)]
```

| Bileşen | Sorumluluk |
|---|---|
| **order-service** | Siparişi alır, `PENDING` olarak kaydeder, olayı outbox ile Kafka'ya yayınlar, stok cevabına göre siparişi onaylar ya da reddeder. Sipariş okumalarını Redis'te önbellekler. |
| **inventory-service** | Ürünlerin, fiyatların ve stokların sahibidir. Sipariş olayını tüketip stok ayırır ("ya hep ya hiç") ve sonucu yayınlar. |
| **frontend** | Ürünleri listeler, sipariş verir, sipariş durumunu polling ile takip eder. |

### Bir siparişin yolculuğu (Choreography Saga)

```mermaid
sequenceDiagram
    participant UI
    participant OS as order-service
    participant DB1 as orders_db
    participant K as Kafka
    participant IS as inventory-service
    participant DB2 as inventory_db

    UI->>OS: POST /api/orders
    OS->>DB1: TX { INSERT order (PENDING) + INSERT outbox_event }
    OS-->>UI: 202 Accepted + Location
    loop her 500 ms
        OS->>DB1: SELECT ... FOR UPDATE SKIP LOCKED
        OS->>K: order-events (key = orderId)
    end
    K->>IS: OrderCreated
    IS->>DB2: işlendi mi? (idempotency) → stok düş → sonucu kaydet
    IS->>K: inventory-events (RESERVED / REJECTED)
    K->>OS: InventoryResult
    OS->>DB1: UPDATE order → CONFIRMED / REJECTED
    UI->>OS: GET /api/orders/{id} (polling)
```

Merkezi bir "orkestratör" yok: her servis olayı dinleyip kendi işini yapıyor ve yeni bir olay
yayınlıyor. Buna **choreography** denir. Alternatifi, adımları tek bir servisin yönettiği
**orchestration**'dır (ör. Temporal, Camunda).

## Çalıştırma

### Docker Compose (en kolayı)

```bash
docker compose up --build
```

- Arayüz: http://localhost:3000
- order-service: http://localhost:8081/api/orders
- inventory-service: http://localhost:8082/api/products

Sıfırdan başlamak için (veritabanı dahil):

```bash
docker compose down -v
```

### Geliştirme modu (servisleri IDE'den çalıştırmak)

```bash
docker compose up postgres redis kafka
```

Sonra `OrderServiceApplication` ve `InventoryServiceApplication` sınıflarını IDE'den başlat
(varsayılan ayarlar `localhost`'u gösterir). Frontend için:

```bash
cd frontend && npm install && npm run dev
```

http://localhost:5173 adresini aç. Vite, `/api` isteklerini servislere yönlendirir.

### Kubernetes (kind ile)

```bash
kind create cluster --name order-platform
```

```bash
docker build -t order-platform/order-service:latest ./order-service
docker build -t order-platform/inventory-service:latest ./inventory-service
docker build -t order-platform/frontend:latest ./frontend
```

```bash
kind load docker-image order-platform/order-service:latest order-platform/inventory-service:latest order-platform/frontend:latest --name order-platform
```

```bash
kubectl apply -f k8s/
```

```bash
kubectl -n order-platform port-forward svc/frontend 3000:80
```

Ingress denemek istersen cluster'a [ingress-nginx](https://kubernetes.github.io/ingress-nginx/deploy/)
kur ve `/etc/hosts` dosyasına `127.0.0.1 order-platform.local` ekle.

### Testler

```bash
cd order-service && mvn test
```

```bash
cd inventory-service && mvn test
```

## Kavram haritası: hangi teknik nerede?

| Kavram | Nerede | Neden |
|---|---|---|
| **Transactional Outbox** | `order-service/.../service/OrderService.java` (`createOrder`), `outbox/*` | DB'ye ve Kafka'ya "ya ikisi ya hiçbiri" yazmak (dual write problemi) |
| **FOR UPDATE SKIP LOCKED** | `OutboxEventRepository.lockNextBatch` | Birden fazla pod aynı outbox satırını aynı anda yayınlamasın |
| **At-least-once teslim + idempotent consumer** | `ReservationService.process`, `OrderService.applyInventoryResult` | Kafka bir mesajı birden fazla kez teslim edebilir |
| **Kafka partition key** | `OutboxRelay.send`, `OrderEventListener` | Aynı siparişin olayları aynı partition'a, yani sıralı gider |
| **Retry + Dead Letter Topic** | `config/KafkaConfig.java` (iki serviste) | Bozuk mesaj (poison pill) partition'ı tıkamasın |
| **Optimistic locking (`@Version`)** | `Product`, `Order` | Eşzamanlı güncellemede kayıp güncelleme (lost update) olmasın |
| **Cache-aside (Redis)** | `OrderService.getOrder`, `config/CacheConfig.java` | Sık okunan veriyi DB'ye gitmeden sunmak |
| **Database per service** | `infra/postgres/init-databases.sh` | Servisler birbirinin tablosuna dokunmasın |
| **Spring `@Transactional` proxy mantığı** | `OutboxRelay` / `OutboxPublisher` ayrımı | Transaction sadece proxy üzerinden yapılan çağrıda açılır |
| **ProblemDetail (RFC 9457)** | `GlobalExceptionHandler` | Standart hata gövdesi |
| **202 Accepted + Location** | `OrderController.create` | Asenkron işlenen istek için doğru HTTP semantiği |
| **Virtual threads (Java 21)** | `application.yml` → `spring.threads.virtual.enabled` | Bloklayan I/O'yu ucuz thread'lerle ölçeklemek |
| **Records, switch expression, text block** | DTO'lar, `applyInventoryResult`, native query | Modern Java |
| **Flyway** | `src/main/resources/db/migration` | Şema versiyonlama; Hibernate sadece `validate` eder |
| **Multi-stage Docker build** | `*/Dockerfile` | Küçük, root olmayan, katman cache'li imajlar |
| **Probes, rolling update, resources** | `k8s/20-*.yaml`, `k8s/21-*.yaml` | Kesintisiz deploy ve sağlıklı pod yönetimi |
| **StatefulSet vs Deployment** | `k8s/10-postgres.yaml` vs `k8s/11-redis.yaml` | Durum tutan ve tutmayan bileşen farkı |
| **React: effect cleanup, AbortController** | `frontend/src/hooks/useOrderPolling.ts` | Unmount sonrası state güncellemesi ve sızıntı olmasın |
| **Tek origin / reverse proxy** | `frontend/nginx.conf`, `vite.config.ts`, Ingress | CORS'a gerek kalmadan API çağrısı |

## Bilinçli sadeleştirmeler (gerçek projede farklı olurdu)

- **inventory-service'te dual write var:** stok DB'ye yazılıyor, sonuç Kafka'ya ayrıca gönderiliyor.
  Gönderim başarısız olursa mesaj tekrar işleniyor ve kayıtlı sonuç yeniden yayınlanıyor; outbox
  kadar sağlam değil ama idempotency sayesinde tutarlı.
- **Kimlik doğrulama yok:** `customerId` istekten geliyor. Gerçekte JWT/OAuth2'den alınır.
- **Telafi (compensation) adımı yok:** sipariş iptali olsaydı `OrderCancelled` olayıyla stok iade edilirdi.
- **Şema kayıt defteri yok:** olaylar düz JSON. Büyük sistemlerde Avro/Protobuf + Schema Registry kullanılır.
- **Gözlemlenebilirlik sınırlı:** dağıtık tracing (OpenTelemetry), merkezi log ve metrik panosu eklenebilir.
- **Entegrasyon testi yok:** Testcontainers ile gerçek Postgres/Kafka/Redis üzerinde test yazılabilir
  (ipucu: bu projedeki 2 hata da birim testlerinden geçiyor ama entegrasyon testinde yakalanırdı).

## Çalışma soruları

1. `createOrder` içinde outbox yerine doğrudan `kafkaTemplate.send()` çağırsaydık hangi hata senaryoları oluşurdu?
2. Outbox'tan Kafka'ya gönderim başarılı olup DB commit'i başarısız olursa ne olur? Sistem bunu nasıl tolere ediyor?
3. order-service'i 2 replica çalıştırırken `FOR UPDATE SKIP LOCKED` olmasaydı ne olurdu?
4. `order-events` topic'i 3 partition'lı. inventory-service'i 5 pod'a çıkarsak paralellik artar mı?
5. Mesaj anahtarı (key) olarak `orderId` yerine `null` gönderseydik ne değişirdi?
6. Redis cache'i yerine her pod'da in-memory (Caffeine) cache kullansaydık 2 replica'da ne sorun çıkardı?
7. `@Transactional` bir metot aynı sınıfın başka bir metodundan çağrıldığında ne olur? Neden?
8. Liveness ve readiness probe'larının farkı ne? Readiness'a DB kontrolü koymak mantıklı mı, liveness'a?
9. `useOrderPolling` içindeki cleanup fonksiyonu olmasaydı ne olurdu? StrictMode bunu nasıl ortaya çıkarır?
10. Bu projedeki 2 hatayı hangi testler yakalardı?
