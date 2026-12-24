import assert from "node:assert/strict";
import { beforeEach, test } from "node:test";

let api;
let sent;
let pluginCalls;
let respond;
let importCount = 0;

// Stands in for the parts of the Android web view that Capacitor looks for when it is first imported.
globalThis.androidBridge = {};
globalThis.Capacitor = {
  PluginHeaders: [
    { name: "CapacitorHttp", methods: [{ name: "request", rtype: "promise" }] },
    { name: "Filesystem", methods: [{ name: "rmdir", rtype: "promise" }, { name: "writeFile", rtype: "promise" }] },
    { name: "Share", methods: [{ name: "share", rtype: "promise" }] },
  ],
  nativePromise: async (plugin, method, options) => {
    if (plugin !== "CapacitorHttp") {
      pluginCalls.push([method, options]);
      return { uri: "file:///cache/invoice" };
    }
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
  pluginCalls = [];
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

test("an upload lists each part and sets the boundary itself", async () => {
  respond = () => ({ status: 201, data: { id: 1 }, headers: {} });
  const form = new FormData();
  form.append("invoice", new Blob(['{"amount":5}'], { type: "application/json" }));
  form.append("document", new File(["%PDF-"], 'बिल "1".pdf', { type: "application/pdf" }));

  await api.uploadRequest("/api/admin/invoices", form);

  const { data, dataType, headers } = sent.at(-1);
  assert.equal(dataType, "formData");
  assert.match(headers["Content-Type"], /^multipart\/form-data; boundary=centrix-/);
  assert.deepEqual(data.map(({ key, contentType, value }) => [key, contentType, atob(value)]), [
    ["invoice", "application/json", '{"amount":5}'],
    ["document", "application/pdf", "%PDF-"],
  ]);
  assert.match(data[1].fileName, /^[\x20-\x7e]+\.pdf$/);
  assert.doesNotMatch(data[1].fileName, /"/);
});

test("a download is saved privately and offered in the share sheet", async () => {
  respond = () => ({ status: 200, data: btoa("%PDF-"), headers: {} });

  await api.downloadInvoiceDocument("/api/customer/invoices/1/documents/2", "may/june.pdf");

  assert.equal(sent.at(-1).responseType, "blob");
  const write = pluginCalls.find(([method]) => method === "writeFile")[1];
  assert.deepEqual([write.path, write.directory, write.data], ["invoices/may_june.pdf", "CACHE", btoa("%PDF-")]);
  assert.deepEqual(pluginCalls.at(-1), ["share", { files: ["file:///cache/invoice"] }]);
});

test("a refused download shows the reason and saves nothing", async () => {
  respond = () => ({ status: 404, data: { message: "The requested document was not found." }, headers: {} });

  await assert.rejects(api.downloadInvoiceDocument("/api/customer/invoices/1/documents/2", "a.pdf"), /was not found/);
  assert.deepEqual(pluginCalls, []);
});
