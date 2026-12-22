import { useEffect, useRef, useState, type FormEvent } from 'react';
import { ArrowUp, Bot, CheckCircle2, Loader2, Sparkles, X } from 'lucide-react';
import { Link } from 'react-router-dom';
import { store } from '../api/store';
import type { ChatResponse } from '../types';
import { errorMessage, money } from './format';
import { useCart } from '../context/CartContext';
import { ProductImage } from './ProductCard';

type Message = { role: 'user' | 'assistant'; text: string; response?: ChatResponse; error?: boolean };

function sessionId() {
  const previous = sessionStorage.getItem('shopstream-chat-id');
  if (previous) return previous;
  const id = crypto.randomUUID();
  sessionStorage.setItem('shopstream-chat-id', id);
  return id;
}

const ideas = ['Find something for my commute', 'A gift for someone who runs', 'What goes with a pour-over set?'];
const toolLabels: Record<string, string> = { searchProducts: 'Searched catalog', getProduct: 'Checked product details',
  getRelated: 'Found related items', prepareOrder: 'Prepared order', placeOrder: 'Placed order' };

export function ChatDrawer({ open, close }: { open: boolean; close: () => void }) {
  const cart = useCart();
  const [session] = useState(sessionId);
  const [messages, setMessages] = useState<Message[]>([]);
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const busyRef = useRef(false);
  const bottom = useRef<HTMLDivElement>(null);
  const composer = useRef<HTMLInputElement>(null);
  const lastMessage = messages[messages.length - 1];
  const pending = lastMessage?.response?.pendingOrder;

  useEffect(() => { if (open) { bottom.current?.scrollIntoView({ behavior: 'smooth', block: 'end' }); } }, [messages, busy, open]);
  useEffect(() => {
    if (!open) return;
    composer.current?.focus();
    function keydown(event: KeyboardEvent) { if (event.key === 'Escape') close(); }
    document.addEventListener('keydown', keydown);
    return () => document.removeEventListener('keydown', keydown);
  }, [open, close]);

  async function send(value: string, action?: 'CONFIRM' | 'CANCEL', token?: string) {
    if (!value.trim() || busyRef.current) return;
    busyRef.current = true;
    setBusy(true); setText('');
    setMessages((previous) => [...previous, { role: 'user', text: value }]);
    try {
      const response = await store.chat(session, value, action, token);
      if (response.order) cart.setEmail(response.order.customerEmail);
      setMessages((previous) => [...previous, { role: 'assistant', text: response.text, response }]);
    } catch (error) {
      setMessages((previous) => [...previous, { role: 'assistant', text: errorMessage(error), error: true }]);
    } finally { setBusy(false); busyRef.current = false; }
  }

  function submit(event: FormEvent) { event.preventDefault(); void send(text); }

  if (!open) return null;
  return <div className="drawer-overlay" onMouseDown={(event) => { if (event.target === event.currentTarget) close(); }}>
    <aside className="chat-drawer" role="dialog" aria-modal="true" aria-label="Shopping assistant">
      <header className="chat-header"><div className="chat-avatar"><Sparkles size={24} /></div><div><strong>ShopStream Assistant</strong><span>Find, compare, and order with chat</span></div><button className="icon-button" onClick={close} aria-label="Close shopping assistant"><X size={23} /></button></header>
      <div className="chat-messages" aria-live="polite">
        <div className="chat-message assistant"><div className="chat-bubble">Hi! I'm your shopping assistant. Tell me what you're looking for and I'll help you find it.</div></div>
        {messages.length === 0 && <div className="chat-ideas">{ideas.map((idea) => <button key={idea} onClick={() => void send(idea)}>{idea}<ArrowUp size={14} /></button>)}</div>}
        {messages.map((message, index) => <div key={index} className={'chat-message ' + message.role}>
          <div className={'chat-bubble ' + (message.error ? 'chat-error' : '')}>{message.text}</div>
          {message.response && <>
            {message.response.toolCalls.length > 0 && <div className="tool-activity">{message.response.toolCalls.map((tool, i) => <span key={i}><CheckCircle2 size={13} /> {toolLabels[tool.name] ?? tool.name}</span>)}</div>}
            {message.response.suggestedProducts.map((product) => <article className="chat-product" key={product.id}>
              <Link to={'/products/' + product.id} onClick={close}><ProductImage product={product} /></Link>
              <div><Link to={'/products/' + product.id} onClick={close}>{product.name}</Link><span>{money(product.price)} · {product.stockLevel} available</span>
                <button disabled={busy} onClick={() => void send('Show complements for ' + product.id)}>See accessories</button>
              </div>
            </article>)}
            {message.response.pendingOrder && <div className="chat-pending"><strong>Order preview</strong><span>{message.response.pendingOrder.customerEmail}</span>
              {message.response.pendingOrder.lines.map((line) => <div className="chat-pending-line" key={line.productId}><span>{line.quantity} × {line.productName}</span><strong>{money(line.lineTotal)}</strong></div>)}
              <div className="chat-pending-total"><span>Total</span><strong>{money(message.response.pendingOrder.subtotal)}</strong></div>
              {index === messages.length - 1 && <div className="chat-confirm"><button className="secondary-button" disabled={busy} onClick={() => void send('Cancel order', 'CANCEL')}>Cancel</button>
                <button className="primary-button" disabled={busy} onClick={() => void send('Yes, place it', 'CONFIRM', pending?.confirmationToken)}>Confirm order</button></div>}
            </div>}
            {message.response.order && <Link className="chat-order-link" to={'/orders/' + message.response.order.id} onClick={close}><CheckCircle2 size={18} /> View {message.response.order.orderNumber}</Link>}
          </>}
        </div>)}
        {busy && <div className="chat-message assistant"><div className="chat-bubble chat-typing"><Loader2 size={17} className="spin" /> Working on it…</div></div>}
        <div ref={bottom} />
      </div>
      <form className="chat-composer" onSubmit={submit}><div><Bot size={19} /><input ref={composer} value={text} onChange={(event) => setText(event.target.value)} placeholder="Ask about a product…" maxLength={2000} aria-label="Message shopping assistant" /><button type="submit" disabled={busy || !text.trim()} aria-label="Send chat message"><ArrowUp size={21} /></button></div></form>
    </aside>
  </div>;
}
