import { useEffect, useState, type FormEvent } from 'react';
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, ArrowRight, Check, CheckCircle2, Package, Search } from 'lucide-react';
import { useCart } from '../context/CartContext';
import { store } from '../api/store';
import type { Order } from '../types';
import { OrderDetails } from '../components/OrderDetails';
import { EmptyState, ErrorMessage } from '../components/Feedback';
import { date, errorMessage, money } from '../components/format';

export function OrderHistoryPage() {
  const cart = useCart();
  const navigate = useNavigate();
  const [email, setEmail] = useState(cart.email);
  const [orderNumber, setOrderNumber] = useState('');
  const [orders, setOrders] = useState<Order[]>([]);
  const [loading, setLoading] = useState(false);
  const [hasLoaded, setHasLoaded] = useState(false);
  const [error, setError] = useState('');

  async function findHistory(value: string, signal?: AbortSignal) {
    setLoading(true);
    setError('');
    try {
      const result = await store.history(value.trim(), signal);
      if (!signal?.aborted) { setOrders(result); setHasLoaded(true); }
    } catch (error) {
      if (!signal?.aborted) setError(errorMessage(error));
    } finally {
      if (!signal?.aborted) setLoading(false);
    }
  }

  useEffect(() => {
    if (!cart.email) return;
    const controller = new AbortController();
    void findHistory(cart.email, controller.signal);
    return () => controller.abort();
  }, []);

  async function lookup(event: FormEvent) {
    event.preventDefault();
    const normalized = email.trim().toLowerCase();
    cart.setEmail(normalized);
    if (orderNumber.trim()) {
      setLoading(true); setError('');
      try {
        const order = await store.order(orderNumber.trim(), normalized);
        navigate('/orders/' + order.id, { state: { order } });
      } catch (error) {
        setError(errorMessage(error));
      } finally { setLoading(false); }
    } else {
      await findHistory(normalized);
    }
  }

  return <main className="main-container orders-page">
    <Link className="back-link" to="/"><ArrowLeft size={17} /> Back to collection</Link>
    <div className="page-title"><h1>My orders</h1><p>Find and revisit your past purchases.</p></div>
    <form className="lookup-box" onSubmit={lookup}>
      <div className="lookup-field"><label htmlFor="lookup-email">Email address</label><input type="email" id="lookup-email" className="field-input" required value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" /></div>
      <div className="lookup-field"><label htmlFor="order-number">Order number or ID <span>(optional)</span></label><input id="order-number" className="field-input" value={orderNumber} onChange={(event) => setOrderNumber(event.target.value)} placeholder="SS-…" /></div>
      <button className="primary-button" disabled={loading}><Search size={18} /> {loading ? 'Looking up…' : 'Find orders'}</button>
    </form>
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {loading ? <div className="skeleton history-skeleton" /> : hasLoaded && orders.length === 0
      ? <EmptyState title="No orders found" text="Check the email you used at checkout, or browse the collection." />
      : orders.length > 0 ? <div className="history-list">{orders.map((order) => <Link to={'/orders/' + order.id} state={{ order }} className="history-row" key={order.id}>
        <span className="history-icon"><Package size={23} strokeWidth={1.5} /></span>
        <div className="history-info"><strong>{order.orderNumber}</strong><span>{date(order.createdAt)} · {order.lines.reduce((sum, item) => sum + item.quantity, 0)} items</span></div>
        <span className="order-status"><CheckCircle2 size={15} /> Placed</span>
        <strong>{money(order.subtotal)}</strong><ArrowRight size={18} />
      </Link>)}</div> : <EmptyState title="Find your orders" text="Enter the email you used at checkout to see your order history." />}
  </main>;
}

export function OrderDetailPage({ confirmation = false }: { confirmation?: boolean }) {
  const { id = '' } = useParams();
  const location = useLocation();
  const cart = useCart();
  const existing = (location.state as { order?: Order } | null)?.order;
  const [email, setEmail] = useState(cart.email);
  const [order, setOrder] = useState<Order | null>(existing?.id === id ? existing : null);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(!order && !!cart.email);

  async function getOrder(value: string, signal?: AbortSignal) {
    setLoading(true); setError('');
    try {
      const result = await store.order(id, value.trim(), signal);
      if (!signal?.aborted) setOrder(result);
    } catch (error) {
      if (!signal?.aborted) setError(errorMessage(error));
    } finally { if (!signal?.aborted) setLoading(false); }
  }

  useEffect(() => {
    if (existing?.id === id && existing.customerEmail === cart.email) {
      setOrder(existing); return;
    }
    setOrder(null);
    if (!cart.email) { setLoading(false); return; }
    const controller = new AbortController();
    void getOrder(cart.email, controller.signal);
    return () => controller.abort();
  }, [id]);

  function submit(event: FormEvent) {
    event.preventDefault();
    cart.setEmail(email.trim().toLowerCase());
    void getOrder(email);
  }

  return <main className="main-container order-detail-page">
    <Link className="back-link" to="/orders"><ArrowLeft size={17} /> My orders</Link>
    {confirmation && order ? <div className="confirmation-heading"><div className="confirmation-check"><Check size={32} strokeWidth={2} /></div><h1>Order placed!</h1><p>Thank you for shopping with ShopStream. Your order is ready to view.</p></div>
      : <div className="page-title"><h1>Order details</h1><p>Review the items and total for your purchase.</p></div>}
    {error && <ErrorMessage>{error}</ErrorMessage>}
    {loading ? <div className="skeleton order-loading" /> : order
      ? <><OrderDetails order={order} /><div className="order-actions">
          <Link to="/" className="secondary-button">Continue shopping</Link>
          {confirmation && <Link to={'/orders/' + order.id} className="primary-button">View order <ArrowRight size={17} /></Link>}
        </div></>
      : <form className="email-lookup" onSubmit={submit}><label htmlFor="detail-email">Verify your checkout email</label>
          <input id="detail-email" type="email" required className="field-input" value={email} onChange={(event) => setEmail(event.target.value)} placeholder="you@example.com" />
          <button className="primary-button" type="submit">View order <ArrowRight size={17} /></button></form>}
  </main>;
}
