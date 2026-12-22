# ShopStream Store

A Java and React storefront for discovering products by meaning, exploring related items and placing guest orders. The shopping assistant uses the same REST APIs as the storefront.

## Quick start

### Prerequisites

- Java 17 or newer
- Node.js 20.19+ or 22.12+ and npm
- Ollama for semantic search and conversational shopping

The default embedding model is **Nomic Embed Text** (`nomic-embed-text`, 768 dimensions). The default conversational model is **Qwen 2.5 3B** (`qwen2.5:3b`). Both run locally through Ollama's OpenAI-compatible API. The project works with a configurable remote provider too.

### 1. Start Ollama

In a terminal, run:

```bash
ollama serve
```

In another terminal, download the models once:

```bash
ollama pull nomic-embed-text
ollama pull qwen2.5:3b
```

If Ollama is already running, skip the serve command. Model downloads are one-time setup. The catalog, keyword fallback, cart and orders are usable even when Ollama is stopped.

### 2. Start the Java backend

```bash
cd backend
./mvnw spring-boot:run
```

On a Mac where Java 17 was installed using Homebrew, set `JAVA_HOME` before running Maven if necessary:

```bash
export JAVA_HOME="$(brew --prefix openjdk@17)/libexec/openjdk.jdk/Contents/Home"
```

Windows users can run `mvnw.cmd spring-boot:run`. Maven and the dependencies download on the first run. The backend is available at [http://127.0.0.1:8080](http://127.0.0.1:8080). The catalog is seeded automatically, and the embedding index builds in the background. Look for the log message `Indexed 18 products with nomic-embed-text (768 dimensions)`.

### 3. Start the React storefront

In a separate terminal:

```bash
cd frontend
npm ci
npm run dev
```

Open **[http://127.0.0.1:5173](http://127.0.0.1:5173)**. Vite proxies calls to the backend. Product photos and fonts are bundled locally.

## Architecture

```mermaid
flowchart LR
    UI[React storefront] --> API[Spring Boot REST controllers]
    API --> Catalog
    API --> Search
    API --> Discovery
    API --> Orders
    API --> Assistant
    Catalog --> DB[(H2)]
    Orders --> DB
    Search --> Index[In-memory product vectors]
    Discovery --> Index
    Search --> Ollama[Nomic embedding provider]
    Index --> Ollama
    Assistant --> Chat[Qwen chat provider]
    Assistant --> Tools[Storefront HTTP client]
    Tools --> API
```

The product catalog and orders persist in a file-backed H2 database under `backend/data`. Startup inserts missing seed products without resetting existing stock. Product embeddings are rebuilt in memory and use cosine similarity. Search combines vector similarity and lexical matching, with clearly labeled keyword fallback. Both related-item providers consult the catalog.

Orders run in a single database transaction. The service locks requested products in sorted ID order, validates stock, saves historical names and pricing, decrements stock and commits. The optional idempotency key identifies retries of the same checkout. The store uses guest email for order lookup and history.

The AI assistant has read tools for semantic search, product detail and related items, plus a preview tool. Only the server can call the actual order endpoint, after the shopper confirms the exact preview.

## Project structure

| Directory | Purpose |
|---|---|
| `backend/src/main/java/com/shopstream/store/catalog` | Product model, persistence and catalog API |
| `backend/src/main/java/com/shopstream/store/search` | Provider adapter, indexing, cosine and hybrid search |
| `backend/src/main/java/com/shopstream/store/discovery` | Similar alternatives and accessory mappings |
| `backend/src/main/java/com/shopstream/store/order` | Order domain, atomic checkout, idempotency and lookup |
| `backend/src/main/java/com/shopstream/store/assistant` | Chat gateway, tool registry, preview and confirmation |
| `frontend/src` | Catalog, detail, cart, orders, assistant drawer, styles |
| `frontend/public/products` | Generated product catalog photography |
| `backend/src/test` | Integration and assistant regression tests |

## API

| Method | Endpoint | Parameters or body |
|---|---|---|
| GET | `/products` | Optional `page=0&size=12&category=HOME&q=coffee` |
| GET | `/products/{id}` | Product ID such as PRD-001 |
| POST | `/search/semantic` | `{"query":"morning coffee ritual","limit":10}` |
| GET | `/products/{id}/related` | `type=SIMILAR` or `type=COMPLEMENT` |
| POST | `/orders` | Guest email and product IDs/quantities, optional Idempotency-Key header |
| GET | `/orders/{id}` | Internal UUID or public order number, optional `customerEmail` |
| GET | `/orders` | Required `customerEmail` |
| POST | `/assistant/chat` | Session ID, message, optional confirmation token and action |

### Semantic search

```bash
curl -s http://127.0.0.1:8080/search/semantic \
  -H 'Content-Type: application/json' \
  -d '{"query":"wireless listening for commuting","limit":3}'
```

The actual local-model result includes product details, rank, score and `searchMode: HYBRID`. Cosine is mapped from [-1, 1] to [0, 1], then combined with lexical token coverage using 85% vector similarity and 15% keyword score. Nomic uses `search_document:` for indexed product text and `search_query:` for customer queries. Each seed's catalog text includes name, descriptions, category and tags.

The lexical-only catalog endpoint searches product names and tags:

```bash
curl -s 'http://127.0.0.1:8080/products?q=wireless%20listening%20for%20commuting'
```

### Order example

The example creates a real local order and changes stock.

```bash
curl -s http://127.0.0.1:8080/orders \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: examples-checkout-001' \
  -d '{"customerEmail":"demo@example.com","lines":[{"productId":"PRD-001","quantity":1},{"productId":"PRD-007","quantity":1}]}'

curl -s 'http://127.0.0.1:8080/orders?customerEmail=demo%40example.com'
```

A successful response contains an ID, human-readable order number, status, price snapshots and subtotal of $124.98 at initial catalog prices. Reusing the same key with the identical normalized request returns the committed order. Missing products return 404, invalid input returns 400, and stock or idempotency conflicts return 409.

## Live walkthrough

1. Open the storefront. Search for **wireless listening for commuting**. Nomic should rank Wireless Earbuds Pro first. Compare against the keyword-only catalog call above.
2. Open the earbuds detail. Show the **Complete the set** recommendations including Portable Charger 20K, plus the **Similar products** section.
3. Add the earbuds and charger to the cart. Confirm both quantities are one and the total is $124.98.
4. Enter a guest email and click **Place order**. Show the generated order number, line prices and confirmed status. Open My orders and retrieve the order using the same email or public number.
5. Explain the stock transaction and demonstrate the insufficient-stock response using a quantity larger than the available stock. The database should retain all previous stock quantities on that failed request.
6. Open **Ask assistant**. Try “Find wireless listening for commuting”, then “Show complements for PRD-001”. Ask “Prepare an order for one PRD-001 and one PRD-007 for demo@example.com”. The assistant displays a pending summary. Click **Confirm order**, then follow the returned order link.
7. Demonstrate fallback by starting the backend with an unavailable embedding endpoint, for example `EMBEDDING_BASE_URL=http://127.0.0.1:11435/v1 ./mvnw spring-boot:run`. A search returns `KEYWORD_FALLBACK` and the UI displays the degradation. Restore the default local URL for semantic searches.

## Verified search quality

Actual results from `nomic-embed-text` on the 18-product seed catalog. All three required expected items ranked first.

| Evaluation query | Rank 1 (score) | Rank 2 (score) | Rank 3 (score) |
|---|---|---|---|
| wireless listening for commuting | PRD-001 Wireless Earbuds Pro (0.8269) | PRD-018 Silent Wireless Mouse (0.7268) | PRD-011 Travel Audio Case (0.6581) |
| gift for someone who runs | PRD-008 Hoodie — Heather Grey (0.8496) | PRD-004 Running Shorts — Navy (0.7602) | PRD-013 Reflective Running Belt (0.6989) |
| morning coffee ritual | PRD-005 Ceramic Pour-Over Set (0.8711) | PRD-016 Manual Coffee Grinder (0.7244) | PRD-015 Pour-Over Paper Filters (0.7181) |

The keyword-only catalog query for “wireless listening for commuting” returned zero matches. Hybrid semantic search therefore demonstrates meaningful retrieval for shopper intent.

## Configuration

Override the following environment variables before starting the backend.

| Variable | Default |
|---|---|
| `EMBEDDING_BASE_URL` | `http://127.0.0.1:11434/v1` |
| `EMBEDDING_MODEL` | `nomic-embed-text` |
| `EMBEDDING_API_KEY` | Empty (local Ollama) |
| `CHAT_BASE_URL` | `http://127.0.0.1:11434/v1` |
| `CHAT_MODEL` | `qwen2.5:3b` |
| `CHAT_API_KEY` | Empty (local Ollama) |
| `PORT` | 8080 |
| `SERVER_ADDRESS` | 127.0.0.1 |
| `DATABASE_URL` | `jdbc:h2:file:./data/shopstream` |
| `DATABASE_USER` | sa |
| `DATABASE_PASSWORD` | Empty |
| `INTERNAL_API_URL` | `http://127.0.0.1:<PORT>` |
| `FRONTEND_ORIGIN` | `http://localhost:5173,http://127.0.0.1:5173` |

For an OpenAI-compatible remote deployment, supply base URL, key and model for each adapter (for example, `https://api.openai.com/v1` and `text-embedding-3-small` for embeddings). Restart the backend after changing models to rebuild the index. With an external local MLX or ML server, set the corresponding OpenAI-compatible endpoint and model name. Keep provider keys in the environment.

The frontend proxy can be overridden using `VITE_BACKEND_URL` before launching Vite. Example: `VITE_BACKEND_URL=http://127.0.0.1:8081 npm run dev`.

## Tests and build

```bash
cd backend
./mvnw test
```

The regression suite uses an isolated in-memory H2 database and mocked AI providers. All ten tests passed. It covers catalog and discovery, ranked search/fallback, checkout with snapshots, rollback, concurrent stock requests, retry idempotency, browser-origin compatibility and assistant confirmation/cancellation.

Live verification in an isolated test database also passed:

- Semantic search, product detail, related recommendations, two-item checkout, order detail and history in Chrome.
- Mobile catalog at a 390px viewport without horizontal overflow.
- Local Qwen assistant search, related discovery, preview, explicit order confirmation and history lookup.
- Real unavailable embedding endpoint returning `KEYWORD_FALLBACK`.
- The normal demo database retained the initial stock levels.

The discovery integration test also checks that each of the 18 seeded products returns three to six similar products and three to six complementary products.

```bash
cd frontend
npm run build
npm run preview
```

See [ADR.md](ADR.md) for the architecture decisions and [IMPLEMENTATION_PLAN.md](IMPLEMENTATION_PLAN.md) for the project plan.
