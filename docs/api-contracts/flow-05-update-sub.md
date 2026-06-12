# Flow 5 — Update Subscription (change plan / cancel)

The rest of the subscription lifecycle after [Flow 2 — Create Subscription](./flow-02-create-sub.md):
a user can **change the plan** of their ACTIVE subscription (upgrade/downgrade) or **cancel**
it. Both are controlled transitions on an existing subscription — the legal moves are declared
once in the subscription state machine, and illegal moves are rejected (never silently
performed).

> Scope of this contract: the **change-plan** and **cancel** endpoints. Creating a
> subscription is [Flow 2](./flow-02-create-sub.md).

- Code: `controller/SubscriptionController.java` (methods `changePlan`, `cancel`),
  `dto/ChangePlanRequest.java`, `dto/SubscriptionResponse.java`,
  `service/subscription/SubscriptionService.java` (methods `changePlan`, `cancel`),
  `service/subscription/SubscriptionStateMachine.java`, `model/Subscription.java`

### Prerequisites
- The **subscription** must already exist (created via [Flow 2](./flow-02-create-sub.md)).
  Both endpoints take the **subscription id** in the path (not the user id).
- For change-plan, the **new plan** must exist; plan ids come from `GET /api/plans`.

---

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/subscriptions/{id}/change-plan` | Upgrade/downgrade the plan of an ACTIVE subscription. Recomputes expiry. |
| POST | `/api/subscriptions/{id}/cancel` | Cancel an ACTIVE subscription. |

Both `{id}` path params are the **subscription id**.

---

## POST `/api/subscriptions/{id}/change-plan`

Switch an ACTIVE subscription to a different plan. Modeled as an `ACTIVE -> ACTIVE`
transition: only an ACTIVE subscription can change plan.

### Request

| Part | Type | Notes |
|---|---|---|
| `id` (path) | integer (int64) | the subscription's id |

Body (`ChangePlanRequest`):

| Field | Type | Required | Notes |
|---|---|---|---|
| `newPlanId` | integer (int64) | yes (`@NotNull`) | id of an existing plan to switch to |

Example:

```json
{ "newPlanId": 3 }
```

### Responses

#### `200 OK` — plan changed

Body (`SubscriptionResponse`):

| Field | Type | Notes |
|---|---|---|
| `id` | integer (int64) | the subscription id |
| `userId` | integer (int64) | the owning user |
| `planId` | integer (int64) | the **new** plan id |
| `status` | string (enum) | still `ACTIVE` |
| `startDate` | string (date) | unchanged (original start) |
| `expiryDate` | string (date) | **recomputed**: today `+ newPlan.durationDays` |
| `tierId` | integer (int64) \| null | the user's current tier id — **unchanged** by change-plan (tier is a user attribute) |

> Expiry is recomputed from **today** using the new plan's duration, not extended from the
> old expiry. Tier is untouched: changing how you pay does not change the status you earned.

Example:

```json
{
  "id": 10,
  "userId": 1,
  "planId": 3,
  "status": "ACTIVE",
  "startDate": "2026-06-12",
  "expiryDate": "2026-09-10",
  "tierId": 1
}
```

#### `400 Bad Request` — validation failed
`newPlanId` missing. `ProblemDetail`:

```json
{
  "type": "urn:membership:validation",
  "title": "Validation failed",
  "status": 400,
  "detail": "newPlanId: must not be null"
}
```

#### `404 Not Found` — subscription or new plan does not exist
`ProblemDetail`:

```json
{
  "type": "urn:membership:not-found",
  "title": "Resource not found",
  "status": 404,
  "detail": "Subscription not found: 999"
}
```

#### `409 Conflict` — subscription is not ACTIVE
Change-plan is only legal from `ACTIVE`. A `CANCELLED`/`EXPIRED` subscription is terminal.
`ProblemDetail`:

```json
{
  "type": "urn:membership:conflict",
  "title": "Conflict",
  "status": 409,
  "detail": "Illegal subscription transition: CANCELLED -> ACTIVE"
}
```

#### `500 Internal Server Error`
Structured `ProblemDetail` (never a stack trace). Includes the rare case where two
concurrent edits to the same subscription both lose the optimistic-lock retry.

---

## POST `/api/subscriptions/{id}/cancel`

Cancel an ACTIVE subscription (`ACTIVE -> CANCELLED`). No request body.

### Request

| Part | Type | Notes |
|---|---|---|
| `id` (path) | integer (int64) | the subscription's id |

No request body.

### Responses

#### `200 OK` — subscription cancelled

Body (`SubscriptionResponse`), same shape as above:

| Field | Type | Notes |
|---|---|---|
| `status` | string (enum) | now `CANCELLED` |
| `tierId` | integer (int64) \| null | **unchanged** — tier is kept on the user for history/loyalty |

Example:

```json
{
  "id": 10,
  "userId": 1,
  "planId": 3,
  "status": "CANCELLED",
  "startDate": "2026-06-12",
  "expiryDate": "2026-09-10",
  "tierId": 1
}
```

> Tier vs benefits after cancel: the **tier is kept** on the user (`tierId` still set), but
> the user's **effective benefits become empty** — perks are an entitlement of an ACTIVE
> subscription. See [Flow 4 — View Membership](./flow-04-view-mem.md). Benefits resume on
> re-subscribe.

#### `404 Not Found` — subscription does not exist
`ProblemDetail` with `urn:membership:not-found`.

#### `409 Conflict` — subscription is not ACTIVE
Cancelling an already `CANCELLED`/`EXPIRED` subscription is illegal (terminal states allow
no transitions). `ProblemDetail`:

```json
{
  "type": "urn:membership:conflict",
  "title": "Conflict",
  "status": 409,
  "detail": "Illegal subscription transition: CANCELLED -> CANCELLED"
}
```

#### `500 Internal Server Error`
Structured `ProblemDetail` (never a stack trace).

---

## The state machine (behavioral contract)

Both endpoints delegate "is this legal?" to one declaration in `SubscriptionStateMachine`:

```
  ACTIVE    -> ACTIVE      ✓ (change-plan)
  ACTIVE    -> CANCELLED   ✓ (cancel)
  ACTIVE    -> EXPIRED     ✓ (expiry — not wired to an endpoint yet)
  CANCELLED -> anything    ✗ (terminal)
  EXPIRED   -> anything    ✗ (terminal)
```

Any transition not listed is rejected with `409 Conflict`
(`IllegalStateTransitionException`). This is why change-plan/cancel on a non-ACTIVE
subscription returns 409 rather than silently doing nothing.

---

## Concurrency (behavioral contract)

Change-plan and cancel mutate an **existing** subscription row in place, so they are guarded
by **optimistic locking** (`@Version` on `Subscription`):

- On `save`, the versioned `UPDATE ... WHERE version = ?` detects a concurrent edit (0 rows
  updated) and raises a conflict.
- **change-plan retries once**: the conflicting first attempt rolled back and wrote nothing,
  so it re-runs against the freshly-read row. If even the retry conflicts (extremely rare),
  it surfaces as `500`.
- Rationale: per-subscription contention is low and transactions are short, so optimistic +
  one retry beats holding a pessimistic lock. (Contrast: *subscribe* uses a pessimistic
  per-user lock because the race there is inserting two different rows, which `@Version`
  cannot catch — see [Flow 2](./flow-02-create-sub.md).)

Every successful change-plan/cancel also writes an append-only `audit_log` row
(`CHANGE_PLAN` with `plan:old -> plan:new`, or `CANCEL` with `ACTIVE -> CANCELLED`).

---

## Curl examples

Change plan (path id is the **subscription** id):

```bash
curl -i -X POST http://localhost:8080/api/subscriptions/10/change-plan \
  -H 'Content-Type: application/json' \
  -d '{"newPlanId":3}'
```

Cancel:

```bash
curl -i -X POST http://localhost:8080/api/subscriptions/10/cancel
```

Cancelling twice returns `409` the second time (terminal state):

```bash
curl -i -X POST http://localhost:8080/api/subscriptions/10/cancel   # 200 -> CANCELLED
curl -i -X POST http://localhost:8080/api/subscriptions/10/cancel   # 409 Conflict
```

---

## Notes & invariants
- Both endpoints take the **subscription id** in the path, not the user id.
- Only **ACTIVE** subscriptions can be changed or cancelled; everything else is a `409`.
- `tierId` is **never** modified by change-plan or cancel — tier is a user attribute,
  decoupled from billing.
- change-plan recomputes `expiryDate` from **today** + the new plan's duration.
- Both actions are recorded in the append-only audit trail.
- No authentication today. PROD: behind an API gateway; cancel would also issue a refund via
  the payment gateway (not built).
