# Bank Account Management API (Event Sourcing + CQRS)

Java Spring Boot backend implementing Event Sourcing and CQRS for bank accounts, with PostgreSQL as event store/read model DB and Docker Compose for orchestration.

## Tech Stack

- Java 21
- Spring Boot 3
- PostgreSQL 15
- Docker + Docker Compose

## Run With Docker

1. Copy `.env.example` to `.env` and adjust values if needed.
2. Build and run:

   docker-compose up --build

3. Health check:

   GET http://localhost:${API_PORT}/health

## Required Artifacts

- `README.md`
- `docker-compose.yml`
- `Dockerfile`
- `.env.example`
- `submission.json`
- `seeds/001_schema.sql`
- Application source under `src/main/java`

## Environment Variables

See `.env.example`:

- API_PORT
- DATABASE_URL
- DB_USER
- DB_PASSWORD
- DB_NAME

## API Endpoints

## Built-In Frontend

- UI URL: `/` (redirects to `/index.html`)
- Direct URL: `/index.html`

The frontend is a lightweight static dashboard served by Spring Boot and calls the same REST endpoints in this project.

### Command Side

- POST `/api/accounts`
- POST `/api/accounts/{accountId}/deposit`
- POST `/api/accounts/{accountId}/withdraw`
- POST `/api/accounts/{accountId}/close`

### Query Side

- GET `/api/accounts/{accountId}`
- GET `/api/accounts/{accountId}/events`
- GET `/api/accounts/{accountId}/balance-at/{timestamp}`
- GET `/api/accounts/{accountId}/transactions?page=1&pageSize=10`

### Projection Admin

- POST `/api/projections/rebuild`
- GET `/api/projections/status`

## Notes on Architecture

- Event Store table: `events` (immutable append-only stream).
- Snapshot table: `snapshots`.
- Read models: `account_summaries`, `transaction_history`.
- Synchronous projection updates immediately after event commit.
- Idempotent projection behavior via:
  - upsert logic for account summary updates,
  - unique transaction IDs in `transaction_history`,
  - projection offsets in `projection_offsets`.
- Snapshot strategy: snapshot after each 50th aggregate event.

## Local Run Without Docker

1. Start PostgreSQL and create DB/user matching `.env`.
2. Apply SQL from `seeds/001_schema.sql`.
3. Run:

   mvn spring-boot:run

## Example Requests

Create account:

POST `/api/accounts`

{
  "accountId": "acc-test-12345",
  "ownerName": "Jane Doe",
  "initialBalance": 100.00,
  "currency": "USD"
}

Deposit:

POST `/api/accounts/acc-test-12345/deposit`

{
  "amount": 50.00,
  "description": "salary",
  "transactionId": "txn-1"
}

Withdraw:

POST `/api/accounts/acc-test-12345/withdraw`

{
  "amount": 30.00,
  "description": "atm",
  "transactionId": "txn-2"
}
