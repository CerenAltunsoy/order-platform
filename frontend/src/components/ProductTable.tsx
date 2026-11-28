import type { Product } from '../types';
import { formatMoney } from '../format';

interface Props {
  products: Product[];
  quantities: Record<number, number>;
  onQuantityChange: (productId: number, quantity: number) => void;
}

export function ProductTable({ products, quantities, onQuantityChange }: Props) {
  return (
    <table>
      <thead>
        <tr>
          <th>Ürün</th>
          <th className="num">Fiyat</th>
          <th className="num">Stok</th>
          <th className="num">Adet</th>
        </tr>
      </thead>
      <tbody>
        {products.map((p) => (
          <tr key={p.id}>
            <td>{p.name}</td>
            <td className="num">{formatMoney(p.price)}</td>
            <td className="num">{p.stock}</td>
            <td className="num">
              {/* Bilerek stoktan fazla girilebiliyor: reddedilen siparişi denemek için */}
              <input
                type="number"
                min={0}
                max={100}
                value={quantities[p.id] ?? 0}
                onChange={(e) => onQuantityChange(p.id, Math.max(0, Number(e.target.value)))}
                aria-label={`${p.name} adedi`}
              />
            </td>
          </tr>
        ))}
      </tbody>
    </table>
  );
}
