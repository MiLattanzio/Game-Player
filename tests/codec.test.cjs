const test = require("node:test");
const assert = require("node:assert/strict");
const { deflateSync, inflateSync } = require("node:zlib");
const codec = require("../app/src/main/assets/editor/codec.js");
const LZString = require("../app/src/main/assets/vendor/lz-string.js");
const sample = {
  system: { "@": "Game_System", _saveCount: 4 },
  party: { _gold: 120, _items: { 1: 3 } },
  actors: {
    _data: {
      "@a": [
        null,
        {
          "@": "Game_Actor",
          _name: "勇者 è 海",
          _hp: 17,
          _paramPlus: { "@a": [0, 0, 1, 0, 0, 0, 0, 0], "@c": 4 },
        },
      ],
      "@c": 3,
    },
  },
  plugin: { nested: { "@r": 3 }, unknown: [1, "a", false, null] },
};
test("reads an independently compressed MV save and preserves JsonEx references", () => {
  const raw = LZString.compressToBase64(JSON.stringify(sample));
  const decoded = codec.decode(raw, "file1.rpgsave");
  assert.equal(decoded.codec, "mv");
  assert.deepEqual(decoded.data, sample);
  codec.set(decoded.data, ["party", "_gold"], 999);
  const out = codec.encode(decoded.data, decoded.codec);
  const parsed = JSON.parse(LZString.decompressFromBase64(out));
  assert.equal(parsed.party._gold, 999);
  assert.deepEqual(parsed.plugin, sample.plugin);
  assert.deepEqual(parsed.actors, sample.actors);
});
test("reads an independent zlib MZ save and exports UTF-8 binary-string format", () => {
  const compressed = deflateSync(Buffer.from(JSON.stringify(sample))).toString(
    "latin1",
  );
  const decoded = codec.decode(compressed, "file1.rmmzsave");
  assert.equal(decoded.codec, "mz");
  assert.deepEqual(decoded.data, sample);
  const encoded = codec.encode(decoded.data, "mz");
  assert.deepEqual(
    JSON.parse(inflateSync(Buffer.from(encoded, "latin1")).toString("utf8")),
    sample,
  );
  assert.deepEqual(
    codec.decode(
      Buffer.from(encoded, "utf8").toString("utf8"),
      "file1.rmmzsave",
    ).data,
    sample,
  );
});
test("detects actual codec despite a misleading extension", () =>
  assert.equal(
    codec.decode(codec.encode(sample, "mv"), "file1.rmmzsave").codec,
    "mv",
  ));
test("wrapped MV and plain MZ arrays expose the correct path", () => {
  assert.deepEqual(codec.arrayPath(sample.actors._data), ["@a"]);
  assert.deepEqual(codec.arrayPath([1]), []);
  assert.equal(codec.array(sample.actors._data)[1]._name, "勇者 è 海");
});
test("rejects invalid files and prototype paths", () => {
  for (const raw of ["", "not a save", "N4IgLgnhA"])
    assert.throws(() => codec.decode(raw, "file1.rpgsave"));
  assert.throws(() => codec.set({}, ["__proto__", "poison"], true));
  assert.throws(() => codec.set(sample, ["party", "_gold"], NaN));
  assert.equal({}.poison, undefined);
});
test("generic JSON round trip retains unknown fields", () =>
  assert.deepEqual(
    codec.decode(codec.encode(sample, "json"), "slot.json").data,
    sample,
  ));
