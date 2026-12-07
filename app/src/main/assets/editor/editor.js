(function () {
  "use strict";
  const $ = (id) => document.getElementById(id),
    codec = window.SaveCodec;
  let data,
    format,
    current = "",
    tab = "Party",
    page = 0,
    dirty = false,
    original = "",
    database = {};
  const pageSize = 60;
  function status(text, error = false) {
    $("status").textContent = text;
    $("status").classList.toggle("error", error);
  }
  function native(method, ...args) {
    const result = JSON.parse(NativeSaves[method](...args));
    if (!result.ok) throw new Error(result.error);
    return result.value;
  }
  function isDirty() {
    return dirty;
  }
  function refresh(selected) {
    const names = JSON.parse(NativeSaves.list());
    $("slots").replaceChildren();
    if (!names.length) {
      const option = document.createElement("option");
      option.value = "";
      option.textContent = "Nessun salvataggio";
      $("slots").append(option);
    }
    for (const name of names) {
      const o = document.createElement("option");
      o.value = name;
      o.textContent = name;
      $("slots").append(o);
    }
    if (names.includes(selected || current))
      $("slots").value = selected || current;
    $("export").disabled = !names.length;
    $("restore").disabled = !names.length;
  }
  function open(force = false) {
    if (dirty && !force) {
      status(
        "Ci sono modifiche non salvate. Salva oppure premi di nuovo Apri per scartarle.",
      );
      $("open").onclick = () => {
        $("open").onclick = () => open();
        open(true);
      };
      return;
    }
    try {
      const name = $("slots").value;
      if (!name) throw new Error("Importa o seleziona un salvataggio");
      const text = native("read", name);
      const decoded = codec.decode(text, name);
      data = decoded.data;
      format = decoded.codec;
      current = name;
      original = JSON.stringify(data);
      dirty = false;
      page = 0;
      status(
        current + " · " + format.toUpperCase() + " · Backup automatico attivo",
      );
      render();
    } catch (e) {
      status(e.message, true);
    }
  }
  function changed() {
    dirty = !!data && JSON.stringify(data) !== original;
    $("changes").textContent = dirty
      ? "Modifiche da salvare"
      : "Nessuna modifica";
    $("save").disabled = !dirty;
  }
  function descriptors() {
    if (!data) return [];
    const out = [];
    const add = (label, path, kind, options = {}) => {
      const value = codec.get(data, path);
      if (value === undefined && !options.create) return;
      out.push({ label, path, kind: kind || typeof value, ...options });
    };
    const ap = (path) => path.concat(codec.arrayPath(codec.get(data, path)));
    if (tab === "Party") {
      add("Oro", ["party", "_gold"], "number", { min: 0 });
      codec.array(data.actors && data.actors._data).forEach((a, i) => {
        if (!a) return;
        const base = ap(["actors", "_data"]).concat(i),
          name = a._name || "Attore " + i;
        [
          ["_level", "Livello", 1],
          ["_hp", "HP", 0],
          ["_mp", "MP", 0],
          ["_tp", "TP", 0],
        ].forEach(([key, label, min]) =>
          add(name + " · " + label, base.concat(key), "number", { min }),
        );
        if (a._exp)
          add(
            name + " · EXP",
            base.concat("_exp", String(a._classId || 1)),
            "number",
            { min: 0 },
          );
        const stats = ["HP", "MP", "ATK", "DEF", "MAT", "MDF", "AGI", "LUK"];
        codec
          .array(a._paramPlus)
          .forEach((n, j) =>
            add(
              name + " · Bonus " + stats[j],
              ap(base.concat("_paramPlus")).concat(j),
              "number",
            ),
          );
      });
    } else if (["Oggetti", "Armi", "Armature"].includes(tab)) {
      const kind =
          tab === "Oggetti" ? "Items" : tab === "Armi" ? "Weapons" : "Armors",
        key = "_" + kind.toLowerCase(),
        inventory = data.party && data.party[key];
      if (inventory) {
        const ids = new Set(Object.keys(inventory));
        (database[kind] || []).forEach((x) => {
          if (x && x.name) ids.add(String(x.id));
        });
        [...ids]
          .sort((a, b) => a - b)
          .forEach((id) =>
            add(
              "#" + id + " " + ((database[kind] || [])[id]?.name || ""),
              ["party", key, id],
              "number",
              { min: 0, create: true },
            ),
          );
      }
    } else if (tab === "Switch" || tab === "Variabili") {
      const key = tab === "Switch" ? "switches" : "variables",
        value = data[key] && data[key]._data;
      if (value) {
        const names = (database.System || {})[key] || [],
          wrapped = codec.array(value),
          path = ap([key, "_data"]);
        const ids = new Set(
          Object.keys(wrapped.length ? wrapped : value).filter(
            (k) => !k.startsWith("@"),
          ),
        );
        names.forEach((v, i) => {
          if (i) ids.add(String(i));
        });
        [...ids]
          .filter((id) => id !== "0")
          .sort((a, b) => a - b)
          .forEach((id) => {
            const v = codec.get(data, path.concat(id));
            add(
              "#" + id + " " + (names[id] || ""),
              path.concat(id),
              tab === "Switch"
                ? "boolean"
                : v === undefined
                  ? "number"
                  : typeof v,
              { create: true },
            );
          });
      }
    } else {
      const walk = (value, path, depth) => {
        if (depth > 40 || out.length > 50000) return;
        if (value === null) {
          add(path.join("."), path, "null");
          return;
        }
        if (typeof value !== "object") {
          add(path.join("."), path);
          return;
        }
        Object.keys(value).forEach((k) => {
          if (!k.startsWith("@") || k === "@a")
            walk(value[k], path.concat(k), depth + 1);
        });
      };
      walk(data, [], 0);
    }
    return out;
  }
  function render() {
    changed();
    $("tabs")
      .querySelectorAll("button")
      .forEach((b) => b.classList.toggle("active", b.textContent === tab));
    if (!data) return;
    const query = $("search").value.toLowerCase(),
      fields = descriptors().filter((f) =>
        (f.label + " " + f.path.join(".")).toLowerCase().includes(query),
      );
    const max = Math.max(0, Math.ceil(fields.length / pageSize) - 1);
    page = Math.min(page, max);
    $("fields").replaceChildren();
    fields.slice(page * pageSize, (page + 1) * pageSize).forEach((f, i) => {
      const row = document.createElement("div");
      row.className = "field";
      const label = document.createElement("label");
      label.textContent = f.label;
      label.htmlFor = "value" + i;
      const small = document.createElement("small");
      small.textContent = f.path.join(".");
      label.append(small);
      const input = document.createElement("input");
      input.id = label.htmlFor;
      const value = codec.get(data, f.path);
      if (f.kind === "boolean") {
        input.type = "checkbox";
        input.checked = !!value;
      } else {
        input.type = f.kind === "number" ? "number" : "text";
        input.value =
          value === undefined
            ? "0"
            : f.kind === "object" || f.kind === "null"
              ? JSON.stringify(value)
              : String(value);
        if (input.type === "number") {
          input.step = "any";
          if (f.min !== undefined) input.min = f.min;
        }
      }
      input.onchange = () => {
        try {
          let next =
            f.kind === "boolean"
              ? input.checked
              : f.kind === "number"
                ? Number(input.value)
                : f.kind === "object" || f.kind === "null"
                  ? JSON.parse(input.value)
                  : input.value;
          if (
            f.kind === "number" &&
            (!input.value.trim() ||
              !Number.isFinite(next) ||
              (f.min !== undefined && next < f.min))
          )
            throw new Error("Numero non valido");
          codec.set(data, f.path, next);
          row.classList.add("changed");
          changed();
          status("Valore modificato. Premi Salva modifiche per scriverlo.");
        } catch (e) {
          status(e.message, true);
        }
      };
      row.append(label, input);
      $("fields").append(row);
    });
    if (!fields.length) {
      const empty = document.createElement("p");
      empty.className = "empty";
      empty.textContent =
        "Nessun valore in questa sezione. Prova Avanzate per i campi dei plugin o i salvataggi JSON.";
      $("fields").append(empty);
    }
    $("count").textContent = fields.length + " valori";
    $("page").textContent = page + 1 + " / " + (max + 1);
    $("previous").disabled = page === 0;
    $("next").disabled = page >= max;
  }
  function save() {
    try {
      if (!data || !current) return;
      document.activeElement?.blur();
      const encoded = codec.encode(data, format);
      const check = codec.decode(encoded, current);
      if (JSON.stringify(check.data) !== JSON.stringify(data))
        throw new Error("Verifica del salvataggio fallita");
      native("write", current, encoded);
      original = JSON.stringify(data);
      dirty = false;
      render();
      status(
        "Salvato · " +
          current +
          "\nIl file precedente è disponibile in Ripristina backup.",
      );
    } catch (e) {
      status(e.message, true);
    }
  }
  function navigate(code) {
    let active = document.activeElement;
    if (code === 27) {
      NativeEditor.close(dirty);
      return;
    }
    if (code === 13) {
      if (active?.tagName === "INPUT") {
        if (active.type === "checkbox") {
          active.checked = !active.checked;
          active.dispatchEvent(new Event("change"));
        } else active.blur();
      } else active?.click();
      return;
    }
    if (
      (code === 37 || code === 39) &&
      active?.tagName === "INPUT" &&
      active.type === "number"
    ) {
      active.value = String(Number(active.value) + (code === 39 ? 1 : -1));
      active.dispatchEvent(new Event("change"));
      return;
    }
    if ((code === 37 || code === 39) && active?.tagName === "SELECT") {
      active.selectedIndex = Math.max(
        0,
        Math.min(
          active.options.length - 1,
          active.selectedIndex + (code === 39 ? 1 : -1),
        ),
      );
      active.dispatchEvent(new Event("change"));
      return;
    }
    const items = [...document.querySelectorAll("button,input,select")].filter(
        (e) => !e.disabled && e.getClientRects().length,
      ),
      i = items.indexOf(active),
      step = code === 38 || code === 37 ? -1 : 1;
    if (items.length) {
      const next = items[(i + step + items.length) % items.length];
      next.focus();
      next.scrollIntoView({ block: "center", behavior: "smooth" });
    }
  }
  $("open").onclick = () => open();
  $("save").onclick = save;
  $("search").oninput = () => {
    page = 0;
    render();
  };
  $("previous").onclick = () => {
    page--;
    render();
  };
  $("next").onclick = () => {
    page++;
    render();
  };
  $("import").onclick = () => NativeEditor.importFile();
  $("folder").onclick = () => NativeEditor.importFolder();
  $("refresh").onclick = () => refresh();
  $("export").onclick = () => NativeEditor.exportFile($("slots").value);
  $("restore").onclick = () => {
    if (dirty) {
      status(
        "Salva le modifiche o riapri il file prima di ripristinare il backup.",
        true,
      );
      return;
    }
    try {
      native("restore", $("slots").value);
      open(true);
      status(
        "Backup ripristinato. La versione sostituita è conservata come nuovo backup.",
      );
    } catch (e) {
      status(e.message, true);
    }
  };
  $("back").onclick = () => NativeEditor.close(dirty);
  [
    "Party",
    "Oggetti",
    "Armi",
    "Armature",
    "Switch",
    "Variabili",
    "Avanzate",
  ].forEach((name) => {
    const b = document.createElement("button");
    b.textContent = name;
    b.onclick = () => {
      tab = name;
      page = 0;
      render();
    };
    $("tabs").append(b);
  });
  window.SaveEditor = { refresh, navigate, isDirty, notify: status };
  try {
    const meta = JSON.parse(NativeEditor.metadata());
    $("title").textContent = meta.title;
    $("engine").textContent = meta.engine || "";
    database = meta.data || {};
    refresh();
    changed();
  } catch (e) {
    status(e.message, true);
  }
})();
