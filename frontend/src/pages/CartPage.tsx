import { useEffect, useRef, useState, type FormEvent } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Minus, Plus, ShoppingBag, Trash2 } from 'lucide-react';
import { useCart } from '../context/CartContext';
import { store } from '../api/store';
import { errorMessage, money } from '../components/format';
import { ProductImage } from '../components/ProductCard';
import { EmptyState, ErrorMessage } from '../components/Feedback';

function checkoutKey(payload: string) {
  try {
    const stored = JSON.parse(sessionStorage.getItem('shopstream-checkout') || 'null') as { payload: string; key: string } | null;
    if (stored?.payload === payload) return stored.key;
  } catch { /* A new key is safe for an invalid stored checkout. */ }
  const key = crypto.randomUUID();
  sessionStorage.setItem('shopstream-checkout', JSON.stringify({ payload, key }));
  return key;
}

export function CartPage() {
  const cart = useCart();
  const navigate = useNavigate();
  const [submitting, setSubmitting] = useState(false);
  const [refreshing, setRefreshing] = useState(true);
  const [error, setError] = useState('');
  const [refreshError, setRefreshError] = useState('');
  const submittingRef = useRef(false);
  const refreshProducts = useRef(cart.refreshProduct);
  refreshProducts.current = cart.refreshProduct;
  const productIds = cart.lines.map((line) => line.product.id).sort().join(',');

  useEffect(() => {
    const controller = new AbortController();
    setRefreshing(true);
    setRefreshError('');
    const ids = productIds.split(',').filter(Boolean);
    Promise.all(ids.map((id) => store.product(id, controller.signal)))
      .then((products) => { if (!controller.signal.aborted) products.forEach((product) => refreshProducts.current(product)); })
      .catch((error) => { if (!controller.signal.aborted) setRefreshError(errorMessage(error)); })
      .finally(() => { if (!controller.signal.aborted) setRefreshing(false); });
    return () => controller.abort();
  }, [productIds]);

  const unavailable = cart.lines.some((line) => line.quantity > line.product.stockLevel || line.product.status === 'OUT_OF_STOCK');
  async function place(event: FormEvent) {
    event.preventDefault();
    if (submittingRef.current || unavailable || refreshing || cart.lines.length === 0) return;
    const body = {
      customerEmail: cart.email.trim().toLowerCase(),
      lines: cart.lines.map((line) => ({ productId: line.product.id, quantity: line.quantity }))
        .sort((a, b) => a.productId.localeCompare(b.productId)),
    };
    const key = checkoutKey(JSON.stringify(body));
    setError('');
    setSubmitting(true);
    submittingRef.current = true;
    try {
      const order = await store.placeOrder(body, key);
      sessionStorage.removeItem('shopstream-checkout');
      cart.clear();
      navigate('/orders/confirmation/' + order.id, { state: { order } });
    } catch (error) {
      setError(errorMessage(error));
      const refreshed = await Promise.allSettled(cart.lines.map((line) => store.product(line.product.id)));
      refreshed.forEach((result) => { if (result.status === 'fulfilled') cart.refreshProduct(result.value); });
    } finally {
      setSubmitting(false);
      submittingRef.current = false;
    }
  }

  return <main className="main-container checkout-page">
    <Link to="/" className="back-link"><ArrowLeft size={17} /> Continue shopping</Link>
    <div className="page-title"><h1>Your shopping bag</h1><p>{cart.count} {cart.count === 1 ? 'item' : 'items'} ready for checkout</p></div>
    {cart.lines.length === 0 ? <EmptyState title="Your bag is empty" text="Find something that fits your everyday." >
      <Link to="/" className="primary-button"><ShoppingBag size={18} /> Explore the collection</Link>
    </EmptyState> : <div className="checkout-layout">
      <section className="cart-panel">
        {refreshError && <ErrorMessage>{refreshError}</ErrorMessage>}
        {cart.lines.map(({ product, quantity }) => <article className="cart-row" key={product.id}>
          <Link to={'/products/' + product.id}><ProductImage product={product} /></Link>
          <div className="cart-info"><Link to={'/products/' + product.id}>{product.name}</Link><p>{money(product.price)} each</p>
            {quantity > product.stockLevel && <span className="cart-stock-warning">Only {product.stockLevel} available</span>}
            <div className="quantity-control small">
              <button disabled={submitting} aria-label={'Decrease ' + product.name + ' quantity'} onClick={() => cart.setQuantity(product.id, quantity - 1)}><Minus size={15} /></button>
              <span>{quantity}</span>
              <button disabled={submitting || quantity >= product.stockLevel} aria-label={'Increase ' + product.name + ' quantity'} onClick={() => cart.setQuantity(product.id, quantity + 1)}><Plus size={15} /></button>
            </div>
          </div>
          <div className="cart-line-total"><strong>{money(product.price * quantity)}</strong>
            <button className="icon-button" disabled={submitting} aria-label={'Remove ' + product.name} onClick={() => cart.remove(product.id)}><Trash2 size={18} /></button>
          </div>
        </article>)}
      </section>
      <form className="order-summary" onSubmit={place}>
        <h2>Order summary</h2>
        <div className="summary-row"><span>Subtotal</span><span>{money(cart.subtotal)}</span></div>
        <div className="summary-row total"><strong>Total</strong><strong>{money(cart.subtotal)}</strong></div>
        <label className="field-label" htmlFor="email">Email address</label>
        <input id="email" className="field-input" type="email" required maxLength={254} placeholder="you@example.com"
          value={cart.email} onChange={(event) => cart.setEmail(event.target.value)} disabled={submitting} />
        <p className="field-help">Use this email to find your order later.</p>
        {unavailable && <ErrorMessage>Adjust quantities for unavailable items before placing your order.</ErrorMessage>}
        {error && <ErrorMessage>{error}</ErrorMessage>}
        <button className="primary-button place-button" disabled={submitting || refreshing || unavailable || !!refreshError} type="submit">
          {submitting ? 'Placing order…' : refreshing ? 'Checking availability…' : 'Place order'} <ArrowRight size={18} />
        </button>
      </form>
    </div>}
  </main>;
}
