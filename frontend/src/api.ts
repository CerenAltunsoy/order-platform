import type { CreateOrderRequest, Order, ProblemDetail, Product } from './types';

export class ApiError extends Error {
  constructor(
    public readonly status: number,
    message: string,
  ) {
    super(message);
  }
}

async function request<T>(url: string, init?: RequestInit): Promise<T> {
  const response = await fetch(url, {
    ...init,
    headers: { 'Content-Type': 'application/json', ...init?.headers },
  });

  if (!response.ok) {
    // Backend hata gövdesini ProblemDetail olarak döner; okunamazsa HTTP durumunu kullan.
    const problem = (await response.json().catch(() => null)) as ProblemDetail | null;
    throw new ApiError(response.status, problem?.detail ?? problem?.title ?? `HTTP ${response.status}`);
  }
  return (await response.json()) as T;
}

export const api = {
  listProducts: (signal?: AbortSignal) => request<Product[]>('/api/products', { signal }),

  getOrder: (id: string, signal?: AbortSignal) => request<Order>(`/api/orders/${id}`, { signal }),

  createOrder: (body: CreateOrderRequest) =>
    request<Order>('/api/orders', { method: 'POST', body: JSON.stringify(body) }),
};
