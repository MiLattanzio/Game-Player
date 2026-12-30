const test = require("node:test");
const assert = require("node:assert/strict");
const fs = require("node:fs");
const { create, messages } = require("../app/src/main/assets/i18n.js");

test("web translations cover the same keys and interpolation arguments", () => {
  assert.deepEqual(
    Object.keys(messages.it).sort(),
    Object.keys(messages.en).sort(),
  );
  for (const key of Object.keys(messages.en)) {
    assert.ok(messages.it[key].trim(), key);
    assert.deepEqual(
      [...messages.it[key].matchAll(/\{\d+\}/g)].map((m) => m[0]).sort(),
      [...messages.en[key].matchAll(/\{\d+\}/g)].map((m) => m[0]).sort(),
      key,
    );
  }
});

test("locale resolution and interpolation preserve game-supplied text", () => {
  assert.equal(create("it-IT").t("gold"), "Oro");
  assert.equal(create("en-GB").t("gold"), "Gold");
  assert.equal(create("fr-FR").t("gold"), "Gold");
  assert.equal(create().language, "en");
  const label = "$& <b>Custom</b> {1}";
  assert.equal(create("en").t("applied", label), "Change applied: " + label);
  assert.equal(
    create("it").t("applied", label),
    "Modifica applicata: " + label,
  );
});

test("editor markup and scripts only reference available translation keys", () => {
  const files = [
    "tools.js",
    "cheats.js",
    "runtime.js",
    "desktop.js",
    "editor/codec.js",
    "editor/editor.js",
  ];
  for (const file of files) {
    const source = fs.readFileSync("app/src/main/assets/" + file, "utf8");
    for (const match of source.matchAll(/\bt\("([a-z_]+)"/g))
      assert.ok(messages.en[match[1]], file + ": " + match[1]);
  }
  const html = fs.readFileSync("app/src/main/assets/editor/index.html", "utf8");
  for (const match of html.matchAll(/data-i18n(?:-[a-z-]+)?="([a-z_]+)"/g))
    assert.ok(messages.en[match[1]], match[1]);
});

test("Android translations retain resources, quantity forms and format arguments", () => {
  function catalog(folder) {
    const xml = fs.readFileSync(
      `app/src/main/res/${folder}/strings.xml`,
      "utf8",
    );
    const result = {};
    for (const m of xml.matchAll(
      /<(string|plurals) name="([^"]+)">([\s\S]*?)<\/\1>/g,
    )) {
      result[m[2]] =
        m[1] === "string"
          ? { value: m[3] }
          : Object.fromEntries(
              [
                ...m[3].matchAll(
                  /<item quantity="([^"]+)">([\s\S]*?)<\/item>/g,
                ),
              ].map((i) => [i[1], i[2]]),
            );
    }
    return result;
  }
  const en = catalog("values"),
    it = catalog("values-it");
  assert.deepEqual(Object.keys(it).sort(), Object.keys(en).sort());
  for (const key of Object.keys(en)) {
    for (const form of Object.keys(en[key]))
      assert.ok(it[key][form], key + ": " + form);
    for (const form of Object.keys(it[key])) {
      assert.deepEqual(
        [...it[key][form].matchAll(/%\d+\$[ds]/g)].map((m) => m[0]).sort(),
        [...(en[key][form] ?? en[key].other).matchAll(/%\d+\$[ds]/g)]
          .map((m) => m[0])
          .sort(),
        key + ": " + form,
      );
    }
  }
});
