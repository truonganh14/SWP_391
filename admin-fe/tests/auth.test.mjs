import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

async function compile(path) {
  const source = await readFile(new URL(path, import.meta.url), "utf8");
  return ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
  }).outputText;
}

const [authSource, apiSource] = await Promise.all([
  compile("../src/auth.ts"),
  compile("../src/shared/api/index.ts"),
]);

async function loadAuth(fetch, abortSignal = AbortSignal) {
  const context = createContext({ AbortSignal: abortSignal, fetch });
  const auth = new SourceTextModule(authSource, {
    context,
    initializeImportMeta(meta) {
      meta.env = { VITE_API_BASE_URL: "http://test.example/" };
    },
  });
  const api = new SourceTextModule(apiSource, { context });
  await api.link((specifier, referencingModule) => {
    assert.equal(referencingModule, api);
    assert.equal(specifier, "../../auth");
    return auth;
  });
  await api.evaluate();
  return { ...auth.namespace, requestEnvelope: api.namespace.requestEnvelope };
}

const loadSignIn = async (fetch) => (await loadAuth(fetch)).signIn;

const profile = { id: "1", name: "Owner", email: "owner@example.test", avatar: null, role: "OWNER" };
const json = (data) => ({ ok: true, json: async () => data });

test("signIn sends credentials and uses the returned access token to verify the profile", async () => {
  const controller = new AbortController();
  const requests = [];
  const deadlines = [];
  const { signIn } = await loadAuth(async (url, options) => {
    requests.push({ url, options });
    return requests.length === 1 ? json({ accessToken: "unit-only" }) : json({ data: profile });
  }, {
    any: AbortSignal.any,
    timeout(milliseconds) {
      deadlines.push(milliseconds);
      return AbortSignal.timeout(milliseconds);
    },
  });

  const session = await signIn(profile.email, "password", controller.signal);
  assert.equal(session.accessToken, "unit-only");
  assert.deepEqual(session.profile, profile);
  assert.deepEqual(requests.map(({ url }) => url), ["http://test.example/auth/login", "http://test.example/api/users/me"]);
  assert.equal(requests[0].options.method, "POST");
  assert.equal(requests[0].options.headers.Authorization, undefined);
  assert.equal(requests[0].options.headers["Content-Type"], "application/json");
  assert.deepEqual(JSON.parse(requests[0].options.body), { email: profile.email, password: "password" });
  assert.equal(requests[1].options.headers.Authorization, "Bearer unit-only");
  assert.deepEqual(deadlines, [12_000, 12_000]);
});

test("JSON requests preserve the refresh body, caller signal, and raw response", async () => {
  const { signal } = new AbortController();
  const tokens = { accessToken: "new-access", refreshToken: "new-refresh" };
  const response = { success: true, data: tokens, ...tokens };
  const { apiJson } = await loadAuth(async (url, options) => {
    assert.equal(url, "http://test.example/auth/refresh");
    assert.equal(options.method, "POST");
    assert.equal(options.signal, signal);
    assert.equal(options.headers.Authorization, undefined);
    assert.equal(options.headers["Content-Type"], "application/json");
    assert.deepEqual(JSON.parse(options.body), { refreshToken: "old-refresh" });
    return json(response);
  });

  assert.equal(await apiJson("/auth/refresh", undefined, { signal, body: { refreshToken: "old-refresh" } }), response);
});

test("JSON 204 and signOut do not read the response body", async () => {
  const deadlines = [];
  const paths = [];
  const { apiJson, signOut } = await loadAuth(async (url, options) => {
    paths.push(url);
    assert.equal(options.method, "POST");
    assert.equal(options.headers.Authorization, "Bearer unit-only");
    assert.equal(options.headers["Content-Type"], undefined);
    return { ok: true, status: 204, json: () => assert.fail("204 has no body") };
  }, {
    timeout(milliseconds) {
      deadlines.push(milliseconds);
      return AbortSignal.timeout(milliseconds);
    },
  });

  assert.equal(await apiJson("/auth/logout", "unit-only", { method: "POST" }), null);
  await signOut("unit-only");
  assert.deepEqual(paths, ["http://test.example/auth/logout", "http://test.example/auth/logout"]);
  assert.deepEqual(deadlines, [15_000, 5_000]);
});

test("401 and 403 stay distinct and do not trigger refresh or retry", async () => {
  let calls = 0;
  const { apiJson, AuthError, verifyAdminSession, InvalidAdminSessionError } = await loadAuth(async () => {
    const status = ++calls % 2 ? 401 : 403;
    return { ok: false, status, json: async () => ({ errorCode: status === 401 ? "TOKEN_REVOKED" : "FORBIDDEN" }) };
  });

  for (const [status, code] of [[401, "TOKEN_REVOKED"], [403, "FORBIDDEN"]]) {
    await assert.rejects(apiJson("/api/users/me", "unit-only"),
      (error) => error instanceof AuthError && error.status === status && error.code === code);
    assert.equal(calls, status === 401 ? 1 : 2);
  }
  const { signal } = new AbortController();
  await assert.rejects(verifyAdminSession("unit-only", signal), InvalidAdminSessionError);
  await assert.rejects(verifyAdminSession("unit-only", signal), InvalidAdminSessionError);
  assert.equal(calls, 4);
});

test("shared envelope returns data, preserves HTTP errors, and rejects malformed success", async () => {
  const responses = [
    json({ success: true, data: null }),
    { ok: false, status: 409, json: async () => ({ errorCode: "NOT_PAYMENT_YET" }) },
    json({ success: true }),
  ];
  class ApiError extends Error {
    constructor(status, code) {
      super();
      this.status = status;
      this.code = code;
    }
  }
  const { requestEnvelope } = await loadAuth(async () => responses.shift());
  const send = () => requestEnvelope("/api/tables/change-availability", "unit-only",
    new AbortController().signal, ApiError, "PUT", { tableId: "table", isAvailable: true });

  assert.equal(await send(), null);
  await assert.rejects(send(), { status: 409, code: "NOT_PAYMENT_YET" });
  await assert.rejects(send(), { status: 502 });
  assert.equal(responses.length, 0);
});

test("shared envelope propagates cancellation during response parsing", async () => {
  const controller = new AbortController();
  const { requestEnvelope } = await loadAuth(async (_url, { signal }) => ({
    ok: true,
    async json() {
      controller.abort();
      assert.equal(signal.aborted, true);
      throw new Error("Body read interrupted");
    },
  }));

  await assert.rejects(requestEnvelope("/api/branches/", "unit-only", controller.signal, Error, "GET"),
    { name: "AbortError" });
});

test("signIn does not request a profile when the backend rejects credentials", async () => {
  let calls = 0;
  const signIn = await loadSignIn(async () => {
    calls++;
    return { ok: false, status: 401 };
  });

  await assert.rejects(signIn(profile.email, "invalid", new AbortController().signal), /đăng nhập không hợp lệ/);
  assert.equal(calls, 1);
});

test("an aborted login cannot start the profile request even when its response arrives", async () => {
  const controller = new AbortController();
  let calls = 0;
  const signIn = await loadSignIn(async (_url, { signal }) => {
    calls++;
    assert.equal(signal.aborted, false);
    return {
      ok: true,
      async json() {
        controller.abort();
        assert.equal(signal.aborted, true);
        return { accessToken: "discard-this" };
      },
    };
  });

  await assert.rejects(signIn(profile.email, "password", controller.signal), { name: "AbortError" });
  assert.equal(calls, 1);
});

test("an aborted profile request cannot return a session even when its body arrives", async () => {
  const controller = new AbortController();
  let calls = 0;
  const signIn = await loadSignIn(async (_url, { signal }) => {
    if (++calls === 1) return json({ accessToken: "discard-this" });
    return {
      ok: true,
      async json() {
        controller.abort();
        assert.equal(signal.aborted, true);
        return { data: profile };
      },
    };
  });

  await assert.rejects(signIn(profile.email, "password", controller.signal), { name: "AbortError" });
  assert.equal(calls, 2);
});
