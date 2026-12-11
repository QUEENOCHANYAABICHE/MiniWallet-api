# Mini Wallet API

A Spring Boot API for naira wallets. You can create wallets, fund them, pay merchants by virtual
card (debits), transfer between wallets, read the transaction history and reconcile a wallet's
ledger. The frontend lives in a separate repository: **mini-wallet-web**.

Correctness comes first. Money is integer kobo. Every balance change runs under a row lock in
one database transaction, together with its ledger entry and its idempotency record. Each of
these guarantees is tested against a real PostgreSQL server.

## Prerequisites

| Tool | Version | Needed for |
|------|---------|-----------|
| Java (JDK) | 21+ | building, running and testing |
| Docker + Docker Compose | recent | the one-command setup (optional) |
| PostgreSQL | 14+ (17 in Docker) | only if you run against your own database |

You don't need to install Maven: the repo includes the wrapper (`./mvnw`). The tests need
**no Docker and no database**. They start a real embedded PostgreSQL 17 automatically (see
[Tests](#tests)).

## Run it

### Option A: Docker (API + PostgreSQL)

```bash
cp .env.example .env          # optional: docker compose works with its built-in defaults too
docker compose up --build
```

- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html (OpenAPI JSON at `/v3/api-docs`)
- Health: http://localhost:8080/actuator/health

If **mini-wallet-web** is cloned next to this repo (`../mini-wallet-web`), you can start the web
app too:

```bash
docker compose --profile full up --build      # web app on http://localhost:5173
```

### Option B: no Docker, no database setup

```bash
./mvnw spring-boot:test-run
```

This starts the API on port 8080 against a throwaway embedded PostgreSQL. The data is lost
when the process stops. It is the quickest way to try the API or develop the frontend.

### Option C: against your own PostgreSQL

```bash
createdb miniwallet
cp .env.example .env                    # set DB_USERNAME / DB_PASSWORD for your server
set -a; source .env; set +a             # export the variables
./mvnw spring-boot:run
```

Flyway migrates the schema on startup.

## Environment variables

All configuration comes from the environment (see [.env.example](.env.example)). Nothing secret
is committed. The defaults are for local development only.

| Variable | Default | Meaning |
|----------|---------|---------|
| `DB_URL` | `jdbc:postgresql://localhost:5432/miniwallet` | JDBC URL |
| `DB_USERNAME` / `DB_PASSWORD` | `miniwallet` / `miniwallet` | database credentials |
| `DB_NAME` | `miniwallet` | database name (docker-compose only) |
| `DB_POOL_SIZE` | `10` | connection pool size |
| `DB_LOCK_TIMEOUT` | `5s` | max wait for a busy wallet's row lock before a `409` |
| `PORT` | `8080` | HTTP port |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:5173` | comma-separated browser origins allowed to call the API directly |
| `WALLET_DAILY_DEBIT_LIMIT` | `200000.00` | max card debits per wallet per calendar day (naira) |
| `WALLET_TIMEZONE` | `Africa/Lagos` | time zone that defines a calendar day |
| `API_DOCS_ENABLED` | `true` | serve `/v3/api-docs` and Swagger UI |
| `LOG_LEVEL` | `INFO` | log level for `com.miniwallet` |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | unset (plain text) | `ecs` or `logstash` for JSON logs; docker-compose uses `ecs` |

## Tests

```bash
./mvnw test        # or ./mvnw verify
```

Integration tests run against **real PostgreSQL 17**. It is started in-process by
[zonky embedded-postgres](https://github.com/zonkyio/embedded-postgres), which ships the
genuine PostgreSQL binaries for Linux, macOS and Windows, so Docker isn't required. One server
is shared by the whole run. Every test creates its own wallets, so the tests need no cleanup and
don't interfere with each other. Nothing runs on H2 or another imitation: row locks, isolation,
constraints and SQL must behave exactly as in production.

| Test | Covers |
|------|--------|
| `WalletOperationsApiTest#debitLargerThanBalanceIsRejectedAndBalanceIsUnchanged` | **required 1**: insufficient funds leaves the balance and ledger unchanged |
| `WalletOperationsApiTest#replayingAFundRequestWithTheSameKeyCreditsOnlyOnce` | **required 2**: a replay credits once and returns the original response byte for byte |
| `ConcurrencyTest#twoConcurrentDebitsCannotOverdrawTheWallet` | **required 3**: racing debits cannot overdraw |
| `ConcurrencyTest` (others) | 20 racing debits, 10 racing retries of one key, racing debits against the daily limit, racing sign-ups for one username, opposing transfers (no deadlock) |
| `AtomicityTest` | a PostgreSQL trigger fails a write mid-transaction; the balance, ledger and idempotency record all roll back, and a retry then succeeds once |
| `IdempotencyApiTest` | rejections are replayed (a declined debit stays declined), key reuse across operations, validation errors are not recorded |
| `WalletOperationsApiTest` (nested) | amount, card and header validation; pagination; daily limit; reconciliation, including detection of tampered balances, entries and transfer legs |
| `TransferApiTest`, `WalletApiTest` | transfers (atomic, idempotent, no self-transfer, unknown recipient), wallet creation, duplicate usernames, lookups |
| `IdempotentExecutorTest`, `DailyDebitLimitPolicyTest` (Mockito) | idempotency decision logic; the Lagos calendar-day window and limit edges |
| `MoneyTest`, `RequestIdFilterTest` | exact money arithmetic; correlation ids; the OpenAPI document |

The concurrency tests release all threads together from a start gate. **They fail if the row
lock is removed** (checked by deleting `@Lock` from `WalletRepository#findByIdForUpdate`: 5 of 6
fail).

## API

Base path `/api/v1`. Interactive documentation: **`/swagger-ui.html`**.

**Money** is sent as a JSON number or string (`100.50` or `"100.50"`) with at most 2 decimals.
It is **always returned as a string with exactly 2 decimals** (`"100.50"`), so no client parses it
into a float.

| Method | Path | Description | Success |
|--------|------|-------------|---------|
| `POST` | `/wallets` | Create a wallet `{username, fullName}` | `201` + `Location` |
| `GET` | `/wallets` | List all wallets | `200` |
| `GET` | `/wallets/{id}` | Get a wallet by id | `200` |
| `GET` | `/wallets/by-username/{username}` | Get a wallet by username (case-insensitive) | `200` |
| `POST` | `/wallets/{id}/fund` | Fund `{amount, description?}` | `201` |
| `POST` | `/wallets/{id}/debit` | Card debit `{amount, merchant, cardLast4, description?}` | `201` |
| `POST` | `/wallets/{id}/transfers` | Transfer `{toWalletId, amount, description?}` | `201` |
| `GET` | `/wallets/{id}/transactions?page=0&size=20` | History, newest first (size 1–100) | `200` |
| `GET` | `/wallets/{id}/reconciliation` | Check that the ledger adds up to the balance | `200` |

Fund, debit and transfer **require an `Idempotency-Key` header** (1–100 characters, for example a
UUID). Their responses, success or business rejection, carry
`Idempotent-Replayed: true|false`. Every response carries an `X-Request-Id`, which you can also
send yourself to correlate logs.

```bash
curl -X POST localhost:8080/api/v1/wallets -H 'Content-Type: application/json' \
  -d '{"username":"ada","fullName":"Ada Lovelace"}'

curl -X POST localhost:8080/api/v1/wallets/{id}/debit \
  -H 'Content-Type: application/json' -H "Idempotency-Key: $(uuidgen)" \
  -d '{"amount":"2500.00","merchant":"Jumia","cardLast4":"4242"}'
```

```json
{ "id": "…", "walletId": "…", "type": "DEBIT", "amount": "2500.00", "balanceAfter": "7500.00",
  "currency": "NGN", "merchant": "Jumia", "cardLast4": "4242", "idempotencyKey": "6c1e…",
  "createdAt": "2026-12-11T12:00:00Z" }
```

### Errors

Every error is an [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) Problem Details object
(`application/problem+json`). Clients branch on its stable `code`. Validation errors also list
the invalid fields:

```json
{ "status": 400, "title": "Bad Request", "detail": "One or more fields are invalid",
  "instance": "/api/v1/wallets/…/fund", "code": "VALIDATION_FAILED",
  "errors": [ { "field": "amount", "message": "must have at most 2 decimal places" } ] }
```

| Status | `code` | Retry with the same key? |
|--------|--------|--------------------------|
| 400 | `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `INVALID_AMOUNT` | fix the request first (nothing was recorded) |
| 404 | `WALLET_NOT_FOUND`, `NOT_FOUND` | no |
| 409 | `USERNAME_TAKEN` | no |
| 409 | `CONFLICT` (wallet busy / lock timeout) | **yes**: nothing was applied |
| 422 | `INSUFFICIENT_FUNDS`, `DAILY_DEBIT_LIMIT_EXCEEDED` | a retry replays the same rejection; use a new key for a new attempt |
| 422 | `SELF_TRANSFER`, `IDEMPOTENCY_KEY_REUSED` | no |
| 500 | `INTERNAL_ERROR` | yes: the transaction was rolled back |

## Design

### Layout

```
com.miniwallet
├── config/              Clock, CORS, OpenAPI
├── shared/
│   ├── money/           Money value object (kobo)
│   ├── error/           ErrorCode, DomainException, BusinessRuleViolation (no HTTP knowledge)
│   └── web/             ApiExceptionHandler (ErrorCode → HTTP, Problem Details), RequestIdFilter
└── wallet/
    ├── domain/          Wallet, Transaction, IdempotencyRecord (entities with behaviour)
    ├── repository/      Spring Data repositories, ledger SQL for reconciliation
    ├── service/         use cases: WalletService, WalletOperationsService, TransferService,
    │                    TransactionQueryService, IdempotentExecutor, DailyDebitLimitPolicy
    └── web/             controllers, request/response DTOs, @TransactionAmount
```

Controllers only translate HTTP to commands and results to DTOs. Entities are never serialized.
Business rules live in the domain (`Wallet`, `Money`) and in services.

### Money

Money is stored as **`BIGINT` kobo** and wrapped in the `Money` record. Integer arithmetic is
exact, and the column cannot quietly round. Input is parsed with `BigDecimal`:
`Money.ofNaira` **rejects** sub-kobo input (`10.005`) rather than rounding it. The conversion
happens once, at the API boundary. Amounts must be positive and at most ₦1,000,000.00. The rule
is checked by bean validation, for field-level errors, and again by `Money.transactionAmount`.

### Concurrency: no overdrafts, no lost updates

Every fund, debit and transfer runs in one database transaction:

1. `SELECT … FOR UPDATE` on the wallet row (`WalletRepository#findByIdForUpdate`). Operations on
   one wallet are serialized. A second concurrent debit waits, then sees the balance the first
   one left.
2. With the lock held, the idempotency check runs, then the business rules: sufficient funds,
   and the daily limit (summed under the lock, so two debits can't both slip under it).
3. The balance update, the ledger entry and the idempotency record commit together.

Transfers lock both wallets **in ascending id order**, so A→B and B→A can't deadlock.
`lock_timeout` (`DB_LOCK_TIMEOUT`) bounds the wait on a hot wallet: a timed-out request gets a
`409` and nothing is applied.

Defence in depth: `CHECK (balance_kobo >= 0)`, plus a JPA `@Version` column that turns a lost
update into an error if a future code path forgets the lock. `Wallet` has no balance setter. Its
only mutators (`fund`, `debit`, `transferOut`, `transferIn`) return the ledger `Transaction`, so
"every balance change is recorded" holds by construction.

### Idempotency: each operation runs at most once

`idempotency_records` stores, per `(wallet_id, idempotency_key)`:

- the operation,
- a SHA-256 **fingerprint** of the request,
- the **outcome**: `SUCCEEDED` with the transaction id, or `REJECTED` with the error code and
  message.

The record is written in the same transaction as the money movement. A `UNIQUE (wallet_id,
idempotency_key)` constraint backs it up.

- **Concurrent duplicates:** the record lookup happens *after* the wallet row lock is taken. A
  second request with the same key waits for the first to commit, finds its record and replays
  it. The concurrency test fires 10 identical requests at once, and the money moves once.
- **Replays return the original response.** A success returns the original immutable ledger
  entry, including its `balanceAfter` at the time, with `201`. A rejection returns the original
  `422`. Both carry `Idempotent-Replayed: true`. The outcome is stored in domain form rather than
  as raw HTTP bytes. The response is a pure projection of it, so the stored data doesn't depend
  on the wire format.
- **Rejections are recorded.** A debit declined for insufficient funds stays declined on retry,
  even if the wallet is funded in between. A key never yields a decline first and a charge later.
  A new attempt needs a new key.
- **Not recorded:** validation errors (`400`), unknown wallets (`404`), and anything that rolls
  back (`409` busy, `500`). Nothing happened, so the same key can be used again.
- The same key with a **different body or operation** gets `422 IDEMPOTENCY_KEY_REUSED`.

How rejections get committed: a `BusinessRuleViolation` is caught by `IdempotentExecutor`,
recorded, and returned as part of the outcome rather than thrown, so the transaction commits
normally. The controller then turns it into the `422`. As a safety net, the executor checks that
no balance changed before it records a rejection; if one did, it throws and everything rolls
back. Rules are therefore always checked before mutation.

### Atomicity

The balance update, ledger entries (both legs of a transfer) and idempotency record share one
transaction. `AtomicityTest` proves this by having PostgreSQL itself fail the transfer's credit
leg, or the idempotency record insert, mid-transaction. Nothing persists, and a retry with the
same key then succeeds exactly once.

### History and reconciliation

Ledger entries are immutable (`@Immutable`, with no update path). Each one carries `entry_no`,
a database identity value. Entries for one wallet are inserted under its lock, so `entry_no`
order is the true order of balance changes, unlike timestamps, which can tie or go backwards.
History is ordered by it, newest first, and paginated (`page`, `size` 1–100).

`GET /wallets/{id}/reconciliation` reads one consistent snapshot (`REPEATABLE READ`) and
checks:

1. stored balance = total credits − total debits,
2. stored balance = the latest entry's `balanceAfter`,
3. every entry's `balanceAfter` = the previous entry's ± its amount (`runningBalanceBreaks`),
4. every transfer leg has its matching opposite leg on the counterparty wallet
   (`unmatchedTransferLegs`).

### Observability

Each request gets an `X-Request-Id`: the caller's if it is well formed, otherwise a new UUID. It
is added to the logging MDC and echoed in the response. Money movements log structured key-value
events (operation, walletId, transactionId, amount, or the rejection code). Card data is limited
to the last 4 digits, and names are not logged. Set `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs` for
JSON logs.

### Decisions and assumptions

- **Spring Boot 4.2 (not 3.x).** Open-source support for 3.x ended in mid-2026. A financial
  service shouldn't start life on an unsupported line. Nothing here depends on 4.x-only
  features, so a downgrade would be mechanical: rename the starters and swap
  `HttpStatus.UNPROCESSABLE_CONTENT` for `UNPROCESSABLE_ENTITY`.
- **Usernames are case-insensitive** and stored in lower case: 3–30 letters, digits or `_`.
- **The daily limit covers card debits** (type `DEBIT`), the operation the spec calls "debit".
  It doesn't cover transfers. It resets at midnight Africa/Lagos, and `createdAt` is stored in
  UTC.
- **Idempotency keys are scoped per wallet.** For a transfer, the key belongs to the source
  wallet, and a replay returns the source's `TRANSFER_OUT` entry. The recipient's balance is never
  exposed to the sender.
- **Business rejections are idempotent outcomes; validation errors are not** (see above).
- **Integration tests use embedded PostgreSQL, not Testcontainers.** Both run the real engine.
  Embedded PostgreSQL also works where Docker is unavailable, as on the machine this was built
  on.
- **No authentication.** It is out of scope for the exercise; see below.

## Before production I would

- Add **authentication and authorization**: only a wallet's owner may read it or move its
  money. Right now anyone with an id can. Scope idempotency keys per client as well.
- **Expire idempotency records** (for example after 24–72 h) with a scheduled purge.
- Use **keyset (cursor) pagination** on `entry_no` for long histories, instead of offset pages.
- Run **reconciliation as a scheduled job** over all wallets, with alerting, not only on demand.
- Add **metrics** (rejections by code, lock waits, replay rate), tracing, and an audit trail of
  who did what.
- Add **rate limiting** and an API gateway, and run CI with the test suite plus dependency and
  container scanning.
