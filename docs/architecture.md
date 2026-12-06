# PayFlow Architecture

## 1. Overview

PayFlow is a backend payment processing application built with Java 17 and Spring Boot 4.1.2.

It follows a **feature-oriented modular monolith architecture**. Payment processing, Razorpay integration, messaging, health checks, and rate limiting are organized into focused packages within a single Spring Boot application.

The architecture emphasizes:

- Reliable payment state transitions
- Idempotent payment creation
- Concurrent payment update handling
- Razorpay order creation and webhook verification
- Redis caching and rate limiting
- Transactional Outbox pattern
- Asynchronous event processing with Kafka
- Integration testing with Testcontainers
- Containerized local development using Docker Compose

## 2. Technology Stack

| Component | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.2 |
| Build | Maven |
| Database | PostgreSQL |
| Database migrations | Flyway |
| Cache and rate limiting | Redis |
| Messaging | Apache Kafka |
| Payment provider | Razorpay |
| Testing | JUnit, Mockito, Testcontainers |
| Containerization | Docker and Docker Compose |

## 3. High-Level Architecture

```mermaid
flowchart TD
    Client[Client]
    API[REST API Controllers]
    RateLimit[Rate Limiting]
    PaymentApp[Payment Application Services]
    RazorpayApp[Razorpay Application Services]
    Provider[Razorpay API]
    DB[(PostgreSQL)]
    Redis[(Redis)]
    Outbox[Transactional Outbox]
    Publisher[Outbox Publisher]
    Kafka[Apache Kafka]
    Consumer[Payment Event Consumer]
    Processed[(Processed Kafka Events)]

    Client --> API
    API --> RateLimit
    RateLimit --> Redis
    API --> PaymentApp
    API --> RazorpayApp
    PaymentApp --> DB
    PaymentApp --> Redis
    RazorpayApp --> DB
    RazorpayApp --> Provider
    RazorpayApp --> Outbox
    PaymentApp --> Outbox
    Outbox --> Publisher
    Publisher --> Kafka
    Kafka --> Consumer
    Consumer --> Processed
```

The application runs as one Spring Boot service. PostgreSQL stores persistent business data, Redis supports caching and rate limiting, and Kafka handles asynchronous payment events.

## 4. Package Structure

The production code is organized by business feature and responsibility.

```text
com.kartik.payflow
├── PayflowApplication.java
├── common/
│   ├── ApiError.java
│   ├── ApiExceptionHandler.java
│   └── config/
├── config/
├── health/
│   ├── api/
│   └── application/
├── messaging/
│   ├── kafka/
│   │   ├── application/
│   │   ├── config/
│   │   ├── consumer/
│   │   ├── persistence/
│   │   └── producer/
│   └── outbox/
├── payment/
│   ├── api/
│   │   └── dto/
│   ├── application/
│   │   ├── event/
│   │   ├── exception/
│   │   └── util/
│   ├── domain/
│   │   └── exception/
│   ├── infrastructure/
│   │   ├── cache/
│   │   ├── persistence/
│   │   └── provider/
│   └── provider/
├── ratelimit/
└── razorpay/
    ├── api/
    │   └── dto/
    ├── application/
    │   └── exception/
    ├── client/
    ├── config/
    ├── infrastructure/
    │   └── persistence/
    └── security/
```

### Package responsibilities

- **common:** Shared API error handling and common configuration.
- **config:** Application-level web configuration.
- **health:** Application health endpoints and dependency health checks.
- **payment:** Payment API, business logic, domain model, provider contracts, and payment infrastructure.
- **razorpay:** Razorpay order creation, checkout support, webhook processing, and signature verification.
- **messaging:** Kafka producers and consumers, event processing, and transactional Outbox implementation.
- **ratelimit:** Redis-backed API rate limiting.

## 5. Payment Processing Flow

The payment lifecycle is controlled through explicit state transitions.

```mermaid
stateDiagram-v2
    [*] --> CREATED
    CREATED --> PROCESSING
    PROCESSING --> SUCCESS
    PROCESSING --> FAILED
    CREATED --> FAILED
```

Invalid state transitions are rejected by the payment domain logic.

Payment processing services coordinate state changes and persistence. Transaction boundaries protect database updates and associated Outbox event recording.

## 6. Idempotency and Concurrency

PayFlow uses idempotency to prevent duplicate payment creation for repeated requests.

- An idempotency key identifies a request.
- A request fingerprint detects conflicting reuse of the same key.
- Database constraints provide persistence-level protection.
- Payment state transitions use transactional and locking mechanisms to protect concurrent updates.

## 7. Razorpay Integration

The Razorpay integration is separated into API, application, client, configuration, persistence, and security responsibilities.

The main flows include:

1. Creating a Razorpay order for a payment.
2. Returning checkout information to the client.
3. Verifying payment signatures.
4. Receiving Razorpay webhooks.
5. Processing verified webhook events.
6. Updating payment state and recording the corresponding Outbox event.

Webhook signature verification validates the authenticity of incoming webhook payloads. Payment state is updated through webhook processing rather than treating checkout signature verification alone as proof of successful capture.

## 8. Redis

Redis supports:

- Payment caching.
- Cache operations through `PaymentCacheService`.
- API rate limiting.
- Health checks.

Redis is an infrastructure dependency, not the primary source of payment data.

## 9. Kafka and Transactional Outbox

PayFlow uses the Transactional Outbox pattern to coordinate database changes with asynchronous event publication.

The flow is:

1. A payment update and its Outbox event are recorded in the same database transaction.
2. The Outbox publisher reads pending events.
3. Events are published to Kafka.
4. The Kafka consumer processes payment events.
5. Processed event records support duplicate-delivery handling.

The delivery model is **at-least-once**. Consumers must therefore handle duplicate delivery safely.

## 10. Database Migrations

Flyway manages PostgreSQL schema changes.

The project maintains versioned migrations, currently through `V8`, covering payment data and supporting persistence structures.

## 11. Testing Strategy

The project includes:

- Unit tests for application services and domain behavior.
- Controller tests for API behavior.
- Redis-related service and rate-limiting tests.
- Kafka consumer tests.
- PostgreSQL integration tests using Testcontainers.
- Spring application context tests.

Latest full test verification:

- **57 tests executed**
- **0 failures**
- **0 errors**
- **0 skipped**

Command:

```bash
./mvnw clean test
```

## 12. Local Infrastructure

Docker Compose starts the application and its infrastructure dependencies:

- PayFlow Spring Boot application
- PostgreSQL
- Redis
- Apache Kafka

The application container communicates with the infrastructure using Docker Compose service names and internal ports.

See [Local Development](local-development.md) for setup and execution instructions.

## 13. Known Engineering Considerations

- Razorpay integration is intended for test-mode development.
- Outbox publishing provides at-least-once delivery.
- Multi-instance Outbox coordination is not currently implemented.
- PostgreSQL remains the source of truth for payment state.
- Redis and Kafka are supporting infrastructure components.
