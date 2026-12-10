import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

const source = await readFile(new URL("../src/shared/auth.ts", import.meta.url), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});

async function loadSignIn(fetch) {
  const module = new SourceTextModule(outputText, {
    context: createContext({ AbortSignal, fetch }),
    initializeImportMeta(meta) {
      meta.env = { VITE_API_BASE_URL: "http://test.example/" };
    },
  });
  await module.link(() => assert.fail("auth.ts should not import dependencies"));
  await module.evaluate();
  return module.namespace.signIn;
}

const profile = { id: "1", name: "Owner", email: "owner@example.test", avatar: null, role: "OWNER" };
const json = (data) => ({ ok: true, json: async () => data });

test("signIn sends credentials and uses the returned access token to verify the profile", async () => {
  const controller = new AbortController();
  const requests = [];
  const signIn = await loadSignIn(async (url, options) => {
    requests.push({ url, options });
    return requests.length === 1 ? json({ accessToken: "unit-only" }) : json({ data: profile });
  });

  const session = await signIn(profile.email, "password", controller.signal);
  assert.equal(session.accessToken, "unit-only");
  assert.deepEqual(session.profile, profile);
  assert.deepEqual(requests.map(({ url }) => url), ["http://test.example/auth/login", "http://test.example/api/users/me"]);
  assert.equal(requests[0].options.method, "POST");
  assert.deepEqual(JSON.parse(requests[0].options.body), { email: profile.email, password: "password" });
  assert.equal(requests[1].options.headers.Authorization, "Bearer unit-only");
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
