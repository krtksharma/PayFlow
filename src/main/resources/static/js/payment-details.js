const paymentId = new URLSearchParams(window.location.search).get("id");
const processButton = document.getElementById("processButton");
const razorpayButton = document.getElementById("razorpayButton");
const message = document.getElementById("message");


function renderPaymentAttempts(attempts) {
    const container = document.getElementById("attempts");
    container.replaceChildren();

    if (attempts.length === 0) {
        const emptyMessage = document.createElement("p");
        emptyMessage.textContent = "No payment attempts yet.";
        container.appendChild(emptyMessage);
        return;
    }

    attempts.forEach((attempt) => {
        const card = document.createElement("article");
        card.className = "payment-attempt";

        const heading = document.createElement("h3");
        heading.textContent = `Attempt #${attempt.attemptNumber}`;

        const status = document.createElement("p");
        status.className = `status ${attempt.status}`;
        status.textContent = `Status: ${attempt.status}`;

        card.append(heading, status);

        const addDetail = (label, value) => {
            if (!value) return;

            const detail = document.createElement("p");
            const strong = document.createElement("strong");
            strong.textContent = `${label}: `;
            detail.append(strong, document.createTextNode(value));
            card.appendChild(detail);
        };

        addDetail("Provider Reference", attempt.providerReference);
        addDetail("Message", attempt.message);
        addDetail(
            "Started",
            attempt.createdAt ? PayFlow.formatDate(attempt.createdAt) : null
        );
        addDetail(
            "Completed",
            attempt.completedAt ? PayFlow.formatDate(attempt.completedAt) : null
        );

        container.appendChild(card);
    });
}

async function loadPaymentDetails() {
    if (!paymentId) {
        message.textContent = "Payment ID is missing from the URL.";
        document.getElementById("paymentId").textContent = "Unavailable";
        return;
    }

    try {
        const payment = await PayFlow.apiRequest(
            `/api/payments/${encodeURIComponent(paymentId)}`
        );

        document.getElementById("paymentId").textContent = payment.id;
        document.getElementById("amount").textContent =
            PayFlow.formatAmount(payment.amount, payment.currency);
        document.getElementById("currency").textContent = payment.currency;

        const status = document.getElementById("status");
        status.textContent = payment.status;
        status.className = `status ${payment.status}`;

        document.getElementById("createdAt").textContent =
            PayFlow.formatDate(payment.createdAt);

        renderPaymentAttempts(payment.attempts || []);

        const isCreated = payment.status === "CREATED";
        processButton.hidden = !isCreated;
        razorpayButton.hidden = !isCreated;
    } catch (error) {
        message.textContent = error.message;
        document.getElementById("paymentId").textContent = "Not found";
        processButton.hidden = true;
        razorpayButton.hidden = true;
    }
}

razorpayButton.addEventListener("click", async () => {
    if (typeof window.Razorpay !== "function") {
        message.textContent =
            "Razorpay Checkout could not load. Check your internet connection and try again.";
        return;
    }

    razorpayButton.disabled = true;
    processButton.disabled = true;
    message.textContent = "Creating Razorpay order...";

    try {
        const order = await PayFlow.apiRequest(
            `/api/payments/${encodeURIComponent(paymentId)}/razorpay-order`,
            { method: "POST" }
        );

        const options = {
            key: order.razorpayKeyId,
            amount: order.amount,
            currency: order.currency,
            name: "PayFlow",
            description: "Payment",
            order_id: order.razorpayOrderId,
            handler: async function (response) {
                message.textContent = "Verifying Razorpay payment signature...";

                try {
                    await PayFlow.apiRequest(
                        "/api/payments/razorpay/verify",
                        {
                            method: "POST",
                            body: JSON.stringify({
                                razorpay_order_id: response.razorpay_order_id,
                                razorpay_payment_id: response.razorpay_payment_id,
                                razorpay_signature: response.razorpay_signature
                            })
                        }
                    );

                    message.textContent =
                        "Signature verified. Waiting for Razorpay payment confirmation. Refresh shortly to see the updated status.";
                    await loadPaymentDetails();
                } catch (error) {
                    message.textContent =
                        "Payment was submitted, but signature verification failed: " + error.message;
                }
            },
            modal: {
                ondismiss: function () {
                    message.textContent =
                        "Razorpay Checkout closed. Payment status has not been changed.";
                }
            },
            theme: {
                color: "#3399cc"
            }
        };

        const checkout = new window.Razorpay(options);

        checkout.on("payment.failed", function (response) {
            const description =
                response.error?.description || "Payment failed.";
            message.textContent = description;
        });

        checkout.open();
    } catch (error) {
        message.textContent = error.message;
    } finally {
        razorpayButton.disabled = false;
        processButton.disabled = false;
    }
});

processButton.addEventListener("click", async () => {
    processButton.disabled = true;
    razorpayButton.disabled = true;
    message.textContent = "Processing mock payment...";

    try {
        await PayFlow.apiRequest(
            `/api/payments/${encodeURIComponent(paymentId)}/process`,
            { method: "POST" }
        );

        message.textContent =
            "Mock processing request completed. Refreshing payment status...";

        await loadPaymentDetails();
    } catch (error) {
        message.textContent = error.message;
    } finally {
        processButton.disabled = false;
        razorpayButton.disabled = false;
    }
});

if (PayFlow.requireAuth()) {
    loadPaymentDetails();
}
