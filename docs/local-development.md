# PayFlow Local Development Guide

## 1. Prerequisites

Install the following:

| Tool | Purpose |
|---|---|
| Docker Desktop | Run PayFlow and its infrastructure |
| Java 17 or later | Build and test the application |
| Git-independent Maven Wrapper | Build and test using `./mvnw` |
| IntelliJ IDEA | Recommended IDE |
| Razorpay Test Mode account | Test payment provider integration |

The project targets Java 17.

## 2. Environment Configuration

PayFlow uses `application.properties` and environment variables.

The project root must contain a `.env` file with the following variables:

| Variable | Purpose |
|---|---|
| `POSTGRES_DB` | PostgreSQL database name |
| `POSTGRES_USER` | PostgreSQL username |
| `POSTGRES_PASSWORD` | PostgreSQL password |

Example values (replace the password with your own):

```dotenv
POSTGRES_DB=payflow
POSTGRES_USER=payflow
POSTGRES_PASSWORD=YOUR_STRONG_LOCAL_PASSWORD
```

Keep `.env` private. Never publish database passwords or Razorpay credentials.

Razorpay Test Mode credentials should be configured through the existing Razorpay properties when testing provider integration.

## 3. Build the Application

From the project root, run:

```bash
./mvnw clean package
```

This compiles the application, runs the tests, and creates the executable JAR used by the Docker image.

## 4. Start the Complete Application

Start all services:

```bash
docker compose up --build -d
```

Docker Compose starts:

- PayFlow application
- PostgreSQL
- Redis
- Apache Kafka

The application connects to the services using their Docker Compose service names.

## 5. Verify Container Status

Run:

```bash
docker compose ps
```

PostgreSQL and Redis should report healthy status. The application should start after its required dependencies are available.

To inspect application logs:

```bash
docker logs payflow-app
```

## 6. Verify Application Health

Run:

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

If Redis or Kafka is unavailable, the application can report `DEGRADED`.

## 7. Service Ports

| Service | Host address | Container address |
|---|---|---|
| PayFlow | `localhost:8080` | `app:8080` |
| PostgreSQL | `localhost:5433` | `postgres:5432` |
| Redis | `localhost:6379` | `redis:6379` |
| Kafka | `localhost:9092` | `kafka:29092` |

Kafka uses separate internal and external listeners. The application container uses `kafka:29092`; host-based clients use `localhost:9092`.

## 8. Running the Application Outside Docker

If you want to run Spring Boot directly from IntelliJ or Maven while keeping infrastructure in Docker:

Start the infrastructure:

```bash
docker compose up -d postgres redis kafka
```

Configure the host application database connection:

```text
DB_URL=jdbc:postgresql://localhost:5433/payflow
DB_USERNAME=payflow
DB_PASSWORD=YOUR_LOCAL_DATABASE_PASSWORD
```

Use these host-based service addresses:

- Redis: `localhost:6379`
- Kafka: `localhost:9092`

Then run:

```bash
./mvnw spring-boot:run
```

## 9. Running Tests

Run the complete test suite:

```bash
./mvnw clean test
```

The project includes unit tests, controller tests, Redis and Kafka tests, and PostgreSQL integration tests using Testcontainers.

## 10. Stop Services

Stop the application and supporting containers:

```bash
docker compose down
```

This retains named Docker volumes, so persistent database and service data are preserved.

## 11. Troubleshooting

### PostgreSQL connection failure

Check the PostgreSQL container:

```bash
docker logs payflow-postgres
```

Verify the `.env` database variables and ensure host-based connections use port `5433`.

### Redis connection failure

Check:

```bash
docker exec payflow-redis redis-cli ping
```

Expected output:

```text
PONG
```

### Kafka connection failure

Inspect Kafka logs:

```bash
docker logs payflow-kafka
```

For the application container, verify that Kafka uses `kafka:29092`, not `localhost:9092`.

### Application startup failure

Inspect:

```bash
docker logs payflow-app
```

Confirm that the JAR was built successfully and that PostgreSQL and Redis are healthy.

### Port already in use

Check whether another process is using ports `8080`, `5433`, `6379`, or `9092`.

## 12. Related Documentation

- [API Reference](api-reference.md)
- [Architecture Overview](architecture.md)
- [Project README](../README.md)