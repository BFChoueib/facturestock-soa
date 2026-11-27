const API = "http://localhost:8080/api";

export function getToken() {
  return localStorage.getItem("token");
}

export function getUsername() {
  return localStorage.getItem("username");
}

export function saveSession(token, username) {
  localStorage.setItem("token", token);
  localStorage.setItem("username", username);
}

export function clearSession() {
  localStorage.removeItem("token");
  localStorage.removeItem("username");
}

async function request(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  const token = getToken();
  if (token) {
    headers.Authorization = `Bearer ${token}`;
  }

  const res = await fetch(`${API}${path}`, { ...options, headers });

  if (res.status === 401 && path !== "/v1/auth/login") {
    clearSession();
    window.location.href = "/login";
    throw new Error("Session expired");
  }

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    try {
      const data = await res.json();
      if (data.message) message = data.message;
    } catch (e) {
      // no JSON body, keep the default message
    }
    throw new Error(message);
  }

  const text = await res.text();
  return text ? JSON.parse(text) : null;
}

function send(method, body) {
  return {
    method,
    headers: { "Content-Type": "application/json" },
    body: JSON.stringify(body),
  };
}

// Auth
export const login = (username, password) =>
  request("/v1/auth/login", send("POST", { username, password }));

// Clients
export const getClients = () => request("/v1/clients");
export const addClient = (client) => request("/v1/clients", send("POST", client));
export const deleteClient = (id) => request(`/v1/clients/${id}`, { method: "DELETE" });

// Products
export const getProducts = () => request("/v1/products");
export const addProduct = (product) => request("/v1/products", send("POST", product));
export const deleteProduct = (id) => request(`/v1/products/${id}`, { method: "DELETE" });

// Invoices
export const getInvoices = () => request("/v1/invoices");
export const createInvoice = (invoice) => request("/v1/invoices", send("POST", invoice));