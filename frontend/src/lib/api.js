export const AUTH_STORAGE_KEY = "nnl-marketplace.auth";

export class ApiError extends Error {
  constructor(status, message, body) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.body = body;
  }
}

function resolveService(service) {
  if (service === "user") return "/api/user";
  if (service === "product") return "/api/product";
  if (service === "order") return "/api/order";
  if (service === "shipping") return "/api/shipping";
  if (service === "chat") return "/api/chat";
  throw new Error(`Unknown API service: ${service}`);
}

export function getStoredSession() {
  if (typeof window === "undefined") return null;
  try {
    const raw = window.localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const session = JSON.parse(raw);
    if (!session?.accessToken) return null;
    if (session.expiresAt && session.expiresAt * 1000 <= Date.now()) {
      window.localStorage.removeItem(AUTH_STORAGE_KEY);
      return null;
    }
    return session;
  } catch {
    return null;
  }
}

function extractErrorMessage(payload, fallback) {
  if (!payload) return fallback;
  if (typeof payload === "string") return payload || fallback;
  if (typeof payload.message === "string" && payload.message.trim()) {
    return payload.message;
  }
  if (payload.error) return String(payload.error);
  return fallback;
}

export async function request(
  service,
  path,
  { method = "GET", body, auth = true, headers = {}, signal } = {},
) {
  const base = resolveService(service);
  const url = `${base}${path.startsWith("/") ? path : `/${path}`}`;
  const requestHeaders = {
    Accept: "application/json",
    ...headers,
  };

  if (body !== undefined && !(body instanceof FormData)) {
    requestHeaders["Content-Type"] = "application/json";
  }

  if (auth) {
    const session = getStoredSession();
    if (session?.accessToken) {
      requestHeaders.Authorization = `Bearer ${session.accessToken}`;
    }
  }

  let response;
  try {
    response = await fetch(url, {
      method,
      headers: requestHeaders,
      body:
        body === undefined
          ? undefined
          : body instanceof FormData
            ? body
            : JSON.stringify(body),
      cache: "no-store",
      signal,
    });
  } catch (error) {
    if (error?.name === "AbortError") throw error;
    throw new ApiError(
      0,
      "Không kết nối được tới backend. Hãy kiểm tra Product, User, Order, Shipping và Chat Service đang chạy.",
      null,
    );
  }

  let payload = null;
  if (response.status !== 204) {
    const text = await response.text();
    if (text) {
      try {
        payload = JSON.parse(text);
      } catch {
        payload = text;
      }
    }
  }

  if (!response.ok) {
    if (response.status === 401 && auth && typeof window !== "undefined") {
      window.dispatchEvent(new CustomEvent("marketplace:unauthorized"));
    }
    throw new ApiError(
      response.status,
      extractErrorMessage(
        payload,
        `Yêu cầu thất bại (HTTP ${response.status}).`,
      ),
      payload,
    );
  }

  return payload;
}

export function qs(path, params = {}) {
  const search = new URLSearchParams();
  Object.entries(params).forEach(([key, value]) => {
    if (value === undefined || value === null || value === "") return;
    search.set(key, String(value));
  });
  const query = search.toString();
  return query ? `${path}?${query}` : path;
}

function createClient(service) {
  return {
    get: (path, options) =>
      request(service, path, { ...options, method: "GET" }),
    post: (path, body, options) =>
      request(service, path, { ...options, method: "POST", body }),
    put: (path, body, options) =>
      request(service, path, { ...options, method: "PUT", body }),
    patch: (path, body, options) =>
      request(service, path, { ...options, method: "PATCH", body }),
    delete: (path, options) =>
      request(service, path, { ...options, method: "DELETE" }),
  };
}

export const api = {
  user: createClient("user"),
  product: createClient("product"),
  order: createClient("order"),
  shipping: createClient("shipping"),
  chat: createClient("chat"),
};

export async function checkHealth(service) {
  try {
    const response = await fetch(`/health/${service}`, {
      cache: "no-store",
      signal: AbortSignal.timeout(4000),
    });
    return response.ok;
  } catch {
    return false;
  }
}
