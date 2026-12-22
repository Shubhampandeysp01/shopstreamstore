import { useEffect, useState } from 'react';
import { Link, NavLink, Route, Routes, useLocation } from 'react-router-dom';
import { ArrowRight, CheckCircle2, ShoppingBag, Sparkles, X } from 'lucide-react';
import { CartProvider, useCart } from './context/CartContext';
import { CatalogPage } from './pages/CatalogPage';
import { ProductPage } from './pages/ProductPage';
import { CartPage } from './pages/CartPage';
import { OrderDetailPage, OrderHistoryPage } from './pages/OrderPages';
import { ChatDrawer } from './components/ChatDrawer';
import { EmptyState } from './components/Feedback';

function Layout() {
  const cart = useCart();
  const [chatOpen, setChatOpen] = useState(false);
  const location = useLocation();
  useEffect(() => { window.scrollTo({ top: 0 }); }, [location.pathname]);

  return <>
    <header className="site-header">
      <div className="header-content">
        <Link to="/" className="brand" aria-label="ShopStream home"><span className="brand-mark"><ShoppingBag size={23} strokeWidth={1.8} /></span><span>shopstream<span className="brand-dot">.</span></span></Link>
        <nav className="main-nav" aria-label="Main navigation">
          <NavLink to="/" end>Explore</NavLink>
          <NavLink to="/orders">My orders</NavLink>
        </nav>
        <div className="header-actions">
          <button className="assistant-button" aria-label="Ask assistant" onClick={() => setChatOpen(true)}><Sparkles size={17} /><span>Ask assistant</span></button>
          <Link to="/cart" className="bag-link" aria-label={`Shopping bag, ${cart.count} items`}><ShoppingBag size={21} strokeWidth={1.7} /><span className="bag-count">{cart.count}</span></Link>
        </div>
      </div>
    </header>
    <Routes>
      <Route path="/" element={<CatalogPage />} />
      <Route path="/products/:id" element={<ProductPage />} />
      <Route path="/cart" element={<CartPage />} />
      <Route path="/orders" element={<OrderHistoryPage />} />
      <Route path="/orders/confirmation/:id" element={<OrderDetailPage confirmation />} />
      <Route path="/orders/:id" element={<OrderDetailPage />} />
      <Route path="*" element={<main className="main-container"><EmptyState title="Page not found" text="Let's get you back to the collection."><Link to="/" className="primary-button">Explore <ArrowRight size={17} /></Link></EmptyState></main>} />
    </Routes>
    <footer className="site-footer"><div><Link to="/" className="brand small">shopstream<span className="brand-dot">.</span></Link><span>Find what fits your everyday.</span></div><Link to="/orders">Order history</Link></footer>
    <ChatDrawer open={chatOpen} close={() => setChatOpen(false)} />
    {cart.notice && <div className="cart-toast" role="status"><CheckCircle2 size={21} /><span>{cart.notice}</span><Link to="/cart" onClick={cart.dismissNotice}>View bag</Link><button className="icon-button" onClick={cart.dismissNotice} aria-label="Dismiss notification"><X size={18} /></button></div>}
  </>;
}

export default function App() {
  return <CartProvider><Layout /></CartProvider>;
}
