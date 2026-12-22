import { useEffect, useState, type FormEvent } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { ArrowDownRight, ArrowLeft, ArrowRight, ArrowUpRight, Check, Search, Sparkles, X } from 'lucide-react';
import { store } from '../api/store';
import type { Category, Product, SearchResponse } from '../types';
import { categories, errorMessage } from '../components/format';
import { ProductCard, ProductSkeleton } from '../components/ProductCard';
import { EmptyState, ErrorMessage } from '../components/Feedback';

const prompts = ['Gift for someone who runs', 'Something for my home office', 'Morning coffee ritual'];

export function CatalogPage() {
  const [params, setParams] = useSearchParams();
  const query = params.get('q')?.trim() ?? '';
  const category = categories.find((item) => item.value === params.get('category'))?.value;
  const page = Math.max(0, Number(params.get('page')) || 0);
  const [draft, setDraft] = useState(query);
  const [products, setProducts] = useState<Product[]>([]);
  const [search, setSearch] = useState<SearchResponse | null>(null);
  const [total, setTotal] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [retry, setRetry] = useState(0);

  useEffect(() => { setDraft(query); }, [query]);

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    setError('');
    setSearch(null);
    async function load() {
      try {
        if (query) {
          const result = await store.search(query, category, controller.signal);
          if (controller.signal.aborted) return;
          setSearch(result);
          setProducts(result.results.map((item) => item.product));
          setTotal(result.results.length);
          setTotalPages(1);
        } else {
          const result = await store.products(page, category, controller.signal);
          if (controller.signal.aborted) return;
          setProducts(result.content);
          setTotal(result.totalElements);
          setTotalPages(result.totalPages);
        }
      } catch (error) {
        if (!controller.signal.aborted) setError(errorMessage(error));
      } finally {
        if (!controller.signal.aborted) setLoading(false);
      }
    }
    void load();
    return () => controller.abort();
  }, [query, category, page, retry]);

  function applySearch(value: string) {
    const next = new URLSearchParams();
    if (value.trim()) next.set('q', value.trim());
    if (category) next.set('category', category);
    setParams(next);
  }

  function chooseCategory(value?: Category) {
    const next = new URLSearchParams();
    if (query) next.set('q', query);
    if (value) next.set('category', value);
    setParams(next);
  }

  function navigatePage(value: number) {
    const next = new URLSearchParams(params);
    next.set('page', String(value));
    setParams(next);
    scrollToCatalog();
  }

  function scrollToCatalog() {
    document.getElementById('catalog')?.scrollIntoView({ behavior: 'smooth' });
  }

  function submit(event: FormEvent) {
    event.preventDefault();
    applySearch(draft);
  }

  return <main className="main-container">
    <section className="hero">
      <div className="hero-content">
        <div className="hero-kicker"><Sparkles size={15} /> A smarter way to shop</div>
        <h1>Find what fits<br />your everyday.</h1>
        <p>Tell us what you need, in your own words. Discover products for the moments that matter.</p>
        <form className="hero-search" onSubmit={submit}>
          <Search className="search-icon" size={21} strokeWidth={1.8} />
          <input aria-label="Search products by meaning" value={draft} onChange={(event) => setDraft(event.target.value)}
            placeholder="Try “wireless listening for commuting”" maxLength={500} />
          {draft && <button type="button" className="clear-search" aria-label="Clear search" onClick={() => { setDraft(''); applySearch(''); }}><X size={16} /></button>}
          <button type="submit" className="search-submit"><span>Search</span><ArrowRight size={17} /></button>
        </form>
        <div className="hero-prompts">
          <span>Try searching</span>
          {prompts.map((prompt) => <button key={prompt} onClick={() => { setDraft(prompt); applySearch(prompt); }}>
            {prompt} <ArrowUpRight size={12} /></button>)}
        </div>
      </div>
      <div className="hero-art">
        <Link className="hero-photo hero-photo-primary" to="/?category=HOME" onClick={scrollToCatalog} aria-label="Explore Home & living">
          <img src="/products/coffee.webp" alt="Ceramic pour-over coffee dripper and glass carafe" />
          <span>Home & living <ArrowUpRight size={16} /></span>
        </Link>
        <Link className="hero-photo hero-photo-top" to="/?category=ELECTRONICS" onClick={scrollToCatalog} aria-label="Explore Electronics">
          <img src="/products/earbuds.webp" alt="Wireless earbuds in their charging case" /><span>Electronics <ArrowUpRight size={15} /></span>
        </Link>
        <Link className="hero-photo hero-photo-bottom" to="/?category=APPAREL" onClick={scrollToCatalog} aria-label="Explore Apparel">
          <img src="/products/shorts.webp" alt="Navy running shorts" /><span>Apparel <ArrowUpRight size={15} /></span>
        </Link>
      </div>
    </section>

    <section id="catalog" className="catalog-section">
      <div className="catalog-heading">
        <div>
          <h2>{query ? 'Search results' : 'Explore the collection'}</h2>
          <p>{query ? <>Results for “{query}”</> : 'Thoughtful finds across home, tech and everyday essentials.'}</p>
        </div>
        {query && <button className="text-button clear-results" onClick={() => applySearch('')}>Clear search <X size={16} /></button>}
      </div>
      <div className="filter-bar">
        <div className="filters" aria-label="Filter by category">
          <button className={!category ? 'filter active' : 'filter'} onClick={() => chooseCategory()}>{!category && <Check size={15} />} All products</button>
          {categories.map((item) => <button className={category === item.value ? 'filter active' : 'filter'} key={item.value}
            onClick={() => chooseCategory(item.value)}>{category === item.value && <Check size={15} />}{item.label}</button>)}
        </div>
        {!loading && !error && <span className="result-count">{total} {total === 1 ? 'product' : 'products'}</span>}
      </div>
      {search && !error && <div className={'search-status ' + (search.searchMode === 'KEYWORD_FALLBACK' ? 'fallback' : '')}>
        <Sparkles size={17} /> {search.searchMode === 'KEYWORD_FALLBACK'
          ? 'Keyword fallback — semantic search is temporarily unavailable.'
          : 'Semantic matches ranked by relevance'} <ArrowDownRight size={15} />
      </div>}
      {error ? <ErrorMessage retry={() => setRetry(retry + 1)}>{error}</ErrorMessage> : loading
        ? <div className="product-grid">{Array.from({ length: 8 }, (_, index) => <ProductSkeleton key={index} />)}</div>
        : products.length > 0
          ? <div className="product-grid">{products.map((product, index) =>
              <ProductCard key={product.id} product={product} rank={search ? index + 1 : undefined} />)}</div>
          : <EmptyState title="No matching products" text="Try a different search or choose another category.">
              <button className="primary-button" onClick={() => { setDraft(''); setParams({}); }}>Browse all products</button>
            </EmptyState>}
      {!loading && !error && !query && totalPages > 1 && <div className="pagination">
        <button className="secondary-button" onClick={() => navigatePage(page - 1)} disabled={page === 0}><ArrowLeft size={16} /> Previous</button>
        <span>Page {page + 1} of {totalPages}</span>
        <button className="secondary-button" onClick={() => navigatePage(page + 1)} disabled={page >= totalPages - 1}>Next <ArrowRight size={16} /></button>
      </div>}
    </section>
  </main>;
}
