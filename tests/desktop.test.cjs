const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const posix = require("node:path").posix;
const source = fs.readFileSync("app/src/main/assets/desktop.js", "utf8");
function desktop(options = {}) {
  const calls = [],
    files = new Map([["/game/data/test.json", '{"text":"caffè 日本"}']]);
  const bridge = {
    call(operation, path, data) {
      calls.push({ operation, path, data });
      if (options.failure)
        return JSON.stringify({ ok: false, code: "EIO", error: "read failed" });
      if (operation === "read")
        return files.has(path)
          ? JSON.stringify({
              ok: true,
              value: Buffer.from(files.get(path)).toString("base64"),
            })
          : '{"ok":false,"code":"ENOENT","error":"missing"}';
      if (operation === "stat")
        return files.has(path)
          ? JSON.stringify({
              ok: true,
              value: {
                directory: false,
                size: Buffer.byteLength(files.get(path)),
                mtimeMs: 1234,
              },
            })
          : '{"ok":false,"code":"ENOENT","error":"missing"}';
      if (operation === "write") files.set(path, data);
      if (operation === "unlink") files.delete(path);
      return JSON.stringify({ ok: true, value: null });
    },
  };
  const c = {
    PlayerI18n: require("../app/src/main/assets/i18n.js").create("en"),
    TextEncoder,
    TextDecoder,
    Uint8Array,
    atob,
    btoa,
    queueMicrotask,
    NativeDesktop: bridge,
    location: { pathname: "/index.html" },
    Utils: { isNwjs: () => true },
  };
  c.window = c;
  Object.assign(c, options.globals);
  vm.createContext(c);
  vm.runInContext(source, c);
  return { c, calls, files };
}
test("desktop mode exposes only supported modules and retains browser library detection", () => {
  const { c } = desktop();
  assert.equal(c.require("fs"), c.require("node:fs"));
  assert.equal(c.require("path"), c.require("node:path/posix"));
  assert.equal(c.require("fs/promises"), c.require("fs").promises);
  assert.equal(c.process.mainModule.filename, "/game/index.html");
  assert.equal(c.__dirname, "/game");
  assert.equal(c.process.cwd(), "/game");
  assert.equal(c.process.versions.node, undefined);
  assert.equal(c.require.main, undefined);
  assert.equal(c.module, undefined);
  assert.equal(c.exports, undefined);
  assert.equal(c.Utils.isNwjs(), false);
  for (const name of [
    "nw.gui",
    "child_process",
    "crypto",
    "./custom",
    "https://example.com/script",
  ])
    assert.throws(() => c.require(name), { code: "MODULE_NOT_FOUND" });
  assert.throws(() => c.require("fs").renameSync("a", "b"), { code: "ENOSYS" });
});
test("desktop setup does not replace an existing loader and requires its native bridge", () => {
  const existing = () => 42;
  assert.equal(desktop({ globals: { require: existing } }).c.require, existing);
  assert.equal(
    desktop({ globals: { NativeDesktop: undefined } }).c.require,
    undefined,
  );
});
test("desktop path operations follow POSIX behavior for common plugin paths", () => {
  const p = desktop().c.require("path");
  for (const value of [
    "",
    ".",
    "..",
    "/",
    "//",
    "/game/",
    "/game//data/../save/",
    "./data/test.json",
    "/game/save/file1.rpgsave",
    "../data/.hidden",
    "/game/a.tar.gz",
    "a//b",
    "./file.json",
    "/a/..",
    "...",
  ]) {
    for (const method of [
      "normalize",
      "dirname",
      "basename",
      "extname",
      "isAbsolute",
    ])
      assert.equal(
        p[method](value),
        posix[method](value),
        method + ": " + value,
      );
    assert.deepEqual(
      JSON.parse(JSON.stringify(p.parse(value))),
      posix.parse(value),
      "parse: " + value,
    );
  }
  for (const values of [
    [],
    ["/game", "save", "file1.rpgsave"],
    ["/game", "..", "other"],
    ["", "a", "", "b"],
  ]) {
    assert.equal(p.join(...values), posix.join(...values));
    assert.equal(p.resolve(...values), posix.resolve("/game", ...values));
  }
  assert.equal(
    p.relative("/game/data", "/game/save/file1.rpgsave"),
    "../save/file1.rpgsave",
  );
  assert.equal(
    p.format(p.parse("/game/data/test.json")),
    "/game/data/test.json",
  );
  assert.throws(() => p.join("/game", null), { code: "ERR_INVALID_ARG_TYPE" });
});
test("desktop files preserve Unicode and binary content when reading", () => {
  const { c, files } = desktop(),
    f = c.require("fs");
  assert.equal(
    f.readFileSync("data/test.json", "utf-8"),
    files.get("/game/data/test.json"),
  );
  const data = f.readFileSync("/game/data/test.json");
  assert.ok(data instanceof Uint8Array);
  assert.equal(JSON.parse(data).text, "caffè 日本");
  assert.equal(data.toString("base64"), Buffer.from(data).toString("base64"));
  assert.equal(data.toString("hex"), Buffer.from(data).toString("hex"));
  assert.equal(data.toString("latin1"), Buffer.from(data).toString("latin1"));
  assert.throws(() => f.readFileSync("missing.txt", "utf8"), {
    code: "ENOENT",
  });
  assert.equal(f.existsSync("missing.txt"), false);
  assert.equal(f.statSync("data/test.json").mtime.getTime(), 1234);
  assert.equal(f.statSync("data/test.json").isFile(), true);
});
test("desktop file paths cannot escape the current game before reaching the bridge", () => {
  const { c, calls } = desktop(),
    f = c.require("fs");
  for (const path of [
    "../other/file",
    "/game/../../file",
    "/game-other/file",
    "/etc/passwd",
    "https://example.com/file",
    "file:///game/data",
    "C:/game/file",
    "save\\file1.rpgsave",
    "save/file\0.json",
  ]) {
    assert.throws(() => f.readFileSync(path, "utf8"), { code: "EACCES" });
    assert.throws(() => f.writeFileSync(path, "{}"), { code: "EACCES" });
  }
  assert.equal(calls.length, 0);
  assert.equal(
    f.readFileSync("data/../data/test.json", "utf8").includes("caffè"),
    true,
  );
});
test("desktop writes and unsupported options never silently change their format", () => {
  const { c, files, calls } = desktop(),
    f = c.require("fs");
  f.writeFileSync("save/shared.json", '{"ready":true}', { encoding: "utf8" });
  assert.equal(files.get("/game/save/shared.json"), '{"ready":true}');
  const count = calls.length;
  assert.throws(
    () => f.writeFileSync("save/shared.json", "text", { flag: "a" }),
    { code: "ENOSYS" },
  );
  assert.throws(() => f.writeFileSync("save/shared.json", "text", "latin1"), {
    code: "ENOSYS",
  });
  assert.throws(
    () => f.writeFileSync("save/shared.json", new Uint8Array([0xff])),
    { code: "ERR_INVALID_ARG_TYPE" },
  );
  assert.throws(() => f.readdirSync("data", { withFileTypes: true }), {
    code: "ENOSYS",
  });
  assert.equal(calls.length, count);
});
test("desktop asynchronous calls preserve result and error semantics", async () => {
  const { c } = desktop(),
    f = c.require("fs");
  let synchronous = true;
  const value = await new Promise((resolve, reject) => {
    f.readFile("data/test.json", "utf8", (error, data) => {
      assert.equal(synchronous, false);
      error ? reject(error) : resolve(data);
    });
    synchronous = false;
  });
  assert.equal(JSON.parse(value).text, "caffè 日本");
  assert.equal(await f.promises.readFile("data/test.json", "utf8"), value);
  await assert.rejects(f.promises.readFile("missing.txt"), { code: "ENOENT" });
  assert.equal(
    await new Promise((resolve) =>
      f.readFile("missing.txt", (e) => resolve(e.code)),
    ),
    "ENOENT",
  );
  assert.throws(() => f.readFile("data/test.json"), {
    code: "ERR_INVALID_ARG_TYPE",
  });
});
test("desktop IO failures do not pretend files are missing", () => {
  const f = desktop({ failure: true }).c.require("fs");
  assert.throws(() => f.existsSync("data/test.json"), { code: "EIO" });
  assert.throws(() => f.readFileSync("data/test.json"), { code: "EIO" });
});
