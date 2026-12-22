export type Category = 'ELECTRONICS' | 'APPAREL' | 'HOME';
export type ProductStatus = 'ACTIVE' | 'OUT_OF_STOCK';

export interface Product {
  id: string;
  sku: string;
  name: string;
  shortDescription: string;
  description: string;
  category: Category;
  price: number;
  stockLevel: number;
  tags: string[];
  status: ProductStatus;
  imageUrl?: string;
}

export interface ProductPage {
  content: Product[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface SearchResult {
  productId: string;
  name: string;
  price: number;
  stockLevel: number;
  status: ProductStatus;
  rank: number;
  score: number;
  product: Product;
}

export interface SearchResponse {
  query: string;
  searchMode: 'HYBRID' | 'SEMANTIC' | 'KEYWORD_FALLBACK';
  results: SearchResult[];
}

export interface RelatedItem {
  productId: string;
  name: string;
  price: number;
  reason: string;
  product: Product;
}

export type RelationType = 'SIMILAR' | 'COMPLEMENT';

export interface CartLine {
  product: Product;
  quantity: number;
}

export interface OrderLine {
  productId: string;
  productName: string;
  quantity: number;
  unitPrice: number;
  lineTotal: number;
}

export interface Order {
  id: string;
  orderNumber: string;
  customerEmail: string;
  subtotal: number;
  status: 'PLACED';
  createdAt: string;
  lines: OrderLine[];
}

export interface PlaceOrderRequest {
  customerEmail: string;
  lines: { productId: string; quantity: number }[];
}

export interface PendingOrder {
  confirmationToken: string;
  customerEmail: string;
  lines: OrderLine[];
  subtotal: number;
}

export interface ChatResponse {
  text: string;
  toolCalls: { name: string; detail: string }[];
  suggestedProducts: Product[];
  pendingOrder?: PendingOrder;
  order?: Order;
}
