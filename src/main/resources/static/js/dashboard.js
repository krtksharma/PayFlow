if (PayFlow.requireAuth()) {
    loadDashboard();
}

async function loadDashboard() {
    const message = document.getElementById("message");
    const tableBody = document.getElementById("recentPayments");

    try {
        const page = await PayFlow.apiRequest("/api/payments?page=0&size=5");
        const payments = page.content || [];

        document.getElementById("totalPayments").textContent =
            page.totalElements ?? payments.length;

        document.getElementById("completedPayments").textContent =
            payments.filter(p => p.status === "COMPLETED").length;

        document.getElementById("failedPayments").textContent =
            payments.filter(p => p.status === "FAILED").length;

        tableBody.replaceChildren();

        if (payments.length === 0) {
            tableBody.innerHTML =
                '<tr><td colspan="4">No payments yet.</td></tr>';
            return;
        }

        payments.forEach(payment => {
            const row = document.createElement("tr");

            const idCell = document.createElement("td");
            const link = document.createElement("a");
            link.href = `/payment-details.html?id=${encodeURIComponent(payment.id)}`;
            link.textContent = payment.id;
            idCell.appendChild(link);

            const amountCell = document.createElement("td");
            amountCell.textContent =
                PayFlow.formatAmount(payment.amount, payment.currency);

            const statusCell = document.createElement("td");
            const status = document.createElement("span");
            status.className = `status ${payment.status}`;
            status.textContent = payment.status;
            statusCell.appendChild(status);

            const dateCell = document.createElement("td");
            dateCell.textContent = PayFlow.formatDate(payment.createdAt);

            row.append(idCell, amountCell, statusCell, dateCell);
            tableBody.appendChild(row);
        });
    } catch (error) {
        message.textContent = error.message;
        tableBody.innerHTML =
            '<tr><td colspan="4">Could not load payments.</td></tr>';
    }
}
