import type { Category, ChatResponse, Order, PlaceOrderRequest, Product, ProductPage, RelatedItem, RelationType, SearchResponse } from '../types';

export class ApiError extends Error {
  constructor(message: string, public status: number, public code?: string) {
    super(message);
    this.name = 'ApiError';
  }
}

async function request<T>(path: string, options?: RequestInit): Promise<T> {
  const response = await fetch('/api' + path, {
    ...options,
    headers: { Accept: 'application/json', ...(options?.body ? { 'Content-Type': 'application/json' } : {}), ...options?.headers },
  });
  let data;
  try {
    data = await response.json();
  } catch {
    throw new ApiError('The store returned an unexpected response. Please try again.', response.status);
  }
  if (!response.ok) {
    throw new ApiError(data.message || 'Something went wrong. Please try again.', response.status, data.code);
  }
  return data as T;
}

export const store = {
  products(page = 0, category?: Category, signal?: AbortSignal) {
    const params = new URLSearchParams({ page: String(page), size: '12' });
    if (category) params.set('category', category);
    return request<ProductPage>('/products?' + params, { signal });
  },
  product(id: string, signal?: AbortSignal) {
    return request<Product>('/products/' + encodeURIComponent(id), { signal });
  },
  search(query: string, category?: Category, signal?: AbortSignal) {
    return request<SearchResponse>('/search/semantic', {
      method: 'POST', body: JSON.stringify({ query, limit: 18, category }), signal,
    });
  },
  related(id: string, type: RelationType, signal?: AbortSignal) {
    return request<RelatedItem[]>('/products/' + encodeURIComponent(id) + '/related?type=' + type, { signal });
  },
  placeOrder(body: PlaceOrderRequest, key: string) {
    return request<Order>('/orders', { method: 'POST', body: JSON.stringify(body), headers: { 'Idempotency-Key': key } });
  },
  order(id: string, email: string, signal?: AbortSignal) {
    return request<Order>('/orders/' + encodeURIComponent(id) + '?customerEmail=' + encodeURIComponent(email), { signal });
  },
  history(email: string, signal?: AbortSignal) {
    return request<Order[]>('/orders?customerEmail=' + encodeURIComponent(email), { signal });
  },
  chat(sessionId: string, message: string, action?: 'CONFIRM' | 'CANCEL', confirmationToken?: string) {
    return request<ChatResponse>('/assistant/chat', {
      method: 'POST', body: JSON.stringify({ sessionId, message, action, confirmationToken }),
    });
  },
};
