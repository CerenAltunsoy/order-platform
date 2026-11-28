import { useCallback, useEffect, useState } from 'react';
import { api } from './api';
import { OrderCard } from './components/OrderCard';
import { ProductTable } from './components/ProductTable';
import type { OrderItem, Product } from './types';

export default function App() {
  const [products, setProducts] = useState<Product[]>([]);
  const [quantities, setQuantities] = useState<Record<number, number>>({});
  const [customerId, setCustomerId] = useState('musteri-1');
  const [orderIds, setOrderIds] = useState<string[]>([]);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const loadProducts = useCallback(async (signal?: AbortSignal) => {
    try {
      setProducts(await api.listProducts(signal));
    } catch (e) {
      if (!signal?.aborted) setError((e as Error).message);
    }
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    void loadProducts(controller.signal);
    return () => controller.abort();
  }, [loadProducts]);

  const items: OrderItem[] = Object.entries(quantities)
    .filter(([, qty]) => qty > 0)
    .map(([productId, quantity]) => ({ productId: Number(productId), quantity }));

  const submit = async () => {
    setSubmitting(true);
    setError(null);
    try {
      const order = await api.createOrder({ customerId, items });
      setOrderIds((ids) => [order.id, ...ids]); // functional update: eski state'e güvenli erişim
      setQuantities({});
    } catch (e) {
      setError((e as Error).message);
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <main>
      <h1>Order Platform</h1>

      <section>
        <div className="section-head">
          <h2>Ürünler</h2>
          <button className="secondary" onClick={() => void loadProducts()}>
            Stokları yenile
          </button>
        </div>
        <ProductTable
          products={products}
          quantities={quantities}
          onQuantityChange={(id, qty) => setQuantities((q) => ({ ...q, [id]: qty }))}
        />

        <div className="order-form">
          <label>
            Müşteri
            <input value={customerId} onChange={(e) => setCustomerId(e.target.value)} />
          </label>
          <button onClick={() => void submit()} disabled={submitting || items.length === 0 || !customerId.trim()}>
            {submitting ? 'Gönderiliyor…' : 'Sipariş ver'}
          </button>
        </div>
        {error && <p className="error">{error}</p>}
      </section>

      <section>
        <h2>Siparişlerim</h2>
        {orderIds.length === 0 && <p className="muted">Henüz sipariş yok.</p>}
        <ul className="orders">
          {orderIds.map((id) => (
            <OrderCard key={id} orderId={id} products={products} />
          ))}
        </ul>
      </section>
    </main>
  );
}
