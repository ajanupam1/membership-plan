# Flow 1 — Users

The Users flow covers creating a user. A user is the actor who later subscribes to a plan
and earns a tier. A newly created user has **no subscription and no tier yet**
(`currentTierId` is `null`).

- Code: `controller/UserController.java`, `dto/CreateUserRequest.java`,
  `dto/UserResponse.java`, `model/User.java`, `enums/CohortType.java`

---

## Endpoints

| Method | Path | Purpose |
|---|---|---|
| POST | `/api/users` | Create a user. Returns the new user. |

---

## POST `/api/users`

Create a user.

### Request

Headers:

| Header | Value |
|---|---|
| `Content-Type` | `application/json` |

Body (`CreateUserRequest`):

| Field | Type | Required | Rules | Notes |
|---|---|---|---|---|
| `phone` | string | yes | not blank (`@NotBlank`) | the user's phone number |
| `cohort` | string (enum) | yes | one of `GOOD`, `MEDIUM`, `BAD` (`@NotNull`) | coarse quality cohort; later used as a tier criterion (`USER_COHORT`) |

Example:

```json
{
  "phone": "9990000000",
  "cohort": "MEDIUM"
}
```

### Responses

#### `201 Created` — user created

Body (`UserResponse`):

| Field | Type | Notes |
|---|---|---|
| `id` | integer (int64) | database-generated id |
| `phone` | string | echoes the input |
| `cohort` | string (enum) | echoes the input |
| `currentTierId` | integer (int64) \| null | **always `null` on creation** — a new user has no tier until orders promote them |

Example:

```json
{
  "id": 1,
  "phone": "9990000000",
  "cohort": "MEDIUM",
  "currentTierId": null
}
```

#### `400 Bad Request` — validation failed

Returned when `phone` is blank/missing, `cohort` is missing, or `cohort` is not one of the
allowed enum values. Body is an RFC 7807 `ProblemDetail`:

```json
{
  "type": "urn:membership:validation",
  "title": "Validation failed",
  "status": 400,
  "detail": "phone: must not be blank; cohort: must not be null"
}
```

#### `500 Internal Server Error` — unexpected error

Also a `ProblemDetail` (never a stack trace):

```json
{
  "type": "urn:membership:internal-error",
  "title": "Internal server error",
  "status": 500,
  "detail": "An unexpected error occurred."
}
```

---

## Curl examples

Create a user:

```bash
curl -i -X POST http://localhost:8080/api/users \
  -H 'Content-Type: application/json' \
  -d '{"phone":"9990000000","cohort":"MEDIUM"}'
```

Trigger a validation error (empty body):

```bash
curl -i -X POST http://localhost:8080/api/users \
  -H 'Content-Type: application/json' \
  -d '{}'
```

---

## Notes & invariants

- `id` is assigned by the database (`@GeneratedValue(IDENTITY)`); clients never send it.
- `cohort` is stored as text in the DB (`@Enumerated(STRING)`), so values are the literal
  words `GOOD` / `MEDIUM` / `BAD`.
- No authentication today. PROD: this would sit behind an API gateway.
- Idempotency: creating two users with the same phone currently produces two distinct users
  (phone is not unique). If that should be prevented, it is a future change to `model/User`
  (a unique constraint) and this contract.
