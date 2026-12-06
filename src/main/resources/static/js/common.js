const PayFlow = {
    getToken() {
        return sessionStorage.getItem("payflowToken");
    },

    requireAuth() {
        if (!this.getToken()) {
            window.location.href = "/";
            return false;
        }
        return true;
    },

    async apiRequest(url, options = {}) {
        const headers = {
            ...(options.headers || {}),
            "Content-Type": "application/json"
        };

        const token = this.getToken();

        if (token) {
            headers.Authorization = `Bearer ${token}`;
        }

        const response = await fetch(url, {
            ...options,
            headers
        });

        if (response.status === 401) {
            this.logout();
            throw new Error("Your session has expired. Please log in again.");
        }

        const text = await response.text();
        let data = null;

        if (text) {
            try {
                data = JSON.parse(text);
            } catch {
                data = text;
            }
        }

        if (!response.ok) {
            const message = data && typeof data === "object"
                ? data.message || data.error || "Request failed."
                : data || "Request failed.";

            throw new Error(message);
        }

        return data;
    },

    logout() {
        sessionStorage.removeItem("payflowToken");
        window.location.href = "/";
    },

    formatAmount(amount, currency = "INR") {
        return new Intl.NumberFormat("en-IN", {
            style: "currency",
            currency
        }).format(amount);
    },

    formatDate(date) {
        return new Date(date).toLocaleString("en-IN");
    }
};
