import { createContext, useContext, useEffect, useState, type ReactNode } from 'react';
import type { CartLine, Product } from '../types';

interface CartState {
  lines: CartLine[];
  count: number;
  subtotal: number;
  email: string;
  setEmail: (email: string) => void;
  add: (product: Product, quantity?: number) => void;
  setQuantity: (productId: string, quantity: number) => void;
  remove: (productId: string) => void;
  refreshProduct: (product: Product) => void;
  clear: () => void;
  notice: string;
  dismissNotice: () => void;
}

const CartContext = createContext<CartState | null>(null);

function readStored<T>(key: string, fallback: T): T {
  try {
    const value = sessionStorage.getItem(key);
    return value ? JSON.parse(value) as T : fallback;
  } catch {
    return fallback;
  }
}

export function CartProvider({ children }: { children: ReactNode }) {
  const [lines, setLines] = useState<CartLine[]>(() => readStored('shopstream-cart', []));
  const [email, setEmail] = useState(() => readStored('shopstream-email', ''));
  const [notice, setNotice] = useState('');

  useEffect(() => { sessionStorage.setItem('shopstream-cart', JSON.stringify(lines)); }, [lines]);
  useEffect(() => { sessionStorage.setItem('shopstream-email', JSON.stringify(email)); }, [email]);
  useEffect(() => {
    if (!notice) return;
    const timer = window.setTimeout(() => setNotice(''), 4000);
    return () => window.clearTimeout(timer);
  }, [notice]);

  function add(product: Product, quantity = 1) {
    if (product.status !== 'ACTIVE' || !product.stockLevel) return;
    const current = lines.find((line) => line.product.id === product.id);
    if ((current?.quantity ?? 0) + quantity > product.stockLevel) {
      setNotice('Only ' + product.stockLevel + ' units of ' + product.name + ' are available.');
      return;
    }
    setLines((previous) => {
      const existing = previous.find((line) => line.product.id === product.id);
      if (!existing) return [...previous, { product, quantity }];
      if (existing.quantity + quantity > product.stockLevel) return previous;
      return previous.map((line) => line.product.id === product.id ? { product, quantity: line.quantity + quantity } : line);
    });
    setNotice(product.name + ' added to your bag.');
  }

  function setQuantity(id: string, quantity: number) {
    setLines((previous) => quantity <= 0 ? previous.filter((line) => line.product.id !== id) :
      previous.map((line) => line.product.id === id ? { ...line, quantity: quantity } : line));
  }

  function refreshProduct(product: Product) {
    setLines((previous) => previous.map((line) => line.product.id === product.id ? { ...line, product } : line));
  }

  return <CartContext.Provider value={{
    lines, email, setEmail, count: lines.reduce((sum, line) => sum + line.quantity, 0),
    subtotal: lines.reduce((sum, line) => sum + line.product.price * line.quantity, 0),
    add, setQuantity, remove: (id) => setLines((previous) => previous.filter((line) => line.product.id !== id)),
    refreshProduct, clear: () => setLines([]), notice, dismissNotice: () => setNotice(''),
  }}>{children}</CartContext.Provider>;
}

export function useCart() {
  const context = useContext(CartContext);
  if (!context) throw new Error('CartProvider is missing.');
  return context;
}
