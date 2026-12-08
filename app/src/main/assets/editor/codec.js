/* MV/MZ codec and JsonEx array handling adapted from RPG Save Editor.
 * Apache-2.0; see vendor/RPG-SAVE-EDITOR-LICENSE and THIRD_PARTY_NOTICES.md. */
(function (root) {
  "use strict";
  const t = (root.PlayerI18n || require("../i18n.js").create("en")).t;
  const lz =
    typeof module === "object"
      ? require("../vendor/lz-string.js")
      : root.LZString;
  const zlib =
    typeof module === "object" ? require("../vendor/pako.js") : root.pako;
  function parse(text) {
    const data = JSON.parse(text);
    if (!data || typeof data !== "object" || Array.isArray(data))
      throw new Error(t("save_object"));
    return data;
  }
  function binary(bytes) {
    let text = "";
    for (let i = 0; i < bytes.length; i += 8192)
      text += String.fromCharCode.apply(null, bytes.subarray(i, i + 8192));
    return text;
  }
  function decode(text, name = "") {
    if (!text || text.length > 32 * 1024 * 1024)
      throw new Error(t("empty_large_file"));
    if (name.toLowerCase().endsWith(".json"))
      return { data: parse(text), codec: "json" };
    const order = name.toLowerCase().endsWith(".rmmzsave")
      ? ["mz", "mv"]
      : ["mv", "mz"];
    for (const codec of order) {
      try {
        let raw;
        if (codec === "mv") raw = lz.decompressFromBase64(text);
        else {
          const bytes = Uint8Array.from(text, (c) => c.charCodeAt(0) & 255);
          const inflator = new zlib.Inflate({ to: "string" });
          let chunks = [],
            size = 0;
          inflator.onData = (chunk) => {
            size += chunk.length;
            if (size > 64 * 1024 * 1024) throw new Error(t("inflated_large"));
            chunks.push(chunk);
          };
          inflator.push(bytes, true);
          if (inflator.err) throw new Error(inflator.msg);
          raw = chunks.join("");
        }
        if (raw) return { data: parse(raw), codec };
      } catch (_) {}
    }
    throw new Error(t("save_format"));
  }
  function encode(data, codec) {
    const text = JSON.stringify(data);
    parse(text);
    if (codec === "json") return JSON.stringify(data, null, 2);
    return codec === "mv"
      ? lz.compressToBase64(text)
      : binary(zlib.deflate(text, { level: 1 }));
  }
  function array(value) {
    return Array.isArray(value)
      ? value
      : Array.isArray(value && value["@a"])
        ? value["@a"]
        : [];
  }
  function arrayPath(value) {
    return Array.isArray(value && value["@a"]) ? ["@a"] : [];
  }
  function get(data, path) {
    return path.reduce((o, k) => (o == null ? undefined : o[k]), data);
  }
  function set(data, path, value) {
    if (
      !path.length ||
      path.some((k) =>
        ["__proto__", "prototype", "constructor"].includes(String(k)),
      )
    )
      throw new Error(t("readonly_path"));
    let node = data;
    for (let i = 0; i < path.length - 1; i++) {
      if (!node || typeof node !== "object") throw new Error(t("missing_path"));
      node = node[path[i]];
    }
    if (!node || typeof node !== "object") throw new Error(t("missing_path"));
    if (typeof value === "number" && !Number.isFinite(value))
      throw new Error(t("invalid_number"));
    node[path[path.length - 1]] = value;
  }
  const api = { decode, encode, array, arrayPath, get, set };
  root.SaveCodec = api;
  if (typeof module === "object") module.exports = api;
})(typeof globalThis === "undefined" ? window : globalThis);
