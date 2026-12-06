# PayFlow

PayFlow is a payment-processing backend built with Java and Spring Boot. It demonstrates practical backend engineering concepts including payment lifecycle management, idempotency, concurrency control, payment provider integration, webhook verification, caching, rate limiting, asynchronous messaging, and reliable event delivery.

It integrates with Razorpay Test Mode and uses PostgreSQL, Redis, and Apache Kafka.

> **Note:** PayFlow is an educational portfolio project. Razorpay integration uses Test Mode. It is not intended to process real financial transactions.

## Features

- RESTful payment APIs with request validation and standardized error handling.
- Payment lifecycle management with controlled state transitions.
- PostgreSQL persistence with Flyway database migrations.
- Idempotent payment creation using the `Idempotency-Key` header.
- Optimistic and pessimistic locking for concurrency control.
- Razorpay order creation and Checkout signature verification.
- Razorpay webhook signature verification and duplicate-event handling.
- Redis-backed payment caching and API rate limiting.
- Kafka-based asynchronous payment event processing.
- Transactional Outbox pattern for reliable event publishing.
- Consumer-side duplicate-event protection using PostgreSQL.
- Automated tests covering important application flows.
- Docker and Docker Compose support for local development.

## Technology Stack

| Area | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 |
| Build | Maven |
| Database | PostgreSQL |
| Database migrations | Flyway |
| Cache and rate limiting | Redis |
| Messaging | Apache Kafka |
| Payment provider | Razorpay Test Mode |
| API documentation | SpringDoc / OpenAPI |
| Testing | JUnit 5, Mockito, Testcontainers |
| Containerization | Docker, Docker Compose |

## Architecture

PayFlow follows a feature-oriented modular monolith architecture. Responsibilities are separated into API, application, domain, and infrastructure packages.

PostgreSQL handles transactional persistence, Redis supports caching and rate limiting, Razorpay provides payment-provider integration, and Kafka supports asynchronous event delivery.

### High-level architecture

```mermaid
flowchart TD
    Client[Client / Checkout]
    API[REST API]
    RateLimit[Rate Limiting]
    Service[Payment Application Services]
    Provider[Razorpay / Mock Provider]
    Webhook[Razorpay Webhooks]
    DB[(PostgreSQL)]
    Redis[(Redis)]
    Outbox[(Transactional Outbox)]
    Publisher[Outbox Publisher]
    Kafka[Apache Kafka]
    Consumer[Event Consumer]

    Client --> API
    API --> RateLimit
    RateLimit --> Service
    Service --> DB
    Service --> Redis
    Service --> Provider
    Webhook --> Service
    Service --> Outbox
    Outbox --> Publisher
    Publisher --> Kafka
    Kafka --> Consumer
    Consumer --> DB
```

For more detail, see [Architecture Documentation](docs/architecture.md).

## Payment Lifecycle

The payment state machine supports controlled transitions:

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING
    PROCESSING --> COMPLETED
    PROCESSING --> FAILED
```

`COMPLETED` and `FAILED` are terminal states under the current transition rules. Invalid transitions are rejected rather than silently changing payment state.

## Key Engineering Concepts

### Idempotency

Payment creation supports the `Idempotency-Key` header to prevent duplicate payment creation when clients retry requests.

The application stores the key and a request fingerprint to identify repeated requests and handle conflicting reuse.

### Concurrency Control

The application uses optimistic and pessimistic locking to protect payment operations from concurrent updates.

### Razorpay Integration

- Razorpay Test Mode order creation and reuse.
- Amount and currency validation.
- HMAC-SHA256 Checkout signature verification.
- Webhook signature verification using a dedicated webhook secret.
- Duplicate webhook event handling.

### Redis

Redis is used for:

- Payment caching.
- Cache eviction after successful database transaction commits.
- Fixed-window API rate limiting using an atomic Lua script.

The configured rate limit is 60 requests per 60-second window.

### Kafka and Transactional Outbox

Payment events are persisted through a transactional outbox so database changes and event publication intent are committed together.

An outbox publisher sends pending events to Kafka. Consumers use PostgreSQL-backed duplicate-event protection to handle repeated deliveries.

## API Overview

Base URL: `http://localhost:8080`

| Method | Endpoint | Purpose |
|---|---|---|
| GET | `/health` | Application health |
| POST | `/api/payments` | Create a payment |
| GET | `/api/payments/{paymentId}` | Retrieve a payment |
| GET | `/api/payments?page=0&size=20` | List payments |
| PATCH | `/api/payments/{paymentId}/status` | Update payment status |
| POST | `/api/payments/{paymentId}/process` | Process a payment |
| POST | `/api/payments/{paymentId}/razorpay-order` | Create or reuse a Razorpay order |
| POST | `/api/payments/razorpay/verify` | Verify Checkout signature |
| POST | `/api/webhooks/razorpay` | Receive Razorpay webhooks |

See the [API Reference](docs/api-reference.md) for request formats, response examples, headers, and status codes.

## Project Structure

The codebase follows a feature-oriented modular monolith structure.

```text
payflow/
├── docs/
├── src/
│   ├── main/
│   │   ├── java/com/kartik/payflow/
│   │   │   ├── health/
│   │   │   ├── messaging/
│   │   │   ├── payment/
│   │   │   ├── ratelimit/
│   │   │   └── razorpay/
│   │   └── resources/
│   │       ├── db/migration/
│   │       └── application.properties
│   └── test/
│       └── java/com/kartik/payflow/
├── Dockerfile
├── compose.yaml
├── pom.xml
├── mvnw
└── README.md
```

## Getting Started

The easiest way to run PayFlow locally is with Docker Compose.

### Prerequisites

- Docker Desktop or Docker Engine with Docker Compose.
- Java 17 or later for local builds and tests.
- Maven Wrapper (`./mvnw`).
- Razorpay Test Mode credentials for provider integration testing.

### 1. Configure environment variables

Create a `.env` file in the project root:

```dotenv
POSTGRES_DB=payflow
POSTGRES_USER=payflow
POSTGRES_PASSWORD=YOUR_LOCAL_DATABASE_PASSWORD

DB_URL=jdbc:postgresql://postgres:5432/payflow
DB_USERNAME=payflow
DB_PASSWORD=YOUR_LOCAL_DATABASE_PASSWORD

RAZORPAY_KEY_ID=YOUR_RAZORPAY_TEST_KEY_ID
RAZORPAY_KEY_SECRET=YOUR_RAZORPAY_TEST_SECRET
RAZORPAY_WEBHOOK_SECRET=YOUR_RAZORPAY_TEST_WEBHOOK_SECRET

JWT_SECRET=YOUR_BASE64_ENCODED_SECRET
PAYFLOW_MOCK_PROVIDER_OUTCOME=SUCCEEDED
```

Use your own local credentials and Razorpay Test Mode credentials. Keep `.env` private and never commit secrets.

### 2. Build the application

From the project root:

```bash
./mvnw clean package
```

This compiles the application, runs tests, and creates the executable JAR.

### 3. Start the complete application

Run:

```bash
docker compose up --build -d
```

Docker Compose starts:

- PayFlow application.
- PostgreSQL.
- Redis.
- Apache Kafka.

### 4. Verify services

Check container status:

```bash
docker compose ps
```

Check application health:

```bash
curl -i http://localhost:8080/health
```

Expected healthy response:

```json
{
  "status": "UP",
  "redis": "PONG",
  "kafka": "UP"
}
```

For complete setup instructions and troubleshooting, see the [Local Development Guide](docs/local-development.md).

## Service Ports

| Service | Host address | Container address |
|---|---|---|
| PayFlow | `localhost:8080` | `app:8080` |
| PostgreSQL | `localhost:5433` | `postgres:5432` |
| Redis | `localhost:6379` | `redis:6379` |
| Kafka | `localhost:9092` | `kafka:29092` |

Kafka uses separate internal and external listeners. The application container connects through `kafka:29092`, while host-based clients use `localhost:9092`.

## Running Tests

Run the complete test suite:

```bash
./mvnw clean test
```

Build the project:

```bash
./mvnw clean package
```

The tests cover important payment, provider integration, messaging, and application behavior.

**Latest verified test result: 8 tests passed, with zero failures, zero errors, and zero skipped tests.**

## Database Migrations

Flyway manages the database schema. The current migration sequence contains six migrations:

| Migration | Purpose |
|---|---|
| V1 | Create users table |
| V2 | Create payments and payment attempts |
| V3 | Create Razorpay webhook events |
| V4 | Create event infrastructure, including transactional outbox and processed Kafka events |
| V5 | Add payment processing start timestamp |
| V6 | Create payment event history |

Hibernate is configured to validate the database schema rather than automatically modify it.

Existing applied migrations should not be edited. New schema changes should use new migration files.

## API Documentation

When the application is running:

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI specification: `http://localhost:8080/v3/api-docs`

Additional documentation:

- [API Reference](docs/api-reference.md)
- [Architecture Overview](docs/architecture.md)
- [Local Development Guide](docs/local-development.md)

## Engineering Notes and Limitations

- Razorpay integration currently uses Test Mode.
- Outbox publishing provides at-least-once delivery.
- Consumer-side duplicate-event protection uses PostgreSQL.
- Multi-instance outbox publishing coordination is not yet implemented.
- Redis and Kafka are required for the complete local health check to report `UP`.
- External free-tier services may have availability and resource limitations.

## Security

- Never expose Razorpay Key Secrets or webhook secrets to clients.
- Keep database credentials and provider secrets out of source control.
- Verify Checkout signatures and webhook signatures on the server.
- Use the exact raw webhook request body for webhook signature verification.
- Treat provider webhooks as potentially duplicated and retried.
- Do not treat client-provided payment status as proof of successful payment capture.
- Use Razorpay Test Mode credentials for development and demonstrations.
