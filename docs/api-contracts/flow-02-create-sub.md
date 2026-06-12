# Flow 2 — Create Subscription

Subscribing links a **user** to a **plan** (how they pay) and creates an `ACTIVE`
subscription. A user may hold **at most one ACTIVE subscription at a time**.

> Scope of this contract: the **subscribe** endpoint only. `change-plan` and `cancel`
> (the rest of the subscription lifecycle) are documented in
> [Flow 5 — Update Subscription](./flow-05-update-sub.md).

- Code: `controller/SubscriptionController.java` (method `subscribe`),
  `dto/SubscribeRequest.java`, `dto/SubscriptionResponse.java`,
  `service/subscription/SubscriptionService.java` (method `subscribe`),
  `model/Subscription.java`, `resources/schema-postgres.sql`

### Prerequisites
- The **user** must already exist (see [Flow 1 — Users](./flow-01-users.md)).
- The **plan** must exist. Plans are seeded at startup (Monthly/Quarterly/Yearly); their ids
  come from `GET /api/plans`.

---

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/subscriptions` | Subscribe a user to a plan. Returns the new ACTIVE subscription. |

---

## POST `/api/subscriptions`

Create an ACTIVE subscription for a user on a plan.

### Request

Headers:

| Header | Required | Value / Notes |
|---|---|---|
| `Content-Type` | yes | `application/json` |
| `Idempotency-Key` | no | Opaque string. A **retry** with the same key returns the *same* subscription instead of creating a new one (safe double-submit). See "Idempotency" below. |

Body (`SubscribeRequest`):

| Field | Type | Required | Notes |
|---|---|---|---|
| `userId` | integer (int64) | yes (`@NotNull`) | id of an existing user |
| `planId` | integer (int64) | yes (`@NotNull`) | id of an existing plan |

Example:

```json
{ "userId": 1, "planId": 2 }
```

### Responses

#### `201 Created` — subscription created

Body (`SubscriptionResponse`):

| Field | Type | Notes |
|---|---|---|
| `id` | integer (int64) | database-generated subscription id |
| `userId` | integer (int64) | echoes the input |
| `planId` | integer (int64) | echoes the input |
| `status` | string (enum) | always `ACTIVE` on creation; later `CANCELLED` / `EXPIRED` |
| `startDate` | string (date) | today (`YYYY-MM-DD`) |
| `expiryDate` | string (date) | `startDate + plan.durationDays` (e.g. +30 for Monthly) |
| `tierId` | integer (int64) \| null | the user's current tier id after subscribing (Silver baseline, or higher if cohort qualifies); `null` only if no tier. Kept id-style to match `userId`/`planId`. |

> Note on tier: tier is a **user** attribute, not part of the subscription — it's surfaced
> here for convenience as an id (consistent with `userId`/`planId`). On subscribe the user is
> granted the **baseline Silver tier** immediately (or higher if their cohort already
> qualifies them); *higher* tiers are earned through order activity (Flow 3). For the
> human-readable tier name (and benefits), use `GET /api/users/{id}/membership`. The same
> `tierId` field also appears on the change-plan/cancel responses (shared DTO), unchanged by them.

Example:

```json
{
  "id": 10,
  "userId": 1,
  "planId": 2,
  "status": "ACTIVE",
  "startDate": "2026-06-12",
  "expiryDate": "2026-07-12",
  "tierId": 1
}
```

#### `400 Bad Request` — validation failed
`userId` or `planId` missing. `ProblemDetail`:

```json
{
  "type": "urn:membership:validation",
  "title": "Validation failed",
  "status": 400,
  "detail": "userId: must not be null"
}
```

#### `404 Not Found` — user or plan does not exist
`ProblemDetail`:

```json
{
  "type": "urn:membership:not-found",
  "title": "Resource not found",
  "status": 404,
  "detail": "User not found: 999"
}
```

#### `409 Conflict` — user already has an ACTIVE subscription
Also returned to the losing request when two subscribes for the same user race.
`ProblemDetail`:

```json
{
  "type": "urn:membership:conflict",
  "title": "Conflict",
  "status": 409,
  "detail": "User already has an active subscription: 1"
}
```

#### `500 Internal Server Error`
Structured `ProblemDetail` (never a stack trace).

---

## Curl examples

Subscribe (replace ids with real ones):

```bash
curl -i -X POST http://localhost:8080/api/subscriptions \
  -H 'Content-Type: application/json' \
  -d '{"userId":1,"planId":2}'
```

Subscribe with an idempotency key (a retry with the same key is a no-op):

```bash
curl -i -X POST http://localhost:8080/api/subscriptions \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: signup-abc-123' \
  -d '{"userId":1,"planId":2}'
```

---

## Idempotency & concurrency (behavioral contract)

The "at most one ACTIVE subscription per user" invariant is enforced at three layers:

1. **`Idempotency-Key` (optional, UX):** a **sequential** retry with the same key returns
   the originally created subscription — no duplicate, no error.
2. **Per-user lock (application correctness):** concurrent subscribes for the same user are
   serialized, so the "already active?" check is race-free.
3. **Partial unique index (hard DB guarantee):** Postgres physically forbids a second
   ACTIVE row for a user (`ux_active_sub`).

Edge case to be aware of: two requests with the **same** `Idempotency-Key` arriving
**simultaneously** — only one creates the subscription; the other receives `409`
(not a replay). The single-active-subscription guarantee always holds.

---

## Notes & invariants
- `status` is `ACTIVE` immediately on success; payment is charged first (mocked — always
  succeeds today).
- `id`, `startDate`, `expiryDate` are server-computed; clients never send them.
- No authentication today. PROD: behind an API gateway.
