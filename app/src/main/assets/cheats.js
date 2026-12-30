(function () {
  "use strict";
  const t = window.PlayerI18n.t;
  const active = new Map();
  let saved = new Map();
  try {
    saved = new Map(JSON.parse(window.NativePlayer?.readCheatLocks() || "[]"));
    for (const [key, value] of saved) {
      if (typeof key !== "string" || !scalar(value)) saved.delete(key);
    }
  } catch (_) {
    // A damaged preference must not stop the game from loading.
  }

  function scalar(value) {
    return Number.isSafeInteger(value) || typeof value === "boolean" || typeof value === "string";
  }

  function persist() {
    if (!NativePlayer.saveCheatLocks(JSON.stringify([...saved])))
      throw new Error(t("lock_save_error"));
  }

  // Resolve IDs against the current game objects. A save never contains a lock.
  function field(key) {
    const party = window.$gameParty;
    if (!party) return;
    if (key === "gold") {
      return {
        key, label: t("gold"), owner: party, method: "gainGold",
        get: () => party.gold(), set: n => party.gainGold(n - party.gold()),
        max: () => party.maxGold(),
      };
    }
    const match = /^(level|hp|mp|tp|items|weapons|armors|variables|switches):(\d+)$/.exec(key);
    if (!match) return;
    const [, kind, index] = match;
    const id = Number(index);
    if (kind === "variables" || kind === "switches") {
      const owner = kind === "variables" ? window.$gameVariables : window.$gameSwitches;
      const names = window.$dataSystem?.[kind];
      if (!owner || !id || !names || id >= names.length) return;
      return {
        key, label: "#" + id + " " + names[id], owner, method: "setValue", slot: id,
        get: () => owner.value(id), set: value => owner.setValue(id, value),
        min: -999999999, json: kind === "variables" && typeof owner.value(id) !== "number",
      };
    }
    if (["items", "weapons", "armors"].includes(kind)) {
      const db = { items: window.$dataItems, weapons: window.$dataWeapons, armors: window.$dataArmors };
      const item = db[kind]?.[id];
      if (!item?.name) return;
      return {
        key, label: "#" + id + " " + item.name, owner: party, method: "gainItem", slot: item,
        get: () => party.numItems(item),
        set: n => party.gainItem(item, n - party.numItems(item), false),
        max: () => party.maxItems(item),
      };
    }
    const actor = (party.allMembers?.() || party.members()).find(a => a.actorId() === id);
    if (!actor) return;
    const label = actor.name() + " · " + (kind === "level" ? t("level") : kind.toUpperCase());
    if (kind === "level") {
      return {
        key, label, owner: actor, method: "changeExp",
        get: () => actor.level, set: n => actor.changeLevel(n, false),
        min: 1, max: () => actor.maxLevel(),
      };
    }
    const method = { hp: "setHp", mp: "setMp", tp: "setTp" }[kind];
    return {
      key, label, owner: actor, method, get: () => actor[kind], set: n => actor[method](n),
      max: () => kind === "tp" ? actor.maxTp() : actor["m" + kind],
    };
  }

  function valid(f, value) {
    if (!f || !scalar(value) || typeof f.get() !== typeof value) return false;
    return typeof value !== "number" ||
      (value >= (f.min ?? 0) && value <= (f.max?.() ?? 999999999));
  }

  // Stop changes before events or damage calculations can use a temporary value.
  // Only wrap the live instance and restore its method when the last lock is removed.
  const guards = new WeakMap();
  let editing;
  function protect(f) {
    const { owner, method, slot, key } = f;
    let methods = guards.get(owner);
    if (!methods) {
      methods = new Map();
      guards.set(owner, methods);
    }
    let guard = methods.get(method);
    if (!guard) {
      const descriptor = Object.getOwnPropertyDescriptor(owner, method);
      const original = owner[method];
      if (typeof original !== "function" || descriptor?.configurable === false ||
          (!descriptor && !Object.isExtensible(owner))) return;
      const slots = new Map();
      function guarded(first) {
        const locked = slots.get(slot === undefined ? undefined : first);
        if (this === owner && locked && locked !== editing) return;
        return original.apply(this, arguments);
      }
      Object.defineProperty(owner, method, {
        value: guarded, configurable: true, writable: true, enumerable: false,
      });
      guard = { slots, descriptor, guarded };
      methods.set(method, guard);
    }
    guard.slots.set(slot, key);
    return () => {
      guard.slots.delete(slot);
      if (guard.slots.size) return;
      methods.delete(method);
      if (owner[method] !== guard.guarded) return;
      if (guard.descriptor) Object.defineProperty(owner, method, guard.descriptor);
      else delete owner[method];
    };
  }

  function release(key) {
    const lock = active.get(key);
    active.delete(key);
    lock?.restore?.();
  }

  function write(f, value) {
    editing = f.key;
    try {
      if (f.get() !== value) f.set(value);
    } finally {
      editing = undefined;
    }
  }

  function enable(f, value) {
    if (!valid(f, value)) throw new Error(t("lock_unavailable"));
    write(f, value);
    if (f.get() !== value) throw new Error(t("lock_unavailable"));
    if (!active.has(f.key)) active.set(f.key, { field: f, restore: protect(f) });
  }

  function apply(f, value, lock = false) {
    if (!lock && !active.has(f.key)) return write(f, value);
    const previous = saved.get(f.key);
    const wasActive = active.has(f.key);
    saved.set(f.key, value);
    try {
      if (JSON.stringify([...saved]).length > 262144) throw new Error(t("lock_save_error"));
      enable(f, value);
      persist();
    } catch (error) {
      if (previous === undefined) saved.delete(f.key);
      else saved.set(f.key, previous);
      if (wasActive) write(f, previous);
      else release(f.key);
      throw error;
    }
  }

  function remove(key) {
    release(key);
    saved.delete(key);
    persist();
  }

  function clear() {
    for (const key of active.keys()) release(key);
    saved.clear();
    persist();
  }

  function restore(key) {
    enable(field(key), saved.get(key));
  }

  let party, system, offered;
  function session() {
    if (party === window.$gameParty && system === window.$gameSystem) return;
    for (const key of active.keys()) release(key);
    party = window.$gameParty;
    system = window.$gameSystem;
    offered = false;
  }

  function update(manager) {
    if (!saved.size && !party) return;
    session();
    if (!saved.size || !party || window.GamePlayer.paused) return;
    const scene = manager._scene;
    if (!offered && !manager._nextScene && scene &&
        ((window.Scene_Map && scene instanceof Scene_Map) ||
         (window.Scene_Battle && scene instanceof Scene_Battle)) &&
        scene.isActive?.() && scene.isStarted?.() !== false) {
      offered = true;
      if (active.size < saved.size) window.PlayerTools.promptLocks();
    }
    enforce();
  }

  function enforce() {
    for (const [key, lock] of active) {
      try {
        // Some plugins and skill costs modify the backing fields directly.
        const f = lock.field;
        const value = saved.get(key);
        if (f.get() === value) continue;
        const target = f.max ? Math.min(value, f.max()) : value;
        write(f, target);
        if (f.get() !== target) release(key);
      } catch (_) {
        release(key);
      }
    }
  }

  window.PlayerCheats = {
    field, scalar, apply, remove, clear, restore, session, update, enforce,
    isActive: key => active.has(key),
    count: () => active.size,
    entries: () => [...saved],
  };
})();
