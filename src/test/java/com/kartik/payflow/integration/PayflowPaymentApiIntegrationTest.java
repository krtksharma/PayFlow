package com.kartik.payflow.integration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;

class PayflowPaymentApiIntegrationTest extends PayflowIntegrationTestBase {

    @LocalServerPort
    private int port;

    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Test
    void shouldCompleteCustomerRegistrationLoginAndMockPaymentFlow() throws Exception {
        String email = "integration-" + UUID.randomUUID() + "@example.com";
        String password = "TestPassword123!";

        // Register.
        HttpResponse<String> registerResponse = send(
                "POST", "/api/auth/register", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                Map.of()
        );

        assertThat(registerResponse.statusCode()).isEqualTo(201);
        assertThat(field(registerResponse.body(), "accessToken")).isNotBlank();

        // Login.
        HttpResponse<String> loginResponse = send(
                "POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                Map.of()
        );

        assertThat(loginResponse.statusCode()).isEqualTo(200);

        String token = field(loginResponse.body(), "accessToken");
        assertThat(token).isNotBlank();

        // Create payment.
        String paymentRequest = "{\"amount\":25.00,\"currency\":\"USD\"}";
        String idempotencyKey = UUID.randomUUID().toString();

        HttpResponse<String> createResponse = send(
                "POST", "/api/payments", token,
                paymentRequest,
                Map.of("Idempotency-Key", idempotencyKey)
        );

        assertThat(createResponse.statusCode()).isEqualTo(201);

        String paymentId = field(createResponse.body(), "id");
        assertThat(paymentId).isNotBlank();
        assertThat(field(createResponse.body(), "status")).isEqualTo("CREATED");

        // Verify idempotency.
        HttpResponse<String> repeatedResponse = send(
                "POST", "/api/payments", token,
                paymentRequest,
                Map.of("Idempotency-Key", idempotencyKey)
        );

        assertThat(repeatedResponse.statusCode()).isEqualTo(201);
        assertThat(field(repeatedResponse.body(), "id")).isEqualTo(paymentId);

        // Retrieve payment.
        HttpResponse<String> getResponse = send(
                "GET", "/api/payments/" + paymentId, token,
                null, Map.of()
        );

        assertThat(getResponse.statusCode()).isEqualTo(200);
        assertThat(field(getResponse.body(), "id")).isEqualTo(paymentId);
        assertThat(getResponse.body()).contains("\"attempts\":[]");

        // List payments.
        HttpResponse<String> listResponse = send(
                "GET", "/api/payments?page=0&size=20", token,
                null, Map.of()
        );

        assertThat(listResponse.statusCode()).isEqualTo(200);
        assertThat(listResponse.body()).contains(paymentId);

        // Process through Mock provider.
        HttpResponse<String> processResponse = send(
                "POST", "/api/payments/" + paymentId + "/process", token,
                null, Map.of()
        );

        assertThat(processResponse.statusCode()).isEqualTo(200);
        assertThat(field(processResponse.body(), "status")).isEqualTo("COMPLETED");

        // Verify persisted final state.
        HttpResponse<String> finalResponse = send(
                "GET", "/api/payments/" + paymentId, token,
                null, Map.of()
        );

        assertThat(finalResponse.statusCode()).isEqualTo(200);
        assertThat(field(finalResponse.body(), "status")).isEqualTo("COMPLETED");
        assertThat(finalResponse.body()).contains("\"attempts\"");
    }


    @Test
    void shouldRejectUnauthenticatedPaymentApiRequests() throws Exception {
        String paymentId = UUID.randomUUID().toString();

        HttpResponse<String> listResponse = send(
                "GET", "/api/payments", null, null, Map.of()
        );
        assertThat(listResponse.statusCode()).isEqualTo(401);

        HttpResponse<String> createResponse = send(
                "POST", "/api/payments", null,
                "{\"amount\":25.00,\"currency\":\"USD\"}", Map.of()
        );
        assertThat(createResponse.statusCode()).isEqualTo(401);

        HttpResponse<String> getResponse = send(
                "GET", "/api/payments/" + paymentId, null, null, Map.of()
        );
        assertThat(getResponse.statusCode()).isEqualTo(401);

        HttpResponse<String> processResponse = send(
                "POST", "/api/payments/" + paymentId + "/process",
                null, null, Map.of()
        );
        assertThat(processResponse.statusCode()).isEqualTo(401);
    }


    @Test
    void shouldRejectInvalidPaymentRequests() throws Exception {
        String email = "validation-" + UUID.randomUUID() + "@example.com";
        String password = "TestPassword123!";

        HttpResponse<String> register = send(
                "POST", "/api/auth/register", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                Map.of()
        );
        assertThat(register.statusCode()).isEqualTo(201);

        HttpResponse<String> login = send(
                "POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}",
                Map.of()
        );
        assertThat(login.statusCode()).isEqualTo(200);

        String token = field(login.body(), "accessToken");

        HttpResponse<String> zeroAmount = send(
                "POST", "/api/payments", token,
                "{\"amount\":0,\"currency\":\"USD\"}", Map.of()
        );
        assertThat(zeroAmount.statusCode()).isEqualTo(400);

        HttpResponse<String> negativeAmount = send(
                "POST", "/api/payments", token,
                "{\"amount\":-10,\"currency\":\"USD\"}", Map.of()
        );
        assertThat(negativeAmount.statusCode()).isEqualTo(400);

        HttpResponse<String> invalidCurrency = send(
                "POST", "/api/payments", token,
                "{\"amount\":25,\"currency\":\"usd\"}", Map.of()
        );
        assertThat(invalidCurrency.statusCode()).isEqualTo(400);

        HttpResponse<String> missingAmount = send(
                "POST", "/api/payments", token,
                "{\"currency\":\"USD\"}", Map.of()
        );
        assertThat(missingAmount.statusCode()).isEqualTo(400);
    }


    @Test
    void shouldPreventCustomersFromAccessingOtherCustomersPayments() throws Exception {
        String password = "TestPassword123!";
        String email1 = "owner-" + UUID.randomUUID() + "@example.com";
        String email2 = "other-" + UUID.randomUUID() + "@example.com";

        send("POST", "/api/auth/register", null,
                "{\"email\":\"" + email1 + "\",\"password\":\"" + password + "\"}", Map.of());
        send("POST", "/api/auth/register", null,
                "{\"email\":\"" + email2 + "\",\"password\":\"" + password + "\"}", Map.of());

        HttpResponse<String> login1 = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email1 + "\",\"password\":\"" + password + "\"}", Map.of());
        HttpResponse<String> login2 = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email2 + "\",\"password\":\"" + password + "\"}", Map.of());

        assertThat(login1.statusCode()).isEqualTo(200);
        assertThat(login2.statusCode()).isEqualTo(200);

        String ownerToken = field(login1.body(), "accessToken");
        String otherToken = field(login2.body(), "accessToken");

        HttpResponse<String> create = send("POST", "/api/payments", ownerToken,
                "{\"amount\":40.00,\"currency\":\"USD\"}", Map.of());

        assertThat(create.statusCode()).isEqualTo(201);
        String paymentId = field(create.body(), "id");

        HttpResponse<String> otherGet = send(
                "GET", "/api/payments/" + paymentId, otherToken, null, Map.of()
        );
        assertThat(otherGet.statusCode()).isEqualTo(404);

        HttpResponse<String> otherList = send(
                "GET", "/api/payments", otherToken, null, Map.of()
        );
        assertThat(otherList.statusCode()).isEqualTo(200);
        assertThat(otherList.body()).doesNotContain(paymentId);
    }


    @Test
    void shouldRejectInvalidPaymentPagination() throws Exception {
        String email = "pagination-" + UUID.randomUUID() + "@example.com";
        String password = "TestPassword123!";

        send("POST", "/api/auth/register", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", Map.of());

        HttpResponse<String> login = send("POST", "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}", Map.of());

        assertThat(login.statusCode()).isEqualTo(200);
        String token = field(login.body(), "accessToken");

        HttpResponse<String> negativePage = send(
                "GET", "/api/payments?page=-1&size=20", token, null, Map.of()
        );
        assertThat(negativePage.statusCode()).isEqualTo(400);

        HttpResponse<String> zeroSize = send(
                "GET", "/api/payments?page=0&size=0", token, null, Map.of()
        );
        assertThat(zeroSize.statusCode()).isEqualTo(400);

        HttpResponse<String> excessiveSize = send(
                "GET", "/api/payments?page=0&size=1000", token, null, Map.of()
        );
        assertThat(excessiveSize.statusCode()).isEqualTo(400);
    }

    @Test
    void shouldProtectRazorpayEndpointsAndRejectInvalidWebhookSignature() throws Exception {
        HttpResponse<String> verify = send(
                "POST",
                "/api/payments/razorpay/verify",
                null,
                "{\"razorpay_order_id\":\"order_test\",\"razorpay_payment_id\":\"pay_test\",\"razorpay_signature\":\""
                        + "a".repeat(64) + "\"}",
                Map.of()
        );
        assertThat(verify.statusCode()).isEqualTo(401);

        String paymentId = java.util.UUID.randomUUID().toString();
        HttpResponse<String> createOrder = send(
                "POST",
                "/api/payments/" + paymentId + "/razorpay-order",
                null,
                null,
                Map.of()
        );
        assertThat(createOrder.statusCode()).isEqualTo(401);

        HttpResponse<String> webhook = send(
                "POST",
                "/api/webhooks/razorpay",
                null,
                "{\"event\":\"payment.captured\"}",
                Map.of(
                        "X-Razorpay-Signature", "a".repeat(64),
                        "x-razorpay-event-id", java.util.UUID.randomUUID().toString()
                )
        );
        assertThat(webhook.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> send(
            String method,
            String path,
            String token,
            String body,
            Map<String, String> headers
    ) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path));

        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }

        headers.forEach(builder::header);

        if (body != null) {
            builder.header("Content-Type", "application/json");
        }

        HttpRequest request = builder
                .method(
                        method,
                        body == null
                                ? HttpRequest.BodyPublishers.noBody()
                                : HttpRequest.BodyPublishers.ofString(body)
                )
                .build();

        return httpClient.send(
                request,
                HttpResponse.BodyHandlers.ofString()
        );
    }

    private String field(String json, String name) {
        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(name) + "\"\\s*:\\s*\"([^\"]*)\""
        );

        Matcher matcher = pattern.matcher(json);

        assertThat(matcher.find())
                .as("JSON field '%s' should exist in: %s", name, json)
                .isTrue();

        return matcher.group(1);
    }
}
