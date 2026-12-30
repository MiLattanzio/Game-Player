const test = require("node:test");
const assert = require("node:assert/strict");
const vm = require("node:vm");
const fs = require("node:fs");
const code = fs.readFileSync("app/src/main/assets/cheats.js", "utf8");

function game(data = {}) {
  const values = () => ({
    data: [0, 0, 0, "test"],
    value(id) { return this.data[id]; },
    setValue(id, n) { this.data[id] = n; },
  });
  const actor = {
    actorId: () => 4, name: () => "Actor",
    level: 2, maxLevel: () => 99,
    changeLevel(n) { this.changeExp(n * 10); },
    changeExp(n) { this.level = Math.floor(n / 10); },
    hp: 30, mhp: 40, setHp(n) { this.hp = n; },
    mp: 15, mmp: 20, setMp(n) { this.mp = n; },
    tp: 0, maxTp: () => 100, setTp(n) { this.tp = n; },
  };
  class Party {
    constructor() {
      this.money = 12;
      this.bag = new Map();
    }
    members() { return [actor]; }
    gold() { return this.money; }
    maxGold() { return 1000; }
    gainGold(delta) { this.money += delta; }
    numItems(item) { return this.bag.get(item) || 0; }
    maxItems() { return 99; }
    gainItem(item, delta) { this.bag.set(item, this.numItems(item) + delta); }
  }
  class Scene_Map {
    isActive() { return true; }
    isStarted() { return true; }
  }
  const c = {
    $gameParty: new Party(), $gameVariables: values(), $gameSwitches: values(),
    $dataSystem: { variables: ["", "A", "B", "C"], switches: ["", "Door"] },
    $dataItems: [null, { name: "Potion" }],
    $dataWeapons: [null, { name: "Blade" }],
    $dataArmors: [null, { name: "Armor" }],
    NativePlayer: {
      readCheatLocks: () => data.json || "[]",
      saveCheatLocks(json) { data.json = json; return true; },
    },
    PlayerI18n: require("../app/src/main/assets/i18n.js").create("en"),
    GamePlayer: { paused: false },
    prompts: 0,
    PlayerTools: { promptLocks() { c.prompts++; } },
    Scene_Map,
  };
  c.$gameSwitches.data[1] = false;
  c.window = c;
  vm.runInNewContext(code, c);
  const api = c.PlayerCheats;
  const tick = () => api.update({ _scene: new Scene_Map() });
  api.session();
  const lock = (key, n) => api.apply(api.field(key), n, true);
  return { c, actor, party: c.$gameParty, api, tick, lock };
}

test("multiple locks protect only the selected IDs, including zero and false", () => {
  const { c, api, tick, lock } = game();
  const v = c.$gameVariables;
  const original = v.setValue;
  lock("variables:1", -10);
  lock("variables:2", 0);
  lock("variables:3", "hello");
  lock("switches:1", false);
  v.setValue(1, 100);
  v.setValue(2, 20);
  v.setValue(3, "new");
  c.$gameSwitches.setValue(1, true);
  assert.deepEqual(v.data, [0, -10, 0, "hello"]);
  assert.equal(c.$gameSwitches.value(1), false);
  api.apply(api.field("variables:1"), 8);
  assert.equal(v.value(1), 8);
  v.data[1] = 100;
  tick();
  assert.equal(v.value(1), 8);
  api.remove("variables:2");
  v.setValue(2, 45);
  v.setValue(1, 7);
  assert.deepEqual(v.data, [0, 8, 45, "hello"]);
  api.clear();
  assert.equal(v.setValue, original);
  assert.equal(api.count(), 0);
  assert.equal(api.entries().length, 0);
});

test("party stats and inventory are independent, with transient lower stat caps", () => {
  const { c, actor, party, api, tick, lock } = game();
  const initial = party.gainGold;
  lock("gold", 500);
  party.gainGold(-300);
  assert.equal(party.gold(), 500);
  assert.equal(Object.keys(party).includes("gainGold"), false);
  lock("items:1", 4);
  lock("weapons:1", 3);
  party.gainItem(c.$dataItems[1], -1);
  party.gainItem(c.$dataArmors[1], 2);
  assert.equal(party.numItems(c.$dataItems[1]), 4);
  assert.equal(party.numItems(c.$dataWeapons[1]), 3);
  assert.equal(party.numItems(c.$dataArmors[1]), 2);
  lock("level:4", 6);
  lock("hp:4", 36);
  lock("mp:4", 18);
  lock("tp:4", 50);
  actor.changeExp(120);
  actor.setHp(0);
  actor.mp -= 10;
  actor.setTp(0);
  tick();
  assert.deepEqual([actor.level, actor.hp, actor.mp, actor.tp], [6, 36, 18, 50]);
  actor.hp = actor.mhp = 20;
  tick();
  assert.equal(actor.hp, 20);
  actor.mhp = 40;
  tick();
  assert.equal(actor.hp, 36);
  api.clear();
  assert.equal(party.gainGold, initial);
  assert.equal(Object.hasOwn(party, "gainGold"), false);
  actor.setHp(0);
  assert.equal(actor.hp, 0);
});

test("loading or starting a game prompts once and never changes values before consent", () => {
  const data = {};
  const old = game(data);
  old.lock("gold", 140);
  old.lock("switches:1", true);
  old.api.apply(old.api.field("gold"), 250);
  const { c, api, party, tick } = game(data);
  api.update({ _scene: {} });
  c.GamePlayer.paused = true;
  tick();
  assert.equal(c.prompts, 0);
  c.GamePlayer.paused = false;
  tick();
  tick();
  assert.equal(c.prompts, 1);
  assert.equal(party.gold(), 12);
  assert.equal(c.$gameSwitches.value(1), false);
  api.restore("gold");
  assert.equal(party.gold(), 250);
  const next = game();
  c.$gameParty = next.party;
  tick();
  assert.equal(c.prompts, 2);
  assert.equal(next.party.gold(), 12);
  assert.equal(api.count(), 0);
  party.gainGold(1);
  assert.equal(party.gold(), 251);
  api.restore("switches:1");
  assert.equal(c.$gameSwitches.value(1), true);
  assert.equal(game().api.entries().length, 0);
  api.clear();
  assert.equal(game(data).api.entries().length, 0);
});

test("invalid saved IDs and incompatible values cannot modify the current game", () => {
  const { api, c, party, lock } = game({
    json: JSON.stringify([["hp:7", 50], ["gold", 9000], ["variables:1", "x"]]),
  });
  for (const [key] of api.entries()) assert.throws(() => api.restore(key));
  assert.equal(party.gold(), 12);
  assert.equal(c.$gameVariables.value(1), 0);
  assert.throws(() => lock("variables:1", {}));
  assert.equal(api.count(), 0);
  assert.equal(game({ json: "bad" }).api.entries().length, 0);
});
