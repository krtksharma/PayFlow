let currentPage = 0;
const pageSize = 10;

document.getElementById("previousButton").addEventListener("click", () => {
    if (currentPage > 0) {
        loadPayments(currentPage - 1);
    }
});

document.getElementById("nextButton").addEventListener("click", () => {
    loadPayments(currentPage + 1);
});

async function loadPayments(pageNumber) {
    const table = document.getElementById("paymentsTable");
    const message = document.getElementById("message");

    message.textContent = "";
    table.innerHTML = '<tr><td colspan="5">Loading payments...</td></tr>';

    try {
        const result = await PayFlow.apiRequest(
            `/api/payments?page=${pageNumber}&size=${pageSize}`
        );

        currentPage = result.page ?? pageNumber;
        const payments = result.content || [];

        table.replaceChildren();

        if (payments.length === 0) {
            table.innerHTML =
                '<tr><td colspan="5">No payments found.</td></tr>';
        }

        payments.forEach(payment => {
            const row = document.createElement("tr");

            const idCell = document.createElement("td");
            idCell.textContent = payment.id;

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

            const actionCell = document.createElement("td");
            const link = document.createElement("a");
            link.href = `/payment-details.html?id=${encodeURIComponent(payment.id)}`;
            link.textContent = "View details";
            actionCell.appendChild(link);

            row.append(idCell, amountCell, statusCell, dateCell, actionCell);
            table.appendChild(row);
        });

        document.getElementById("pageInfo").textContent =
            `Page ${currentPage + 1} of ${Math.max(result.totalPages || 1, 1)}`;

        document.getElementById("previousButton").disabled =
            currentPage === 0;

        document.getElementById("nextButton").disabled =
            result.last === true || payments.length === 0;
    } catch (error) {
        message.textContent = error.message;
        table.innerHTML =
            '<tr><td colspan="5">Could not load payments.</td></tr>';
    }
}

if (PayFlow.requireAuth()) {
    loadPayments(0);
}
