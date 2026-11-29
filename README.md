# Order Platform


Two microservices built with Java 21, Spring Boot 3, Kafka, Redis,
PostgreSQL, Docker, Kubernetes, and a React + TypeScript frontend. The goal is not features. It is to show the problems a backend developer deals with every day (distributed transactions, event-driven
communication, idempotency, cache consistency, container orchestration) in a small amount of readable code.

## How it was built: 

I asked the agent to deliberately leave **two bugs of the kind AI-generated code typically has**: code that compiles, asses unit tests and looks right in review, but behaves wrongly in a running system. The agent told me which flows were affected, but not the cause or the fix.

### Bug 1: Partial stock reservation was never rolled back

**Symptom:** For an order with several items, if stock ran out on the second item, the first item's
stock had already been decreased and stayed decreased. The order was rejected, but the stock was lost.

**Cause:** `ReservationService.process()` called `reserveStock()`, a `@Transactional` method in the
**same class**. Spring applies `@Transactional` through a proxy, and a call from inside the class
(`this.reserveStock(...)`) goes around the proxy. So no transaction was ever opened, and each
`save()` committed on its own. The unit tests used mocks, so they could not see this.

**What I tried first, and why it was wrong:**
- `@Transactional(rollbackFor = ...)`: changes *which* exceptions roll back, but there was no
  transaction to roll back.
- A pessimistic lock: prevents concurrent updates, but does nothing for a single request that
  partially fails.

Working out why these didn't help is how I understood the proxy model.

**Fix:**
- Moved the transactional work into its own bean, [`StockReserver`](inventory-service/src/main/java/com/example/inventory/service/StockReserver.java),
  so the call goes through the Spring proxy and a real transaction is opened.
- Saved the **idempotency record** (`ProcessedOrder`) **in the same transaction** as the stock update.
  Before, they were separate writes: if the service crashed between them, Kafka would redeliver the
  event and the stock would be decreased twice.
- Rejected orders are recorded by `ReservationService` after the rollback, so a duplicate event
  returns the stored result instead of being processed again.
- Rewrote `ReservationServiceTest` and added `StockReserverTest` for the new split.

### Bug 2: Order status stuck at PENDING

**Symptom:** After the inventory service confirmed or rejected an order, the UI kept showing
`PENDING`.

**Cause:** `OrderService.getOrder()` was `@Cacheable` (Redis), but nothing evicted the cache when
`applyInventoryResult()` changed the order's status, and the cache had **no TTL**. The first read
cached the `PENDING` order, and every later read returned that stale copy forever.

**Fix:**
- Added `@CacheEvict` on `applyInventoryResult()` for the updated order.
- Made the cache manager **transaction-aware** (`RedisCacheManager...transactionAware()`), so the
  eviction happens **after the DB commit**. Otherwise a concurrent read between the eviction and the
  commit could load the old `PENDING` row and put it back in the cache.
- Added a **10-minute TTL** as a safety net, so a missed eviction can never keep data stale forever.


## Architecture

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

| Component | Responsibility |
|---|---|
| **order-service** | Accepts an order, saves it as `PENDING`, publishes the event to Kafka through an outbox, and confirms or rejects the order based on the inventory result. Caches order reads in Redis. |
| **inventory-service** | Owns products, prices and stock. Consumes order events, reserves stock all-or-nothing, and publishes the result. |
| **frontend** | Lists products, places orders, and polls the order status. |

### The life of an order (choreography saga)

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
    loop every 500 ms
        OS->>DB1: SELECT ... FOR UPDATE SKIP LOCKED
        OS->>K: order-events (key = orderId)
    end
    K->>IS: OrderCreated
    IS->>DB2: TX { already processed? (idempotency) → decrease stock → save result }
    IS->>K: inventory-events (RESERVED / REJECTED)
    K->>OS: InventoryResult
    OS->>DB1: UPDATE order → CONFIRMED / REJECTED (cache evicted after commit)
    UI->>OS: GET /api/orders/{id} (polling)
```

There is no central orchestrator: each service listens for an event, does its own work and
publishes a new event. This is **choreography**. The alternative is **orchestration**, where one
service drives the steps (e.g. Temporal, Camunda).

## Running it

### Docker Compose (easiest)

```bash
docker compose up --build
```

- UI: http://localhost:3000
- order-service: http://localhost:8081/api/orders
- inventory-service: http://localhost:8082/api/products

To start from scratch (including the databases):

```bash
docker compose down -v
```

### Dev mode (services from the IDE)

```bash
docker compose up postgres redis kafka
```

Then start `OrderServiceApplication` and `InventoryServiceApplication` from your IDE (the default
settings point to `localhost`). For the frontend:

```bash
cd frontend && npm install && npm run dev
```

Open http://localhost:5173. Vite proxies `/api` requests to the services.

### Kubernetes (with kind)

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

To try the Ingress, install [ingress-nginx](https://kubernetes.github.io/ingress-nginx/deploy/) in the
cluster and add `127.0.0.1 order-platform.local` to `/etc/hosts`.

### Tests

```bash
cd order-service && mvn test
```

```bash
cd inventory-service && mvn test
```

## Concept map: which technique is where?

| Concept | Where | Why |
|---|---|---|
| **Transactional Outbox** | `order-service/.../service/OrderService.java` (`createOrder`), `outbox/*` | Write to the DB and Kafka all-or-nothing (the dual write problem) |
| **FOR UPDATE SKIP LOCKED** | `OutboxEventRepository.lockNextBatch` | Several pods never publish the same outbox row at the same time |
| **At-least-once delivery + idempotent consumer** | `ReservationService.process`, `StockReserver.reserve`, `OrderService.applyInventoryResult` | Kafka can deliver a message more than once |
| **Kafka partition key** | `OutboxRelay.send`, `OrderEventListener` | Events for the same order go to the same partition, in order |
| **Retry + Dead Letter Topic** | `config/KafkaConfig.java` (both services) | A broken message (poison pill) doesn't block the partition |
|