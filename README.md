# PayFlow — Payment Processing Backend

PayFlow is a payment-processing backend built with Java and Spring Boot. It demonstrates practical backend engineering concepts including payment lifecycle management, idempotency, concurrency control, payment provider integration, webhook verification, caching, rate limiting, asynchronous messaging, and reliable event delivery.

PayFlow integrates with Razorpay Test Mode and uses PostgreSQL, Redis, and Apache Kafka.

## Project Highlights

- RESTful payment APIs with validation and standardized error handling.
- Payment state machine with controlled status transitions.
- PostgreSQL persistence with Flyway database migrations.
- Idempotent payment creation using the `Idempotency-Key` header.
- Optimistic and pessimistic locking for concurrency control.
- Razorpay order creation, reuse, and Checkout signature verification.
- Razorpay webhook signature verification and duplicate-event handling.
- Redis-backed payment caching and API rate limiting.
- Kafka-based asynchronous payment events.
- Transactional Outbox pattern for reliable event publishing.
- Consumer-side duplicate-event protection using PostgreSQL.
- Integration testing with Testcontainers.
- Docker Compose setup for the complete application stack.

## Technology Stack

| Category | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 |
| Build tool | Maven |
| Database | PostgreSQL |
| Persistence | Spring Data JPA, Hibernate |
| Database migrations | Flyway |
| Cache and rate limiting | Redis |
| Messaging | Apache Kafka |
| Payment provider | Razorpay Test Mode |
| API documentation | SpringDoc OpenAPI |
| Testing | JUnit 5, Mockito, Testcontainers |
| Containerization | Docker, Docker Compose |

The project targets Java 17. The development environment has also been tested using Java 25.

## Architecture

PayFlow follows a feature-oriented modular monolith architecture. Responsibilities are separated into API, application, domain, and infrastructure packages where appropriate.

The application uses PostgreSQL for transactional persistence, Redis for caching and rate limiting, Razorpay for payment provider integration, and Kafka for asynchronous event delivery.

### High-Level Architecture

```mermaid
flowchart TD
    Client[Client / Checkout]
    API[REST API Controllers]
    RateLimit[Rate Limiting]
    PaymentService[Payment Application Services]
    RazorpayAPI[Razorpay API Controllers]
    Webhook[Razorpay Webhook]
    Provider[Razorpay / Mock Provider]

    DB[(PostgreSQL)]
    Redis[(Redis Cache)]
    Outbox[(Transactional Outbox)]
    Publisher[Outbox Publisher]
    Kafka[Apache Kafka]
    Consumer[Payment Event Consumer]
    Processed[(Processed Kafka Events)]

    Client --> API
    API --> RateLimit
    RateLimit --> PaymentService
    PaymentService --> DB
    PaymentService --> Redis
    PaymentService --> Provider

    Client --> RazorpayAPI
    RazorpayAPI --> PaymentService
    Webhook --> RazorpayAPI

    PaymentService --> Outbox
    Outbox --> Publisher
    Publisher --> Kafka
    Kafka --> Consumer
    Consumer --> Processed
    Consumer --> DB
```

For more detail, see [Architecture Documentation](docs/architecture.md).

## Payment Lifecycle

The payment state machine supports the following transitions:

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING
    PROCESSING --> COMPLETED
    PROCESSING --> FAILED
```

`COMPLETED` and `FAILED` are terminal states under the current transition rules.

Invalid transitions are rejected rather than silently changing payment state.

## Key Engineering Concepts

### Idempotency

Payment creation supports the `Idempotency-Key` request header.

The application stores the key and a request fingerprint to identify repeated requests and reject conflicting reuse of the same key.

### Concurrency Control

- Optimistic locking through JPA `@Version`.
- Pessimistic locking for Razorpay order creation.
- Database constraints for uniqueness and payment-state integrity.

### Razorpay Integration

- Razorpay Test Mode order creation.
- Existing order reuse.
- Amount and currency validation.
- HMAC-SHA256 Checkout signature verification.
- Webhook signature verification using a dedicated webhook secret.
- Handling of `payment.authorized`, `payment.failed`, and `payment.captured` events.
- Duplicate webhook event protection.

Checkout signature verification and webhook processing are separate operations. A valid Checkout signature alone does not establish that a payment has been captured.

### Redis

Redis is used for:

- Payment response caching with a five-minute TTL.
- Cache eviction after successful database transaction commits.
- Fixed-window API rate limiting using an atomic Lua script.

Current rate limit: 60 requests per 60-second window.

### Kafka and Transactional Outbox

Payment events are first persisted in PostgreSQL as outbox records within the payment transaction.

A scheduled publisher sends pending events to the `payment-events` Kafka topic and marks them as published after Kafka acknowledges them.

The consumer records processed event IDs in PostgreSQL to prevent duplicate processing.

The publishing approach provides at-least-once delivery. Consumer-side idempotency protects against duplicate deliveries.

## API Endpoints

Base URL: `http://localhost:8080`

| Method | Endpoint | Description |
|---|---|---|
| GET | `/health` | Redis and Kafka health |
| POST | `/api/payments` | Create a payment |
| GET | `/api/payments/{paymentId}` | Retrieve a payment |
| GET | `/api/payments?page=0&size=20` | List payments |
| PATCH | `/api/payments/{paymentId}/status` | Request a status transition |
| POST | `/api/payments/{paymentId}/process` | Process using the mock provider |
| POST | `/api/payments/{paymentId}/razorpay-order` | Create or reuse a Razorpay order |
| POST | `/api/payments/razorpay/verify` | Verify Checkout signature |
| POST | `/api/webhooks/razorpay` | Receive Razorpay webhooks |

Detailed request formats, response examples, headers, and status codes are documented in the [API Reference](docs/api-reference.md).

## Project Structure

The codebase follows a feature-oriented modular monolith structure:

```text
payflow/
├── docs/
│   ├── api-reference.md
│   ├── architecture.md
│   └── local-development.md
├── src/
│   ├── main/
│   │   ├── java/com/kartik/payflow/
│   │   │   ├── common/
│   │   │   ├── config/
│   │   │   ├── health/
│   │   │   ├── messaging/
│   │   │   │   ├── kafka/
│   │   │   │   └── outbox/
│   │   │   ├── payment/
│   │   │   │   ├── api/
│   │   │   │   ├── application/
│   │   │   │   ├── domain/
│   │   │   │   ├── infrastructure/
│   │   │   │   └── provider/
│   │   │   ├── ratelimit/
│   │   │   └── razorpay/
│   │   │       ├── api/
│   │   │       ├── application/
│   │   │       ├── client/
│   │   │       ├── config/
│   │   │       ├── infrastructure/
│   │   │       └── security/
│   │   └── resources/
│   │       ├── db/migration/
│   │       └── application.properties
│   └── test/
│       └── java/com/kartik/payflow/
│           ├── messaging/
│           ├── payment/
│           ├── ratelimit/
│           └── razorpay/
├── Dockerfile
├── compose.yaml
├── pom.xml
└── README.md
```

## Getting Started

The easiest way to run PayFlow locally is with Docker Compose.

### Prerequisites

- Docker Desktop.
- Java 17 or later for local builds and tests.
- Maven Wrapper (`./mvnw`).
- Razorpay Test Mode credentials for provider integration testing.

### 1. Configure Environment Variables

Create a `.env` file in the project root:

```dotenv
POSTGRES_DB=payflow
POSTGRES_USER=payflow
POSTGRES_PASSWORD=YOUR_STRONG_LOCAL_PASSWORD
```

Use a strong local password. Keep `.env` private and never publish credentials.

Configure Razorpay Test Mode credentials through the existing Razorpay properties when testing provider integration.

### 2. Build the Application

From the project root:

```bash
./mvnw clean package
```

This compiles the application, runs tests, and creates the executable JAR used by the Docker image.

### 3. Start the Complete Application

Run:

```bash
docker compose up --build -d
```

Docker Compose starts:

- PayFlow application.
- PostgreSQL.
- Redis.
- Apache Kafka.

### 4. Verify Services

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

The test suite includes:

- Payment service and state-transition unit tests.
- Razorpay order and signature verification tests.
- Webhook processing and signature verification tests.
- Redis cache and rate-limiter tests.
- Kafka consumer duplicate-event tests.
- PostgreSQL integration tests using Testcontainers.

**Latest verified full test result: 57 tests passed, with zero failures, zero errors, and zero skipped tests.**

## Database Migrations

Flyway manages the database schema.

The current migration sequence ends at **V8**.

| Migration | Purpose |
|---|---|
| V1 | Initial payments table |
| V2 | Optimistic-locking version |
| V3 | Payment status constraints |
| V4 | Payment idempotency |
| V5 | Razorpay order ID |
| V6 | Razorpay webhook events |
| V7 | Transactional Outbox |
| V8 | Processed Kafka events |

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

## Project Status

**Day 6 — Core Payment Processing and Event-Driven Integration: Completed**

Implemented capabilities include payment processing, Razorpay integration, webhook handling, Redis caching and rate limiting, Kafka messaging, and Transactional Outbox publishing.

**Day 7 — Production Readiness and Portfolio Finalization**

- [x] Testcontainers integration and automated testing.
- [x] Dockerize the application and supporting infrastructure.
- [x] Review and organize production and test package structures.
- [ ] Finalize project documentation.
- [ ] Prepare a technical project walkthrough for interviews.

## Engineering Notes and Limitations

- Razorpay integration currently uses Test Mode.
- Outbox publishing provides at-least-once delivery.
- Consumer-side duplicate-event protection uses PostgreSQL.
- Multi-instance outbox publishing coordination is not yet implemented.
- Redis and Kafka are required for the complete local health check to report `UP`.

## Security

- Never expose Razorpay Key Secrets or webhook secrets to clients.
- Keep database credentials and provider secrets out of published documentation.
- Verify Checkout signatures and webhook signatures on the server.
- Use the exact raw webhook request body for signature verification.
- Treat provider webhooks as potentially duplicated and retried.
- Do not treat client-provided payment status as proof of successful payment capture.