# Architecture decision records

ShopStream Store · Java 17 / Spring Boot 3.5 / React 18

Each decision describes the context, considered options, final choice, and tradeoffs.

## 1. Application and persistence

**Context**

A solo hackathon needs a reproducible full-stack application with persistent products and orders.

**Options**

- Spring Boot modular monolith with local H2
- Spring Boot with PostgreSQL and separate vector infrastructure
- Multiple backend services

**Decision**

Use one modular Spring Boot application, React 18 with Vite, Spring Data JPA and file-backed H2. Organize Java packages by catalog, search, discovery, orders and assistant. The Maven Wrapper and npm lockfile provide reproducible builds.

**Tradeoffs**

H2 eliminates database setup and supports the transactions and locks this project needs. A production deployment with larger workloads can replace H2 through JPA configuration and appropriate database migrations. The local implementation focuses on a single running backend.

## 2. Embedding model, storage and reindexing

**Context**

Product retrieval must interpret natural-language shopping intent. The catalog has 18 demo items and could grow to hundreds.

**Options**

- SQL keyword matching alone
- Dense embeddings with a local in-memory index
- A managed vector database or pgvector

**Decision**

Use Nomic Embed Text through Ollama's OpenAI-compatible `/v1/embeddings` endpoint by default. It produces 768-dimensional vectors in the verified local run. Embed each product's name, descriptions, category and tags with Nomic's document prefix. Embed each fresh customer query with the query prefix. Normalize vectors and store them in an immutable in-memory snapshot keyed by product ID, tagged with the configured model name and vector dimensions.

Index construction runs after the database seeder. Failed builds retry in the background and search uses keyword fallback until the index is ready. A backend restart rebuilds the index if any product embedding text or model changes. A detected query-vector dimension change invalidates the current index for rebuilding. The `EmbeddingGateway` interface allows another compatible embedding model.

**Tradeoffs**

A linear scan has work proportional to the number of product vectors, which is acceptable for the small catalog. The index rebuilds on process restart and requires access to the embedding provider. A persistent vector store would reduce rebuild overhead at larger scale. The local Nomic model avoids the memory cost of loading a large 8B embedding model for live queries alongside chat.

References: [Nomic Embed Text](https://ollama.com/library/nomic-embed-text), [Ollama embeddings compatibility](https://docs.ollama.com/api/openai-embeddings).

## 3. Hybrid ranking and graceful fallback

**Context**

Search must recognize intent and still handle exact product terms, and the storefront must stay usable when model inference fails.

**Options**

- Classic keyword search
- Cosine similarity alone
- Hybrid vector and lexical scoring

**Decision**

Rank with the following formula:

```
vectorScore  = (cosine(query, product) + 1) / 2
lexicalScore = matched meaningful query tokens / meaningful query tokens
hybridScore  = 0.85 × vectorScore + 0.15 × lexicalScore
```

Lexical matching uses normalized, lowercase tokens from the product's indexed text, with common stop words removed. Rank descending, break ties by product ID and apply the requested category and result limit. Return a score and rank alongside current product details and the HYBRID response mode. On unavailable embeddings, query failure or incompatible dimensions, filter positive lexical matches and return KEYWORD_FALLBACK.

**Tradeoffs**

This straightforward weighting is explainable. It is calibrated for the small demo catalog and can be tuned for larger data using a labeled query set. The verified Nomic configuration achieved the expected result at rank one for all three brief queries. Broader semantic queries can also return lower-scoring products because search returns ranked candidates up to the requested limit.

## 4. Product discovery

**Context**

Customers need alternative products and items that make their intended purchase more useful.

**Options**

- Same category filtering
- Vector nearest neighbors
- Explicit complementary product rules
- LLM-generated suggestions

**Decision**

Use the `RelatedItemsProvider` seam. SIMILAR selects other same-category products and sorts available products first, followed by vector similarity when the index is ready or tag overlap otherwise. COMPLEMENT uses explicit accessory mappings with product-specific reasons. Every result is retrieved from the live catalog. Both strategies exclude the source product and return at most six items.

**Tradeoffs**

Similar items adapt naturally to catalog descriptions. Complement rules make relevance easy to explain and verify, for example the charger for earbuds or filters for a ceramic pour-over set. The rules require maintenance when merchandise changes. A future provider can add co-purchase or personalization signals.

## 5. Order transaction and stock concurrency

**Context**

Each successful order must reserve all requested products exactly once, with historical prices, even if two shoppers request the last unit.

**Options**

- Independently save each line and product
- A transaction with pessimistic row locks
- Optimistic concurrency with version conflicts and retries

**Decision**

`OrderTransaction.place` is the single transactional boundary for order placement. Normalize email and merge duplicate lines first. Lock product records in sorted product ID order and check all stock before updating anything. Use current prices from the catalog, store product name and unit price snapshots, compute subtotal with BigDecimal, persist all lines, decrement stock, mark depleted products OUT_OF_STOCK, and commit together. A failed request rolls back the entire operation. Return 409 for insufficient stock.

**Tradeoffs**

Pessimistic locking serializes competing requests for the same stock, and deterministic lock order reduces deadlock risk. That is simple for a small shop. High-throughput inventory could eventually use optimistic updates or a reservation workflow.

## 6. Idempotent checkout

**Context**

Double clicks, browser retries and assistant retries can occur after an order was already committed.

**Options**

- Disable the UI submit button
- Use an idempotency key with a durable unique constraint
- A dedicated request-lock service

**Decision**

Accept an optional `Idempotency-Key` on the order API. Store it uniquely with a SHA-256 fingerprint of the normalized email and sorted merged lines. Identical retries return the original order. A key reused with different content returns 409. Recheck after acquiring product locks and handle uniqueness races outside the rolled-back transaction. Both cart and assistant retain a stable request key until the result is resolved. The cart also disables submission during the request.

**Tradeoffs**

Idempotency keys are preserved with orders, providing durable retry behavior. A client that omits a key may intentionally place the same basket again. The backend still protects inventory.

## 7. Shopping assistant and explicit confirmation

**Context**

A shopper should be able to discover products conversationally and place the same orders the storefront supports.

**Options**

- Assistant with direct access to database repositories
- Function tools calling the application's REST API
- Separate conversation and ordering microservices

**Decision**

Use Qwen 2.5 3B through Ollama's OpenAI-compatible chat endpoint by default. `searchProducts`, `getProduct` and `getRelated` call the respective live HTTP APIs. `prepareOrder` fetches each product and builds a pending preview in the backend session. The model cannot directly place an order. Explicit confirmation checks the pending token, re-fetches current catalog details, requests a fresh confirmation if the summary changes and invokes the standard POST /orders endpoint with a stable idempotency key.

Structured product cards and order details come from tool responses. Tool rounds, history and session lifetime are bounded. The backend accepts natural-language and structured confirmation, supports cancellation, and rejects a stale token. Session memory expires after 30 minutes.

**Tradeoffs**

HTTP tool delegation adds a small internal round trip and keeps the same public contracts and order validation for manual checkout and chat. Local chat inference may take longer on the first request. The small model can produce imperfect function arguments, so the backend normalizes type/value wrappers and validates tool data. When inference fails, the storefront search and checkout remain usable.

Reference: [Ollama chat completion compatibility](https://docs.ollama.com/api/openai-chat-completions).

## 8. Deliberate scope and future extensions

**Context**

The first sprint focuses on natural-language discovery and simple guest orders.

**Options**

- Full ecommerce checkout, accounts and payment integration
- Catalog discovery and guest checkout
- Browser-local shopping prototype

**Decision**

Implement catalog browsing, meaning-based search, recommendations, durable stock/order placement, and email-based retrieval. Store the shopper's cart and email in browser session storage. The email acts as a guest identity selector. Payments, shipping, authenticated accounts, cancellation and admin editing are future capabilities. Bind the backend to localhost by default.

**Tradeoffs**

This creates an end-to-end demonstration without payment infrastructure or account setup. A production storefront requires authenticated access to order records, dedicated deployment configuration, and stronger customer/session handling. The transaction service and discovery provider are natural extension points for future inventory reservation and personalization.
