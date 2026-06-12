# API Contracts

Human-readable contracts for the Membership Program API.

This folder is the **source of truth for the API as a contract**. It complements the live,
auto-generated Swagger UI (served at `/swagger-ui.html` when the app is running) by giving
you something reviewable in a PR and viewable without booting the app.

## Layout

```
docs/api-contracts/
├── README.md                      ← you are here (index + conventions)
├── swagger-ui.html                ← open in a browser; renders the API with no app/build
├── flow-01-users.md               ← contract for the Users flow
├── flow-02-create-sub.md          ← contract for the Subscribe flow
├── flow-03-place-order.md         ← contract for the Place Order flow
├── flow-04-view-mem.md            ← contract for the View Membership flow
└── flow-05-update-sub.md          ← contract for the Change Plan / Cancel flow
```

One markdown file **per flow**. As we build each flow we add the matching
`flow-NN-<name>.md`.

## Two ways to view the API

1. **Live (always current):** run the app and open
   <http://localhost:8080/swagger-ui.html>. SpringDoc generates this from the code, so it
   never drifts. Use this as the ground truth while developing.
2. **Offline, no app needed:** double-click [`swagger-ui.html`](./swagger-ui.html). It embeds
   a snapshot of the generated OpenAPI spec, so it renders the full API without running
   anything. Regenerate it from `/v3/api-docs` after API changes (steps are in the file's
   header comment).

## How the contract maps to the code

| Contract piece | Lives in code as |
|---|---|
| Path + method | `@PostMapping` / `@GetMapping` in a `controller/` class |
| Request body schema | a `record` in `dto/` (e.g. `CreateUserRequest`) |
| Validation rules | Bean Validation annotations on that record (`@NotBlank`, `@NotNull`) |
| Response body schema | a `record` in `dto/` (e.g. `UserResponse`) |
| Error bodies | `ProblemDetail` (RFC 7807) produced by `exception/GlobalExceptionHandler` |

When the code changes, update the matching `flow-NN-*.md` in the same change so the
contract stays honest.
