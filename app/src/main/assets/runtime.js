(function () {
  "use strict";
  const t = window.PlayerI18n.t;
  const held = new Map();
  const keyNames = new Map(
    window.PlayerKeyboard.map((key) => [key.keyCode, key]),
  );
  const locks = { CapsLock: false, NumLock: true, ScrollLock: false };
  function emit(code, down) {
    const names = keyNames.get(code);
    if (!names) return;
    if (down && Object.hasOwn(locks, names.key))
      locks[names.key] = !locks[names.key];
    const pressed = new Set(held.values());
    const shift = pressed.has(16);
    let value = names.key;
    if (code >= 65 && code <= 90)
      value = shift !== locks.CapsLock ? names.shift : names.key;
    else if (shift && names.shift) value = names.shift;
    const modifiers = {
      Shift: shift,
      Control: pressed.has(17),
      Alt: pressed.has(18),
      Meta: pressed.has(91),
      ...locks,
    };
    const event = new KeyboardEvent(down ? "keydown" : "keyup", {
      key: value,
      code: names.code,
      location: names.location || 0,
      bubbles: true,
      cancelable: true,
      shiftKey: modifiers.Shift,
      ctrlKey: modifiers.Control,
      altKey: modifiers.Alt,
      metaKey: modifiers.Meta,
    });
    Object.defineProperty(event, "keyCode", { get: () => code });
    Object.defineProperty(event, "which", { get: () => code });
    Object.defineProperty(event, "getModifierState", {
      value: (name) => !!modifiers[name],
    });
    (document.activeElement || document.body || document).dispatchEvent(event);
  }
  function key(source, code, down) {
    if (down) {
      if (!keyNames.has(code) || held.has(source)) return;
      const already = Array.from(held.values()).includes(code);
      held.set(source, code);
      if (!already) emit(code, true);
    } else {
      const old = held.get(source);
      held.delete(source);
      if (old && !Array.from(held.values()).includes(old)) emit(old, false);
    }
  }
  function release() {
    for (const [source, code] of held) key(source, code, false);
    if (window.Input) Input.clear();
  }
  function call(method, ...args) {
    const result = JSON.parse(window.NativeSaves[method](...args));
    if (!result.ok) throw new Error(result.error || t("save_error"));
    return result.value;
  }
  function mvName(id) {
    let name;
    if (typeof StorageManager.localFilePath === "function") {
      const storage = StorageManager;
      const directory = Object.getOwnPropertyDescriptor(
        storage,
        "localFileDirectoryPath",
      );
      // Plugin resolvers can access the singleton directly as well as through this.
      Object.defineProperty(storage, "localFileDirectoryPath", {
        value: () => "",
        writable: true,
        configurable: directory ? directory.configurable : true,
        enumerable: directory ? directory.enumerable : true,
      });
      try {
        name = storage.localFilePath(id);
      } finally {
        if (directory)
          Object.defineProperty(storage, "localFileDirectoryPath", directory);
        else delete storage.localFileDirectoryPath;
      }
    } else {
      name =
        (Number(id) < 0
          ? "config"
          : Number(id) === 0
            ? "global"
            : "file" + id) + ".rpgsave";
    }
    if (
      typeof name !== "string" ||
      !/^[A-Za-z0-9_-]{1,100}\.(rpgsave|rmmzsave|json)$/.test(name)
    )
      throw new Error(t("plugin_save_name"));
    return name;
  }
  let commonStorageInstalled = false;
  function installCommonStorage() {
    if (
      commonStorageInstalled ||
      !window.PluginManager ||
      !window.Storage ||
      !window.LZString
    )
      return;
    const parameters = PluginManager.parameters("CommonSave");
    const enabled =
      Array.isArray(window.$plugins) &&
      $plugins.some(
        (plugin) => plugin.status && /^CommonSave$/i.test(plugin.name),
      );
    if (
      !enabled &&
      !Object.prototype.hasOwnProperty.call(parameters, "SaveKey")
    )
      return;
    const key = String(parameters.SaveKey || "oppai");
    if (!/^[A-Za-z0-9_-]{1,100}$/.test(key)) return;
    const filename = key + ".rpgsave";
    const local = window.localStorage;
    const prototype = Storage.prototype;
    const get = prototype.getItem;
    const set = prototype.setItem;
    const remove = prototype.removeItem;
    const existing = call("read", filename);
    const legacy = get.call(local, key);
    if (existing === null && legacy !== null) {
      // Move browser-only plugin progress into the same backed-up archive as other saves.
      JSON.parse(LZString.decompressFromBase64(legacy));
      call("write", filename, legacy);
    }
    prototype.getItem = function (name) {
      if (this !== local || String(name) !== key) return get.call(this, name);
      const value = call("read", filename);
      // This plugin parses even a missing value; supply its empty initial object.
      return value === null ? LZString.compressToBase64("{}") : value;
    };
    prototype.setItem = function (name, value) {
      if (this !== local || String(name) !== key)
        return set.call(this, name, value);
      call("write", filename, String(value));
    };
    prototype.removeItem = function (name) {
      if (this !== local || String(name) !== key)
        return remove.call(this, name);
      call("remove", filename);
      remove.call(local, key);
    };
    commonStorageInstalled = true;
  }
  function installAnimationLoading() {
    if (
      !window.Utils ||
      Utils.RPGMAKER_NAME !== "MV" ||
      !window.Imported ||
      !Imported.Drill_CoreOfActionSequence
    )
      return;
    const prototype = window.Game_Temp && Game_Temp.prototype;
    if (
      prototype &&
      typeof prototype.drill_COAS_preloadInit === "function" &&
      !prototype.drill_COAS_preloadInit._playerOnDemand &&
      typeof Utils.generateRuntimeId === "function"
    ) {
      // Avoid reserving every animation at boot; the renderer requests the current frame.
      const onDemand = function () {
        this._drill_COAS_cacheId = Utils.generateRuntimeId();
        this._drill_COAS_preloadTank = [];
      };
      onDemand._playerOnDemand = true;
      prototype.drill_COAS_preloadInit = onDemand;
    }
    const decorator = window.Drill_COAS_SpriteDecorator?.prototype;
    if (
      !decorator ||
      typeof decorator.drill_initSprite !== "function" ||
      typeof decorator.drill_COAS_isAllBitmapReady !== "function" ||
      typeof decorator.drill_COAS_updateParentBitmap !== "function" ||
      decorator.drill_initSprite._playerOnDemand
    )
      return;
    // A restored sprite also preloads every state and action, independently of the boot reservation.
    const initialize = function () {
      this._drill_COAS_stateBitmap = [];
      this._drill_COAS_actBitmap = [];
    };
    const update = decorator.drill_COAS_updateParentBitmap;
    decorator.drill_COAS_updateParentBitmap = function () {
      const controller = this._drill_controller;
      if (controller?._drill_data?.visible && controller._drill_curBitmapName) {
        const bitmap = ImageManager.loadBitmap(
          controller._drill_curBitmapPath,
          controller._drill_curBitmapName,
          controller._drill_curBitmapTint,
          controller._drill_curBitmapSmooth,
        );
        // Retain the last decoded frame while its replacement loads, avoiding blank flashes.
        if (!bitmap.isReady()) return;
      }
      return update.apply(this, arguments);
    };
    initialize._playerOnDemand = true;
    decorator.drill_initSprite = initialize;
  }
  let missingImageObserver;
  function installMissingImageHandling() {
    if (
      missingImageObserver ||
      window.Utils?.RPGMAKER_NAME !== "MV" ||
      typeof window.Bitmap?.prototype?.eraseError !== "function" ||
      typeof window.PerformanceObserver !== "function" ||
      !window.PerformanceResourceTiming ||
      !("responseStatus" in PerformanceResourceTiming.prototype)
    )
      return;
    // MV can leave a bitmap pending after a 404 without notifying the game's
    // missing-image plugin. Only forward failures for the exact local image.
    missingImageObserver = new PerformanceObserver((list) => {
      const missing = new Set();
      for (const entry of list.getEntries()) {
        if (
          entry.responseStatus !== 404 ||
          entry.initiatorType !== "xmlhttprequest"
        )
          continue;
        const url = new URL(entry.name);
        if (
          url.origin !== location.origin ||
          !url.pathname.endsWith(".rpgmvp")
        )
          continue;
        url.pathname = url.pathname.replace(/\.rpgmvp$/, ".png");
        missing.add(url.href);
      }
      if (!missing.size) return;
      const items = window.ImageManager?._imageCache?._items;
      for (const { bitmap } of Object.values(items || {})) {
        if (
          bitmap?._loadingState !== "decrypting" ||
          !bitmap._image ||
          bitmap._image.src ||
          !bitmap._url ||
          typeof bitmap._onError !== "function" ||
          typeof bitmap.eraseError !== "function" ||
          typeof bitmap.isReady !== "function" ||
          typeof bitmap._callLoadListeners !== "function" ||
          !missing.has(new URL(bitmap._url, document.baseURI).href)
        )
          continue;
        bitmap._onError();
        if (bitmap.isReady()) bitmap._callLoadListeners();
      }
    });
    missingImageObserver.observe({ type: "resource", buffered: true });
  }
  function installImagePreloading() {
    const cache = window.Galv?.CACHE;
    if (
      !window.Utils ||
      Utils.RPGMAKER_NAME !== "MV" ||
      !window.Imported?.Galv_ImageCache ||
      !cache ||
      typeof cache.load !== "function" ||
      cache.load._playerQueuedPreload ||
      typeof window.ImageManager?.requestBitmap !== "function"
    )
      return;
    // Both boot lists and event scripts use this helper. Queue weak requests instead of permanent reservations.
    const preload = function (folder, filename) {
      ImageManager.requestBitmap(
        "img/" + (folder ? folder + "/" : ""),
        filename,
        0,
        false,
      );
    };
    preload._playerQueuedPreload = true;
    cache.load = preload;
  }
  function installAudioPlayback() {
    if (
      !window.Utils ||
      Utils.RPGMAKER_NAME !== "MV" ||
      !window.AudioManager ||
      !window.WebAudio ||
      typeof AudioManager.shouldUseHtml5Audio !== "function" ||
      AudioManager.shouldUseHtml5Audio._playerWebAudio
    )
      return;
    const original = AudioManager.shouldUseHtml5Audio;
    const useHtml5 = function () {
      // Old mobile BGM playback waits for touch; the engine's working audio context also supports controllers.
      return WebAudio._context ? false : original.apply(this, arguments);
    };
    useHtml5._playerWebAudio = true;
    AudioManager.shouldUseHtml5Audio = useHtml5;
  }
  function installStateIcons() {
    const prototype = window.Sprite_StateIcon && Sprite_StateIcon.prototype;
    if (
      !window.Utils ||
      Utils.RPGMAKER_NAME !== "MV" ||
      !prototype ||
      typeof prototype.updateFrame !== "function" ||
      prototype.updateFrame._playerIconTiles
    )
      return;
    const original = prototype.updateFrame;
    const limits = new WeakMap();
    const updateFrame = function () {
      const result = original.apply(this, arguments);
      const atlas =
        this.bitmap === this._playerIconTile
          ? this._playerIconAtlas
          : this.bitmap;
      const gl = window.Graphics && Graphics._renderer && Graphics._renderer.gl;
      if (!atlas || !atlas.isReady()) return result;
      if (gl && !limits.has(gl))
        limits.set(gl, gl.getParameter(gl.MAX_TEXTURE_SIZE));
      const limit = gl && limits.get(gl);
      if (!limit || (atlas.width <= limit && atlas.height <= limit)) {
        if (this.bitmap === this._playerIconTile) this.bitmap = atlas;
        this._playerIconAtlas = null;
        this._playerIconTile = null;
        return result;
      }
      // Upload only the current icon when the full atlas exceeds the device's texture limit.
      const { x, y, width, height } = this._frame;
      if (!(width > 0 && height > 0 && width <= limit && height <= limit))
        return result;
      let tile = this._playerIconTile;
      if (!tile || tile.width !== width || tile.height !== height) {
        tile = new Bitmap(width, height);
        this._playerIconTile = tile;
      }
      tile.clear();
      tile.blt(atlas, x, y, width, height, 0, 0);
      this._playerIconAtlas = atlas;
      this.bitmap = tile;
      this.setFrame(0, 0, width, height);
      return result;
    };
    updateFrame._playerIconTiles = true;
    prototype.updateFrame = updateFrame;
  }
  function resetFrameTime(scene) {
    if (typeof scene._getTimeInMsWithoutMobileSafari === "function")
      scene._currentTime = scene._getTimeInMsWithoutMobileSafari();
    scene._accumulator = 0;
  }
  function adaptTextureManager(renderer) {
    const manager = renderer && renderer.textureManager;
    if (
      !manager ||
      !manager.gl ||
      typeof manager.updateTexture !== "function" ||
      manager.updateTexture._playerTextureLimit
    )
      return;
    const limit = manager.gl.getParameter(manager.gl.MAX_TEXTURE_SIZE);
    if (!(limit > 0)) return;
    const original = manager.updateTexture;
    let canvas;
    const updateTexture = function (texture) {
      const source = texture.source;
      const width =
        source && (source.naturalWidth || source.videoWidth || source.width);
      const height =
        source && (source.naturalHeight || source.videoHeight || source.height);
      if (
        !texture.hasLoaded ||
        texture._glRenderTargets ||
        !width ||
        !height ||
        (width <= limit && height <= limit)
      )
        return original.apply(this, arguments);
      if (!canvas) canvas = document.createElement("canvas");
      const scale = Math.min(limit / width, limit / height);
      canvas.width = Math.max(1, Math.floor(width * scale));
      canvas.height = Math.max(1, Math.floor(height * scale));
      const context = canvas.getContext("2d");
      context.imageSmoothingEnabled = texture.scaleMode !== 0;
      context.drawImage(source, 0, 0, canvas.width, canvas.height);
      // Keep logical atlas dimensions and UV coordinates; resize only the GPU upload.
      texture.source = canvas;
      try {
        return original.apply(this, arguments);
      } finally {
        texture.source = source;
        canvas.width = 1;
        canvas.height = 1;
      }
    };
    updateTexture._playerTextureLimit = true;
    manager.updateTexture = updateTexture;
    for (const texture of (manager._managedTextures || []).slice()) {
      texture.off("update", original, manager);
      texture.on("update", updateTexture, manager);
      if (texture.realWidth > limit || texture.realHeight > limit)
        updateTexture.call(manager, texture);
    }
  }
  function installResourceTextureUploads() {
    const prototype = window.PIXI?.resources?.BaseImageResource?.prototype;
    if (
      !prototype ||
      typeof prototype.upload !== "function" ||
      prototype.upload._playerTextureLimit
    )
      return;
    const original = prototype.upload;
    const limits = new WeakMap();
    let canvas;
    const upload = function (renderer, texture, gpuTexture, source) {
      source = source || this.source;
      const gl = renderer?.gl;
      const width =
        source && (source.naturalWidth || source.videoWidth || source.width);
      const height =
        source && (source.naturalHeight || source.videoHeight || source.height);
      if (!gl || texture.target !== gl.TEXTURE_2D || !width || !height)
        return original.apply(this, arguments);
      if (!limits.has(gl)) limits.set(gl, gl.getParameter(gl.MAX_TEXTURE_SIZE));
      const limit = limits.get(gl);
      if (!(limit > 0) || (width <= limit && height <= limit))
        return original.apply(this, arguments);
      if (!canvas) canvas = document.createElement("canvas");
      // Large models can have many atlas pages; bound each upload to 16 MiB of RGBA.
      const uploadLimit = Math.min(limit, 2048);
      const scale = Math.min(uploadLimit / width, uploadLimit / height);
      canvas.width = Math.max(1, Math.floor(width * scale));
      canvas.height = Math.max(1, Math.floor(height * scale));
      const alphaMode = texture.alphaMode;
      try {
        // Resample on the CPU so the oversized source does not need another GPU texture.
        const context = canvas.getContext("2d", { willReadFrequently: true });
        context.imageSmoothingEnabled = texture.scaleMode !== 0;
        context.drawImage(source, 0, 0, canvas.width, canvas.height);
        // A rejected upload may already have recorded the oversized dimensions.
        // Force allocation, keeping atlas geometry and UVs at their original size.
        gpuTexture.width = -1;
        gpuTexture.height = -1;
        const args = Array.from(arguments);
        args[3] = canvas;
        // A canvas needs unpack premultiplication even when an ImageBitmap already supplied it.
        if (alphaMode === PIXI.ALPHA_MODES?.PMA)
          texture.alphaMode = PIXI.ALPHA_MODES.UNPACK;
        const result = original.apply(this, args);
        if (result) {
          gpuTexture.width = canvas.width;
          gpuTexture.height = canvas.height;
        }
        return result;
      } finally {
        texture.alphaMode = alphaMode;
        canvas.width = 1;
        canvas.height = 1;
      }
    };
    upload._playerTextureLimit = true;
    prototype.upload = upload;
    const renderer = Graphics.app?.renderer;
    const gl = renderer?.gl;
    if (!gl) return;
    const limit = gl.getParameter(gl.MAX_TEXTURE_SIZE);
    for (const texture of renderer.texture?.managedTextures || []) {
      if (
        texture.resource instanceof PIXI.resources.BaseImageResource &&
        (texture.realWidth > limit || texture.realHeight > limit)
      ) {
        const gpuTexture = texture._glTextures[renderer.CONTEXT_UID];
        if (gpuTexture) gpuTexture.dirtyId = -1;
      }
    }
  }
  function installTextureUploads() {
    if (!window.Utils || !window.PIXI || !window.Graphics) return;
    if (Utils.RPGMAKER_NAME === "MZ" && /^5\./.test(PIXI.VERSION)) {
      installResourceTextureUploads();
      return;
    }
    if (Utils.RPGMAKER_NAME !== "MV" || !/^4\./.test(PIXI.VERSION)) return;
    const create = Graphics._createRenderer;
    if (typeof create === "function" && !create._playerTextureLimit) {
      const createRenderer = function () {
        const result = create.apply(this, arguments);
        adaptTextureManager(this._renderer);
        return result;
      };
      createRenderer._playerTextureLimit = true;
      Graphics._createRenderer = createRenderer;
    }
    adaptTextureManager(Graphics._renderer);
  }
  function installPictureSampling() {
    const prototype = window.Game_Screen && Game_Screen.prototype;
    if (
      !window.Utils ||
      Utils.RPGMAKER_NAME !== "MV" ||
      !prototype ||
      typeof prototype._getPicturePointColor !== "function" ||
      prototype._getPicturePointColor._playerReadyPicture ||
      !Array.isArray(window.$plugins) ||
      !$plugins.some((p) => p.status && p.name === "PicturePointColor")
    )
      return;
    const getColor = function (id) {
      const picture = this.picture(id);
      if (!picture) return -1;
      const bitmap = new Sprite_Picture(id).bitmap;
      if (!bitmap || !bitmap.isReady() || !bitmap.width || !bitmap.height)
        return -1;
      const scaleX = picture.scaleX() / 100;
      const scaleY = picture.scaleY() / 100;
      const centered = picture.origin() === 1;
      const x =
        (TouchInput.x - picture.x()) / scaleX +
        (centered ? bitmap.width / 2 : 0);
      const y =
        (TouchInput.y - picture.y()) / scaleY +
        (centered ? bitmap.height / 2 : 0);
      if (
        !Number.isFinite(x) ||
        !Number.isFinite(y) ||
        x < 0 ||
        y < 0 ||
        x >= bitmap.width ||
        y >= bitmap.height
      )
        return -1;
      return bitmap.getPixel(x, y);
    };
    getColor._playerReadyPicture = true;
    prototype._getPicturePointColor = getColor;
  }
  function installMessagePalette() {
    const prototype = window.Window_Message?.prototype;
    if (
      window.Utils?.RPGMAKER_NAME !== "MV" ||
      !prototype ||
      typeof prototype.resetTextColor !== "function" ||
      prototype.resetTextColor._playerMessagePalette ||
      !window.PluginManager ||
      !Array.isArray(window.$plugins)
    )
      return;
    const plugin = $plugins.find(
      (p) => p.status && /^messageColor$/i.test(p.name),
    );
    if (!plugin) return;
    const reset = prototype.resetTextColor;
    // The renamed plugin can read an empty parameter set and pass NaN to the palette.
    const resetTextColor = function () {
      const configured = Number(
        PluginManager.parameters(plugin.name)["Color Number"],
      );
      const fallback =
        Number.isInteger(configured) && configured >= 0 && configured <= 31
          ? configured
          : 0;
      const descriptor = Object.getOwnPropertyDescriptor(this, "textColor");
      const textColor = this.textColor;
      Object.defineProperty(this, "textColor", {
        configurable: true,
        value: function (index, ...args) {
          return textColor.call(
            this,
            Number.isFinite(Number(index)) ? index : fallback,
            ...args,
          );
        },
      });
      try {
        return reset.apply(this, arguments);
      } finally {
        if (descriptor) Object.defineProperty(this, "textColor", descriptor);
        else delete this.textColor;
      }
    };
    resetTextColor._playerMessagePalette = true;
    prototype.resetTextColor = resetTextColor;
  }
  function installMessageNamePalette() {
    const prototype = window.MPP?.Window_MessageName?.prototype;
    if (
      window.Utils?.RPGMAKER_NAME !== "MV" ||
      !prototype ||
      typeof prototype.initialize !== "function" ||
      prototype.initialize._playerNameColor ||
      !Array.isArray(window.$plugins) ||
      !$plugins.some(
        (plugin) => plugin.status && plugin.name === "MPP_MessageEX",
      )
    )
      return;
    const initialize = prototype.initialize;
    const initializeNameWindow = function () {
      // Base window construction samples the palette before this plugin sets its color.
      if (this._colorIndex === undefined) this._colorIndex = 0;
      return initialize.apply(this, arguments);
    };
    initializeNameWindow._playerNameColor = true;
    prototype.initialize = initializeNameWindow;
  }
  function installBattlePluginState() {
    if (window.Utils?.RPGMAKER_NAME !== "MV") return;
    if (
      window.Imported?.EnemyReinforcements &&
      window.$gameTroop &&
      $gameTroop._newEnemies === undefined &&
      typeof $gameTroop.clearReinforcements === "function"
    )
      $gameTroop.clearReinforcements();
    if (!window.Imported?.MOG_HPGauge || !window.Moghunter) return;
    if (window.$gameTemp && $gameTemp._hpGauge === undefined)
      $gameTemp._hpGauge = [true, false];
    if (window.$gameSystem && $gameSystem._hpGaugeEDef === undefined)
      $gameSystem._hpGaugeEDef = [];
    const battlers = [
      ...(window.$gameActors?._data || []),
      ...(window.$gameTroop?.members?.() || []),
    ];
    for (const battler of battlers) {
      if (
        !battler ||
        battler._ehpgauge !== undefined ||
        typeof battler.checkHPGaugeNotes !== "function"
      )
        continue;
      const visible = battler.isActor()
        ? Moghunter.hpgauge_actors
        : Moghunter.hpgauge_enemies;
      // Older saves predate the plugin's constructors; initialize only its missing fields.
      battler._ehpgauge = [String(visible) === "true", 0, 0, false, false];
      battler.checkHPGaugeNotes();
    }
  }
  function install() {
    installMissingImageHandling();
    installAnimationLoading();
    installImagePreloading();
    installAudioPlayback();
    installStateIcons();
    installTextureUploads();
    installPictureSampling();
    installMessagePalette();
    installMessageNamePalette();
    installBattlePluginState();
    if (window.Input && !Input._playerMapped) {
      Input._playerMapped = true;
      Input._pollGamepads = function () {};
    }
    if (window.SceneManager && !SceneManager._playerPause) {
      const update = SceneManager.updateMain;
      SceneManager.updateMain = function () {
        if (this._nextScene) {
          installMessagePalette();
          installMessageNamePalette();
          installBattlePluginState();
        }
        if (!GamePlayer.paused) {
          const result = update.apply(this, arguments);
          window.PlayerCheats?.update(this);
          return result;
        }
        if (window.Utils && Utils.RPGMAKER_NAME === "MV") {
          // MV schedules its next frame inside updateMain, including while the game is paused.
          resetFrameTime(this);
          this.requestUpdate();
        }
      };
      SceneManager._playerPause = true;
    }
    if (!window.StorageManager || !window.Utils || !window.NativeSaves) return;
    if (Utils.RPGMAKER_NAME === "MV") installCommonStorage();
    if (StorageManager._playerStorage) return;
    const storage = StorageManager;
    if (Utils.RPGMAKER_NAME === "MV") {
      storage.save = function (id, json) {
        call("write", mvName(id), LZString.compressToBase64(json));
      };
      storage.load = function (id) {
        const data = call("read", mvName(id));
        return data == null ? null : LZString.decompressFromBase64(data);
      };
      storage.exists = (id) => NativeSaves.exists(mvName(id));
      storage.remove = (id) => call("remove", mvName(id));
      storage.backup = (id) => {
        if (storage.exists(id))
          call("write", mvName(id) + ".bak", call("read", mvName(id)));
      };
      storage.backupExists = (id) => NativeSaves.exists(mvName(id) + ".bak");
      storage.restoreBackup = (id) => call("restore", mvName(id));
      storage.cleanBackup = function () {};
    } else if (Utils.RPGMAKER_NAME === "MZ") {
      storage.saveZip = (name, zip) =>
        Promise.resolve().then(() => call("write", name + ".rmmzsave", zip));
      storage.loadZip = (name) =>
        Promise.resolve().then(() => {
          const zip = call("read", name + ".rmmzsave");
          if (zip == null) throw new Error(t("save_missing"));
          return zip;
        });
      storage.exists = (name) => NativeSaves.exists(name + ".rmmzsave");
      storage.remove = (name) =>
        Promise.resolve().then(() => call("remove", name + ".rmmzsave"));
      storage.updateForageKeys = () => Promise.resolve();
      storage.forageKeysUpdated = () => true;
    } else return;
    storage.isLocalMode = () => false;
    storage._playerStorage = true;
  }
  window.GamePlayer = {
    key,
    release,
    install,
    paused: false,
    panel: false,
    pause(value) {
      release();
      if (
        this.paused &&
        !value &&
        window.Utils &&
        Utils.RPGMAKER_NAME === "MV" &&
        window.SceneManager
      )
        resetFrameTime(SceneManager);
      this.paused = value;
    },
    nav(code) {
      if (window.PlayerTools) PlayerTools.navigate(code);
    },
  };
  try {
    Object.defineProperty(navigator, "getGamepads", {
      value: () => [],
      configurable: true,
    });
  } catch (_) {}
  window.addEventListener("blur", release);
  document.addEventListener("visibilitychange", () => {
    if (document.hidden) release();
  });
  document.addEventListener("DOMContentLoaded", install);
  window.addEventListener("load", install);
  const timer = setInterval(install, 100);
  window.addEventListener("pagehide", () => clearInterval(timer));
})();
