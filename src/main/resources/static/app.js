const outputBox = document.getElementById("outputBox");
const healthBadge = document.getElementById("healthBadge");

function show(data, title = "Response") {
    outputBox.textContent = `${title}\n${"=".repeat(title.length)}\n${JSON.stringify(data, null, 2)}`;
}

function readForm(form) {
    const formData = new FormData(form);
    const result = {};
    for (const [key, value] of formData.entries()) {
        result[key] = typeof value === "string" ? value.trim() : value;
    }
    return result;
}

async function apiFetch(url, options = {}) {
    const response = await fetch(url, {
        headers: { "Content-Type": "application/json" },
        ...options
    });

    const text = await response.text();
    let body;
    try {
        body = text ? JSON.parse(text) : null;
    } catch (_err) {
        body = text;
    }

    if (!response.ok) {
        throw {
            status: response.status,
            body: body || { message: "Request failed" }
        };
    }

    return { status: response.status, body };
}

function bindCommand(formId, buildRequest) {
    const form = document.getElementById(formId);
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        const data = readForm(form);

        try {
            const req = buildRequest(data);
            const result = await apiFetch(req.url, {
                method: req.method,
                body: req.body ? JSON.stringify(req.body) : undefined
            });
            show(result, `${req.method} ${req.url}`);

            if (data.accountId) {
                document.getElementById("summaryAccountId").value = data.accountId;
            }
        } catch (error) {
            show(error, "Command Error");
        }
    });
}

function bindQuery(formId, buildRequest) {
    const form = document.getElementById(formId);
    form.addEventListener("submit", async (event) => {
        event.preventDefault();
        const data = readForm(form);

        try {
            const req = buildRequest(data);
            const result = await apiFetch(req.url, { method: "GET" });
            show(result.body, `GET ${req.url}`);
        } catch (error) {
            show(error, "Query Error");
        }
    });
}

bindCommand("createForm", (data) => ({
    method: "POST",
    url: "/api/accounts",
    body: {
        accountId: data.accountId,
        ownerName: data.ownerName,
        initialBalance: Number(data.initialBalance),
        currency: data.currency.toUpperCase()
    }
}));

bindCommand("depositForm", (data) => ({
    method: "POST",
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/deposit`,
    body: {
        amount: Number(data.amount),
        description: data.description || "",
        transactionId: data.transactionId
    }
}));

bindCommand("withdrawForm", (data) => ({
    method: "POST",
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/withdraw`,
    body: {
        amount: Number(data.amount),
        description: data.description || "",
        transactionId: data.transactionId
    }
}));

bindCommand("closeForm", (data) => ({
    method: "POST",
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/close`,
    body: { reason: data.reason || "" }
}));

bindQuery("summaryForm", (data) => ({
    url: `/api/accounts/${encodeURIComponent(data.accountId)}`
}));

bindQuery("transactionsForm", (data) => ({
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/transactions?page=${Number(data.page)}&pageSize=${Number(data.pageSize)}`
}));

bindQuery("eventsForm", (data) => ({
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/events`
}));

bindQuery("timeTravelForm", (data) => ({
    url: `/api/accounts/${encodeURIComponent(data.accountId)}/balance-at/${encodeURIComponent(data.timestamp)}`
}));

document.getElementById("projectionStatusBtn").addEventListener("click", async () => {
    try {
        const result = await apiFetch("/api/projections/status", { method: "GET" });
        show(result.body, "Projection Status");
    } catch (error) {
        show(error, "Projection Status Error");
    }
});

document.getElementById("projectionRebuildBtn").addEventListener("click", async () => {
    try {
        const result = await apiFetch("/api/projections/rebuild", { method: "POST" });
        show(result.body || { status: result.status }, "Projection Rebuild");
    } catch (error) {
        show(error, "Projection Rebuild Error");
    }
});

async function checkHealth() {
    try {
        const result = await apiFetch("/health", { method: "GET" });
        healthBadge.textContent = `API ${result.body.status}`;
        healthBadge.style.borderColor = "rgba(15,122,104,0.45)";
    } catch (_err) {
        healthBadge.textContent = "API DOWN";
        healthBadge.style.borderColor = "rgba(217,79,48,0.55)";
    }
}

checkHealth();
