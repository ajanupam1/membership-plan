# Flow 4 — View Membership

The membership view is the **read** that recombines the separate concepts — plan, tier,
benefits — into one human-facing summary for a user. It's how you observe the result of the
other flows (e.g. the tier a user reached after placing orders).

- Code: `controller/MembershipController.java`, `dto/MembershipView.java`,
  `dto/BenefitView.java`, `service/benefit/BenefitResolver.java`

### Prerequisites

- The **user** must exist (Flow 1). Tier/plan/benefits are populated by Flows 2–3 but are
  optional — the view is meaningful even for a brand-new user.

---

## Endpoints

| Method | Path                         | Purpose                                                      |
| ------ | ---------------------------- | ------------------------------------------------------------ |
| GET    | `/api/users/{id}/membership` | Current plan + dates + tier + effective benefits for a user. |

---

## GET `/api/users/{id}/membership`

Return the composite membership view for one user.

### Request

| Part        | Type            | Notes         |
| ----------- | --------------- | ------------- |
| `id` (path) | integer (int64) | the user's id |

No request body.

### Responses

#### `200 OK` — the membership view

Body (`MembershipView`):

| Field                   | Type                   | Notes                                                                   |
| ----------------------- | ---------------------- | ----------------------------------------------------------------------- |
| `userId`                | integer (int64)        | the user                                                                |
| `tierName`              | string \| null         | human-readable tier (`SILVER`/`GOLD`/`PLATINUM`); `null` if no tier yet |
| `hasActiveSubscription` | boolean                | whether the user currently has an ACTIVE subscription                   |
| `planName`              | string \| null         | the active plan name (`MONTHLY`/…); `null` if no active subscription    |
| `startDate`             | string (date) \| null  | active subscription start; `null` if none                               |
| `expiryDate`            | string (date) \| null  | active subscription expiry; `null` if none                              |
| `subscriptionStatus`    | string \| null         | `ACTIVE` (this view only returns the active one); `null` if none        |
| `effectiveBenefits`     | array of `BenefitView` | perks for the user's current tier; empty if no tier, or if no ACTIVE subscription |

`BenefitView`:

| Field    | Type          | Notes                                                                      |
| -------- | ------------- | -------------------------------------------------------------------------- |
| `type`   | string (enum) | `FREE_DELIVERY` / `PERCENT_DISCOUNT` / `EARLY_ACCESS` / `PRIORITY_SUPPORT` |
| `config` | object        | free-form perk parameters, e.g. `{"percent": 10}`                          |

Example — a fully active Gold member:

```json
{
  "userId": 1,
  "tierName": "GOLD",
  "hasActiveSubscription": true,
  "planName": "MONTHLY",
  "startDate": "2026-06-12",
  "expiryDate": "2026-07-12",
  "subscriptionStatus": "ACTIVE",
  "effectiveBenefits": [
    { "type": "FREE_DELIVERY", "config": { "eligibleOrders": true } },
    { "type": "PERCENT_DISCOUNT", "config": { "percent": 10 } },
    { "type": "EARLY_ACCESS", "config": { "hours": 24 } }
  ]
}
```

#### `404 Not Found` — user does not exist

`ProblemDetail`:

```json
{
  "type": "urn:membership:not-found",
  "title": "Resource not found",
  "status": 404,
  "detail": "User not found: 999"
}
```

#### `500 Internal Server Error`

Structured `ProblemDetail` (never a stack trace).

---

## The states this view can return

Tier and subscription are independent, so the view has a few meaningful shapes:

| User state                            | `tierName`        | `hasActiveSubscription` | plan/dates/status | `effectiveBenefits` |
| ------------------------------------- | ----------------- | ----------------------- | ----------------- | ------------------- |
| Brand new (no subscribe, no orders)   | `null`            | `false`                 | `null`            | `[]`                |
| Subscribed (Option B grants baseline) | `SILVER`+         | `true`                  | populated         | populated           |
| Subscribed + enough orders            | `GOLD`/`PLATINUM` | `true`                  | populated         | populated           |
| Earned a tier, then cancelled         | tier kept         | `false`                 | `null`            | `[]`                |

The "earned a tier, then cancelled" row is the key one: the **tier persists on the user**
(for history/loyalty, because tier is not part of the subscription), but `effectiveBenefits`
is **empty** — benefits are an entitlement of current paid membership, so they are gated on
an ACTIVE subscription and resume when the user subscribes again.

---

## Curl examples

```bash
curl -s http://localhost:8080/api/users/1/membership
```

Observe a promotion after placing orders (Flow 3):

```bash
for i in $(seq 1 10); do
  curl -s -X POST http://localhost:8080/api/internal/orders \
    -H 'Content-Type: application/json' -d '{"userId":1,"amount":100}' > /dev/null
done
sleep 1
curl -s http://localhost:8080/api/users/1/membership   # tierName should now be GOLD
```

---

## Notes & invariants

- This is a **read-only** endpoint (no body, no state change).
- It returns **names** (`tierName`, `planName`) — a human-facing summary — deliberately
  distinct from the id-style write responses (`tierId`, `planId`). Each response shape is
  internally consistent.
- Only the **ACTIVE** subscription is surfaced; cancelled/expired history is not listed here.
- `effectiveBenefits` is resolved live from the tier→benefit mapping, so adding a perk
  (one `TierBenefit` row) appears here with no code change.
- `effectiveBenefits` is **gated on an ACTIVE subscription**: a user who earned a tier and
  then cancelled keeps `tierName` but resolves to `[]` benefits until they re-subscribe.
