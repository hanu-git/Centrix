import { Capacitor, CapacitorHttp } from "@capacitor/core";
import { openFile, toNativeFormData } from "./nativeFiles.js";

const API_URL = import.meta.env?.VITE_API_URL ?? "";
const SAFE_METHODS = new Set(["GET", "HEAD"]);

// The login token lives in an HttpOnly cookie, so scripts never see it. The CSRF token is held only in memory.
let csrfTokenPromise = null;

/**
 * Sends a request from the phone apps outside the web view. Their pages are not on the API's site, so the web view
 * would withhold the SameSite cookies. The device's own HTTP client keeps and sends them, out of reach of scripts.
 */
async function nativeRequest(url, { method = "GET", headers = {}, body, responseType } = {}) {
  const upload = body instanceof FormData ? await toNativeFormData(body) : null;
  try {
    return await CapacitorHttp.request({
      url,
      method,
      headers: { ...headers, ...upload?.headers },
      data: upload ? upload.data : body,
      ...(upload ? { dataType: "formData" } : {}),
      ...(responseType ? { responseType } : {}),
      connectTimeout: 15000,
      readTimeout: upload || responseType ? 120000 : 30000,
    });
  } catch {
    throw new Error("Centrix could not be reached. Check your connection and try again.");
  }
}

async function nativeFetch(url, options) {
  const result = await nativeRequest(url, options);
  // JSON arrives already parsed. The response headers are dropped because they can include the login cookie.
  const text = typeof result.data === "string" ? result.data : JSON.stringify(result.data);
  return new Response(result.status === 204 ? null : text, { status: result.status });
}

function sendRequest(url, options) {
  return Capacitor.isNativePlatform() ? nativeFetch(url, options) : fetch(url, { ...options, credentials: "include" });
}

function getCsrfToken() {
  csrfTokenPromise ??= sendRequest(`${API_URL}/api/auth/csrf`)
    .then((response) => {
      if (!response.ok) {
        throw new Error("Could not reach Centrix securely. Please try again.");
      }
      return response.json();
    })
    .then(({ token }) => token)
    .catch((error) => {
      csrfTokenPromise = null;
      throw error;
    });
  return csrfTokenPromise;
}

async function send(path, { method = "GET", headers, body } = {}, canRetry = true) {
  const needsCsrf = !SAFE_METHODS.has(method);
  const response = await sendRequest(`${API_URL}${path}`, {
    method,
    headers: { ...headers, ...(needsCsrf ? { "X-XSRF-TOKEN": await getCsrfToken() } : {}) },
    body,
  });
  if (needsCsrf && canRetry && response.status === 403) {
    const payload = await response.clone().json().catch(() => ({}));
    if (payload.code === "CSRF_TOKEN_INVALID") {
      csrfTokenPromise = null;
      return send(path, { method, headers, body }, false);
    }
  }
  return response;
}

async function readJson(response, fallbackMessage) {
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    const error = new Error(payload.message ?? fallbackMessage);
    error.status = response.status;
    throw error;
  }
  return payload;
}

export async function request(path, options = {}) {
  const response = await send(path, {
    ...options,
    headers: { "Content-Type": "application/json", ...options.headers },
    body: options.body ? JSON.stringify(options.body) : undefined,
  });
  return readJson(response, "Something went wrong. Please try again.");
}

export async function uploadRequest(path, formData, method = "POST") {
  const response = await send(path, { method, body: formData });
  return readJson(response, "The file could not be uploaded. Please try again.");
}

async function downloadToPhone(path, filename) {
  const result = await nativeRequest(`${API_URL}${path}`, { responseType: "blob" });
  if (result.status !== 200) {
    throw new Error(result.data?.message ?? "The document could not be downloaded.");
  }
  await openFile(filename, result.data);
}

export async function downloadInvoiceDocument(path, filename) {
  if (Capacitor.isNativePlatform()) {
    await downloadToPhone(path, filename);
    return;
  }
  const response = await send(path);
  if (!response.ok) {
    await readJson(response, "The document could not be downloaded.");
  }
  const url = URL.createObjectURL(await response.blob());
  const link = document.createElement("a");
  link.href = url;
  link.download = filename;
  document.body.append(link);
  link.click();
  link.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}
