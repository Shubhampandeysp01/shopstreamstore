# ShopStream Store implementation plan

A complete, explainable implementation of the Semantic Storefront & Orders hackathon brief.

## 1. Product goal and scope

Build a working online storefront where a shopper can describe what they need in natural language, discover relevant products, explore complementary items, add products to a cart, place an order, and retrieve their order later. Provide a shopping assistant that uses the same storefront APIs.

The project will include the required features in T-1 through T-7 and target all three bonus areas (hybrid search, improved storefront UI, and shopping chat). The order API will also support idempotent retries. The user has excluded the demo video, so the README will contain a reproducible live walkthrough instead.

### Final deliverables

- A Spring Boot backend and React frontend in a single Git repository.
- A persistent, seeded catalog and order database.
- Working semantic search with real embeddings, hybrid ranking, and automatic keyword fallback.
- Similar and complementary product recommendations.
- Transaction-safe checkout, order detail and customer order history.
- A shopping assistant with a confirmation step for order placement.
- Automated regression tests for the important business rules and search behavior.
- `README.md` with quick-start instructions, API examples, and a live walkthrough.
- `ADR.md` explaining the design decisions.
- Public GitHub repository for the final submission.

Sprint 2 and Sprint 3 capabilities from the brief are future scope. Guest checkout uses an email address. Payments, shipping, tax, password authentication, inventory administration and optional order cancellation are deferred.

## 2. Technology choices

| Layer | Choice | Purpose and rationale |
|---|---|---|
| Backend | Java 17+, Spring Boot 3.x, Maven Wrapper | Build REST APIs with Spring MVC, dependency injection, validation and transactions. |
| Persistence | Spring Data JPA and file-backed H2 | Run locally with no external database setup, while preserving orders after restart. |
| Search | Local Nomic Embed Text via a configurable OpenAI-compatible provider | Use genuine dense text embeddings. Model and credentials are supplied through environment configuration. |
| Vector storage | In-memory map keyed by product ID | Search a small catalog with a straightforward cosine similarity calculation. |
| Assistant | Local Qwen 2.5 3B via an OpenAI-compatible chat provider with tool calling | Interpret customer intent and call the application's existing REST endpoints. |
| Frontend | React 18, TypeScript, Vite, React Router | Build distinct shopper views with typed API responses and simple navigation. |
| State | React Context and sessionStorage | Keep cart quantities and customer email available during the browser session. |
| Styling | CSS with reusable components and responsive layouts | Deliver a cohesive, accessible storefront with a small dependency footprint. |
| Testing | JUnit 5, Spring Boot Test, MockMvc, H2 test database | Verify transactions, validation, API contracts, indexing, search fallback and assistant confirmation. |

Use one Spring Boot application and one React application. External AI calls stay on the backend so the browser never receives provider credentials. The project starts with no AI credentials and exposes catalog browsing, keyword search, checkout and order lookup immediately. The default semantic search and assistant use locally running Ollama with the Nomic Embed Text and Qwen 2.5 3B models.

## 3. System architecture

```mermaid
flowchart LR
    Shopper[Shopper] --> UI[React storefront]
    UI --> API[Spring Boot REST API]
    API --> Catalog[Catalog service]
    API --> Search[Search service]
    API --> Related[Related items provider]
    API --> Orders[Order service]
    API --> Chat[Assistant service]
    Catalog --> DB[(H2 database)]
    Orders --> DB
    Catalog --> Index[Product embedding index]
    Search --> Index
    Search --> Embeddings[Embedding provider]
    Index --> Embeddings
    Search --> Catalog
    Related --> Catalog
    Related --> Index
    Chat --> LLM[Chat model]
    Chat --> Tools[Storefront API client]
    Tools --> API
```

### How to explain the architecture

The catalog and orders live in the database. The search service converts descriptions and customer queries into vectors, then ranks products by similarity. Recommendations use catalog data and the search index. Order placement runs inside one database transaction. The shopping assistant talks to the same REST APIs as the storefront, so every order passes through the same validation and stock checks.

## 4. Repository structure

```text
shopstreamstore/
├── backend/
│   ├── pom.xml
│   ├── mvnw
│   ├── src/main/java/com/shopstream/store/
│   │   ├── StoreApplication.java
│   │   ├── catalog/           # Product, repository, service, controller, DTOs
│   │   ├── search/            # EmbeddingGateway, index, ranking, controller
│   │   ├── discovery/         # RelatedItemsProvider and recommendation rules
│   │   ├── order/             # Order, OrderLine, checkout service and APIs
│   │   ├── assistant/         # Chat gateway, tool client, session state, controller
│   │   ├── config/            # AI configuration, HTTP timeouts and CORS
│   │   └── common/            # Consistent API errors and exception handling
│   ├── src/main/resources/
│   │   └── application.yml
│   └── src/test/java/com/shopstream/store/
├── frontend/
│   ├── package.json
│   ├── vite.config.ts
│   └── src/
│       ├── api/               # Typed API client
│       ├── components/        # Header, search, product cards, feedback and chat
│       ├── pages/             # Catalog, detail, checkout, order lookup/history
│       ├── context/           # Cart context and customer information
│       ├── styles/
│       ├── types/
│       ├── App.tsx
│       └── main.tsx
├── README.md
├── ADR.md
├── IMPLEMENTATION_PLAN.md
└── .gitignore
```

Organize code by feature. Controllers accept requests and return response DTOs, services hold business rules, and repositories manage persistence. Keep provider adapters and the recommendation interface small and independent of the UI.

## 5. Data model and seed catalog

### Database entities

| Entity | Fields | Important constraints |
|---|---|---|
| `Product` | `id`, `sku`, `name`, `shortDescription`, `description`, `category`, `price`, `stockLevel`, `tags`, `status` | Unique SKU, non-negative price/stock, category enum, status updates when stock reaches zero. |
| `Order` (table `customer_orders`) | `id`, `orderNumber`, `customerEmail`, `subtotal`, `status`, `createdAt`, `idempotencyKey`, `requestFingerprint` | Public order number unique, optional idempotency key unique, status `PLACED`. |
| `OrderLine` | `id`, `orderId`, `productId`, `productName`, `quantity`, `unitPrice` | References order and product, positive quantity, stores name and price snapshots. |

Use `BigDecimal` and fixed-scale decimal columns for money, integer quantities and UTC timestamps. Product IDs remain the `PRD-...` identifiers from the brief. Use a UUID as the order's internal ID and a readable unique number such as `SS-7A92B3F014CE` in the UI. Accept both identifiers on order lookup.

```mermaid
erDiagram
    PRODUCT ||--o{ ORDER_LINE : references
    CUSTOMER_ORDER ||--|{ ORDER_LINE : contains
    PRODUCT {
        string id PK
        string sku UK
        decimal price
        int stockLevel
        string status
    }
    CUSTOMER_ORDER {
        uuid id PK
        string orderNumber UK
        string customerEmail
        decimal subtotal
        string status
    }
    ORDER_LINE {
        uuid id PK
        uuid orderId FK
        string productId FK
        string productName
        decimal unitPrice
        int quantity
    }
```

### Seed data

Seed all six products from Addendum A with their exact product IDs, descriptions, prices and stock levels. Add approximately twelve supplementary products to give each category meaningful recommendations. Example additions include a compact USB-C hub, travel charging cable, headphone case, running socks, running belt, insulated bottle, coffee filters, coffee grinder and reusable mug. Include at least one out-of-stock example. Give each addition clear descriptions and naturally worded tags.

Implement an idempotent startup seeder that inserts missing products by ID. Existing stock levels and historical orders survive a server restart. Index the full active and out-of-stock catalog after seeding, with current availability returned from the database at search time.

## 6. API contract

Use JSON, input validation and consistent error responses across controllers. The following routes match the brief.

| Method and route | Request | Response |
|---|---|---|
| `GET /products` | `page`, `size`, optional `category`, `q` | Paginated results including product summary and page metadata. `q` searches names and tags. |
| `GET /products/{id}` | Product ID | Product details, descriptions, price, stock and status. |
| `POST /search/semantic` | `query`, optional `limit` and `category` | Ranked products, scores, ranks and `searchMode`. |
| `GET /products/{id}/related` | `type=SIMILAR` or `COMPLEMENT` | Product summaries with a short `reason`. Defaults to `SIMILAR`. |
| `POST /orders` | `customerEmail`, `lines`, optional `Idempotency-Key` header | Complete order with `id`, `orderNumber`, status, dated lines and subtotal. Returns `201` on creation and `200` on replay. |
| `GET /orders/{id}` | Order ID or public number, optional `customerEmail` | Order details. The storefront supplies email and matching is validated when present. |
| `GET /orders` | Required `customerEmail` | Shopper order history, newest first. |
| `POST /assistant/chat` | `sessionId`, `message`, optional structured interaction data | Text, tool activity, suggested products, pending summary and/or confirmed order. |

The email-based checkout and lookup follow the hackathon's simplified guest identity model. Email acts as the guest identity selector for this demo. Account authentication is deferred.

### Example payloads

Search request

```json
{"query":"wireless listening for commuting","limit":10}
```

Search response (illustrative score)

```json
{
  "query":"wireless listening for commuting",
  "searchMode":"HYBRID",
  "results":[
    {"productId":"PRD-001","name":"Wireless Earbuds Pro","price":79.99,"stockLevel":45,"status":"ACTIVE","rank":1,"score":0.91}
  ]
}
```

Order request (server reads prices directly from product records)

```json
{
  "customerEmail":"shopper@example.com",
  "lines":[
    {"productId":"PRD-001","quantity":1},
    {"productId":"PRD-007","quantity":1}
  ]
}
```

Order response (illustrative identifiers and timestamp)

```json
{
  "id":"e3fb869f-6f00-496e-ac08-9f01bc91dac7",
  "orderNumber":"SS-7A92B3F014CE",
  "customerEmail":"shopper@example.com",
  "status":"PLACED",
  "subtotal":124.98,
  "createdAt":"2026-01-01T10:00:00Z",
  "lines":[
    {"productId":"PRD-001","productName":"Wireless Earbuds Pro","quantity":1,"unitPrice":79.99,"lineTotal":79.99},
    {"productId":"PRD-007","productName":"Portable Charger 20K","quantity":1,"unitPrice":44.99,"lineTotal":44.99}
  ]
}
```

Error response

```json
{"code":"INSUFFICIENT_STOCK","message":"Wireless Earbuds Pro has only 2 units available.","productId":"PRD-001"}
```

| Status | Meaning |
|---|---|
| `400` | Blank search, invalid category, invalid email, empty cart or invalid quantity. |
| `404` | Product or order cannot be found, including an email mismatch on lookup. |
| `409` | Insufficient stock, unavailable product or reuse of an idempotency key with a different request. |
| `503` | Assistant provider unavailable. UI can continue using the storefront. |

Semantic provider failures return `200` with `searchMode: KEYWORD_FALLBACK` and keyword matches, including an empty array when the query has no keyword matches.

## 7. Feature implementation

### T-1. Catalog and API foundation (20 points)

1. Generate backend using Spring Web, Spring Data JPA, Validation, H2 and Spring Boot Test. Add Maven Wrapper and local configuration.
2. Create the product entity, category and availability enums, repository, seeder, and DTOs.
3. Implement a paginated product list and product detail. Match keyword filters case-insensitively and support category filtering.
4. Create order entities and repository methods for order number and customer email.
5. Add a controller advice that maps validation, missing-resource and business errors to the agreed JSON shape.
6. Configure the Vite proxy or a local CORS allowlist. Verify frontend and backend can communicate.

The catalog is complete when a fresh startup creates the seed data, products can be listed and found by ID, filters and pagination work, invalid requests have clear error messages, and restart preserves data.

### T-2. Semantic search and hybrid ranking (25 + 5 points)

Create an `EmbeddingGateway`, a product embedding index and a search service. Use an OpenAI-compatible embedding endpoint through a backend HTTP client with connection/read timeouts. Configure base URL, API key and embedding model through environment variables. Keep one adapter for the initial implementation, which can be replaced later by another provider.

**Indexing**

- Construct embedding text from `name + shortDescription + description + category + tags`.
- Embed each product during startup after seeding. Store normalized vectors in memory by product ID. Keep catalog indexing separate from query search.
- Build a complete new index and publish it atomically once ready. Use background initialization so an unavailable provider does not prevent storefront startup.
- Associate the index with the configured model and dimensions. Rebuild from the catalog on restart or model change. While a complete compatible index is unavailable, return keyword fallback and retry indexing periodically when provider configuration exists.
- Include real provider setup in README. Provider-generated vectors are required for semantic acceptance. Test doubles are used only in automated tests.

**Query pipeline**

1. Validate query, result limit and optional category.
2. Retrieve current matching-category products from the database.
3. Embed the customer's query using the same model as the product index.
4. Calculate cosine similarity, which measures the angle between two vectors. A larger value represents more closely aligned meanings.
5. Compute a lexical score between 0 and 1 using the fraction of normalized query tokens that match product names, description or tags. A query with zero matched tokens has lexical score 0.
6. Convert cosine similarity from [-1, 1] to [0, 1] and calculate `hybridScore = 0.85 * vectorScore + 0.15 * lexicalScore`. Use this as the initial, documented weighting.
7. Sort descending, with product ID as a deterministic tie-breaker. Apply the requested limit and include live price and availability, rank and score in each result. Return `searchMode: HYBRID`.
8. If the provider throws an error, the index is unavailable, or vector dimensions mismatch, use a keyword-only ranking and label the result `KEYWORD_FALLBACK`.

Default limit is 10 (bounded to 1–50). Include out-of-stock products with their current status so customers can discover them while purchase controls remain disabled.

**Evaluation queries**

| Query | Expected semantic result in top 3 |
|---|---|
| `wireless listening for commuting` | `PRD-001`, Wireless Earbuds Pro |
| `gift for someone who runs` | `PRD-004` or `PRD-008`, Running Shorts or Hoodie |
| `morning coffee ritual` | `PRD-005`, Ceramic Pour-Over Set |

Run the three exact queries against the real configured provider, capture their actual top-three results in README, and compare at least one with `GET /products?q=...`. If the rankings need improvement, adjust product descriptions and weights transparently and record what was changed. Test forced provider failure separately.

### T-3. Product discovery (15 points)

Define `RelatedItemsProvider` with a method accepting a product ID, relationship type and requested limit. Implement two strategies.

- **SIMILAR:** select other products in the same category, rank by vector similarity when ready, otherwise by tag overlap and stable ID. Exclude the current product, prefer available products and return a reason such as “Alternative wireless audio product” or “Same category”.
- **COMPLEMENT:** use transparent product-to-product mappings for accessories that work together. Add rules in both directions where appropriate. Return contextual reasons like “Keeps your earbuds charged while travelling” or “Replacement filters for your pour-over set”.

Example mappings

| Product | Complementary items |
|---|---|
| Wireless Earbuds Pro | Portable Charger 20K, travel charging cable, headphone case |
| Ceramic Pour-Over Set | Coffee filters, coffee grinder, reusable mug |
| Running Shorts | Running belt, running socks, insulated bottle |
| USB-C Hub 7-Port | Wireless mouse, desk cable organizer, laptop stand |

Seed enough products for three or more valid recommendations on every seeded product. Return at most six, with no duplicate or self-recommendations. For future sparse mappings, return all valid matches. The UI displays two independent strips and navigates to the selected item's product page.

The reason for separating the strategies is that similar products serve the same purpose while complements support using the original product. A provider interface allows personalization to be added later.

### T-4. Place and view orders (18 points)

Implement `OrderService.placeOrder` as a single `@Transactional` operation.

1. Validate a normalized email and at least one line with a positive quantity. Bound quantities and merge duplicate product IDs safely.
2. If an idempotency key was supplied, look up any existing order with that key. Compare the fingerprint of normalized email and sorted merged lines. Return the existing order for a matching fingerprint and `409` for a different one.
3. Fetch all requested product records using database pessimistic write locks in ascending product ID order. Recheck the idempotency key after locks are acquired to handle an overlapping retry that committed while the request waited.
4. Verify all products exist, are active, and have enough stock for the merged requested quantities.
5. Read each product's current price and name. Calculate line totals and subtotal using `BigDecimal`.
6. Create the order and line snapshots, decrement each product's stock, update zero-stock products to `OUT_OF_STOCK`, and save everything in the transaction.
7. Return the committed order. Any failure rolls back all changes, including stock updates and order rows. An idempotency-key uniqueness race must be handled outside the failed transaction by looking up the winning order and comparing fingerprints.

Use exception mapping for stock conflicts and missing products. The database locks prevent two requests from overselling the same inventory. The unique idempotency key ensures that an accepted retry cannot create two orders. The frontend will also disable the Place Order button while a request is active.

Order details use saved names and prices. List orders by normalized customer email, most recent first. The order confirmation links to the order detail page.

```mermaid
sequenceDiagram
    participant UI as Checkout UI
    participant API as OrderController
    participant S as OrderService
    participant DB as H2 database
    UI->>API: POST /orders + Idempotency-Key
    API->>S: Place validated request
    S->>DB: Begin transaction and lock products
    S->>DB: Check stock and current prices
    alt Sufficient stock
        S->>DB: Save snapshots and decrement stock
        S->>DB: Commit transaction
        S-->>UI: 201 Created with order number
    else Unavailable stock
        S->>DB: Roll back transaction
        S-->>UI: 409 Conflict
    end
```

### T-5. Shopper storefront (12 + 8 points)

Build a responsive, cohesive storefront with reusable product cards, a header with search/cart/order history access, and clear status feedback. Use the backend as the source of authoritative product prices and stock.

| Screen | Features | API |
|---|---|---|
| `/` | Featured catalog, product grid, natural-language search, category chips, clear filters, result count, rank indicators and fallback badge | `GET /products`, `POST /search/semantic` |
| `/products/:id` | Short and long descriptions, product information, price, stock indicator, quantity selection, add to cart, both related strips | `GET /products/{id}`, `GET /products/{id}/related` |
| `/cart` | Product lines, editable quantities, removal, line subtotals, basket total, customer email, Place Order | `GET /products/{id}`, `POST /orders` |
| `/orders/confirmation/:id` | Order number, item snapshot, total, status and order detail link | `GET /orders/{id}` |
| `/orders` | Lookup by order number/ID and email, list customer orders, empty history state | `GET /orders`, `GET /orders/{id}` |
| `/orders/:id` | Order detail showing stored names, quantities, prices, totals and creation time | `GET /orders/{id}` |
| Chat drawer | Conversation, suggested product cards, pending order preview, Confirm/Cancel controls | `POST /assistant/chat` |

Frontend implementation order

1. Set up routing, typed REST client and shared layout.
2. Build the initial catalog, search box and category filtering for browse and search. Show mode only after search completes.
3. Build product detail with recommendations and an accessible add-to-cart control.
4. Store cart lines and guest email in `sessionStorage`. Display quantity and calculated totals, refreshing relevant product data when entering the cart.
5. Generate one checkout idempotency key per normalized cart and email submission. Reuse it on uncertain retries, rotate it when payload changes or after success, and clear the cart only after confirmed successful placement.
6. Create order confirmation, lookup and history. Provide an email prompt if the customer opens an order page without a saved email.
7. Add loading skeletons, disabled submission states, useful empty/error states, responsive layouts and keyboard-accessible controls. On a stock conflict, keep the cart and show the exact product and availability error.
8. Design simple product photography or category imagery where available, with stable fallbacks for products without pictures.

### T-6. AI shopping assistant (+12 points)

Build a backend assistant that interprets shopping questions and returns grounded results with verified product IDs. Place a chat drawer in the storefront and persist the conversation session ID in `sessionStorage`.

**Tool registry**

| Tool | Delegation |
|---|---|
| `searchProducts(query)` | `POST /search/semantic` |
| `getProduct(id)` | `GET /products/{id}` |
| `getRelated(id, type)` | `GET /products/{id}/related` |
| `placeOrder(customerEmail, lines)` | `POST /orders`, available only to the server after confirmation |

Implement the tools as HTTP calls from the assistant service to the configured internal storefront API base URL. Use the same DTO contracts, validation and timeout/error handling as every other client. The assistant never directly updates the product repository or creates order rows.

**Conversation and confirmation flow**

1. Route natural-language messages to the chat provider with the permitted read tools. When the model requests a tool, validate the arguments, execute the corresponding storefront API, and pass the response back to the model. Bound the number of tool rounds per message.
2. Generate structured `suggestedProducts` from actual tool results. Any cited SKU, price and availability must be grounded in the latest product response. Re-fetch product data when building an order preview.
3. For a purchase request, collect product IDs, quantities and email. Validate candidate IDs against actual catalog responses. The backend creates a `pendingOrder` with live price, subtotal, lines and an opaque confirmation token. Preview the summary in the chat UI.
4. Wait for the next user message or Confirm button. The backend recognizes explicit confirmation (such as `yes, place it` with an active pending order) or the corresponding structured confirmation token. Cancel and edits invalidate the previous preview. The model cannot grant confirmation through a tool call.
5. On confirmation, re-fetch live products and check whether the preview's pricing or details changed. If so, return a new preview requiring confirmation. Otherwise call the existing `POST /orders` API with a stable idempotency key. Return the real order number and detail link.
6. On stock conflict, preserve useful context and show the API error. On an uncertain timeout, preserve the confirmed pending payload and idempotency key. An explicit retry sends that same payload to the order API so an already committed result can be recovered. On LLM failure, show a clear message and keep manual storefront actions accessible.

Use a bounded in-memory session map with recent conversation messages, pending order state and inactivity expiry. Keep pending confirmation associated with that session and serialize its order confirmation processing. Sessions reset when the backend restarts; the actual placed orders remain in H2.

Example demonstration

- Shopper asks, “I need something to listen to podcasts on the train.”
- Assistant calls `searchProducts`, returns earbuds and other actual matches.
- Shopper asks, “What should I buy with the earbuds?”
- Assistant calls `getRelated` and displays the charger and other accessories.
- Shopper asks to order earbuds and the charger with their email.
- Assistant displays a pending order for $124.98 using the initial seeded prices, and waits for explicit confirmation.
- Shopper confirms. The assistant calls `/orders`, shows the real order number, and the order appears in the standard order history.

## 8. Implementation sequence and time budget

Plan the work in dependency order. A five-hour solo session is the brief's target, so timebox each phase and prioritize a functioning core journey. Use AI-assisted scaffolding and incremental checks to keep progress visible. If full provider integration or UI enhancements require longer, complete the remaining bonus areas in a follow-up work session.

| Phase | Time | Work | Exit condition |
|---|---:|---|---|
| 1. Foundation | 10 min | Create repo structure, Spring/Vite scaffolds, dependencies and environment configuration. | Backend and frontend launch. |
| 2. Catalog | 40 min | Product model, seed records, pagination, detail, filtering, errors. | Catalog can be browsed through documented REST calls. |
| 3. Orders | 45 min | Order model, transaction, locks, snapshots, idempotency, list/detail. | Checkout persists and stock conflict rolls back. |
| 4. Search | 50 min | Provider adapter, catalog index, cosine, hybrid rank, fallback, quality evaluation. | Three target queries pass top-three test and failure mode is visible. |
| 5. Discovery | 25 min | Similar and complement strategies, reasons and related API. | Meaningful recommendations for at least two products. |
| 6. Storefront | 55 min | Search, detail, related items, cart, confirmation, lookup/history, polish. | Entire core shopper journey works in browser. |
| 7. Assistant | 40 min | Chat gateway, read tools, pending order, server-side confirmation, UI. | A complete chat purchase calls the same order API. |
| 8. Verification | 25 min | Focused regression tests, responsive and end-to-end checks. | Important business and integration cases pass. |
| 9. Documentation | 10 min | Finalize README/ADR, prepare live walkthrough and GitHub submission. | Project can be understood and reproduced from repo. |
| **Total target** | **300 min** | | |

Record ADR decisions in the relevant implementation phases. Run tests as each business rule is implemented, then repeat the integrated smoke test in Phase 8. If the hackathon is strictly time limited, prioritize T-1 through T-5 and T-7 before the bonus items.

## 9. Acceptance tests and verification

Use a temporary in-memory H2 test database and replace the external AI adapters with controlled test doubles for deterministic automated tests. Also run a separate real-provider search quality check and a manual browser walk-through.

| Area | Verification scenarios |
|---|---|
| Catalog | All seed products available by exact ID; pagination; category and keyword filters; unknown ID returns 404; restart preserves stock. |
| Search | Index uses name, descriptions and tags; cosine ranks expected fixture vectors; three real-provider evaluation queries hit expected SKUs in top 3; keyword results differ for at least one intent query; configured weights produce expected ordering; result limit/category apply; provider error yields labeled fallback; missing/mismatched index yields fallback. |
| Discovery | `SIMILAR` excludes current product; `COMPLEMENT` returns charger for earbuds and filters for pour-over; names/prices/reasons are valid; sparse data returns safe results; suggestions reflect current stock. |
| Orders | Calculate $124.98 subtotal for one initial earbuds and one charger; decrease both stock levels by one; reject malformed email and non-positive or empty lines; duplicate product lines combine; nonexistent product returns 404; insufficient stock returns 409 and commits zero changes; final stock reaches zero correctly; customer email filters history; order price/name snapshots survive catalog changes. |
| Concurrency | Two simultaneous customers requesting the last item produce one successful order and one conflict. Replaying one idempotency key creates one order and decrements stock once. A changed payload with the same key returns 409. |
| UI | Full search → detail → related → cart → place → confirmation → history flow; fallback badge, empty results, cart controls, loading/error messages and reload in the same session. Mobile viewport remains usable. |
| Assistant | Tool calls fetch live products; unknown products and stock errors handled; no `POST /orders` before explicit confirmation; duplicate confirmations resolve to one order; cancel or edits invalidate pending confirmation; provider outage leaves storefront available. |

Before release, run `./mvnw test` in `backend`, `npm run build` in `frontend`, and a browser smoke test against the running backend. Use actual output from those runs when documenting results.

## 10. ADR outline

Create `ADR.md` with the format Context → Options → Decision → Tradeoffs for each entry. The implemented values and verified observations are recorded in ADR.md and README.md.

| Decision | Proposed choice | Explanation to give in the walkthrough |
|---|---|---|
| Frontend and runtime | React 18 with Vite, Spring Boot 3.x, H2 | A small, reproducible frontend/backend stack that runs with no external database installation. |
| Embedding storage | In-memory index rebuilt from catalog on startup | A catalog of this size can be ranked using a linear scan. A future vector DB can serve the same search interface when scale demands it. |
| Semantic/keyword ranking | 85% vector score, 15% lexical match, labeled fallback | Vector similarity captures intent; lexical match promotes exact product terms. Failure remains visible and the catalog stays usable. |
| Similar versus complement | Category/embedding similarity and explicit complement mappings | Vector similarity handles alternative products, while explicit accessory mappings are explainable and testable. |
| Order transaction | Single transactional service, ordered row locks and price snapshots | Stock checks, order creation and inventory changes form one atomic operation. Locks prevent concurrent requests from overselling. |
| Idempotency | Unique optional request key and normalized payload fingerprint | Retries return the first committed order. The fingerprint detects reuse of the same key for another basket. |
| Assistant architecture | Real provider and tools using the same REST APIs, server-owned confirmation state | Chat recommendations are grounded in the catalog and orders go through the standard transaction service. |
| Deliberate exclusions | Simplified email checkout, session cart, no payment or shipping integration | Limits implementation to the storefront scope. Order details and recommendation interfaces leave extension points for future commerce features. |

## 11. Setup and live walkthrough (no video)

### README quick-start contract

Document prerequisites (Java 17+, a supported Node.js version, and optional AI provider access). Include Maven Wrapper, npm lockfile, environment-variable names, and test commands. Keep database files and provider credentials out of Git.

```bash
cd backend
./mvnw spring-boot:run
```

In a second terminal:

```bash
cd frontend
npm ci
npm run dev
```

Use backend port `8080` and frontend port `5173` by default. The Vite proxy forwards API calls. For the full AI demo, start Ollama with the default Nomic Embed Text and Qwen 2.5 3B models. Optional alternate providers use variables such as `EMBEDDING_BASE_URL`, `EMBEDDING_API_KEY`, `EMBEDDING_MODEL`, `CHAT_BASE_URL`, `CHAT_API_KEY` and `CHAT_MODEL`. Include exact chosen model, URL format and instructions for exporting configuration in the implementation README. The README should get the basic application running within five minutes given installed prerequisites, with troubleshooting for provider connectivity.

### Live walkthrough script

1. Open the storefront and introduce ShopStream as a natural-language product discovery and guest checkout system.
2. Search for “wireless listening for commuting.” Show the ranked earbuds result, then compare with the keyword-filter endpoint. Explain that catalog descriptions were embedded once and query vectors are compared by cosine similarity.
3. Open `PRD-001`. Show similar products and the complementary Portable Charger 20K. Explain how each recommendation strategy works.
4. Add one of each to the cart. With initial seeded prices, verify a subtotal of $124.98. Enter a demo email, submit, and show the generated order number.
5. Find the same order by its number and email, show the product snapshots and history, and confirm stock decreased on both products.
6. Demonstrate an insufficient-stock request and the rollback result with an API example. Show the flagged keyword fallback by disabling or simulating a failed embedding provider in a controlled test environment.
7. Open chat, search for a product, ask for complements, preview an order, confirm and locate that order through the ordinary history page.
8. Open `ADR.md` and walk through the vector store, recommendation rules, transaction, idempotency and assistant confirmation choices.

### Completion checklist

- [x] Backend and frontend launch from README commands with a freshly seeded catalog.
- [x] All eight storefront/assistant API routes work with consistent errors.
- [x] All three required natural-language queries pass the real-provider top-three check.
- [x] Hybrid ranking and visibly flagged fallback work.
- [x] Both recommendation types return valid items and reasons.
- [x] Checkout is atomic, rejects insufficient stock and supports idempotency.
- [x] UI covers the full shopping journey, lookup/history and responsive feedback.
- [x] Assistant uses real storefront tools and only places after explicit confirmation.
- [x] Automated tests and production frontend build pass.
- [x] README and ADR document the implemented design, real verification results and walkthrough.
- [x] Source is ready for public GitHub submission, with secrets and local database files excluded.

The brief's scoring header lists 115 points, while its detailed rubric adds up to 110 base points plus 25 bonus points. Use the individual task requirements and rubric rows as the acceptance criteria.
