# Flow 3 — Place Order

Placing an order is the **event-driven** flow that drives automatic tier changes. The HTTP
call publishes an order event to Kafka and returns immediately (`202 Accepted`); a consumer
processes it **asynchronously**, updates the user's monthly order rollup, and re-evaluates
their tier.

> **Demo-only endpoint.** In production, orders would arrive from the real order service (as
> a Kafka topic), not via an HTTP endpoint you call by hand. This endpoint exists so the
> tier-evaluation pipeline can be exercised end-to-end from Swagger.

> **Asynchronous / eventually consistent.** A `202` means *accepted for processing*, not
> *processed*. The order count, spend, and any tier change become visible a moment later.
> Observe the result with `GET /api/users/{id}/membership` (Flow 4).

> **Run-mode note.** The description above is the **`docker` profile** (Kafka). In the
> **default no-Docker profile**, the same `OrderProcessingService` runs **in-process and
> synchronously** (via `DirectOrderPublisher`) — the response is still `202` and the same
> dedup / aggregate / tier-evaluation logic applies, but the result is visible immediately
> without an async hop. The endpoint contract below is identical in both modes.

- Code: `controller/InternalOrderController.java`, `dto/CreateOrderRequest.java`,
  `messaging/OrderProducer.java`, `messaging/OrderEvent.java`, `messaging/OrderConsumer.java`,
  `messaging/OrderProcessingService.java`, `service/tier/TierEvaluationService.java`

### Prerequisites
- Kafka and Postgres must be running (`docker-compose up -d`) — this flow needs a broker.
- The **user** should exist and be subscribed (Flows 1–2). Note: this endpoint does **not**
  validate that the user exists before publishing (see "Notes" below).

---

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/internal/orders` | Publish a fake order event to Kafka for a user. |

---

## POST `/api/internal/orders`

Publish one order event. The server generates the `orderId`.

### Request

Headers:

| Header | Required | Value |
|---|---|---|
| `Content-Type` | yes | `application/json` |

Body (`CreateOrderRequest`):

| Field | Type | Required | Rules |
|---|---|---|---|
| `userId` | integer (int64) | yes (`@NotNull`) | the user the order belongs to |
| `amount` | number | yes (`@NotNull`, `@Positive`) | order value; must be **> 0** |

Example:

```json
{ "userId": 1, "amount": 100 }
```

### Responses

#### `202 Accepted` — order event published

The order has been **queued** to Kafka, not yet processed. Body:

| Field | Type | Notes |
|---|---|---|
| `orderId` | string (uuid) | server-generated id for this order (also the dedup key) |
| `userId` | integer (int64) | echoes the input |
| `status` | string | always `"PUBLISHED"` |

Example:

```json
{
  "orderId": "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed",
  "userId": 1,
  "status": "PUBLISHED"
}
```

#### `400 Bad Request` — validation failed
`userId` missing, or `amount` missing / not positive. `ProblemDetail`:

```json
{
  "type": "urn:membership:validation",
  "title": "Validation failed",
  "status": 400,
  "detail": "amount: must be greater than 0"
}
```

#### `500 Internal Server Error`
Structured `ProblemDetail` (e.g. if the broker is unreachable).

---

## What happens after the 202 (downstream, asynchronous)

The published event flows through the pipeline (none of this is visible in the HTTP
response — observe it via `GET /api/users/{id}/membership`):

1. **Producer keys the message by `userId`** → all of a user's orders land on one Kafka
   partition → they are processed **serially** (no two at once for the same user).
2. **Consumer dedups on `orderId`** — a redelivered order (Kafka is at-least-once) is
   skipped, so counts are never double-incremented.
3. **Monthly aggregate upsert** — increments this user's `(userId, current-month)` order
   count and total spend. All reads are scoped by `userId`.
4. **Tier re-evaluation** — recomputes the user's tier from the updated activity; if it
   changed (e.g. Silver → Gold at 10 orders), it's written and an audit row is recorded.

---

## Curl examples

Place one order:

```bash
curl -i -X POST http://localhost:8080/api/internal/orders \
  -H 'Content-Type: application/json' \
  -d '{"userId":1,"amount":100}'
```

Drive a Silver → Gold promotion (10 orders), then observe:

```bash
for i in $(seq 1 10); do
  curl -s -X POST http://localhost:8080/api/internal/orders \
    -H 'Content-Type: application/json' \
    -d '{"userId":1,"amount":100}' > /dev/null
done
# give the consumer a moment, then check the tier:
curl -s http://localhost:8080/api/users/1/membership
```

---

## Notes & invariants
- **`orderId` is server-generated** per call, so every HTTP call is a distinct order. The
  dedup mechanism protects against *Kafka redelivery* of the same event, not against you
  calling the endpoint twice (those are two different orders, by design).
- **No user-existence check.** The endpoint publishes regardless of whether `userId` exists.
  If the user doesn't exist, the aggregate row is still created but tier evaluation finds no
  user and does nothing. This is a demo simplification; a production order source would
  validate upstream.
- **Eventual consistency.** There is a small delay between `202` and the tier change being
  visible. Tests call the processing service directly to avoid that timing; clients should
  poll `GET /membership`.
- Tiers only ever go through the evaluation engine — this endpoint never sets a tier
  directly.
