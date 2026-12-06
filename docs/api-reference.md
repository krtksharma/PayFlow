# PayFlow API Reference

**Base URL:** `http://localhost:8080`

All request and response bodies use JSON unless otherwise specified.

## 1. Health Check

### `GET /health`

Checks connectivity to Redis and Kafka.

Example:

```bash
curl -i http://localhost:8080/health
```

Healthy response:

```json
{
  "status": "UP",
  "redis": "PONG",
  "kafka": "UP"
}
```

If either dependency is unavailable, the overall status is `DEGRADED`.

## 2. Payment APIs

### Create a payment

`POST /api/payments`

Headers:

| Header | Required | Description |
|---|---|---|
| Content-Type | Yes | `application/json` |
| Idempotency-Key | No | Identifies a logically repeated create request |

Request:

```json
{
  "amount": 500.00,
  "currency": "INR"
}
```

Validation:
- Amount is required and must be greater than zero.
- Amount supports at most two fractional digits.
- Currency must be a three-letter uppercase code.

Example:

```bash
curl -i -X POST http://localhost:8080/api/payments \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: demo-payment-001" \
  -d '{"amount":500.00,"currency":"INR"}'
```

Success: `201 Created`.

The response contains the payment ID, amount, currency, status, and creation timestamp. A `Location` header identifies the created payment resource.

### Retrieve a payment

`GET /api/payments/{paymentId}`

```bash
curl -i http://localhost:8080/api/payments/REPLACE_WITH_PAYMENT_UUID
```

Success: `200 OK`.

### List payments

`GET /api/payments?page=0&size=20`

| Parameter | Default | Description |
|---|---:|---|
| page | 0 | Zero-based page number |
| size | 20 | Number of records per page |

```bash
curl -i "http://localhost:8080/api/payments?page=0&size=20"
```

The response contains `content`, `page`, `size`, `totalElements`, `totalPages`, `first`, and `last`.

### Request a payment status transition

`PATCH /api/payments/{paymentId}/status`

Request:

```json
{
  "targetStatus": "PROCESSING"
}
```

```bash
curl -i -X PATCH \
  http://localhost:8080/api/payments/REPLACE_WITH_PAYMENT_UUID/status \
  -H "Content-Type: application/json" \
  -d '{"targetStatus":"PROCESSING"}'
```

Supported statuses:

- `CREATED`
- `PROCESSING`
- `COMPLETED`
- `FAILED`

Only valid state transitions are accepted.

### Process a payment using the mock provider

`POST /api/payments/{paymentId}/process`

```bash
curl -i -X POST \
  http://localhost:8080/api/payments/REPLACE_WITH_PAYMENT_UUID/process
```

The mock outcome is controlled by `payflow.mock-provider.outcome`. The current local configuration uses `DECLINED`.

## 3. Razorpay Checkout

### Create or reuse a Razorpay order

`POST /api/payments/{paymentId}/razorpay-order`

```bash
curl -i -X POST \
  http://localhost:8080/api/payments/REPLACE_WITH_PAYMENT_UUID/razorpay-order
```

The response contains:

| Field | Description |
|---|---|
| paymentId | PayFlow payment ID |
| razorpayOrderId | Razorpay order ID |
| razorpayKeyId | Public Razorpay Key ID |
| amount | Amount in paise |
| currency | Order currency |
| orderStatus | Razorpay order status |
| reused | Whether an existing order was reused |

The current integration supports INR payments.

### Verify a Checkout signature

`POST /api/payments/razorpay/verify`

Request:

```json
{
  "razorpay_order_id": "REPLACE_WITH_ORDER_ID",
  "razorpay_payment_id": "REPLACE_WITH_PAYMENT_ID",
  "razorpay_signature": "REPLACE_WITH_SIGNATURE"
}
```

The server verifies the Checkout signature using HMAC-SHA256 and the configured Razorpay Key Secret.

A valid Checkout signature does not independently establish that a payment has been captured. Authoritative payment status is handled separately through webhook processing.

## 4. Razorpay Webhooks

### Receive a Razorpay webhook

`POST /api/webhooks/razorpay`

Required headers:

| Header | Description |
|---|---|
| `X-Razorpay-Signature` | Webhook signature |
| `x-razorpay-event-id` | Unique webhook event ID |

The endpoint receives the raw request body so the signature can be verified against the original payload.

Implemented event types include:

- `payment.authorized`
- `payment.failed`
- `payment.captured`

Webhook processing includes signature verification and duplicate-event handling. The webhook secret is separate from the Razorpay API Key Secret.

## 5. Common HTTP Status Codes

| Status | Meaning |
|---|---|
| 200 | Request completed successfully |
| 201 | Payment created |
| 400 | Invalid request or validation failure |
| 404 | Payment not found |
| 409 | Invalid transition, optimistic-locking conflict, or idempotency conflict |
| 429 | API rate limit exceeded |

## 6. Rate Limiting

Payment API requests are rate-limited using Redis.

Current local configuration:

- Maximum requests: 60
- Window: 60 seconds
- Enabled: true

Rate-limit response headers:

| Header | Description |
|---|---|
| `X-RateLimit-Limit` | Configured request limit |
| `X-RateLimit-Remaining` | Remaining requests in the current window |
| `Retry-After` | Seconds until the request window resets |

Requests exceeding the limit receive `429 Too Many Requests`.
