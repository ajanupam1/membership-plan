# Membership Program — Spring Boot Backend

A tiered membership program backend. Users subscribe to a **plan** (how they pay) and hold
a **tier** (what they get). Tiers change automatically as order activity flows in via Kafka
events and is re-evaluated by a Strategy + Factory engine.

Two extension points the design protects:

1. **What benefits exist** — adding a perk is a config/data change (one row), not a code change.
2. **How tiers are earned** — adding a criterion type is one new `@Component`, nothing else.

---

## Tech stack

- Java 21, Spring Boot 3.3, Maven (with `./mvnw` wrapper — only a JDK is required)
- Spring Data JPA + Hibernate
- **Default run: zero dependencies** — in-memory H2 + in-process order handling (no Docker)
- **`docker` profile: production-like** — PostgreSQL + Kafka via `docker-compose.yml`
- H2 in-memory profile (`application-test.yml`) for fast tests — no Docker, no broker
- SpringDoc OpenAPI (Swagger UI), Lombok, Spring Kafka

---

## Architecture at a glance

| Concept | Where it lives | Why |
|---|---|---|
| **Plan** (billing) | `MembershipPlan` | How a user pays |
| **Tier** (status) | `MembershipTier` + `User.currentTierId` | What a user gets; changes independently of billing, so it lives on the user — not the subscription |
| **Subscription** | `Subscription` (aggregate root) | The user↔plan relationship with an explicit lifecycle |
| **Benefits** | `Benefit` (JSON `config`) + `TierBenefit` | Configurable perks; adding one = inserting a row |
| **Criteria** | `TierCriterion` + `TierCriterionEvaluator` strategies | Configurable rules; adding a type = one `@Component` |

Packages under `src/main/java/com/firstclub/membership/` follow a layered (package-by-layer)
convention:
- `controller` — REST controllers
- `dto` — request/response/view records
- `model` — JPA entities
- `enums` — domain enums
- `repository` — Spring Data repositories
- `service` — business logic, grouped by concern: `service/tier` (Strategy+Factory engine),
  `service/subscription` (state machine + service), `service/benefit`, `service/payment`
  (port + mock), `service/audit`
- `messaging` — Kafka producer/consumer/events + order processing (dedup + aggregate)
- `exception` — typed exceptions + `ProblemDetail` advice
- `config` — OpenAPI, Kafka topic, and idempotent seed initializer

---

## Design patterns (the graded parts)

- **Strategy + Factory for tier criteria** — `TierCriterionEvaluator` interface, one
  `@Component` per type (`OrderCountEvaluator`, `OrderValueEvaluator`, `UserCohortEvaluator`).
  `TierEvaluatorFactory` injects `List<TierCriterionEvaluator>` and indexes them by type in
  `@PostConstruct`. **No switch statements anywhere** — adding a criterion type is one class.
- **Tier evaluation** — any-of within a tier; highest-rank tier wins. **Every aggregate
  lookup is scoped by `userId`** (the critical correctness rule).
- **Subscription lifecycle** — explicit state machine (`SubscriptionStateMachine`);
  illegal transitions throw a typed exception → HTTP 409.
- **Benefit resolution** — single-method `BenefitResolver` (one point-in-time read;
  `// PROD: @Cacheable`).
- **Payment as a port** — `PaymentGateway` interface + `MockPaymentGateway`.
- **Events** — after the order aggregate updates, an in-process `OrderProcessedEvent`
  triggers re-evaluation (`// PROD:` would be its own Kafka topic + outbox).

---

## Concurrency mechanisms

1. **No double-subscribe** — Postgres partial unique index
   `ux_active_sub ON subscription(user_id) WHERE status = 'ACTIVE'` is the hard guarantee
   (in `schema-postgres.sql`). A per-user pessimistic lock + application check makes the
   path race-free on any DB (incl. H2). An `Idempotency-Key` header makes a double-click a
   no-op. `@Version` does **not** solve this (concurrent subscribes insert different rows).
2. **Optimistic locking** — `@Version` on `Subscription`; change-plan retries once on
   conflict. Rationale: low per-user contention + short transactions → optimistic wins.
3. **Kafka partitioned by `userId`** (`docker` profile) — all of a user's orders land on one
   partition → processed serially → the per-user aggregate write is race-free. Aggregate uses
   an UPDATE-then-INSERT upsert. (In the default profile a single process handles orders
   synchronously, which is race-free by construction; the same `OrderProcessingService` runs
   in both modes.)
4. **Dedup on `orderId`** — `ProcessedOrder` gate before processing; a redelivered order is
   skipped. Makes at-least-once delivery safe (an increment is not naturally idempotent).

---

## Running it

You only need a **JDK 21**. Maven ships via the wrapper (`./mvnw`), so nothing else has to be
installed. There are two run modes.

### Option A — Default: zero dependencies (recommended for a quick run)

No Docker, no Postgres, no Kafka. In-memory H2 + in-process order handling:

```bash
./mvnw spring-boot:run
```

Open **Swagger UI**: <http://localhost:8080/swagger-ui.html> and run the demo below.

> In this mode the database is in-memory (resets on restart) and `POST /api/internal/orders`
> is processed synchronously in-process — the full tier-promotion demo still works end-to-end.

### Option B — Production-like: Postgres + Kafka (`docker` profile)

Exercises the production-shaped mechanisms (Postgres partial unique index, Kafka
partition-by-userId async processing):

```bash
docker-compose up -d        # Postgres on host :5544 (container 5432), Kafka on :9092
./mvnw spring-boot:run -Dspring-boot.run.profiles=docker
```

(`docker` also activates the `kafka` profile, which brings the Kafka producer/consumer/topic
beans online.)

### Run tests (no Docker needed)

```bash
./mvnw test       # unit tests (evaluators, factory, state machine)
./mvnw verify     # unit + integration tests (incl. the two concurrency scenarios)
```

Tests run on the H2 `test` profile with no Kafka broker.

---

## Demo script (from Swagger)

1. `./mvnw spring-boot:run` (default, no Docker) → open Swagger UI.
2. **`POST /api/users`** `{ "phone": "9990000000", "cohort": "MEDIUM" }` → note the user `id`.
3. **`GET /api/plans`** and **`GET /api/tiers`** → config-driven data (tiers show resolved benefits).
4. **`POST /api/subscriptions`** `{ "userId": <id>, "planId": <monthly id> }`
   (optionally set an `Idempotency-Key` header).
   Then **`GET /api/users/{id}/membership`** → ACTIVE, tier SILVER.
5. **`POST /api/internal/orders`** `{ "userId": <id>, "amount": 100 }` — fire it **10×**.
   Then **`GET /api/users/{id}/membership`** → tier auto-promoted to **GOLD** (order →
   aggregate → tier re-evaluation). Fire 20 more (30 total) → **PLATINUM**.
   (Under the default profile this is processed in-process; under `docker` it flows through
   Kafka and is eventually consistent — re-check the membership view a moment later.)
6. **`POST /api/subscriptions/{id}/change-plan`** `{ "newPlanId": <yearly id> }` → expiry
   recomputed; audit log records `CHANGE_PLAN`.
7. **`POST /api/subscriptions/{id}/cancel`** → status `CANCELLED`. Cancelling again returns a
   structured **409 ProblemDetail** (illegal transition).

---

## API reference

All under `/api`, documented in Swagger.

| Method | Path | Purpose | Contract |
|---|---|---|---|
| POST | `/users` | Create a user (phone, cohort) | [Flow 1](docs/api-contracts/flow-01-users.md) |
| GET | `/plans` | List active plans | [Flow 1](docs/api-contracts/flow-01-users.md) |
| GET | `/tiers` | List tiers with resolved benefits | [Flow 4](docs/api-contracts/flow-04-view-mem.md) |
| POST | `/subscriptions` | Subscribe `{userId, planId}` (+ optional `Idempotency-Key` header) | [Flow 2](docs/api-contracts/flow-02-create-sub.md) |
| POST | `/subscriptions/{id}/change-plan` | Upgrade/downgrade `{newPlanId}` (ACTIVE only) | [Flow 5](docs/api-contracts/flow-05-update-sub.md) |
| POST | `/subscriptions/{id}/cancel` | Cancel an active subscription | [Flow 5](docs/api-contracts/flow-05-update-sub.md) |
| GET | `/users/{id}/membership` | Plan + dates + tier + effective benefits | [Flow 4](docs/api-contracts/flow-04-view-mem.md) |
| POST | `/internal/orders` | **Demo-only.** Submit a fake order event `{userId, amount}` | [Flow 3](docs/api-contracts/flow-03-place-order.md) |

### API contracts (detailed)

Per-flow request/response/error contracts live in [`docs/api-contracts/`](docs/api-contracts/README.md):

- [Flow 1 — Users](docs/api-contracts/flow-01-users.md) (create user, list plans)
- [Flow 2 — Create Subscription](docs/api-contracts/flow-02-create-sub.md)
- [Flow 3 — Place Order](docs/api-contracts/flow-03-place-order.md) (event-driven tier promotion)
- [Flow 4 — View Membership](docs/api-contracts/flow-04-view-mem.md)
- [Flow 5 — Update Subscription](docs/api-contracts/flow-05-update-sub.md) (change plan / cancel)

Two ways to browse the API interactively: the live UI at
<http://localhost:8080/swagger-ui.html> (app running), or the offline snapshot
[`docs/api-contracts/swagger-ui.html`](docs/api-contracts/swagger-ui.html) (open in a browser,
no app needed).

---

## Seed data (idempotent — only seeded if tables are empty)

- **Plans:** Monthly ₹199/30d, Quarterly ₹499/90d, Yearly ₹1499/365d.
- **Tiers:** Silver (rank 1), Gold (rank 2), Platinum (rank 3).
- **Criteria (any-of):**
  - Gold: `ORDER_COUNT ≥ 10` (ALL_TIME) **or** `ORDER_VALUE ≥ 10000` (MONTHLY) **or** `cohort = GOOD`.
  - Platinum: `ORDER_COUNT ≥ 30` (ALL_TIME) **or** `ORDER_VALUE ≥ 50000` (MONTHLY).
- **Benefits:** Silver → free delivery; Gold → free delivery + 10% discount + early access;
  Platinum → + 15% discount + priority support.

---

## Out of scope (stubbed behind interfaces; `// PROD:` notes, not built)

- Real payments / refund-on-cancel — `PaymentGateway` port + `MockPaymentGateway`.
- Auth/authz — none; would sit behind an API gateway.
- Applying discounts/delivery at checkout — benefit resolution returns config only.
- Multi-currency, notifications, admin UI, a real Kafka topic + outbox for tier re-eval,
  `@Cacheable` benefit resolution.

---

## Acceptance checklist

- [x] Plan, Tier, Subscription are separate; tier lives on the User, not the Subscription.
- [x] Adding a benefit = one row; adding a criterion type = one `@Component`.
- [x] Factory auto-discovers evaluators (no switch statements).
- [x] Subscription transitions guarded by an explicit state machine.
- [x] All four concurrency mechanisms present, with two passing concurrency tests.
- [x] Every aggregate query scoped by `userId`.
- [x] Errors return `ProblemDetail` (RFC 7807); no bare 500s.
- [x] Seeding is idempotent; audit log is append-only.
- [x] Payment is a stubbed port; out-of-scope items are `// PROD:` comments.
- [x] Full demo runs end-to-end from Swagger.
