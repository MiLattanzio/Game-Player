const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const LZString = require("../app/src/main/assets/vendor/lz-string.js");
function runtime(engine, options = {}) {
  const events = [],
    files = new Map(Object.entries(options.files || {})),
    storage = {},
    listeners = {};
  class BrowserStorage {
    constructor(values = {}) {
      this.values = new Map(Object.entries(values));
    }
    getItem(key) {
      return this.values.get(String(key)) ?? null;
    }
    setItem(key, value) {
      this.values.set(String(key), String(value));
    }
    removeItem(key) {
      this.values.delete(String(key));
    }
  }
  const bridge = {
    read: (key) => JSON.stringify({ ok: true, value: files.get(key) ?? null }),
    write: (key, value) => {
      files.set(key, value);
      return '{"ok":true}';
    },
    exists: (key) => files.has(key),
    remove: (key) => {
      files.delete(key);
      return '{"ok":true}';
    },
    restore: () => '{"ok":true}',
  };
  const c = {
    PlayerKeyboard: require("../app/src/main/assets/keyboard.json"),
    PlayerI18n: require("../app/src/main/assets/i18n.js").create("en"),
    Map,
    Set,
    Array,
    JSON,
    Object,
    Promise,
    LZString,
    Storage: BrowserStorage,
    localStorage: new BrowserStorage(options.browser),
    sessionStorage: new BrowserStorage(),
    PluginManager: {
      parameters: () => (options.common ? { SaveKey: "shared" } : {}),
    },
    $plugins: options.common ? [{ name: "CommonSave", status: true }] : [],
    NativeSaves: bridge,
    StorageManager: storage,
    Utils: { RPGMAKER_NAME: engine },
    Input: { clear() {}, _pollGamepads() {} },
    navigator: {},
    KeyboardEvent: class {
      constructor(type, values) {
        this.type = type;
        Object.assign(this, values);
      }
    },
    document: {
      activeElement: { dispatchEvent: (e) => events.push(e) },
      addEventListener: (k, fn) => (listeners[k] = fn),
    },
    addEventListener(k, fn) {
      listeners["window:" + k] = fn;
    },
    setInterval() {
      return 1;
    },
    clearInterval() {},
  };
  c.window = c;
  vm.createContext(c);
  vm.runInContext(fs.readFileSync("app/src/main/assets/runtime.js", "utf8"), c);
  c.GamePlayer.install();
  return { c, events, files, storage, listeners };
}
test("two buttons mapped to the same action do not release each other", () => {
  const { c, events } = runtime("MV");
  c.GamePlayer.key("a", 13, true);
  c.GamePlayer.key("b", 13, true);
  c.GamePlayer.key("a", 13, false);
  assert.equal(events.length, 1);
  c.GamePlayer.key("b", 13, false);
  assert.deepEqual(
    events.map((e) => e.type),
    ["keydown", "keyup"],
  );
  assert.equal(events[0].key, "Enter");
});

test("keyboard targets deliver letters, function keys, navigation, symbols and numpad locations", () => {
  const { c, events } = runtime("HTML5");
  const catalog = require("../app/src/main/assets/keyboard.json");
  assert.equal(new Set(catalog.map((k) => k.keyCode)).size, catalog.length);
  for (const [code, key, physical, location] of [
    [65, "a", "KeyA", 0],
    [90, "z", "KeyZ", 0],
    [48, "0", "Digit0", 0],
    [123, "F12", "F12", 0],
    [135, "F24", "F24", 0],
    [32, " ", "Space", 0],
    [46, "Delete", "Delete", 0],
    [219, "[", "BracketLeft", 0],
    [97, "1", "Numpad1", 3],
  ]) {
    c.GamePlayer.key("button", code, true);
    c.GamePlayer.key("button", code, false);
    const [down, up] = events.splice(0);
    assert.deepEqual(
      [down.keyCode, down.which, down.key, down.code, down.location],
      [code, code, key, physical, location],
    );
    assert.equal(up.type, "keyup");
  }
  c.GamePlayer.key("unknown", 255, true);
  c.GamePlayer.key("unknown", 255, false);
  assert.equal(events.length, 0);
});

test("held modifiers apply to other buttons and release without sticky keys", () => {
  const { c, events } = runtime("MV");
  for (const [source, code] of [
    ["shift", 16],
    ["ctrl", 17],
    ["alt", 18],
    ["meta", 91],
    ["letter", 65],
  ])
    c.GamePlayer.key(source, code, true);
  const letter = events.at(-1);
  assert.equal(letter.key, "A");
  for (const flag of ["shiftKey", "ctrlKey", "altKey", "metaKey"])
    assert.equal(letter[flag], true);
  assert.equal(letter.getModifierState("Control"), true);
  c.GamePlayer.key("shift2", 16, true);
  c.GamePlayer.key("shift", 16, false);
  c.GamePlayer.key("symbol", 187, true);
  assert.equal(events.at(-1).key, "+");
  c.GamePlayer.release();
  assert.equal(
    events.filter((e) => e.type === "keydown").length,
    events.filter((e) => e.type === "keyup").length,
  );
  c.GamePlayer.key("next", 90, true);
  assert.equal(events.at(-1).key, "z");
  for (const flag of ["shiftKey", "ctrlKey", "altKey", "metaKey"])
    assert.equal(events.at(-1)[flag], false);
});

test("Caps Lock changes letter case and does not toggle twice for overlapping sources", () => {
  const { c, events } = runtime("MZ");
  c.GamePlayer.key("caps", 20, true);
  c.GamePlayer.key("caps2", 20, true);
  c.GamePlayer.release();
  c.GamePlayer.key("letter", 65, true);
  assert.equal(events.at(-1).key, "A");
  assert.equal(events.at(-1).getModifierState("CapsLock"), true);
  c.GamePlayer.release();
  c.GamePlayer.key("shift", 16, true);
  c.GamePlayer.key("letter", 65, true);
  assert.equal(events.at(-1).key, "a");
});
test("disconnect and pause release all held inputs", () => {
  const { c, events } = runtime("MV");
  c.GamePlayer.key("stick", 38, true);
  c.GamePlayer.pause(true);
  assert.deepEqual(
    events.map((e) => e.type),
    ["keydown", "keyup"],
  );
  assert.equal(c.GamePlayer.paused, true);
});
test("MV keeps one frame scheduled during pause and resumes without catching up elapsed time", () => {
  const { c } = runtime("MV");
  let now = 0,
    updates = 0;
  const elapsed = [],
    pending = [];
  const scene = (c.SceneManager = {
    _currentTime: 0,
    _accumulator: 0,
    _stopped: false,
    _getTimeInMsWithoutMobileSafari: () => now,
    requestUpdate() {
      if (!this._stopped) pending.push(() => this.updateMain());
    },
    updateMain() {
      updates++;
      elapsed.push(now - this._currentTime);
      this._currentTime = now;
      this.requestUpdate();
    },
  });
  c.GamePlayer.install();
  const tick = (time) => {
    now = time;
    assert.equal(pending.length, 1);
    pending.shift()();
  };
  scene.requestUpdate();
  tick(16);
  for (let cycle = 0; cycle < 3; cycle++) {
    c.GamePlayer.pause(true);
    const before = updates;
    tick(now + 16);
    tick(now + 20000);
    assert.equal(updates, before);
    assert.equal(scene._accumulator, 0);
    c.GamePlayer.pause(false);
    tick(now + 16);
    assert.equal(updates, before + 1);
    assert.equal(elapsed.at(-1), 16);
    assert.equal(pending.length, 1);
  }
  c.GamePlayer.pause(true);
  now += 60000;
  c.GamePlayer.pause(false);
  tick(now + 16);
  assert.equal(elapsed.at(-1), 16);
  c.GamePlayer.pause(true);
  scene._stopped = true;
  tick(now + 16);
  c.GamePlayer.pause(false);
  assert.equal(scene._stopped, true);
  assert.equal(pending.length, 0);
});

test("MZ pause leaves frame scheduling to the engine ticker", () => {
  const { c } = runtime("MZ");
  let updates = 0,
    unexpectedRequests = 0;
  c.SceneManager = {
    updateMain() {
      updates++;
    },
    requestUpdate() {
      unexpectedRequests++;
    },
  };
  c.GamePlayer.install();
  const installed = c.SceneManager.updateMain;
  c.GamePlayer.install();
  assert.equal(c.SceneManager.updateMain, installed);
  c.SceneManager.updateMain();
  c.GamePlayer.pause(true);
  for (let i = 0; i < 10; i++) c.SceneManager.updateMain();
  assert.equal(updates, 1);
  assert.equal(unexpectedRequests, 0);
  c.GamePlayer.pause(false);
  c.SceneManager.updateMain();
  assert.equal(updates, 2);
});
test("MV slots, config and global data use isolated persistent storage", () => {
  const { storage, files } = runtime("MV");
  storage.save(1, '{"party":{"_gold":12}}');
  storage.save(0, "[]");
  storage.save(-1, "{}");
  assert.equal(storage.load(1), '{"party":{"_gold":12}}');
  assert.equal(storage.exists(1), true);
  assert.ok(files.has("config.rpgsave"));
  assert.ok(files.has("global.rpgsave"));
  storage.backup(1);
  assert.equal(storage.backupExists(1), true);
  storage.remove(1);
  assert.equal(storage.exists(1), false);
});
function pluginSavePaths(storage) {
  storage.localFileDirectoryPath = () => {
    throw new Error("desktop filesystem requested");
  };
  storage.localFilePath = function (id) {
    const name =
      id === -5684
        ? "SoundTest"
        : id < 0
          ? "config"
          : id === 0
            ? "global"
            : "file" + id;
    return this.localFileDirectoryPath() + name + ".rpgsave";
  };
}

test("MV plugin save IDs load imported data independently of config and normal slots", () => {
  const sound = '{"@":"Game_SoundTest","_playedList":{"theme":true}}';
  const config = '{"bgmVolume":80}';
  const { storage, files } = runtime("MV", {
    files: {
      "SoundTest.rpgsave": LZString.compressToBase64(sound),
      "config.rpgsave": LZString.compressToBase64(config),
    },
  });
  pluginSavePaths(storage);
  assert.equal(storage.load(-5684), sound);
  assert.equal(storage.load(-1), config);
  storage.save(
    -5684,
    '{"@":"Game_SoundTest","_playedList":{"theme":true,"battle":true}}',
  );
  assert.equal(storage.load(-1), config);
  storage.save(0, "[]");
  storage.save(1, '{"gold":12}');
  assert.equal(storage.load(0), "[]");
  assert.equal(storage.load(1), '{"gold":12}');
  assert.ok(files.has("SoundTest.rpgsave"));
});

test("missing plugin data stays missing and backup operations use its own filename", () => {
  const { c, storage, files } = runtime("MV");
  storage.save(-1, '{"alwaysDash":true}');
  const config = files.get("config.rpgsave");
  pluginSavePaths(storage);
  assert.equal(storage.load(-5684), null);
  assert.equal(storage.exists(-5684), false);
  storage.save(-5684, '{"track":1}');
  storage.backup(-5684);
  assert.equal(storage.backupExists(-5684), true);
  assert.equal(
    files.get("SoundTest.rpgsave.bak"),
    files.get("SoundTest.rpgsave"),
  );
  storage.remove(-5684);
  assert.equal(storage.exists(-5684), false);
  c.NativeSaves.restore = (key) => {
    assert.equal(key, "SoundTest.rpgsave");
    files.set(key, files.get(key + ".bak"));
    return '{"ok":true}';
  };
  storage.restoreBackup(-5684);
  assert.equal(storage.load(-5684), '{"track":1}');
  assert.equal(files.get("config.rpgsave"), config);
});

test("chained MV resolvers can use the global singleton with string save IDs", () => {
  const shared = '{"switches":[null,true],"variables":[null,7]}';
  const { c, storage, files } = runtime("MV", {
    files: { "shared.rpgsave": LZString.compressToBase64(shared) },
  });
  pluginSavePaths(storage);
  const directory = storage.localFileDirectoryPath;
  const original = storage.localFilePath;
  const sharedPath = function (id) {
    assert.equal(this, storage);
    return id === "Shared"
      ? c.StorageManager.localFileDirectoryPath() + "shared.rpgsave"
      : original.call(this, id);
  };
  storage.localFilePath = function (id) {
    return id === "Mirror"
      ? this.localFileDirectoryPath() + "mirror.rpgsave"
      : sharedPath.call(this, id);
  };
  assert.equal(storage.load("Shared"), shared);
  storage.save(-1, '{"volume":80}');
  storage.save(1, '{"gold":12}');
  storage.save("Mirror", '{"chapter":3}');
  storage.backup("Shared");
  assert.equal(storage.backupExists("Shared"), true);
  storage.remove("Shared");
  assert.equal(storage.exists("Shared"), false);
  c.NativeSaves.restore = (key) => {
    assert.equal(key, "shared.rpgsave");
    files.set(key, files.get(key + ".bak"));
    return '{"ok":true}';
  };
  storage.restoreBackup("Shared");
  assert.equal(storage.load("Shared"), shared);
  storage.save("Shared", '{"switches":[null,false]}');
  assert.equal(storage.load("Shared"), '{"switches":[null,false]}');
  assert.equal(storage.load("Mirror"), '{"chapter":3}');
  assert.equal(storage.load(-1), '{"volume":80}');
  assert.equal(storage.load(1), '{"gold":12}');
  assert.equal(storage.localFileDirectoryPath, directory);
  assert.equal(c.require, undefined);
});

test("MV restores directory descriptors after resolver and bridge failures", () => {
  const { c, storage, files } = runtime("MV");
  const directory = {
    get() {
      throw new Error("desktop getter requested");
    },
    set: undefined,
    configurable: true,
    enumerable: false,
  };
  Object.defineProperty(storage, "localFileDirectoryPath", directory);
  storage.localFilePath = function () {
    assert.equal(storage.localFileDirectoryPath(), "");
    throw new Error("resolver failed");
  };
  assert.throws(() => storage.save("Shared", "{}"), /resolver failed/);
  assert.deepEqual(
    Object.getOwnPropertyDescriptor(storage, "localFileDirectoryPath"),
    directory,
  );
  assert.equal(files.size, 0);
  storage.localFilePath = () => "../invalid.rpgsave";
  assert.throws(() => storage.save("Shared", "{}"), /Invalid plugin save name/);
  assert.deepEqual(
    Object.getOwnPropertyDescriptor(storage, "localFileDirectoryPath"),
    directory,
  );
  assert.equal(files.size, 0);
  storage.localFilePath = () =>
    storage.localFileDirectoryPath() + "shared.rpgsave";
  for (const method of ["read", "write"]) {
    c.NativeSaves[method] = () => {
      assert.deepEqual(
        Object.getOwnPropertyDescriptor(storage, "localFileDirectoryPath"),
        directory,
      );
      return '{"ok":false,"error":"bridge failed"}';
    };
  }
  assert.throws(() => storage.load("Shared"), /bridge failed/);
  assert.throws(() => storage.save("Shared", "{}"), /bridge failed/);
  assert.deepEqual(
    Object.getOwnPropertyDescriptor(storage, "localFileDirectoryPath"),
    directory,
  );
});

test("nested MV filename resolution restores each enclosing directory scope", () => {
  const { storage } = runtime("MV", {
    files: { "inner.rpgsave": LZString.compressToBase64('{"ready":true}') },
  });
  pluginSavePaths(storage);
  const directory = storage.localFileDirectoryPath;
  storage.localFilePath = function (id) {
    assert.equal(this, storage);
    const enclosing = storage.localFileDirectoryPath;
    if (id === "Outer") {
      assert.equal(storage.load("Inner"), '{"ready":true}');
      assert.equal(storage.localFileDirectoryPath, enclosing);
    }
    return storage.localFileDirectoryPath() + id.toLowerCase() + ".rpgsave";
  };
  storage.save("Outer", '{"ready":true}');
  assert.equal(storage.load("Outer"), '{"ready":true}');
  assert.equal(storage.localFileDirectoryPath, directory);
});

test("MV resolution restores absent, inherited and nonconfigurable writable directory methods", () => {
  const { storage } = runtime("MV");
  storage.localFilePath = () =>
    storage.localFileDirectoryPath() + "shared.rpgsave";
  storage.save("Shared", "{}");
  assert.equal(Object.hasOwn(storage, "localFileDirectoryPath"), false);
  const parent = { localFileDirectoryPath: () => "/desktop/" };
  Object.setPrototypeOf(storage, parent);
  storage.save("Shared", "{}");
  assert.equal(Object.hasOwn(storage, "localFileDirectoryPath"), false);
  assert.equal(storage.localFileDirectoryPath, parent.localFileDirectoryPath);
  const directory = {
    value: parent.localFileDirectoryPath,
    writable: true,
    enumerable: false,
    configurable: false,
  };
  Object.defineProperty(storage, "localFileDirectoryPath", directory);
  storage.save("Shared", "{}");
  assert.deepEqual(
    Object.getOwnPropertyDescriptor(storage, "localFileDirectoryPath"),
    directory,
  );
});

test("plugin filename changes are read dynamically and unsafe paths are rejected", () => {
  const { storage, files } = runtime("MV");
  storage.save(-1, '{"keep":true}');
  storage.localFilePath = function () {
    return this.localFileDirectoryPath() + "Bonus.rpgsave";
  };
  storage.save(37, '{"bonus":5}');
  assert.equal(storage.load(37), '{"bonus":5}');
  const before = [...files.entries()];
  for (const bad of [
    "../config.rpgsave",
    "/save/config.rpgsave",
    "sub/file.rpgsave",
    "",
    null,
  ]) {
    storage.localFilePath = () => bad;
    for (const action of [
      () => storage.save(37, "{}"),
      () => storage.load(37),
      () => storage.remove(37),
      () => storage.exists(37),
      () => storage.backup(37),
      () => storage.restoreBackup(37),
    ])
      assert.throws(action, /Invalid plugin save name/);
    assert.deepEqual([...files.entries()], before);
  }
});
test("MZ async zip operations reject missing files and preserve payload", async () => {
  const { storage } = runtime("MZ");
  await storage.saveZip("file1", "binary\u0000\u00ff");
  assert.equal(await storage.loadZip("file1"), "binary\u0000\u00ff");
  await storage.remove("file1");
  await assert.rejects(storage.loadZip("file1"));
});
test("CommonSave loads imported progress instead of parsing missing browser data", () => {
  const saved = LZString.compressToBase64('{"unlocked":true,"chapter":7}');
  const { c, files } = runtime("MV", {
    common: true,
    files: { "shared.rpgsave": saved },
  });
  const data = JSON.parse(
    LZString.decompressFromBase64(c.localStorage.getItem("shared")),
  );
  assert.deepEqual(data, { unlocked: true, chapter: 7 });
  assert.equal(files.get("shared.rpgsave"), saved);
});
test("CommonSave initializes missing data without writing over unrelated storage", () => {
  const { c, files } = runtime("MV", { common: true });
  assert.deepEqual(
    JSON.parse(LZString.decompressFromBase64(c.localStorage.getItem("shared"))),
    {},
  );
  assert.equal(files.has("shared.rpgsave"), false);
  c.localStorage.setItem("settings", "custom");
  c.sessionStorage.setItem("shared", "session");
  assert.equal(c.localStorage.getItem("settings"), "custom");
  assert.equal(c.sessionStorage.getItem("shared"), "session");
});
test("CommonSave writes, reloads and deletes using the backed-up native archive", () => {
  const { c, files } = runtime("MV", { common: true });
  const saved = LZString.compressToBase64('{"chapter":8}');
  c.localStorage.setItem("shared", saved);
  assert.equal(files.get("shared.rpgsave"), saved);
  c.GamePlayer.install();
  assert.equal(c.localStorage.getItem("shared"), saved);
  c.localStorage.removeItem("shared");
  assert.equal(files.has("shared.rpgsave"), false);
  assert.deepEqual(
    JSON.parse(LZString.decompressFromBase64(c.localStorage.getItem("shared"))),
    {},
  );
});
test("CommonSave migrates browser-only saves and prefers existing imported progress", () => {
  const old = LZString.compressToBase64('{"chapter":2}'),
    imported = LZString.compressToBase64('{"chapter":9}');
  assert.equal(
    runtime("MV", { common: true, browser: { shared: old } }).files.get(
      "shared.rpgsave",
    ),
    old,
  );
  const { c } = runtime("MV", {
    common: true,
    browser: { shared: old },
    files: { "shared.rpgsave": imported },
  });
  assert.equal(c.localStorage.getItem("shared"), imported);
});
test("CommonSave compatibility leaves other engines and disabled plugins unchanged", () => {
  for (const [engine, common] of [
    ["MV", false],
    ["MZ", true],
    ["HTML5", true],
  ]) {
    const { c, files } = runtime(engine, { common });
    assert.equal(c.localStorage.getItem("shared"), null);
    c.localStorage.setItem("shared", "plain");
    assert.equal(files.size, 0);
  }
});

test("MV animation plugin uses on-demand frames instead of a global boot reservation", () => {
  const { c, listeners } = runtime("MV");
  let reservations = 0,
    nextId = 0;
  c.Utils.generateRuntimeId = () => ++nextId;
  c.Imported = { Drill_CoreOfActionSequence: true };
  c.Game_Temp = function () {};
  c.Game_Temp.prototype.drill_COAS_preloadInit = function () {
    reservations += 3800;
  };
  const normalLoader = () => "frames for active animation";
  c.ImageManager = { loadBitmap: normalLoader };
  listeners["window:load"]();
  const first = new c.Game_Temp(),
    second = new c.Game_Temp();
  first.drill_COAS_preloadInit();
  c.GamePlayer.install();
  second.drill_COAS_preloadInit();
  assert.equal(reservations, 0);
  assert.equal(first._drill_COAS_preloadTank.length, 0);
  assert.notEqual(first._drill_COAS_cacheId, second._drill_COAS_cacheId);
  assert.equal(c.ImageManager.loadBitmap, normalLoader);
});

test("animation compatibility does not change MZ or inactive plugins", () => {
  for (const [engine, enabled] of [
    ["MZ", true],
    ["MV", false],
  ]) {
    const { c } = runtime(engine);
    const original = function () {};
    c.Utils.generateRuntimeId = () => 1;
    c.Imported = { Drill_CoreOfActionSequence: enabled };
    c.Game_Temp = function () {};
    c.Game_Temp.prototype.drill_COAS_preloadInit = original;
    c.GamePlayer.install();
    assert.equal(c.Game_Temp.prototype.drill_COAS_preloadInit, original);
  }
});

function animationDecorator(c) {
  const requests = [],
    bitmaps = new Map();
  c.Drill_COAS_SpriteDecorator = function (controller, parent) {
    this._drill_controller = controller;
    this._drill_parents = [parent];
    this._drill_parentBitmapTank = [parent.bitmap];
    this.drill_initSprite();
  };
  c.ImageManager = {
    loadBitmap(...args) {
      requests.push(args);
      const key = JSON.stringify(args);
      if (!bitmaps.has(key))
        bitmaps.set(key, {
          ready: false,
          isReady() {
            return this.ready;
          },
        });
      return bitmaps.get(key);
    },
  };
  const p = c.Drill_COAS_SpriteDecorator.prototype;
  p.drill_initSprite = function () {
    this._drill_COAS_stateBitmap =
      this._drill_controller._drill_data.frames.map((name) =>
        c.ImageManager.loadBitmap("img/sequence/", name, 0, true),
      );
    this._drill_COAS_actBitmap = [];
  };
  p.drill_COAS_isAllBitmapReady = function () {
    return this._drill_COAS_stateBitmap
      .concat(this._drill_COAS_actBitmap)
      .every((b) => b.isReady());
  };
  p.drill_COAS_updateParentBitmap = function (argument) {
    const data = this._drill_controller;
    for (let i = 0; i < this._drill_parents.length; i++)
      this._drill_parents[i].bitmap = data._drill_data.visible
        ? c.ImageManager.loadBitmap(
            data._drill_curBitmapPath,
            data._drill_curBitmapName,
            data._drill_curBitmapTint,
            data._drill_curBitmapSmooth,
          )
        : this._drill_parentBitmapTank[i];
    return argument;
  };
  return { requests, bitmaps, prototype: p };
}
function animationController() {
  return {
    _drill_data: {
      visible: true,
      waitForPreload: true,
      frames: Array.from({ length: 3000 }, (_, i) => "frame" + i),
    },
    _drill_curBitmapPath: "img/sequence/",
    _drill_curBitmapName: "frame0",
    _drill_curBitmapTint: 20,
    _drill_curBitmapSmooth: true,
  };
}
test("restored animation sprites request only displayed frames and preserve their saved controllers", () => {
  const { c } = runtime("MV");
  c.Imported = { Drill_CoreOfActionSequence: true };
  const { requests, bitmaps } = animationDecorator(c),
    controller = animationController();
  const saved = JSON.stringify(controller),
    parent = { bitmap: { original: true } };
  c.GamePlayer.install();
  const decorator = new c.Drill_COAS_SpriteDecorator(controller, parent);
  assert.equal(requests.length, 0);
  assert.equal(decorator.drill_COAS_isAllBitmapReady(), true);
  decorator.drill_COAS_updateParentBitmap();
  assert.equal(requests.length, 1);
  assert.deepEqual(requests[0], ["img/sequence/", "frame0", 20, true]);
  const first = [...bitmaps.values()][0];
  first.ready = true;
  assert.equal(
    decorator.drill_COAS_updateParentBitmap("forwarded"),
    "forwarded",
  );
  assert.equal(parent.bitmap, first);
  assert.equal(JSON.stringify(controller), saved);
  assert.equal(bitmaps.size, 1);
});
test("pending animation frames retain the last image and visibility restores the original bitmap", () => {
  const { c } = runtime("MV");
  c.Imported = { Drill_CoreOfActionSequence: true };
  const { bitmaps } = animationDecorator(c),
    controller = animationController(),
    original = { original: true },
    parent = { bitmap: original };
  c.GamePlayer.install();
  const decorator = new c.Drill_COAS_SpriteDecorator(controller, parent);
  decorator.drill_COAS_updateParentBitmap();
  assert.equal(parent.bitmap, original);
  const first = [...bitmaps.values()][0];
  first.ready = true;
  decorator.drill_COAS_updateParentBitmap();
  controller._drill_curBitmapName = "frame1";
  decorator.drill_COAS_updateParentBitmap();
  assert.equal(parent.bitmap, first);
  const second = [...bitmaps.values()][1];
  second.ready = true;
  decorator.drill_COAS_updateParentBitmap();
  assert.equal(parent.bitmap, second);
  controller._drill_data.visible = false;
  decorator.drill_COAS_updateParentBitmap();
  assert.equal(parent.bitmap, original);
  assert.equal(bitmaps.size, 2);
});
test("animation renderer adaptation installs after the boot adaptation without repeated wrappers", () => {
  const { c } = runtime("MV");
  c.Imported = { Drill_CoreOfActionSequence: true };
  c.Utils.generateRuntimeId = () => 1;
  c.Game_Temp = function () {};
  c.Game_Temp.prototype.drill_COAS_preloadInit = function () {};
  c.GamePlayer.install();
  const { prototype } = animationDecorator(c);
  c.GamePlayer.install();
  const update = prototype.drill_COAS_updateParentBitmap;
  c.GamePlayer.install();
  assert.equal(prototype.drill_COAS_updateParentBitmap, update);
  assert.equal(prototype.drill_initSprite._playerOnDemand, true);
});
test("animation renderer adaptation leaves other engines and unsupported interfaces untouched", () => {
  for (const [engine, enabled, missing] of [
    ["MZ", true, false],
    ["MV", false, false],
    ["MV", true, true],
  ]) {
    const { c } = runtime(engine);
    c.Imported = { Drill_CoreOfActionSequence: enabled };
    const { prototype } = animationDecorator(c);
    if (missing) delete prototype.drill_COAS_isAllBitmapReady;
    const initialize = prototype.drill_initSprite,
      update = prototype.drill_COAS_updateParentBitmap;
    c.GamePlayer.install();
    assert.equal(prototype.drill_initSprite, initialize);
    assert.equal(prototype.drill_COAS_updateParentBitmap, update);
  }
});

function imageFailureFixture(engine = "MV") {
  const { c } = runtime(engine);
  const observers = [];
  c.URL = URL;
  c.location = new URL("https://fixture.local/www/index.html");
  c.document.baseURI = c.location.href;
  c.PerformanceResourceTiming = class {
    get responseStatus() {
      return 200;
    }
  };
  c.PerformanceObserver = class {
    constructor(notify) {
      this.notify = notify;
    }
    observe(options) {
      assert.equal(options.type, "resource");
      assert.equal(options.buffered, true);
      observers.push(this);
    }
  };
  c.Bitmap = class {
    constructor(name) {
      this._url = "img/pictures/" + name + ".png";
      this._loadingState = "decrypting";
      this._image = { src: "" };
      this.notifications = 0;
    }
    _onError() {
      this._loadingState = "error";
    }
    eraseError() {
      this._loadingState = "loaded";
    }
    isReady() {
      if (this._loadingState === "error") this.eraseError();
      return this._loadingState === "loaded";
    }
    _callLoadListeners() {
      this.notifications++;
    }
  };
  const bitmap = new c.Bitmap("empty%20layer");
  const other = new c.Bitmap("slow");
  const items = { a: { bitmap }, b: { bitmap: other } };
  c.ImageManager = { _imageCache: { _items: items } };
  const missing = {
    initiatorType: "xmlhttprequest",
    responseStatus: 404,
    name: "https://fixture.local/www/img/pictures/empty%20layer.rpgmvp",
  };
  return { c, observers, bitmap, other, missing };
}

test("MV forwards a missing image to the game's error handler exactly once", () => {
  const { c, observers, bitmap, other, missing } = imageFailureFixture();
  c.GamePlayer.install();
  c.GamePlayer.install();
  assert.equal(observers.length, 1);
  for (let i = 0; i < 2; i++)
    observers[0].notify({ getEntries: () => [missing, missing] });
  assert.equal(bitmap.isReady(), true);
  assert.equal(bitmap.notifications, 1);
  assert.equal(other.isReady(), false);
  assert.equal(other.notifications, 0);
});

test("slow, successful, unrelated and already resolved images stay untouched", () => {
  const { c, observers, bitmap, missing } = imageFailureFixture();
  c.GamePlayer.install();
  observers[0].notify({
    getEntries: () => [
      { ...missing, responseStatus: 200 },
      { ...missing, responseStatus: 500 },
      { ...missing, initiatorType: "fetch" },
      { ...missing, name: missing.name.replace("fixture.", "other.") },
      { ...missing, name: missing.name.replace("pictures", "tilesets") },
      { ...missing, name: missing.name.replace("rpgmvp", "png") },
    ],
  });
  assert.equal(bitmap._loadingState, "decrypting");
  bitmap._image.src = "blob:https://fixture.local/ready";
  observers[0].notify({ getEntries: () => [missing] });
  assert.equal(bitmap._loadingState, "decrypting");
  assert.equal(bitmap.notifications, 0);
});

test("missing images only notify listeners if the plugin accepted the error", () => {
  const { c, observers, bitmap, missing } = imageFailureFixture();
  bitmap.eraseError = () => {};
  c.GamePlayer.install();
  observers[0].notify({ getEntries: () => [missing] });
  assert.equal(bitmap._loadingState, "error");
  assert.equal(bitmap.notifications, 0);
});

test("image failure handling requires MV, the plugin and HTTP status reporting", () => {
  for (const mode of ["MZ", "noPlugin", "noStatus"]) {
    const { c, observers } = imageFailureFixture(mode === "MZ" ? "MZ" : "MV");
    if (mode === "noPlugin") delete c.Bitmap.prototype.eraseError;
    if (mode === "noStatus") delete c.PerformanceResourceTiming;
    c.GamePlayer.install();
    assert.equal(observers.length, 0);
  }
});

test("image cache preloads from boot and event scripts use weak engine requests", () => {
  const { c } = runtime("MV");
  c.Imported = { Galv_ImageCache: true };
  const requests = [];
  let reserved = 0;
  const required = () => ++reserved;
  c.ImageManager = {
    requestBitmap: (...args) => requests.push(args),
    reserveSpecific: required,
  };
  c.Galv = {
    CACHE: {
      load(folder, name) {
        c.ImageManager.reserveSpecific(name, folder);
      },
      loadOnBoot() {
        this.load("pictures", "first");
      },
    },
  };
  const boot = c.Galv.CACHE.loadOnBoot;
  c.GamePlayer.install();
  c.Galv.CACHE.loadOnBoot();
  for (let i = 0; i < 2000; i++) c.Galv.CACHE.load("sequence", "frame" + i);
  c.Galv.CACHE.load("", "root");
  assert.equal(reserved, 0);
  assert.equal(requests.length, 2002);
  assert.deepEqual(requests[0], ["img/pictures/", "first", 0, false]);
  assert.deepEqual(requests.at(-1), ["img/", "root", 0, false]);
  assert.equal(c.Galv.CACHE.loadOnBoot, boot);
  assert.equal(c.ImageManager.reserveSpecific, required);
  const load = c.Galv.CACHE.load;
  c.GamePlayer.install();
  assert.equal(c.Galv.CACHE.load, load);
});

test("image preload adaptation requires the supported MV plugin and request queue", () => {
  for (const [engine, enabled, request] of [
    ["MZ", true, true],
    ["MV", false, true],
    ["MV", true, false],
  ]) {
    const { c } = runtime(engine),
      original = () => {};
    c.Imported = { Galv_ImageCache: enabled };
    c.Galv = { CACHE: { load: original } };
    c.ImageManager = request ? { requestBitmap() {} } : {};
    c.GamePlayer.install();
    assert.equal(c.Galv.CACHE.load, original);
  }
});

test("legacy MV music uses its working audio context without a touchscreen unlock", () => {
  const { c, listeners } = runtime("MV");
  c.WebAudio = { _context: null };
  c.AudioManager = {
    mobile: true,
    shouldUseHtml5Audio() {
      return this.mobile;
    },
  };
  listeners["window:load"]();
  assert.equal(c.AudioManager.shouldUseHtml5Audio(), true);
  c.WebAudio._context = {};
  assert.equal(c.AudioManager.shouldUseHtml5Audio(), false);
  const installed = c.AudioManager.shouldUseHtml5Audio;
  c.GamePlayer.install();
  assert.equal(c.AudioManager.shouldUseHtml5Audio, installed);
  c.WebAudio._context = null;
  c.AudioManager.mobile = false;
  assert.equal(c.AudioManager.shouldUseHtml5Audio(), false);
});

test("audio compatibility preserves other engines and unsupported audio runtimes", () => {
  for (const [engine, available] of [
    ["MZ", true],
    ["HTML5", true],
    ["MV", false],
  ]) {
    const { c } = runtime(engine);
    const original = () => true;
    c.AudioManager = { shouldUseHtml5Audio: original };
    if (available) c.WebAudio = { _context: {} };
    c.GamePlayer.install();
    assert.equal(c.AudioManager.shouldUseHtml5Audio, original);
  }
});

function iconFixture(engine = "MV", limit = 64) {
  const { c } = runtime(engine);
  class Bitmap {
    constructor(width, height) {
      this.width = width;
      this.height = height;
      this.ready = true;
      this.pixels = new Uint32Array(width * height);
    }
    isReady() {
      return this.ready;
    }
    clear() {
      this.pixels.fill(0);
    }
    blt(source, x, y, width, height, dx, dy) {
      for (let row = 0; row < height; row++)
        for (let col = 0; col < width; col++)
          this.pixels[(dy + row) * this.width + dx + col] =
            source.pixels[(y + row) * source.width + x + col];
    }
  }
  class StateIcon {
    constructor(bitmap) {
      this.bitmap = bitmap;
      this._iconIndex = 0;
    }
    setFrame(x, y, width, height) {
      this._frame = { x, y, width, height };
    }
    updateFrame() {
      this.setFrame(
        (this._iconIndex % 16) * 2,
        Math.floor(this._iconIndex / 16) * 2,
        2,
        2,
      );
      return "original";
    }
  }
  c.Bitmap = Bitmap;
  c.Sprite_StateIcon = StateIcon;
  c.Graphics = {
    _renderer: { gl: { MAX_TEXTURE_SIZE: 3379, getParameter: () => limit } },
  };
  const original = StateIcon.prototype.updateFrame;
  c.GamePlayer.install();
  return { c, Bitmap, StateIcon, original };
}

test("oversized state icon atlas keeps original pixels beyond the GPU limit", () => {
  const { c, Bitmap, StateIcon } = iconFixture();
  const atlas = new Bitmap(32, 66);
  atlas.pixels[64 * 32 + 2] = 0xff123456;
  atlas.pixels[65 * 32 + 3] = 0xffabcdef;
  const before = atlas.pixels.slice();
  const sprite = new StateIcon(atlas);
  sprite._iconIndex = 513;
  assert.equal(sprite.updateFrame(), "original");
  const tile = sprite.bitmap;
  assert.deepEqual([tile.width, tile.height], [2, 2]);
  assert.deepEqual([...tile.pixels], [0xff123456, 0, 0, 0xffabcdef]);
  assert.deepEqual(sprite._frame, { x: 0, y: 0, width: 2, height: 2 });
  sprite._iconIndex = 0;
  sprite.updateFrame();
  assert.equal(sprite.bitmap, tile);
  assert.ok(tile.pixels.every((p) => p === 0));
  assert.deepEqual(atlas.pixels, before);
  const installed = StateIcon.prototype.updateFrame;
  c.GamePlayer.install();
  assert.equal(StateIcon.prototype.updateFrame, installed);
});

test("icon cropping waits for loaded images and handles replacement atlases", () => {
  const { Bitmap, StateIcon } = iconFixture();
  const atlas = new Bitmap(32, 66);
  atlas.ready = false;
  const sprite = new StateIcon(atlas);
  sprite.updateFrame();
  assert.equal(sprite.bitmap, atlas);
  atlas.ready = true;
  sprite.updateFrame();
  assert.notEqual(sprite.bitmap, atlas);
  const replacement = new Bitmap(32, 66);
  replacement.pixels[0] = 0xff00ff00;
  sprite.bitmap = replacement;
  sprite.updateFrame();
  assert.equal(sprite.bitmap.pixels[0], 0xff00ff00);
  const small = new Bitmap(32, 32);
  sprite.bitmap = small;
  sprite._iconIndex = 17;
  sprite.updateFrame();
  assert.equal(sprite.bitmap, small);
  assert.deepEqual(sprite._frame, { x: 2, y: 2, width: 2, height: 2 });
  assert.equal(sprite._playerIconAtlas, null);
});

test("icon compatibility leaves supported sizes, canvas and other engines unchanged", () => {
  for (const engine of ["MZ", "HTML5"]) {
    const { StateIcon, original } = iconFixture(engine);
    assert.equal(StateIcon.prototype.updateFrame, original);
  }
  for (const mode of ["small", "canvas", "larger GPU"]) {
    const { c, Bitmap, StateIcon } = iconFixture(
      "MV",
      mode === "larger GPU" ? 128 : 64,
    );
    if (mode === "canvas") c.Graphics._renderer.gl = null;
    const atlas = new Bitmap(32, mode === "small" ? 32 : 66);
    const sprite = new StateIcon(atlas);
    sprite._iconIndex = 17;
    sprite.updateFrame();
    assert.equal(sprite.bitmap, atlas);
    assert.deepEqual(sprite._frame, { x: 2, y: 2, width: 2, height: 2 });
  }
});

function textureFixture(engine = "MV", version = "4.5.4", existing = []) {
  const { c } = runtime(engine);
  const canvases = [],
    draws = [],
    uploads = [];
  c.PIXI = { VERSION: version };
  c.document.createElement = (name) => {
    assert.equal(name, "canvas");
    const canvas = {
      width: 0,
      height: 0,
      getContext: () => ({ drawImage: (...args) => draws.push(args) }),
    };
    canvases.push(canvas);
    return canvas;
  };
  function manager(limit = 4096) {
    return {
      gl: { MAX_TEXTURE_SIZE: 3379, getParameter: () => limit },
      _managedTextures: existing,
      updateTexture(texture, location) {
        uploads.push({
          source: texture.source,
          width: texture.source?.width,
          height: texture.source?.height,
          location,
          logical: [texture.width, texture.height],
        });
        if (texture.fail) throw new Error("upload failed");
        return "uploaded";
      },
    };
  }
  const current = manager();
  c.Graphics = {
    _renderer: { textureManager: current },
    _createRenderer() {
      this._renderer = { textureManager: manager() };
    },
  };
  const original = current.updateTexture;
  c.GamePlayer.install();
  return { c, manager, current, original, canvases, draws, uploads };
}

test("large texture uploads fit the GPU while atlas geometry and sources remain intact", () => {
  const { current, canvases, draws, uploads } = textureFixture();
  const source = {
    width: 3000,
    height: 6000,
    naturalWidth: 3000,
    naturalHeight: 6000,
  };
  const texture = {
    source,
    hasLoaded: true,
    width: 3000,
    height: 6000,
    scaleMode: 1,
  };
  assert.equal(current.updateTexture(texture, 3), "uploaded");
  assert.deepEqual([uploads[0].width, uploads[0].height], [2048, 4096]);
  assert.equal(uploads[0].location, 3);
  assert.deepEqual(uploads[0].logical, [3000, 6000]);
  assert.equal(texture.source, source);
  assert.deepEqual(draws[0], [source, 0, 0, 2048, 4096]);
  assert.deepEqual([canvases[0].width, canvases[0].height], [1, 1]);
  texture.fail = true;
  assert.throws(() => current.updateTexture(texture), /upload failed/);
  assert.equal(texture.source, source);
  assert.equal(canvases.length, 1);
  assert.deepEqual([canvases[0].width, canvases[0].height], [1, 1]);
});

test("supported textures, pending images and render targets keep their upload path", () => {
  const { current, canvases, uploads } = textureFixture();
  const textures = [
    { source: { width: 4096, height: 4096 }, hasLoaded: true },
    { source: { width: 5000, height: 5000 }, hasLoaded: false },
    {
      source: { width: 5000, height: 5000 },
      hasLoaded: true,
      _glRenderTargets: {},
    },
    { source: null, hasLoaded: false },
  ];
  for (const texture of textures) current.updateTexture(texture);
  assert.equal(canvases.length, 0);
  assert.deepEqual(
    uploads.map((u) => u.source),
    textures.map((t) => t.source),
  );
});

test("texture adaptation handles existing bindings and renderer recreation once", () => {
  const events = [];
  const texture = {
    source: { width: 2000, height: 5000 },
    width: 2000,
    height: 5000,
    realWidth: 2000,
    realHeight: 5000,
    hasLoaded: true,
    off: (...args) => events.push(["off", ...args]),
    on: (...args) => events.push(["on", ...args]),
  };
  const { c, current, original, uploads, manager } = textureFixture(
    "MV",
    "4.5.4",
    [texture],
  );
  assert.equal(events[0][2], original);
  assert.equal(events[1][2], current.updateTexture);
  assert.equal(uploads[0].height, 4096);
  const wrapped = current.updateTexture;
  c.GamePlayer.install();
  assert.equal(current.updateTexture, wrapped);
  assert.equal(uploads.length, 1);
  c.Graphics._createRenderer();
  assert.equal(
    c.Graphics._renderer.textureManager.updateTexture._playerTextureLimit,
    true,
  );
  c.Graphics._renderer.textureManager = manager(8192);
  c.GamePlayer.install();
  const next = c.Graphics._renderer.textureManager;
  next.updateTexture(texture);
  assert.equal(uploads.at(-1).source, texture.source);
  assert.equal(uploads.at(-1).height, 5000);
});

test("texture upload adaptation is limited to the supported MV renderer", () => {
  for (const [engine, version] of [
    ["MZ", "5.3.12"],
    ["HTML5", "4.5.4"],
    ["MV", "5.3.12"],
  ]) {
    const { current, original } = textureFixture(engine, version);
    assert.equal(current.updateTexture, original);
  }
});

function resourceTextureFixture(
  engine = "MZ",
  version = "5.3.12",
  limit = 4096,
) {
  const { c } = runtime(engine);
  const uploads = [],
    draws = [],
    canvases = [];
  class ImageResource {
    constructor(source) {
      this.source = source;
    }
    upload(renderer, texture, gpu, source) {
      source = source || this.source;
      uploads.push({
        source,
        size: [source.width, source.height],
        logical: [texture.realWidth, texture.realHeight],
        subImage:
          gpu.width === texture.realWidth && gpu.height === texture.realHeight,
        alphaMode: texture.alphaMode,
      });
      if (texture.fail) throw new Error("upload failed");
      gpu.width = texture.realWidth;
      gpu.height = texture.realHeight;
      return true;
    }
  }
  c.PIXI = {
    VERSION: version,
    ALPHA_MODES: { NPM: 0, UNPACK: 1, PMA: 2 },
    resources: { BaseImageResource: ImageResource },
  };
  c.document.createElement = () => {
    const canvas = {
      width: 0,
      height: 0,
      getContext(type, options) {
        assert.equal(type, "2d");
        assert.equal(options.willReadFrequently, true);
        return { drawImage: (...args) => draws.push(args) };
      },
    };
    canvases.push(canvas);
    return canvas;
  };
  const renderer = {
    CONTEXT_UID: 3,
    gl: { TEXTURE_2D: 3553, MAX_TEXTURE_SIZE: 3379, getParameter: () => limit },
    texture: { managedTextures: [] },
  };
  c.Graphics = { app: { renderer } };
  const original = ImageResource.prototype.upload;
  function texture(width = 5000, height = 4800) {
    const source = {
      width,
      height,
      naturalWidth: width,
      naturalHeight: height,
    };
    return {
      resource: new ImageResource(source),
      realWidth: width,
      realHeight: height,
      width,
      height,
      target: 3553,
      scaleMode: 1,
      alphaMode: 1,
      _glTextures: { 3: { width, height, dirtyId: 0 } },
    };
  }
  return {
    c,
    renderer,
    ImageResource,
    original,
    uploads,
    draws,
    canvases,
    texture,
  };
}

test("MZ atlas uploads preserve geometry, alpha and sources within a bounded memory budget", () => {
  const { c, renderer, texture, uploads, draws, canvases } =
    resourceTextureFixture();
  c.GamePlayer.install();
  const t = texture();
  const source = t.resource.source,
    gpu = t._glTextures[3];
  assert.equal(t.resource.upload(renderer, t, gpu), true);
  assert.deepEqual(uploads[0].size, [2048, 1966]);
  assert.deepEqual(uploads[0].logical, [5000, 4800]);
  assert.equal(uploads[0].subImage, false);
  assert.equal(uploads[0].alphaMode, 1);
  assert.deepEqual([gpu.width, gpu.height], [2048, 1966]);
  assert.equal(t.resource.source, source);
  assert.deepEqual(draws[0], [source, 0, 0, 2048, 1966]);
  assert.deepEqual([canvases[0].width, canvases[0].height], [1, 1]);
  t.fail = true;
  assert.throws(() => t.resource.upload(renderer, t, gpu), /upload failed/);
  assert.equal(t.resource.source, source);
  assert.deepEqual([t.width, t.height], [5000, 4800]);
  assert.deepEqual([canvases[0].width, canvases[0].height], [1, 1]);
});

test("MZ repairs rejected atlas uploads once and handles new renderer contexts", () => {
  const { c, renderer, texture, ImageResource, uploads } =
    resourceTextureFixture();
  const large = texture(),
    small = texture(128, 128);
  const renderTarget = {
    realWidth: 5000,
    realHeight: 5000,
    resource: null,
    _glTextures: { 3: { dirtyId: 0 } },
  };
  renderer.texture.managedTextures.push(large, small, renderTarget);
  c.GamePlayer.install();
  assert.equal(large._glTextures[3].dirtyId, -1);
  assert.equal(small._glTextures[3].dirtyId, 0);
  assert.equal(renderTarget._glTextures[3].dirtyId, 0);
  const wrapped = ImageResource.prototype.upload;
  large._glTextures[3].dirtyId = 0;
  c.GamePlayer.install();
  assert.equal(ImageResource.prototype.upload, wrapped);
  assert.equal(large._glTextures[3].dirtyId, 0);
  const next = {
    gl: { TEXTURE_2D: 3553, MAX_TEXTURE_SIZE: 3379, getParameter: () => 1024 },
  };
  large.resource.upload(next, large, {});
  assert.deepEqual(uploads[0].size, [1024, 983]);
});

test("MZ resizes explicit bitmap sources and preserves supported resource upload paths", () => {
  const { c, renderer, texture, uploads, canvases } = resourceTextureFixture();
  c.GamePlayer.install();
  const t = texture(),
    bitmap = { width: 6000, height: 3000 };
  t.resource.upload(renderer, t, {}, bitmap);
  assert.deepEqual(uploads[0].size, [2048, 1024]);
  const small = texture(4096, 4096);
  small.resource.upload(renderer, small, small._glTextures[3]);
  assert.equal(uploads[1].source, small.resource.source);
  const cube = texture();
  cube.target = 34067;
  cube.resource.upload(renderer, cube, {});
  assert.equal(uploads[2].source, cube.resource.source);
  assert.equal(canvases.length, 1);
});

test("MZ canvas uploads retain premultiplied bitmap alpha semantics", () => {
  const { c, renderer, texture, uploads } = resourceTextureFixture();
  c.GamePlayer.install();
  const t = texture();
  t.alphaMode = 2;
  const bitmap = { width: 6000, height: 3000 };
  t.resource.upload(renderer, t, {}, bitmap);
  assert.equal(uploads[0].alphaMode, 1);
  assert.equal(t.alphaMode, 2);
  t.fail = true;
  assert.throws(
    () => t.resource.upload(renderer, t, {}, bitmap),
    /upload failed/,
  );
  assert.equal(t.alphaMode, 2);
});

test("resource texture adaptation only applies to the supported MZ renderer", () => {
  for (const [engine, version] of [
    ["MV", "5.3.12"],
    ["HTML5", "5.3.12"],
    ["MZ", "4.5.4"],
    ["MZ", "6.5.0"],
  ]) {
    const { c, ImageResource, original } = resourceTextureFixture(
      engine,
      version,
    );
    c.GamePlayer.install();
    assert.equal(ImageResource.prototype.upload, original);
  }
});

function messagePaletteFixture(
  engine = "MV",
  enabled = true,
  configured = "19",
) {
  const { c } = runtime(engine);
  c.$plugins = [{ name: "messageColor", status: enabled }];
  c.PluginManager.parameters = (name) =>
    name.toLowerCase() === "messagecolor" ? { "Color Number": configured } : {};
  class BaseWindow {
    textColor(index) {
      if (!Number.isFinite(Number(index)))
        throw new TypeError("Invalid pixel coordinate");
      return "palette:" + index;
    }
    changeTextColor(color) {
      this.color = color;
    }
  }
  class MessageWindow extends BaseWindow {
    resetTextColor(value) {
      const color = Number(
        c.PluginManager.parameters("MessageColorPlugin")["Color Number"],
      );
      this.changeTextColor(this.textColor(color));
      return value;
    }
  }
  c.Window_Message = MessageWindow;
  return { c, BaseWindow, MessageWindow };
}

test("renamed message color plugin uses its configured palette entry without invalid pixel reads", () => {
  const { c, BaseWindow, MessageWindow } = messagePaletteFixture();
  const window = new MessageWindow();
  assert.throws(() => window.resetTextColor(), /Invalid pixel coordinate/);
  c.GamePlayer.install();
  assert.equal(window.resetTextColor("result"), "result");
  assert.equal(window.color, "palette:19");
  assert.equal(Object.hasOwn(window, "textColor"), false);
  assert.throws(
    () => new BaseWindow().textColor(NaN),
    /Invalid pixel coordinate/,
  );
  assert.throws(() => window.textColor(NaN), /Invalid pixel coordinate/);
  const wrapped = MessageWindow.prototype.resetTextColor;
  c.GamePlayer.install();
  assert.equal(MessageWindow.prototype.resetTextColor, wrapped);
});

test("message palette repair preserves valid indices, custom samplers and reset errors", () => {
  const { c, MessageWindow } = messagePaletteFixture();
  const sampled = [];
  MessageWindow.prototype.resetTextColor = function () {
    this.textColor("4", "extra");
    this.textColor(Infinity);
    throw new Error("reset failed");
  };
  const window = new MessageWindow();
  Object.defineProperty(window, "textColor", {
    configurable: true,
    enumerable: true,
    writable: false,
    value: function (...args) {
      assert.equal(this, window);
      sampled.push(args);
    },
  });
  const descriptor = Object.getOwnPropertyDescriptor(window, "textColor");
  c.GamePlayer.install();
  assert.throws(() => window.resetTextColor(), /reset failed/);
  assert.deepEqual(sampled, [["4", "extra"], [19]]);
  assert.deepEqual(
    Object.getOwnPropertyDescriptor(window, "textColor"),
    descriptor,
  );
});

test("invalid configured message colors fall back to the default palette entry", () => {
  for (const value of [undefined, "NaN", "Infinity", "-1", "32", "1.5"]) {
    const { c, MessageWindow } = messagePaletteFixture("MV", true, value);
    // Explicit undefined uses the helper default, so clear the parameter independently.
    if (value === undefined) c.PluginManager.parameters = () => ({});
    c.GamePlayer.install();
    const window = new MessageWindow();
    window.resetTextColor();
    assert.equal(window.color, "palette:0");
  }
});

test("message palette repair leaves disabled plugins and other engines unchanged", () => {
  for (const [engine, enabled] of [
    ["MV", false],
    ["MZ", true],
    ["HTML5", true],
  ]) {
    const { c, MessageWindow } = messagePaletteFixture(engine, enabled);
    const reset = MessageWindow.prototype.resetTextColor;
    c.GamePlayer.install();
    assert.equal(MessageWindow.prototype.resetTextColor, reset);
  }
});

test("late message plugin overrides are repaired before the next scene creates its windows", () => {
  const { c, MessageWindow } = messagePaletteFixture();
  c.SceneManager = {
    updateMain() {
      const window = new MessageWindow();
      window.resetTextColor();
      return window;
    },
  };
  c.GamePlayer.install();
  MessageWindow.prototype.resetTextColor = function () {
    this.changeTextColor(this.textColor(NaN));
  };
  c.SceneManager._nextScene = {};
  const window = c.SceneManager.updateMain();
  assert.equal(window.color, "palette:19");
  assert.equal(Object.hasOwn(window, "textColor"), false);
});

function namePaletteFixture(engine = "MV", enabled = true) {
  const { c } = runtime(engine);
  const samples = [];
  class NameWindow {
    constructor(...args) {
      this.initialize(...args);
    }
    initialize(parent, result) {
      this.parent = parent;
      this.resetTextColor();
      this._colorIndex = 0;
      return result;
    }
    resetTextColor() {
      if (!Number.isFinite(this._colorIndex))
        throw new TypeError("Invalid pixel coordinate");
      samples.push(this._colorIndex);
    }
  }
  c.MPP = { Window_MessageName: NameWindow };
  c.$plugins = [{ name: "MPP_MessageEX", status: enabled }];
  return { c, NameWindow, samples };
}

test("message name windows have a palette color before base construction", () => {
  const { c, NameWindow, samples } = namePaletteFixture();
  assert.throws(() => new NameWindow(), /Invalid pixel coordinate/);
  c.GamePlayer.install();
  const parent = {};
  const window = new NameWindow(parent);
  assert.equal(window.parent, parent);
  assert.deepEqual(samples, [0]);
  window._colorIndex = 12;
  window.resetTextColor();
  assert.deepEqual(samples, [0, 12]);
  assert.equal(window.initialize(parent, "result"), "result");
  assert.deepEqual(samples, [0, 12, 12]);
  const wrapped = NameWindow.prototype.initialize;
  c.GamePlayer.install();
  assert.equal(NameWindow.prototype.initialize, wrapped);
});

test("name palette initialization leaves other engines and disabled plugins unchanged", () => {
  for (const [engine, enabled] of [
    ["MV", false],
    ["MZ", true],
    ["HTML5", true],
  ]) {
    const { c, NameWindow } = namePaletteFixture(engine, enabled);
    const original = NameWindow.prototype.initialize;
    c.GamePlayer.install();
    assert.equal(NameWindow.prototype.initialize, original);
  }
});

test("name palette initialization preserves explicit invalid colors and errors", () => {
  const { c, NameWindow, samples } = namePaletteFixture();
  c.GamePlayer.install();
  const window = new NameWindow();
  for (const color of [NaN, Infinity, null]) {
    window._colorIndex = color;
    assert.throws(() => window.initialize(), /Invalid pixel coordinate/);
    assert.equal(window._colorIndex, color);
  }
  assert.deepEqual(samples, [0]);
  NameWindow.prototype.initialize = function () {
    throw new Error("constructor failed");
  };
  c.GamePlayer.install();
  assert.throws(() => new NameWindow(), /constructor failed/);
});

test("late name window overrides are repaired before scene construction", () => {
  const { c, NameWindow, samples } = namePaletteFixture();
  c.SceneManager = {
    updateMain() {
      return new NameWindow();
    },
  };
  c.GamePlayer.install();
  NameWindow.prototype.initialize = function () {
    this.resetTextColor();
  };
  c.SceneManager._nextScene = {};
  c.SceneManager.updateMain();
  assert.deepEqual(samples, [0]);
});

function battlePluginFixture(
  engine = "MV",
  gauges = true,
  reinforcements = true,
) {
  const { c } = runtime(engine);
  c.Imported = { MOG_HPGauge: gauges, EnemyReinforcements: reinforcements };
  c.Moghunter = { hpgauge_actors: "false", hpgauge_enemies: "true" };
  let cleared = 0;
  function battler(actor, hidden = false) {
    return {
      hp: 87,
      mp: 12,
      states: [4],
      notesRead: 0,
      isActor: () => actor,
      checkHPGaugeNotes() {
        this.notesRead++;
        this._ehpgauge[1] = 7;
        if (hidden) this._ehpgauge[0] = false;
      },
    };
  }
  const actor = battler(true),
    reserve = battler(true),
    enemy = battler(false),
    hidden = battler(false, true);
  c.$gameActors = { _data: [null, actor, reserve] };
  c.$gameTroop = {
    members: () => [enemy, hidden],
    clearReinforcements() {
      cleared++;
      this._newEnemies = [];
    },
  };
  c.$gameTemp = {};
  c.$gameSystem = {};
  return { c, actor, reserve, enemy, hidden, cleared: () => cleared };
}

test("battle plugins initialize old-save fields without changing battler progress", () => {
  const { c, actor, reserve, enemy, hidden, cleared } = battlePluginFixture();
  c.GamePlayer.install();
  assert.deepEqual(Array.from(c.$gameTemp._hpGauge), [true, false]);
  assert.equal(c.$gameSystem._hpGaugeEDef.length, 0);
  assert.equal(c.$gameTroop._newEnemies.length, 0);
  assert.equal(cleared(), 1);
  assert.equal(actor._ehpgauge[0], false);
  assert.equal(reserve._ehpgauge[0], false);
  assert.equal(enemy._ehpgauge[0], true);
  assert.equal(hidden._ehpgauge[0], false);
  for (const b of [actor, reserve, enemy, hidden]) {
    assert.equal(b._ehpgauge[1], 7);
    assert.deepEqual([b.hp, b.mp, b.states], [87, 12, [4]]);
    assert.equal(b.notesRead, 1);
  }
});

test("battle plugin state repair preserves existing flags, history and reinforcement queues", () => {
  const { c, actor, enemy, cleared } = battlePluginFixture();
  const flags = [false, true],
    history = [false, true],
    queued = [{ pending: true }],
    gauge = [true, 22, -9, true, true];
  c.$gameTemp._hpGauge = flags;
  c.$gameSystem._hpGaugeEDef = history;
  c.$gameTroop._newEnemies = queued;
  actor._ehpgauge = gauge;
  c.GamePlayer.install();
  const enemyGauge = enemy._ehpgauge;
  c.GamePlayer.install();
  assert.equal(c.$gameTemp._hpGauge, flags);
  assert.equal(c.$gameSystem._hpGaugeEDef, history);
  assert.equal(c.$gameTroop._newEnemies, queued);
  assert.equal(actor._ehpgauge, gauge);
  assert.equal(enemy._ehpgauge, enemyGauge);
  assert.equal(actor.notesRead, 0);
  assert.equal(enemy.notesRead, 1);
  assert.equal(cleared(), 0);
});

test("battle state adaptation requires the enabled MV plugins", () => {
  for (const [engine, gauges, reinforcements] of [
    ["MZ", true, true],
    ["HTML5", true, true],
    ["MV", false, false],
  ]) {
    const { c, actor, cleared } = battlePluginFixture(
      engine,
      gauges,
      reinforcements,
    );
    c.GamePlayer.install();
    assert.equal(actor._ehpgauge, undefined);
    assert.equal(c.$gameSystem._hpGaugeEDef, undefined);
    assert.equal(c.$gameTroop._newEnemies, undefined);
    assert.equal(cleared(), 0);
  }
  const { c, actor } = battlePluginFixture("MV", false, true);
  c.GamePlayer.install();
  assert.equal(c.$gameTroop._newEnemies.length, 0);
  assert.equal(actor._ehpgauge, undefined);
});

test("restored battle fields are ready before the next scene creates its gauges", () => {
  const { c, actor, enemy } = battlePluginFixture();
  c.SceneManager = {
    updateMain() {
      return [
        actor._ehpgauge[0],
        enemy._ehpgauge[0],
        c.$gameSystem._hpGaugeEDef.length,
      ];
    },
  };
  c.GamePlayer.install();
  delete actor._ehpgauge;
  delete enemy._ehpgauge;
  c.$gameSystem = {};
  c.SceneManager._nextScene = {};
  assert.deepEqual(c.SceneManager.updateMain(), [false, true, 0]);
});

function pictureFixture(enabled = true) {
  const { c } = runtime("MV");
  c.$plugins = [{ name: "PicturePointColor", status: enabled }];
  const samples = [];
  const bitmap = {
    width: 100,
    height: 50,
    ready: true,
    isReady() {
      return this.ready;
    },
    getPixel(x, y) {
      samples.push([x, y]);
      return "#abcdef";
    },
  };
  c.Sprite_Picture = function () {
    this.bitmap = bitmap;
  };
  c.Game_Screen = function () {};
  const original = (c.Game_Screen.prototype._getPicturePointColor = () =>
    "original");
  const picture = {
    x: () => 10,
    y: () => 20,
    scaleX: () => 200,
    scaleY: () => 100,
    origin: () => 0,
  };
  c.Game_Screen.prototype.picture = () => picture;
  c.TouchInput = { x: 30, y: 30 };
  c.GamePlayer.install();
  return { c, screen: new c.Game_Screen(), original, bitmap, picture, samples };
}

test("picture color sampling waits for image dimensions and rejects invalid points", () => {
  const { c, screen, bitmap, picture, samples } = pictureFixture();
  bitmap.ready = false;
  assert.equal(screen._getPicturePointColor(1), -1);
  bitmap.ready = true;
  bitmap.width = 0;
  assert.equal(screen._getPicturePointColor(1), -1);
  bitmap.width = 100;
  c.TouchInput.x = NaN;
  assert.equal(screen._getPicturePointColor(1), -1);
  c.TouchInput.x = 210;
  assert.equal(screen._getPicturePointColor(1), -1);
  c.TouchInput.x = 30;
  picture.scaleX = () => 0;
  assert.equal(screen._getPicturePointColor(1), -1);
  assert.equal(samples.length, 0);
});

test("picture color sampling preserves scaled and centered coordinates", () => {
  const { c, screen, picture, samples } = pictureFixture();
  assert.equal(screen._getPicturePointColor(1), "#abcdef");
  assert.deepEqual(samples.pop(), [10, 10]);
  picture.origin = () => 1;
  assert.equal(screen._getPicturePointColor(1), "#abcdef");
  assert.deepEqual(samples.pop(), [60, 35]);
  picture.scaleX = () => -200;
  assert.equal(screen._getPicturePointColor(1), "#abcdef");
  assert.deepEqual(samples.pop(), [40, 35]);
  const installed = c.Game_Screen.prototype._getPicturePointColor;
  c.GamePlayer.install();
  assert.equal(c.Game_Screen.prototype._getPicturePointColor, installed);
  const inactive = pictureFixture(false);
  assert.equal(inactive.screen._getPicturePointColor, inactive.original);
});
