import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";

let api;
let calls;
let respond;
let importCount = 0;

const json = (status, body) => new Response(JSON.stringify(body), { status });

beforeEach(async () => {
  calls = [];
  let issued = 0;
  respond = () => json(200, {});
  globalThis.fetch = async (url, options) => {
    calls.push({ url, ...options });
    return url.endsWith("/api/auth/csrf") ? json(200, { token: `csrf-${++issued}` }) : respond();
  };
  // A fresh module per test, because the CSRF token is kept in module memory.
  api = await import(`./api.js?test=${++importCount}`);
});

test("reads send the session cookie and need no CSRF token", async () => {
  await api.request("/api/users/me");

  assert.equal(calls.length, 1);
  assert.equal(calls[0].credentials, "include");
  assert.equal(calls[0].headers["X-XSRF-TOKEN"], undefined);
  assert.equal(calls[0].headers.Authorization, undefined);
});

test("writes send a CSRF token that is fetched once and reused", async () => {
  await Promise.all([
    api.request("/api/tickets", { method: "POST", body: { a: 1 } }),
    api.uploadRequest("/api/admin/invoices", new FormData()),
  ]);

  const writes = calls.filter(({ method }) => method === "POST");
  assert.equal(calls.length, 3);
  assert.deepEqual(writes.map(({ headers }) => headers["X-XSRF-TOKEN"]), ["csrf-1", "csrf-1"]);
  assert.ok(writes.every(({ credentials }) => credentials === "include"));
});

test("uploads leave the content type to the browser", async () => {
  await api.uploadRequest("/api/admin/invoices", new FormData());

  assert.equal(calls.at(-1).headers["Content-Type"], undefined);
});

test("a rejected CSRF token is replaced and the write retried once", async () => {
  const responses = [json(403, { code: "CSRF_TOKEN_INVALID" }), json(200, { id: 7 })];
  respond = () => responses.shift();

  assert.deepEqual(await api.request("/api/tickets", { method: "POST", body: {} }), { id: 7 });
  assert.equal(calls.at(-1).headers["X-XSRF-TOKEN"], "csrf-2");
});

test("a CSRF token that keeps failing does not retry forever", async () => {
  respond = () => json(403, { code: "CSRF_TOKEN_INVALID", message: "Refresh the page." });

  await assert.rejects(api.request("/api/tickets", { method: "POST", body: {} }), /Refresh the page/);
  assert.equal(calls.filter(({ method }) => method === "POST").length, 2);
});

test("a missing permission is not retried", async () => {
  respond = () => json(403, { message: "Not allowed." });

  await assert.rejects(api.request("/api/tickets", { method: "POST", body: {} }), /Not allowed/);
  assert.equal(calls.filter(({ method }) => method === "POST").length, 1);
});
