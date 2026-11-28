// Backend DTO'larının TypeScript karşılıkları.
// Not: BigDecimal JSON'da number olarak gelir. Gösterim için yeterli, ama para üzerinde
// hesap yapacaksan float hatalarına dikkat (0.1 + 0.2 !== 0.3).

export interface Product {
  id: number;
  name: string;
  price: number;
  stock: number;
}

export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'REJECTED';

export interface OrderItem {
  productId: number;
  quantity: number;
}

export interface Order {
  id: string;
  customerId: string;
  status: OrderStatus;
  totalAmount: number | null;
  rejectionReason: string | null;
  items: OrderItem[];
  createdAt: string;
  updatedAt: string | null;
}

export interface CreateOrderRequest {
  customerId: string;
  items: OrderItem[];
}

/** Spring'in ProblemDetail (RFC 9457) hata gövdesi */
export interface ProblemDetail {
  title?: string;
  detail?: string;
  status?: number;
}
