import { useOrderPolling } from '../hooks/useOrderPolling';
import { formatMoney } from '../format';
import type { Product } from '../types';

interface Props {
  orderId: string;
  products: Product[];
}

const STATUS_LABEL = {
  PENDING: 'Stok kontrol ediliyor…',
  CONFIRMED: 'Onaylandı',
  REJECTED: 'Reddedildi',
} as const;

export function OrderCard({ orderId, products }: Props) {
  const { order, error, timedOut } = useOrderPolling(orderId);
  const productName = (id: number) => products.find((p) => p.id === id)?.name ?? `#${id}`;

  return (
    <li className={`order-card ${order ? order.status.toLowerCase() : ''}`}>
      <div className="order-head">
        <code>{orderId.slice(0, 8)}</code>
        <span className="badge">{order ? STATUS_LABEL[order.status] : 'Yükleniyor…'}</span>
      </div>

      {order && (
        <>
          <ul className="items">
            {order.items.map((i) => (
              <li key={i.productId}>
                {i.quantity} × {productName(i.productId)}
              </li>
            ))}
          </ul>
          {order.totalAmount !== null && <div>Toplam: {formatMoney(order.totalAmount)}</div>}
          {order.rejectionReason && <div className="reason">{order.rejectionReason}</div>}
        </>
      )}

      {error && <div className="error">Hata: {error}</div>}
      {timedOut && order?.status === 'PENDING' && (
        <div className="error">Sipariş hâlâ beklemede görünüyor; takip durduruldu.</div>
      )}
    </li>
  );
}
