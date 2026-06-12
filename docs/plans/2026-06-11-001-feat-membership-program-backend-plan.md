---
title: "feat: Tiered Membership Program Backend (Spring Boot)"
status: active
date: 2026-06-11
type: feat
depth: deep
---

# feat: Tiered Membership Program Backend (Spring Boot)

> **Target repo:** this repo (`MembershipPlan`, greenfield — no existing code).
> Origin: user-supplied implementation spec ("Membership Program — Implementation Plan").
> This plan is the **HOW**; the spec is the authoritative **WHAT/HOW** source and is
> preserved faithfully below. When a decision is ambiguous, prefer the simpler option and
> leave a `// PROD:` comment noting the production version.

---

## Summary

A runnable Spring Boot 3.x / Java 21 backend for a tiered membership program. Users
subscribe to a **plan** (how they pay), hold a **tier** (what they get), and tiers change
automatically as order activity flows in via Kafka events. The whole design exists to
protect two extension points:

1. **What benefits exist** — adding a perk is a data/config change, not a code change.
2. **How tiers are earned** — adding a criterion is one new `@Component`, nothing else.

This is an interview deliverable graded on **abstractions, entity design, extensibility,
modularity, and concurrency thinking** — not feature count. Build to the scope guards; do
not gold-plate.

---

## Problem Frame

Keep **Plan**, **Tier**, and **Subscription** as three separate concepts that change
independently:

- A **Plan** is a billing artifact (price, duration). A user picks one when subscribing.
- A **Tier** is an earned status (Silver/Gold/Platinum) recomputed from order activity. It
  lives on the **User**, not the Subscription — it changes on its own cadence as orders
  arrive, independent of the billing relationship.
- A **Subscription** is the user↔plan relationship with an explicit lifecycle
  (ACTIVE → CANCELLED / EXPIRED).

The hard parts being graded: a Strategy+Factory engine that auto-discovers criterion
evaluators (no switch statements), an explicit subscription state machine, configurable
benefits, and four concurrency mechanisms (partial unique index, optimistic lock,
partition-by-user Kafka serialization, orderId dedup).

---

## Requirements

Traceability back to the origin spec. R-IDs are plan-local.

- **R1** — Three separate entities: `MembershipPlan`, `MembershipTier`, `Subscription`.
  Tier stored on `User.currentTierId`, never on `Subscription`.
- **R2** — Benefits are data: `Benefit` (type + JSON config) + `TierBenefit` join.
  Adding a perk to a tier = insert one `TierBenefit` row.
- **R3** — Tier criteria are data: `TierCriterion` (type, threshold, operator, period,
  JSON params). Adding a *criterion type* = one new `@Component` implementing the
  evaluator interface.
- **R4** — Strategy + Factory: `TierCriterionEvaluator` interface, one `@Component` per
  type, `TierEvaluatorFactory` builds `Map<CriterionType, Evaluator>` in `@PostConstruct`.
  No switch statements anywhere.
- **R5** — Tier evaluation: highest-rank tier whose criteria are satisfied wins
  (any-of within a tier). **Every aggregate lookup scoped by `userId`.**
- **R6** — Subscription lifecycle is an explicit state machine; illegal transitions
  rejected with a typed exception.
- **R7** — Benefit resolution behind a single-method `BenefitResolver` service.
- **R8** — Payment is a port: `PaymentGateway` interface + `MockPaymentGateway`.
- **R9** — Tier re-evaluation triggered in-process via `ApplicationEventPublisher`
  (`OrderProcessedEvent`).
- **R10** — Concurrency: (a) partial unique index `ux_active_sub`, (b) `@Version`
  optimistic lock with retry-once, (c) Kafka partitioned by `userId` + aggregate UPSERT,
  (d) `ProcessedOrder` dedup on `orderId`. Plus `Idempotency-Key` header on subscribe.
- **R11** — `ProblemDetail` (RFC 7807) error handling via `@RestControllerAdvice`. No
  bare 500s.
- **R12** — Idempotent seeding (`ApplicationRunner`, only if tables empty). Append-only
  `AuditLog`.
- **R13** — All eight endpoints under `/api`, documented with SpringDoc, callable in
  Swagger UI.
- **R14** — Postgres + Kafka via `docker-compose.yml`; H2 `application-test.yml` profile
  for fast tests without Kafka.

### Out of scope (stub behind interface; do NOT build)

- Real payments / refund-on-cancel → `// PROD:` note only.
- Auth / authz → none ("would sit behind an API gateway").
- Real discount/delivery application at checkout → resolution returns config only.
- Multi-currency, notifications, admin UI.

---

## Key Technical Decisions

- **KTD1 — Tier on User, not Subscription.** Tier changes independently of billing
  (driven by order events), so coupling it to the Subscription row would force spurious
  subscription writes and version bumps on every tier recompute. `User.currentTierId`
  isolates the two write paths.

- **KTD2 — `Map<CriterionType, Evaluator>` built from injected `List`.** Spring injects
  all `TierCriterionEvaluator` beans as a `List`; the factory indexes them by
  `getType()` in `@PostConstruct`. This is what makes "add a criterion = add a class"
  literally true — no registration, no switch. A code comment must state this guarantee.

- **KTD3 — Any-of within a tier; highest-rank wins.** Per the spec's "simplest defensible
  model." Iterate tiers by rank ascending; a tier is *earned* if **any** of its criteria
  is satisfied; the user gets the highest-rank earned tier. Default floor = Silver (rank 1).
  Make the any-of vs all-of choice explicit in a comment.

- **KTD4 — Optimistic over pessimistic locking for subscription mutations.** Low per-user
  contention + short transactions → `@Version` + retry-once beats row locks. Justify in a
  comment. Note that `@Version` does **not** prevent double-subscribe (different rows
  inserted, not one row updated) — that's what the partial unique index is for.

- **KTD5 — Partial unique index as the hard double-subscribe guard.**
  `CREATE UNIQUE INDEX ux_active_sub ON subscription(user_id) WHERE status = 'ACTIVE'`.
  The `Idempotency-Key` header makes a double-click a no-op (better UX); the index is the
  correctness guarantee under true concurrency. Postgres chosen over SQLite specifically
  so partial indexes, `@Version`, and row locking behave like production.

- **KTD6 — Kafka partition key = `userId`.** All of one user's orders land on one
  partition → consumed serially → the per-user aggregate is single-threaded by
  construction. The aggregate write is still an UPSERT
  (`ON CONFLICT (user_id, period) DO UPDATE SET order_count = order_count + 1 ...`) for
  safety. `ProcessedOrder` insert-before-process makes at-least-once delivery safe
  (an increment is not naturally idempotent).

- **KTD7 — In-process events for the demo, Kafka note for prod.** After the aggregate
  updates, publish `OrderProcessedEvent`; a listener runs tier evaluation. `// PROD:`
  comment that this would be its own Kafka topic + transactional outbox.

- **KTD8 — Hibernate `ddl-auto` for schema; explicit DDL for the partial index.** JPA
  generates tables; the partial unique index is applied via a schema init SQL (Hibernate
  cannot express a partial/filtered unique index through annotations). Document this.

- **KTD9 — JSONB for `Benefit.config` and `TierCriterion.additionalParams`** on Postgres
  (via Hibernate `@JdbcTypeCode(SqlTypes.JSON)`), falling back cleanly on H2. Keeps perks
  configurable without schema columns per perk type.

---

## High-Level Technical Design

### Entity relationships (ERD)

```mermaid
erDiagram
    User ||--o{ Subscription : has
    User }o--|| MembershipTier : "currentTier (nullable)"
    User ||--o{ OrderAggregate : "rolls up"
    MembershipPlan ||--o{ Subscription : "billed by"
    MembershipTier ||--o{ TierBenefit : "grants"
    Benefit ||--o{ TierBenefit : "mapped by"
    MembershipTier ||--o{ TierCriterion : "earned via"

    User {
        long id PK
        string phone
        enum cohort "GOOD|MEDIUM|BAD"
        long currentTierId FK "nullable"
    }
    MembershipPlan {
        long id PK
        string name "MONTHLY|QUARTERLY|YEARLY"
        decimal price
        int durationDays
        boolean active
    }
    MembershipTier {
        long id PK
        string name "SILVER|GOLD|PLATINUM"
        int rank "higher = better"
        boolean active
    }
    Benefit {
        long id PK
        enum type "FREE_DELIVERY|PERCENT_DISCOUNT|EARLY_ACCESS|PRIORITY_SUPPORT"
        json config
    }
    TierBenefit {
        long id PK
        long tierId FK
        long benefitId FK
    }
    TierCriterion {
        long id PK
        long tierId FK
        enum type "ORDER_COUNT|ORDER_VALUE|USER_COHORT"
        decimal threshold "nullable"
        enum operator "GTE|EQ"
        enum period "ALL_TIME|MONTHLY"
        json additionalParams "nullable"
    }
    Subscription {
        long id PK
        long userId FK
        long planId FK
        enum status "ACTIVE|CANCELLED|EXPIRED"
        date startDate
        date expiryDate
        long version "@Version"
    }
    OrderAggregate {
        long id PK
        long userId FK
        string period "YYYY-MM"
        int orderCount
        decimal totalSpend
    }
    ProcessedOrder {
        string orderId PK
    }
    AuditLog {
        long id PK
        long userId
        enum eventType "SUBSCRIBE|CHANGE_PLAN|CANCEL|TIER_CHANGE"
        string fromValue
        string toValue
        timestamp timestamp
    }
```

### Subscription lifecycle state machine

```mermaid
stateDiagram-v2
    [*] --> ACTIVE : subscribe (PaymentGateway.charge)
    ACTIVE --> ACTIVE : change-plan (recompute expiry)
    ACTIVE --> CANCELLED : cancel
    ACTIVE --> EXPIRED : expiry reached
    CANCELLED --> [*] : terminal (all transitions rejected)
    EXPIRED --> [*] : terminal (all transitions rejected)
```

Allowed transitions declared in one place (an `EnumMap<SubscriptionStatus, Set<...>>` or a
`canTransitionTo` method). Illegal transitions throw `IllegalStateTransitionException` → 409.

### Order ingestion → tier re-evaluation pipeline

```mermaid
sequenceDiagram
    participant C as Client
    participant API as /internal/orders
    participant K as Kafka (key=userId)
    participant CO as OrderConsumer
    participant DB as Postgres
    participant EV as TierEvaluation (listener)

    C->>API: POST {userId, amount}
    API->>K: produce OrderEvent (key=userId)
    K->>CO: deliver (per-user serial)
    CO->>DB: INSERT ProcessedOrder(orderId)
    alt duplicate orderId
        DB-->>CO: conflict → skip whole message
    else new order
        CO->>DB: UPSERT OrderAggregate (userId, period)
        CO->>EV: publish OrderProcessedEvent
        EV->>DB: evaluate tiers (scoped by userId)
        EV->>DB: write currentTier + AuditLog (only if changed)
    end
```

### Tier evaluation algorithm

```
bestTier = SILVER (lowest rank, default floor)
for each tier in tiers ordered by rank ASCENDING:
    if ANY criterion for that tier isSatisfied (resolved via its evaluator):
        bestTier = tier            # higher rank overwrites, so we end on the best
user.currentTier = bestTier        # write + AuditLog ONLY if it changed
# CRITICAL: every aggregate lookup inside an evaluator MUST be scoped by userId.
```

---

## Output Structure

```
MembershipPlan/
├── docker-compose.yml
├── pom.xml
├── README.md
└── src/
    ├── main/
    │   ├── java/com/commerceiq/membership/
    │   │   ├── MembershipApplication.java
    │   │   ├── config/
    │   │   │   ├── OpenApiConfig.java
    │   │   │   └── KafkaTopicConfig.java
    │   │   ├── domain/                 # @Entity classes + enums
    │   │   │   ├── User.java
    │   │   │   ├── MembershipPlan.java
    │   │   │   ├── MembershipTier.java
    │   │   │   ├── Benefit.java
    │   │   │   ├── TierBenefit.java
    │   │   │   ├── TierCriterion.java
    │   │   │   ├── Subscription.java
    │   │   │   ├── OrderAggregate.java
    │   │   │   ├── ProcessedOrder.java
    │   │   │   ├── AuditLog.java
    │   │   │   └── enums/ (CohortType, BenefitType, CriterionType, Operator, Period, SubscriptionStatus, AuditEventType)
    │   │   ├── repository/             # Spring Data JPA repositories
    │   │   ├── tier/                   # Strategy + Factory engine
    │   │   │   ├── TierCriterionEvaluator.java   (interface)
    │   │   │   ├── OrderCountEvaluator.java
    │   │   │   ├── OrderValueEvaluator.java
    │   │   │   ├── UserCohortEvaluator.java
    │   │   │   ├── TierEvaluatorFactory.java
    │   │   │   └── TierEvaluationService.java
    │   │   ├── subscription/           # state machine + lifecycle service
    │   │   │   ├── SubscriptionStateMachine.java
    │   │   │   └── SubscriptionService.java
    │   │   ├── benefit/
    │   │   │   └── BenefitResolver.java
    │   │   ├── payment/
    │   │   │   ├── PaymentGateway.java (port)
    │   │   │   └── MockPaymentGateway.java
    │   │   ├── order/                  # Kafka producer + consumer + event
    │   │   │   ├── OrderProducer.java
    │   │   │   ├── OrderConsumer.java
    │   │   │   ├── OrderEvent.java
    │   │   │   └── OrderProcessedEvent.java
    │   │   ├── web/                    # controllers + DTOs
    │   │   │   ├── UserController.java
    │   │   │   ├── PlanController.java
    │   │   │   ├── TierController.java
    │   │   │   ├── SubscriptionController.java
    │   │   │   ├── MembershipController.java
    │   │   │   ├── InternalOrderController.java
    │   │   │   └── dto/
    │   │   ├── error/                  # ProblemDetail advice + typed exceptions
    │   │   │   ├── GlobalExceptionHandler.java
    │   │   │   └── exceptions/
    │   │   └── seed/
    │   │       └── DataInitializer.java
    │   └── resources/
    │       ├── application.yml
    │       ├── application-test.yml
    │       └── schema-postgres.sql      # partial unique index DDL
    └── test/
        └── java/com/commerceiq/membership/
            ├── tier/ (evaluator + factory unit tests)
            ├── subscription/ (state machine unit tests)
            └── integration/ (concurrency: double-subscribe, orderId dedup)
```

---

## Implementation Units

Build in U-ID order. Each unit maps to a spec build phase (§7) and has a verification gate.

### U1. Scaffold: Maven project, docker-compose, config profiles

**Goal:** A booting Spring Boot app that connects to Postgres + Kafka via docker-compose,
with an H2 test profile.
**Requirements:** R14.
**Dependencies:** none.
**Files:**
- `pom.xml` — Java 21, Spring Boot 3.x parent; deps: `spring-boot-starter-web`,
  `spring-boot-starter-data-jpa`, `spring-boot-starter-validation`, `spring-kafka`,
  `org.postgresql:postgresql`, `com.h2database:h2` (test), `org.projectlombok:lombok`,
  `org.springdoc:springdoc-openapi-starter-webmvc-ui`, `spring-kafka-test` +
  `spring-boot-starter-test` (test).
- `docker-compose.yml` — `postgres:16` on 5432 (db/user/pass), Kafka on 9092
  (single-broker KRaft or zookeeper-less `bitnami/kafka` / `confluentinc/cp-kafka`).
- `src/main/resources/application.yml` — datasource `localhost:5432`, kafka
  `localhost:9092`, `ddl-auto: update`, run `schema-postgres.sql` on startup, springdoc
  enabled, consumer group + `earliest`.
- `src/main/resources/application-test.yml` — H2 in-memory, `ddl-auto: create-drop`,
  Kafka excluded/embedded; no real broker needed.
- `src/main/java/.../MembershipApplication.java` — `@SpringBootApplication`.
**Approach:** Pick a Kafka image that runs single-node without Zookeeper to keep
docker-compose minimal. `application-test.yml` must let unit/integration tests run without
Docker. Leave `// PROD:` notes where the dev config diverges from prod (single broker, no
auth).
**Patterns to follow:** standard Spring Boot layout.
**Test scenarios:** `Test expectation: none -- scaffolding`. Verification is boot.
**Verification:** `docker-compose up -d` brings up Postgres + Kafka; `mvn spring-boot:run`
boots and connects to both without error.

### U2. Domain entities, enums, and repositories

**Goal:** All §3 entities with correct relationships, unique constraints, and Spring Data
repositories; schema generates cleanly.
**Requirements:** R1, R2, R3, R10(a).
**Dependencies:** U1.
**Files:** all of `domain/` and `domain/enums/` (see Output Structure), `repository/*`,
`src/main/resources/schema-postgres.sql`.
**Approach:**
- `Subscription` carries `@Version` (R10b prep). **No tier field.**
- `User.currentTierId` nullable FK.
- `Benefit.config` and `TierCriterion.additionalParams` as JSON columns
  (`@JdbcTypeCode(SqlTypes.JSON)`).
- `OrderAggregate` — unique constraint `(userId, period)` via
  `@Table(uniqueConstraints=...)`.
- `ProcessedOrder` — `orderId` as `@Id` (String/UUID).
- `AuditLog` — no update/delete methods exposed; insert-only.
- `schema-postgres.sql` — the partial unique index
  `CREATE UNIQUE INDEX IF NOT EXISTS ux_active_sub ON subscription(user_id) WHERE status = 'ACTIVE';`
  (Hibernate can't express the `WHERE` filter, so it's applied via SQL init).
**Patterns to follow:** Lombok `@Entity` + `@Getter/@Setter` (avoid `@Data` on entities —
equals/hashCode pitfalls); use `@Builder` where helpful.
**Test scenarios:** `Test expectation: none -- entity mapping verified by U2 boot + later
integration tests`. (Repository CRUD is exercised transitively in U5/U7 integration tests.)
**Verification:** App starts clean; Hibernate generates all tables; `ux_active_sub` exists
in Postgres after startup.

### U3. Idempotent seed data

**Goal:** `DataInitializer implements ApplicationRunner` seeds tiers, plans, benefits,
tier-benefit mappings, and tier-criteria — **only if tables are empty**.
**Requirements:** R12.
**Dependencies:** U2.
**Files:** `seed/DataInitializer.java`.
**Approach:** Per §8 defaults:
- Plans: Monthly ₹199/30d, Quarterly ₹499/90d, Yearly ₹1499/365d.
- Tiers: Silver rank 1, Gold rank 2, Platinum rank 3.
- Benefits + `TierBenefit`: Silver→FREE_DELIVERY; Gold→FREE_DELIVERY +
  PERCENT_DISCOUNT(10%) + EARLY_ACCESS; Platinum→ all of Gold + PERCENT_DISCOUNT(15%) +
  PRIORITY_SUPPORT.
- Criteria (any-of model): Gold = `ORDER_COUNT>=10 (ALL_TIME)` OR
  `ORDER_VALUE>=10000 (MONTHLY)` OR `USER_COHORT=GOOD`; Platinum =
  `ORDER_COUNT>=30 (ALL_TIME)` OR `ORDER_VALUE>=50000 (MONTHLY)`.
- Guard each seed block on `repository.count() == 0`.
**Test scenarios:**
- Happy path: fresh DB → all seed rows present with correct counts.
- Idempotency: run initializer twice → no duplicate rows (counts unchanged).
**Verification:** Restarting the app does not duplicate seed data.

### U4. User + Plan/Tier read APIs

**Goal:** `POST /api/users`, `GET /api/plans`, `GET /api/tiers` (tiers include resolved
benefits).
**Requirements:** R7, R13.
**Dependencies:** U3, and U7 `BenefitResolver` (see note).
**Files:** `web/UserController.java`, `web/PlanController.java`, `web/TierController.java`,
`web/dto/*`, `benefit/BenefitResolver.java` (created here, reused in U9).
**Approach:** `POST /users` body `{phone, cohort}` → returns id. `GET /plans` lists active
plans. `GET /tiers` lists tiers with their resolved benefits (read `TierBenefit` →
`Benefit.config`). SpringDoc annotations on every endpoint. DTOs separate from entities.
`BenefitResolver` is a single service method (the point-in-time read; `// PROD: @Cacheable
keyed by userId, invalidated on subscription/tier change`).
**Test scenarios:**
- `POST /users` with valid body → 200 + id; persisted with cohort.
- `POST /users` missing/invalid cohort → 400 ProblemDetail (after U10).
- `GET /plans` → only active plans, seeded values.
- `GET /tiers` → each tier carries its resolved benefit configs (Gold shows 10% discount).
**Verification:** All three callable in Swagger; return seeded data.

### U5. Subscription lifecycle (state machine + concurrency 1 & 2)

**Goal:** Subscribe / change-plan / cancel via an explicit state machine, with optimistic
locking, the partial unique index, idempotency key, audit log, and the PaymentGateway port.
**Requirements:** R6, R8, R10(a), R10(b), R12 (audit).
**Dependencies:** U4.
**Files:** `subscription/SubscriptionStateMachine.java`, `subscription/SubscriptionService.java`,
`web/SubscriptionController.java`, `web/dto/*`, `payment/PaymentGateway.java`,
`payment/MockPaymentGateway.java`, `error/exceptions/IllegalStateTransitionException.java`,
`subscription/SubscriptionServiceConcurrencyTest.java`.
**Approach:**
- State machine: `EnumMap<SubscriptionStatus, Set<SubscriptionStatus>>` or
  `canTransitionTo`. ACTIVE→CANCELLED ✓, ACTIVE→EXPIRED ✓; CANCELLED/EXPIRED → anything ✗.
- `subscribe(userId, planId)` with `Idempotency-Key` header: call
  `PaymentGateway.charge` (mock always succeeds), insert ACTIVE subscription, write
  `SUBSCRIBE` audit. Idempotency-Key → repeat call is a no-op returning the same result.
  Partial unique index is the hard guard; catch its constraint violation → 409.
  Comment: `@Version` does NOT solve double-subscribe (different rows inserted).
- `change-plan(id, newPlanId)`: ACTIVE only (state machine guards), recompute expiry,
  `@Version` optimistic lock, catch `OptimisticLockException` and **retry once**
  (comment justifying optimistic over pessimistic), write `CHANGE_PLAN` audit.
- `cancel(id)`: ACTIVE→CANCELLED transition, write `CANCEL` audit.
- Refund-on-cancel: `// PROD:` note only.
**Test scenarios:**
- Happy: subscribe → one ACTIVE subscription + SUBSCRIBE audit row.
- State machine unit: every legal transition allowed; every illegal one throws
  `IllegalStateTransitionException` (cancel an already-CANCELLED sub → throws).
- change-plan on non-ACTIVE → rejected.
- **Concurrency (R10a):** two concurrent `subscribe` calls for one user → exactly one
  ACTIVE subscription exists (integration test, partial unique index enforced).
- **Idempotency:** two subscribe calls with same `Idempotency-Key` → one subscription,
  second is a no-op.
- **Optimistic (R10b):** concurrent change-plan triggers `OptimisticLockException`; retry
  succeeds; final state consistent.
**Verification:** §5.1 and §5.2 concurrency tests pass.

### U6. Membership detail API

**Goal:** `GET /api/users/{id}/membership` → current plan + dates + tier + effective
benefits.
**Requirements:** R7, R13.
**Dependencies:** U5.
**Files:** `web/MembershipController.java`, `web/dto/MembershipView.java`.
**Approach:** Compose active subscription (plan, startDate, expiryDate, status), the user's
current tier, and `BenefitResolver` output into one response DTO.
**Test scenarios:**
- User with ACTIVE Monthly sub, Silver tier → returns plan, dates, SILVER, FREE_DELIVERY.
- User with no subscription → membership reflects no active plan (tier may still be present).
**Verification:** Callable in Swagger; reflects current state.

### U7. Kafka order pipeline (concurrency 3 & 4)

**Goal:** Producer (`POST /api/internal/orders`) → Kafka keyed by `userId` → consumer with
`ProcessedOrder` dedup and `OrderAggregate` UPSERT.
**Requirements:** R10(c), R10(d), R9 (publish event).
**Dependencies:** U2 (entities), U5 (so a user/subscription exists for the demo).
**Files:** `order/OrderProducer.java`, `order/OrderConsumer.java`, `order/OrderEvent.java`,
`order/OrderProcessedEvent.java`, `web/InternalOrderController.java`,
`config/KafkaTopicConfig.java`, `order/OrderDedupIntegrationTest.java`.
**Approach:**
- `OrderEvent` = `{orderId (generated UUID), userId, amount}`. Producer sends with
  **key = userId** (R10c — per-user serial processing).
- Consumer: (1) INSERT into `ProcessedOrder(orderId)`; on duplicate-key → **skip the whole
  message** (R10d — at-least-once made safe). (2) UPSERT `OrderAggregate`:
  `INSERT ... ON CONFLICT (user_id, period) DO UPDATE SET order_count = order_count + 1,
  total_spend = total_spend + EXCLUDED.total_spend`. `period` = current `YYYY-MM`.
  (3) Publish `OrderProcessedEvent` (consumed in U8).
- `// PROD:` note that in-process event would be a Kafka topic + outbox.
- Topic auto-created via `KafkaTopicConfig` (multiple partitions to demonstrate keying).
**Test scenarios:**
- Happy: produce one order → aggregate has count 1, spend = amount; `ProcessedOrder` row
  present.
- **Dedup (R10d):** redeliver the same `orderId` twice → aggregate increments only once.
- UPSERT: two distinct orders same period → count 2, spend summed.
- New period (different YYYY-MM) → separate aggregate row.
**Verification:** §5.3 and §5.4 tests pass.

### U8. Tier evaluation engine (Strategy + Factory)

**Goal:** Auto-discovered evaluators, factory-resolved by type, triggered by
`OrderProcessedEvent`, writing tier change + audit. Adding a criterion type = one class.
**Requirements:** R3, R4, R5, R9.
**Dependencies:** U7 (event source), U3 (criteria seeded).
**Files:** `tier/TierCriterionEvaluator.java`, `tier/OrderCountEvaluator.java`,
`tier/OrderValueEvaluator.java`, `tier/UserCohortEvaluator.java`,
`tier/TierEvaluatorFactory.java`, `tier/TierEvaluationService.java`,
`tier/TierEvaluatorFactoryTest.java`, `tier/EvaluatorUnitTests.java`.
**Approach:**
- Interface: `CriterionType getType()` + `boolean isSatisfied(User user, TierCriterion c)`.
- One `@Component` per type. Each evaluator reads aggregates **scoped by userId** (R5
  critical rule — `OrderCountEvaluator` sums all-time orderCount for that user;
  `OrderValueEvaluator` reads the user's MONTHLY aggregate; `UserCohortEvaluator` reads
  `user.cohort`). Comment the userId-scoping requirement explicitly.
- `TierEvaluatorFactory`: inject `List<TierCriterionEvaluator>`, build
  `Map<CriterionType, Evaluator>` in `@PostConstruct`, resolve by `getType()`. Comment:
  "adding a criterion type = add one @Component; no factory edits, no switch statements."
- `TierEvaluationService`: implements the §4.2 algorithm (rank-ascending, any-of, highest
  wins). Writes `User.currentTierId` + `TIER_CHANGE` audit **only if it changed**.
- `@EventListener` on `OrderProcessedEvent` runs evaluation.
**Test scenarios:**
- Each evaluator unit test: satisfied vs not at threshold boundaries (e.g. count 9 vs 10).
- **userId scoping:** an aggregate belonging to user B does NOT satisfy user A's criterion
  (guards the known "query by period only" bug).
- Factory: resolves correct evaluator per `CriterionType`; map covers all enum values.
- **Extensibility proof (Done-when):** add a throwaway `@Component` for a new
  `CriterionType` in a test → factory picks it up with no other change.
- Algorithm: user qualifying for Gold-only gets Gold; qualifying for Platinum gets
  Platinum; qualifying for none stays Silver; tier change writes exactly one audit row;
  no change writes none.
- End-to-end: placing 10 orders via `/internal/orders` promotes Silver→Gold; 30 →
  Platinum, visible in `/users/{id}/membership`.
**Verification:** Adding a criterion type needs one class; adding a perk to a tier needs one
`TierBenefit` row (proved by tests). Orders move a user Silver→Gold→Platinum.

### U9. Benefit resolution finalization

**Goal:** Confirm `BenefitResolver` is a single point-in-time read reused by `/tiers` and
`/membership`, with the prod-caching note.
**Requirements:** R7.
**Dependencies:** U4 (created), U8 (tier finalized).
**Files:** `benefit/BenefitResolver.java` (finalize), `benefit/BenefitResolverTest.java`.
**Approach:** Ensure one method returns effective benefits for a user's current tier.
`// PROD: @Cacheable keyed by userId, invalidated on subscription/tier change.`
**Test scenarios:**
- Platinum user → resolver returns FREE_DELIVERY + PERCENT_DISCOUNT(15%) + EARLY_ACCESS +
  PRIORITY_SUPPORT.
- User with null tier → empty/sensible benefit set.
- **Perk extensibility proof (Done-when):** insert one `TierBenefit` row → resolver returns
  the new perk with no code change.
**Verification:** Resolver output consistent across `/tiers` and `/membership`.

### U10. Error handling (ProblemDetail / RFC 7807)

**Goal:** `@RestControllerAdvice` returning `ProblemDetail`; typed exceptions; no bare 500s.
**Requirements:** R11.
**Dependencies:** U5, U6, U7 (so exceptions exist to map).
**Files:** `error/GlobalExceptionHandler.java`,
`error/exceptions/SubscriptionNotFoundException.java`,
`error/exceptions/IllegalStateTransitionException.java` (a.k.a. IllegalTierTransition),
`error/exceptions/UserNotFoundException.java`, plus mapping for validation errors.
**Approach:** Map `SubscriptionNotFoundException`/`UserNotFoundException` → 404;
`IllegalStateTransitionException` → 409; `MethodArgumentNotValidException`/constraint
violations → 400; a catch-all → 500 *with structured ProblemDetail body* (still no stack
trace leak). Each ProblemDetail carries `type`, `title`, `status`, `detail`.
**Test scenarios:**
- Bad subscription transition (cancel a CANCELLED sub) → structured 409, not a stack trace.
- Unknown subscription id → 404 ProblemDetail.
- Invalid `POST /users` body → 400 ProblemDetail with field detail.
**Verification:** Hitting a bad transition returns a structured 409.

### U11. Tests consolidation + README + demo script

**Goal:** Unit tests (evaluators, state machine) and integration tests (two concurrency
scenarios) green; README with run steps + §9 demo script.
**Requirements:** R13, R14, and the §10 acceptance checklist.
**Dependencies:** U1–U10.
**Files:** `README.md`, any remaining test files under `src/test/`.
**Approach:** README covers: `docker-compose up -d` → `mvn spring-boot:run`, Swagger URL
(`/swagger-ui.html`), the §9 demo walkthrough (create user → plans/tiers → subscribe →
10 orders → Gold → change-plan → cancel), how to run tests (`mvn test`, H2 profile, no
Docker needed), and the §10 acceptance checklist with each item ticked.
**Test scenarios:** Ensure the two concurrency integration tests (double-subscribe,
orderId dedup) and the unit suites run under the H2 test profile without Docker/Kafka
broker (use `spring-kafka-test` embedded broker where a broker is needed).
**Verification:** `mvn test` green; full §9 demo runs end-to-end from Swagger.

---

## Scope Boundaries

### In scope (build fully)
Plan/Tier/Subscription model; configurable benefits + tier→benefit mapping; Strategy+Factory
tier engine; subscription state machine; Kafka ingestion → monthly aggregate → re-evaluation;
all four §5 concurrency mechanisms; ProblemDetail errors; idempotent seed + audit log;
Swagger.

### Stubbed behind an interface (do NOT implement)
- Real payments — `PaymentGateway` port + `MockPaymentGateway` (always succeeds). Refund-on-
  cancel: `// PROD:` note only.
- Auth/authz — none ("would sit behind an API gateway").
- Real discount/delivery application — benefit resolution returns config only.

### Deferred to Follow-Up Work / Out of product identity
Multi-currency, notifications, admin UI, real Kafka topic + outbox for tier re-eval,
`@Cacheable` on benefit resolution, expiry scheduler (ACTIVE→EXPIRED is modeled in the
state machine but a background expiry job is out of scope unless trivially added).

---

## Risks & Dependencies

- **Kafka in docker-compose flakiness.** Single-node Kafka images vary; pick a KRaft-mode
  image that boots reliably. Mitigation: H2 + `spring-kafka-test` embedded broker means
  tests never depend on Docker.
- **Partial unique index not expressible in JPA.** Applied via `schema-postgres.sql` run on
  startup; H2 syntax differs — the index is a Postgres-only correctness guarantee, so the
  concurrency integration test for double-subscribe should run against Postgres
  (Testcontainers) OR assert the application-level idempotency path on H2. Decide at U5:
  prefer a Testcontainers Postgres for that one test if available; otherwise document the
  H2 limitation and rely on Idempotency-Key + application check, noting the prod guard.
- **JSON column portability** between Postgres JSONB and H2. Use Hibernate
  `@JdbcTypeCode(SqlTypes.JSON)`; verify H2 maps it (fallback to a `varchar`-stored JSON
  with a converter if needed).
- **userId-scoping correctness (R5).** The single most-graded correctness rule. Every
  evaluator query and aggregate read must filter by userId — covered by a dedicated U8 test.

---

## Acceptance Checklist (from origin §10)

- [ ] Plan, Tier, Subscription separate; tier on User, not Subscription. (U2)
- [ ] Adding a benefit = one row; adding a criterion type = one `@Component`. (U8/U9)
- [ ] Factory auto-discovers evaluators; no switch statements. (U8)
- [ ] Subscription transitions guarded by explicit state machine. (U5)
- [ ] All four concurrency mechanisms present with two passing tests. (U5, U7)
- [ ] Every aggregate query scoped by userId. (U8)
- [ ] Errors return ProblemDetail; no bare 500s. (U10)
- [ ] Seeding idempotent; audit log append-only. (U3, U5)
- [ ] Payment is a stubbed port; out-of-scope items are `// PROD:` comments. (U5)
- [ ] Full demo (§9) runs end-to-end from Swagger. (U11)

---

## Sources & Research

- Origin: user-supplied "Membership Program — Implementation Plan" (the authoritative spec;
  all R-IDs trace to its §0–§10).
- No local codebase research applicable (greenfield repo).
- Brand color guidance from org settings is recommendation-only and does not apply to a
  backend API deliverable.
