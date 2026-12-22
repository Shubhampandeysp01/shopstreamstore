import { CheckCircle2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { Order } from '../types';
import { date, money } from './format';

export function OrderDetails({ order }: { order: Order }) {
  return <section className="order-details">
    <div className="order-details-head">
      <div><span className="muted-label">Order number</span><h2>{order.orderNumber}</h2><p>{date(order.createdAt)}</p></div>
      <span className="order-status"><CheckCircle2 size={16} /> Placed</span>
    </div>
    <div className="order-customer"><span className="muted-label">Customer email</span><strong>{order.customerEmail}</strong></div>
    <div className="order-table">
      {order.lines.map((line) => <div className="order-table-row" key={line.productId}>
        <div><Link to={'/products/' + line.productId}>{line.productName}</Link><p>{line.quantity} × {money(line.unitPrice)}</p></div>
        <strong>{money(line.lineTotal)}</strong>
      </div>)}
    </div>
    <div className="order-detail-total"><strong>Order total</strong><strong>{money(order.subtotal)}</strong></div>
  </section>;
}
