import { useEffect, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Minus, Plus, ShoppingBag } from 'lucide-react';
import { store } from '../api/store';
import type { Product, RelatedItem } from '../types';
import { ProductCard, ProductImage, ProductSkeleton } from '../components/ProductCard';
import { ErrorMessage } from '../components/Feedback';
import { categoryLabel, errorMessage, money } from '../components/format';
import { useCart } from '../context/CartContext';

export function ProductPage() {
  const { id: routeId = '' } = useParams();
  const id = /^\d{3}$/.test(routeId) ? 'PRD-' + routeId : routeId;
  const cart = useCart();
  const [product, setProduct] = useState<Product | null>(null);
  const [similar, setSimilar] = useState<RelatedItem[]>([]);
  const [complements, setComplements] = useState<RelatedItem[]>([]);
  const [quantity, setQuantity] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [relatedError, setRelatedError] = useState('');
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    setProduct(null); setSimilar([]); setComplements([]); setError(''); setRelatedError(''); setQuantity(1); setLoading(true);
    store.product(id, controller.signal).then((data) => {
      if (!controller.signal.aborted) setProduct(data);
    }).catch((error) => { if (!controller.signal.aborted) setError(errorMessage(error)); })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    Promise.all([store.related(id, 'SIMILAR', controller.signal), store.related(id, 'COMPLEMENT', controller.signal)])
      .then(([similar, complement]) => { if (!controller.signal.aborted) { setSimilar(similar); setComplements(complement); } })
      .catch((error) => { if (!controller.signal.aborted) setRelatedError(errorMessage(error)); });
    return () => controller.abort();
  }, [id, retry]);

  return <main className="main-container detail-page">
    <Link to="/" className="back-link"><ArrowLeft size={17} /> Back to collection</Link>
    {error ? <ErrorMessage retry={() => setRetry(retry + 1)}>{error}</ErrorMessage> : loading || !product
      ? <div className="detail-layout"><ProductSkeleton /><div className="skeleton detail-loading" /></div>
      : <>
          <section className="detail-layout">
            <ProductImage product={product} className="detail-image" />
            <div className="detail-information">
              <Link className="detail-category" to={'/?category=' + product.category}>{categoryLabel(product.category)} <ArrowRight size={14} /></Link>
              <h1>{product.name}</h1>
              <span className="detail-price">{money(product.price)}</span>
              <p className="detail-description">{product.description}</p>
              <div className={'stock-status ' + (product.stockLevel > 0 ? 'available' : 'unavailable')}>
                <span className="status-dot" />{product.stockLevel > 0 ? product.stockLevel + ' in stock' : 'Currently out of stock'}
              </div>
              <div className="detail-actions">
                <div className="quantity-control">
                  <button aria-label="Decrease quantity" disabled={quantity <= 1} onClick={() => setQuantity(quantity - 1)}><Minus size={17} /></button>
                  <span aria-label="Quantity">{quantity}</span>
                  <button aria-label="Increase quantity" disabled={quantity >= product.stockLevel} onClick={() => setQuantity(quantity + 1)}><Plus size={17} /></button>
                </div>
                <button className="primary-button add-to-cart" disabled={product.stockLevel === 0} onClick={() => cart.add(product, quantity)}><ShoppingBag size={19} /> Add to bag</button>
              </div>
              <div className="detail-tags">{product.tags.map((tag) => <span key={tag}>{tag}</span>)}</div>
              <span className="sku">SKU {product.sku}</span>
            </div>
          </section>
          {relatedError && <ErrorMessage>{relatedError}</ErrorMessage>}
          {complements.length > 0 && <section className="recommendation-section">
            <div className="section-head"><div><h2>Complete the set</h2><p>Useful companions for your new find.</p></div></div>
            <div className="related-grid">{complements.map((item) => <ProductCard key={item.productId} product={item.product} reason={item.reason} />)}</div>
          </section>}
          {similar.length > 0 && <section className="recommendation-section">
            <div className="section-head"><div><h2>Similar products</h2><p>More options worth exploring.</p></div></div>
            <div className="related-grid">{similar.map((item) => <ProductCard key={item.productId} product={item.product} reason={item.reason} />)}</div>
          </section>}
        </>}
  </main>;
}
