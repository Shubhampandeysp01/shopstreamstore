import { Link } from 'react-router-dom';
import { ArrowUpRight, Plus, Package } from 'lucide-react';
import type { Product } from '../types';
import { categoryLabel, money } from './format';
import { useCart } from '../context/CartContext';
import { useState } from 'react';

export function ProductImage({ product, className = '' }: { product: Product; className?: string }) {
  const [failed, setFailed] = useState(false);
  return <div className={'product-image ' + className}>
    {product.imageUrl && !failed
      ? <img src={product.imageUrl} alt={product.name} loading="lazy" onError={() => setFailed(true)} />
      : <Package aria-hidden size={54} strokeWidth={1} />}
  </div>;
}

export function ProductCard({ product, rank, reason }: { product: Product; rank?: number; reason?: string }) {
  const cart = useCart();
  const unavailable = product.status === 'OUT_OF_STOCK' || product.stockLevel === 0;
  return <article className="product-card">
    <Link to={'/products/' + product.id} className="product-media" aria-label={'View ' + product.name}>
      <ProductImage product={product} />
      {rank === 1 && <span className="match-badge">Top match</span>}
      {unavailable && <span className="stock-badge">Sold out</span>}
      <span className="product-open"><ArrowUpRight size={17} /></span>
    </Link>
    <div className="product-info">
      <span className="product-category">{categoryLabel(product.category)}</span>
      <Link to={'/products/' + product.id} className="product-name">{product.name}</Link>
      <p className="product-description">{reason ?? product.shortDescription}</p>
      <div className="product-bottom">
        <strong>{money(product.price)}</strong>
        <button type="button" className="add-icon" aria-label={'Add ' + product.name + ' to bag'}
          title={unavailable ? 'Out of stock' : 'Add to bag'} disabled={unavailable} onClick={() => cart.add(product)}>
          <Plus size={19} strokeWidth={1.8} />
        </button>
      </div>
    </div>
  </article>;
}

export function ProductSkeleton() {
  return <div className="product-card skeleton-card" aria-hidden>
    <div className="skeleton skeleton-image" />
    <div className="product-info">
      <div className="skeleton skeleton-short" /><div className="skeleton skeleton-line" /><div className="skeleton skeleton-line shorter" />
    </div>
  </div>;
}
