import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";

let api;
let sent;
let respond;
let importCount = 0;

// Stands in for the parts of the Android web view that Capacitor looks for when it is first imported.
globalThis.androidBridge = {};
globalThis.Capacitor = {
  PluginHeaders: [{ name: "CapacitorHttp", methods: [{ name: "request", rtype: "promise" }] }],
  nativePromise: async (_plugin, _method, options) => {
    sent.push(options);
    return options.url.endsWith("/api/auth/csrf")
      ? { status: 200, data: { token: `csrf-${sent.length}` }, headers: {} }
      : respond(options);
  },
};
globalThis.fetch = async () => {
  throw new Error("The web view must not send API requests.");
};

beforeEach(async () => {
  sent = [];
  api = await import(`./api.js?native=${++importCount}`);
});

test("a write carries the CSRF token and its JSON body", async () => {
  respond = () => ({ status: 200, data: { id: 7 }, headers: { "Set-Cookie": "secret" } });

  assert.deepEqual(await api.request("/api/tickets", { method: "POST", body: { a: 1 } }), { id: 7 });
  assert.equal(sent.length, 2);
  assert.equal(sent[1].data, '{"a":1}');
  assert.equal(sent[1].headers["X-XSRF-TOKEN"], "csrf-1");
});

test("a CSRF token that was lost when the app restarted is replaced once", async () => {
  respond = ({ headers }) => headers["X-XSRF-TOKEN"] === "csrf-1"
    ? { status: 403, data: { code: "CSRF_TOKEN_INVALID" }, headers: {} }
    : { status: 200, data: { id: 7 }, headers: {} };

  assert.deepEqual(await api.request("/api/tickets", { method: "POST", body: {} }), { id: 7 });
  assert.equal(sent.length, 4);
});

test("an empty reply is accepted", async () => {
  respond = () => ({ status: 204, data: "", headers: {} });

  assert.deepEqual(await api.request("/api/auth/logout", { method: "POST" }), {});
});

test("errors keep their status and message", async () => {
  respond = () => ({ status: 400, data: { message: "Password is incorrect." }, headers: {} });

  await assert.rejects(api.request("/api/users/me"), { status: 400, message: "Password is incorrect." });
});

test("a lost connection is explained in plain words", async () => {
  respond = () => { throw new Error("java.net.ConnectException"); };

  await assert.rejects(api.request("/api/users/me"), /Check your connection/);
});
