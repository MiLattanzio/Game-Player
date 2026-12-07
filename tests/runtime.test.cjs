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
      assert.throws(action, /Nome salvataggio/);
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
