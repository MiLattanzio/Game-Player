(function () {
  "use strict";
  if (typeof window.require === "function" || !window.NativeDesktop) return;

  function fail(code, message) {
    const error = new Error(message);
    error.code = code;
    throw error;
  }
  function string(value) {
    if (typeof value !== "string")
      fail("ERR_INVALID_ARG_TYPE", "Il percorso deve essere una stringa");
    return value;
  }
  function normalize(value) {
    const source = string(value);
    if (!source) return ".";
    const absolute = source.startsWith("/");
    const parts = [];
    for (const part of source.split("/")) {
      if (!part || part === ".") continue;
      if (part === ".." && parts.length && parts[parts.length - 1] !== "..")
        parts.pop();
      else if (part !== ".." || !absolute) parts.push(part);
    }
    let result = (absolute ? "/" : "") + parts.join("/");
    if (!result) result = absolute ? "/" : ".";
    if (source.endsWith("/") && result !== "/") result += "/";
    return result;
  }
  function resolve(...values) {
    let result = "";
    for (let i = values.length - 1; i >= -1; i--) {
      const value = i < 0 ? "/game" : string(values[i]);
      if (value) result = value + "/" + result;
      if (value.startsWith("/")) break;
    }
    result = normalize(result);
    return result === "/" ? result : result.replace(/\/$/, "");
  }
  function dirname(value) {
    const source = string(value);
    if (!source) return ".";
    let end = source.length - 1;
    while (end > 0 && source[end] === "/") end--;
    while (end >= 0 && source[end] !== "/") end--;
    if (end < 0) return ".";
    if (end === 0) return "/";
    if (end === 1 && source[0] === "/") return "//";
    return source.slice(0, end);
  }
  function basename(value, suffix) {
    const source = string(value).replace(/\/+$/, "");
    let base = source.slice(source.lastIndexOf("/") + 1);
    if (suffix !== undefined) {
      string(suffix);
      if (suffix && base.endsWith(suffix)) base = base.slice(0, -suffix.length);
    }
    return base;
  }
  function extname(value) {
    const base = basename(value);
    const dot = base.lastIndexOf(".");
    return dot <= 0 || base === ".." ? "" : base.slice(dot);
  }
  const path = {
    sep: "/",
    delimiter: ":",
    normalize,
    resolve,
    dirname,
    basename,
    extname,
    isAbsolute: (value) => string(value).startsWith("/"),
    join: (...values) =>
      normalize(values.map(string).filter(Boolean).join("/")),
    relative(from, to) {
      const a = resolve(from).split("/").filter(Boolean);
      const b = resolve(to).split("/").filter(Boolean);
      let i = 0;
      while (i < a.length && i < b.length && a[i] === b[i]) i++;
      return [...a.slice(i).map(() => ".."), ...b.slice(i)].join("/");
    },
    parse(value) {
      const source = string(value),
        base = basename(source),
        ext = extname(source);
      return {
        root: source.startsWith("/") ? "/" : "",
        dir: source.includes("/") ? dirname(source) : "",
        base,
        ext,
        name: base.slice(0, base.length - ext.length),
      };
    },
    format(value) {
      const dir = value.dir || value.root || "";
      const base =
        value.base ||
        (value.name || "") +
          (value.ext ? (value.ext.startsWith(".") ? "" : ".") + value.ext : "");
      return dir ? dir + (dir === value.root ? "" : "/") + base : base;
    },
  };
  path.posix = path;

  function filePath(value) {
    const source = string(value);
    if (
      source.includes("\0") ||
      source.includes("\\") ||
      /^[A-Za-z][A-Za-z0-9+.-]*:/.test(source)
    )
      fail("EACCES", "Percorso desktop non consentito");
    const result = resolve(source);
    if (result !== "/game" && !result.startsWith("/game/"))
      fail("EACCES", "Accesso consentito soltanto ai file del gioco corrente");
    return result;
  }
  function call(operation, filename, data = "") {
    const result = JSON.parse(
      NativeDesktop.call(operation, filePath(filename), data),
    );
    if (!result.ok)
      fail(result.code || "EIO", result.error || "Errore nei file del gioco");
    return result.value;
  }
  function encoding(options, fallback = null) {
    const name = typeof options === "string" ? options : options?.encoding;
    if (name == null) return fallback;
    const value = String(name).toLowerCase().replace("-", "");
    if (
      value === "utf8" ||
      value === "base64" ||
      value === "latin1" ||
      value === "binary" ||
      value === "hex"
    )
      return value;
    fail("ERR_INVALID_ARG_VALUE", "Codifica non supportata: " + name);
  }
  function decode(bytes, type = "utf8") {
    if (type === "utf8") return new TextDecoder().decode(bytes);
    if (type === "hex")
      return Array.from(bytes, (b) => b.toString(16).padStart(2, "0")).join("");
    let binary = "";
    for (let i = 0; i < bytes.length; i += 8192)
      binary += String.fromCharCode(...bytes.subarray(i, i + 8192));
    return type === "base64" ? btoa(binary) : binary;
  }
  function buffer(base64) {
    const binary = atob(base64);
    const bytes = Uint8Array.from(binary, (c) => c.charCodeAt(0));
    Object.defineProperty(bytes, "toString", {
      value: (type = "utf8") => decode(bytes, encoding(type)),
    });
    return bytes;
  }
  function stats(value) {
    return {
      ...value,
      mtime: new Date(value.mtimeMs),
      isFile: () => !value.directory,
      isDirectory: () => value.directory,
      isSymbolicLink: () => false,
    };
  }
  const fs = {
    readFileSync(filename, options) {
      const type = encoding(options);
      const bytes = buffer(call("read", filename));
      return type ? decode(bytes, type) : bytes;
    },
    writeFileSync(filename, data, options) {
      if (options?.flag && options.flag !== "w")
        fail("ENOSYS", "Modalità di scrittura non supportata");
      const type = encoding(options, "utf8");
      if (type !== "utf8")
        fail("ENOSYS", "La scrittura dei salvataggi richiede UTF-8");
      if (typeof data !== "string")
        fail(
          "ERR_INVALID_ARG_TYPE",
          "La scrittura richiede un salvataggio testuale",
        );
      call("write", filename, data);
    },
    existsSync(filename) {
      try {
        call("stat", filename);
        return true;
      } catch (error) {
        if (["ENOENT", "EACCES", "EROFS"].includes(error.code)) return false;
        throw error;
      }
    },
    statSync: (filename) => stats(call("stat", filename)),
    readdirSync(filename, options) {
      if (
        options?.recursive ||
        options?.withFileTypes ||
        encoding(options, "utf8") !== "utf8"
      )
        fail("ENOSYS", "Opzioni di lettura cartella non supportate");
      return call("list", filename);
    },
    mkdirSync(filename, options) {
      call("mkdir", filename, options?.recursive ? "recursive" : "");
    },
    unlinkSync(filename) {
      call("unlink", filename);
    },
  };
  fs.promises = {};
  for (const name of [
    "readFile",
    "writeFile",
    "stat",
    "readdir",
    "mkdir",
    "unlink",
  ]) {
    fs[name] = (...args) => {
      const callback = args.pop();
      if (typeof callback !== "function")
        fail("ERR_INVALID_ARG_TYPE", "Callback richiesto");
      queueMicrotask(() => {
        let value;
        try {
          value = fs[name + "Sync"](...args);
        } catch (error) {
          callback(error);
          return;
        }
        callback(null, value);
      });
    };
    fs.promises[name] = (...args) =>
      Promise.resolve().then(() => fs[name + "Sync"](...args));
  }
  const fsModule = new Proxy(fs, {
    get(target, name) {
      if (name in target || typeof name === "symbol") return target[name];
      return () =>
        fail("ENOSYS", "Funzione desktop non supportata: fs." + name);
    },
  });
  const process = {
    mainModule: {
      filename: resolve(
        "/game",
        decodeURIComponent(location.pathname).replace(/^\/+/, ""),
      ),
    },
    cwd: () => "/game",
    platform: "android",
    browser: true,
    env: {},
    versions: {},
    argv: [],
    nextTick: (callback, ...args) => queueMicrotask(() => callback(...args)),
  };
  // No CommonJS module/exports globals: browser libraries must retain their browser entry points.
  window.require = function (name) {
    switch (name) {
      case "path":
      case "node:path":
      case "path/posix":
      case "node:path/posix":
        return path;
      case "fs":
      case "node:fs":
        return fsModule;
      case "fs/promises":
      case "node:fs/promises":
        return fs.promises;
      case "process":
      case "node:process":
        return process;
      default:
        return fail(
          "MODULE_NOT_FOUND",
          "Modulo desktop non supportato su Android: " + name,
        );
    }
  };
  window.process = process;
  window.__filename = process.mainModule.filename;
  window.__dirname = dirname(window.__filename);
  window.PlayerDesktop = {
    keepBrowserMode() {
      // A few supported modules do not turn the WebView into an NW.js application.
      if (window.Utils) Utils.isNwjs = () => false;
    },
  };
  PlayerDesktop.keepBrowserMode();
})();
