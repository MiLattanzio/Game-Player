(function () {
  "use strict";
  const t = window.PlayerI18n.t;
  const locks = window.PlayerCheats;
  let host, shadow, focusFrame;
  const style = `:host{all:initial}*{box-sizing:border-box}section{font:16px system-ui;color:#edf2f9;background:#11151c;position:fixed;inset:3%;z-index:2147483647;border:1px solid #53634a;border-radius:20px;overflow:auto;overscroll-behavior:contain;scroll-padding:12px;padding:20px}h2{font-size:24px;margin:0 0 8px}p{color:#9eacc0}button,input,select{font:inherit;color:#edf2f9;background:#252e3a;border:2px solid transparent;border-radius:10px;padding:12px;min-height:46px}button:focus,input:focus,select:focus{outline:3px solid #a9f078}button{cursor:pointer}header,nav,.row{display:flex;gap:12px;align-items:center;flex-wrap:wrap;margin-bottom:12px}header h2{flex:1}label{flex:1;min-width:150px;overflow-wrap:anywhere}input{width:140px;max-width:100%}#rows{display:grid;gap:8px}.row{padding:10px;background:#1d232d;border-radius:12px;margin:0}.row button{color:#a9f078}
    .row[data-locked]{box-shadow:inset 4px 0 #a9f078;background:#203129}
    button[aria-pressed=true]{color:#11151c;background:#a9f078}
    .row .toggle{flex:1;min-width:120px;text-align:left;overflow-wrap:anywhere}
    .row .lock{min-width:92px}
    .row label{min-width:min(100%,140px)}
    .row input{flex:1;min-width:110px}
    .saved{overflow-wrap:anywhere}
    @media(max-width:540px){.row label{flex-basis:100%}.row{gap:6px}.row button{padding:10px 8px}.row input{min-width:86px}.row .lock{min-width:76px}}
    #message{color:#a9f078}@media(max-height:360px){section{padding:10px;border-radius:12px}h2{font-size:20px}p{margin:8px 0}header,nav{gap:6px;margin-bottom:8px}button,input,select{padding:8px;min-height:40px}}`;
  function node(tag, text) {
    const e = document.createElement(tag);
    if (text !== undefined) e.textContent = text;
    return e;
  }
  function isolateInput(root) {
    // RPG Maker cancels scrolling and Backspace on document, even while paused.
    // Let the WebView handle the gesture or edit before it reaches the game.
    const stop = (event) => event.stopPropagation();
    for (const type of [
      "touchstart", "touchmove", "touchend", "touchcancel", "wheel",
      "pointerdown", "pointermove", "pointerup", "pointercancel",
      "mousedown", "mousemove", "mouseup", "click", "contextmenu",
      "keydown", "keypress", "keyup", "beforeinput", "input",
      "selectstart", "cut", "copy", "paste",
    ]) root.addEventListener(type, stop, { passive: true });
  }
  function close() {
    const wasOpen = !!host;
    document.removeEventListener("focusin", keepPanelFocus);
    window.removeEventListener("resize", revealFocus);
    window.visualViewport?.removeEventListener("resize", revealFocus);
    if (focusFrame !== undefined) cancelAnimationFrame(focusFrame);
    focusFrame = undefined;
    shadow?.activeElement?.blur();
    if (host) host.remove();
    host = null;
    shadow = null;
    GamePlayer.panel = false;
    GamePlayer.pause(false);
    if (wasOpen && window.NativePlayer) NativePlayer.panelClosed();
  }
  function keepPanelFocus() {
    // WebView can restore page focus after the initial frame of a loaded game.
    if (shadow && !shadow.activeElement) shadow.querySelector("button")?.focus();
  }
  function revealFocus() {
    if (focusFrame !== undefined) cancelAnimationFrame(focusFrame);
    focusFrame = requestAnimationFrame(() => {
      focusFrame = undefined;
      const active = shadow?.activeElement;
      if (!active) return;
      const section = shadow.querySelector("section");
      const row = active.closest(".row");
      const target =
        row && row.getBoundingClientRect().height <= section.clientHeight - 24
          ? row
          : active;
      target.scrollIntoView({ block: "nearest", inline: "nearest" });
    });
  }
  function navigate(code) {
    if (!shadow) return;
    keepPanelFocus();
    const active = shadow.activeElement;
    if (code === 27) {
      close();
      return;
    }
    if (code === 13) {
      if (active) active.click();
      return;
    }
    if (
      (code === 37 || code === 39) &&
      active &&
      active.tagName === "INPUT" &&
      active.type === "number"
    ) {
      active.value = String(Number(active.value) + (code === 39 ? 1 : -1));
      active.dispatchEvent(new Event("input", { bubbles: true }));
      return;
    }
    const elements = Array.from(
      shadow.querySelectorAll("button,input,select,[tabindex='0']"),
    ).filter((e) => !e.disabled && e.getClientRects().length);
    const i = elements.indexOf(active),
      step = code === 38 || code === 37 ? -1 : 1;
    if (elements.length) {
      const next = elements[(i + step + elements.length) % elements.length];
      next.focus({ preventScroll: true });
      revealFocus();
    }
  }
  function panel(title) {
    GamePlayer.pause(true);
    GamePlayer.panel = true;
    host = document.createElement("div");
    host.style.cssText = "position:fixed;inset:0;z-index:2147483647";
    document.documentElement.appendChild(host);
    shadow = host.attachShadow({ mode: "open" });
    isolateInput(shadow);
    const css = node("style", style);
    shadow.appendChild(css);
    const section = node("section");
    section.lang = window.PlayerI18n.language;
    shadow.appendChild(section);
    shadow.addEventListener("focusin", revealFocus);
    document.addEventListener("focusin", keepPanelFocus);
    window.addEventListener("resize", revealFocus);
    window.visualViewport?.addEventListener("resize", revealFocus);
    const header = node("header");
    header.appendChild(node("h2", title));
    section.appendChild(header);
    shadow.addEventListener("keydown", (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        close();
      }
    });
    return { header, section };
  }

  function describe(key, value) {
    const f = locks.field(key);
    const kind = key.split(":")[0];
    const prefix = ["items", "weapons", "armors", "variables", "switches"].includes(kind)
      ? t(kind) + " · " : "";
    const text = typeof value === "boolean" ? (value ? "ON" : "OFF") : String(value);
    return prefix + (f?.label || key) + " = " + text;
  }

  function promptLocks() {
    if (host) return;
    const { section } = panel(t("lock_prompt"));
    window.NativePlayer?.panelOpened();
    section.appendChild(node("p", t("lock_prompt_hint")));
    const nav = node("nav");
    const skip = node("button", t("lock_skip"));
    const restore = node("button", t("lock_restore"));
    nav.append(skip, restore);
    section.appendChild(nav);
    const entries = locks.entries().filter(([key]) => !locks.isActive(key));
    const list = node("div");
    list.id = "rows";
    for (const [key, value] of entries) {
      const row = node("div", describe(key, value));
      row.className = "row saved";
      row.tabIndex = 0;
      list.appendChild(row);
    }
    section.appendChild(list);
    skip.onclick = close;
    restore.onclick = () => {
      let failed = 0;
      for (const [key] of entries) {
        try {
          locks.restore(key);
        } catch (_) {
          failed++;
        }
      }
      if (!failed) return close();
      restore.remove();
      skip.textContent = t("back_game");
      list.replaceChildren(node("p", t("lock_skipped", failed)));
      skip.focus();
    };
    skip.focus();
    requestAnimationFrame(keepPanelFocus);
  }

  function openCheats() {
    if (host) return;
    locks.session();
    const { header, section } = panel(t("cheat_title"));
    const done = node("button", t("back_game"));
    done.onclick = close;
    header.appendChild(done);
    section.appendChild(node("p", t("cheat_hint")));
    const message = node("p", "");
    message.id = "message";
    message.setAttribute("role", "status");
    section.appendChild(message);
    if (!window.$gameParty || !window.$dataSystem) {
      section.appendChild(node("p", t("cheat_requires_game")));
      done.focus();
      return;
    }
    const nav = node("nav"),
      rows = node("div");
    rows.id = "rows";
    const search = node("input");
    search.placeholder = t("cheat_search");
    search.setAttribute("aria-label", t("cheat_search"));
    search.style.width = "100%";
    let category = "party";
    const saved = node("button");
    function refreshCount() {
      saved.textContent = t("locks", locks.count(), locks.entries().length);
    }
    function addLock(row, field, commit) {
      const button = node("button");
      button.className = "lock";
      function refresh() {
        const active = locks.isActive(field.key);
        row.toggleAttribute("data-locked", active);
        button.textContent = active ? t("unlock") : t("lock");
        button.setAttribute("aria-label", button.textContent + " · " + field.label);
        button.setAttribute("aria-pressed", String(active));
      }
      button.onclick = () => {
        try {
          if (locks.isActive(field.key)) {
            locks.remove(field.key);
            message.textContent = t("unlocked", field.label);
          } else if (commit()) {
            message.textContent = t("locked", field.label);
          }
        } catch (e) {
          message.textContent = e.message;
        }
        refresh();
        refreshCount();
      };
      refresh();
      row.appendChild(button);
    }

    function editable(key) {
      const field = locks.field(key);
      if (!field) return;
      const row = node("div");
      row.className = "row";
      row.appendChild(node("label", field.label));
      const input = node("input");
      const value = field.get();
      input.required = true;
      if (field.json) {
        input.value = JSON.stringify(value);
      } else {
        input.type = "number";
        input.step = "1";
        input.min = String(field.min ?? 0);
        input.max = String(field.max?.() ?? 999999999);
        input.value = String(value);
      }
      input.setAttribute("aria-label", field.label);
      const button = node("button", field.json ? t("apply_json") : t("apply"));
      function commit(lock) {
        if (!input.reportValidity()) return false;
        const next = field.json ? JSON.parse(input.value) : input.valueAsNumber;
        if (!field.json && !Number.isSafeInteger(next)) throw new Error(t("out_of_range"));
        locks.apply(field, next, lock);
        return true;
      }
      button.onclick = () => {
        try {
          if (commit(false)) message.textContent = t("applied", field.label);
        } catch (e) {
          message.textContent = e.message;
        }
      };
      row.append(input, button);
      if (locks.scalar(value)) addLock(row, field, () => commit(true));
      rows.appendChild(row);
    }

    function toggle(id) {
      const field = locks.field("switches:" + id);
      const row = node("div");
      row.className = "row";
      const button = node("button");
      button.className = "toggle";
      const refresh = () => {
        button.textContent = field.label + " · " + (field.get() ? "ON" : "OFF");
      };
      button.onclick = () => {
        try {
          locks.apply(field, !field.get());
          refresh();
        } catch (e) {
          message.textContent = e.message;
        }
      };
      refresh();
      row.appendChild(button);
      addLock(row, field, () => {
        locks.apply(field, field.get(), true);
        return true;
      });
      rows.appendChild(row);
    }

    function savedRows(query) {
      const entries = locks.entries();
      rows.appendChild(node("p", t("lock_hint")));
      if (!entries.length) return;
      const clear = node("button", t("lock_clear"));
      clear.onclick = () => {
        locks.clear();
        render();
        saved.focus();
      };
      rows.appendChild(clear);
      for (const [key, value] of entries) {
        const text = describe(key, value);
        if (!text.toLowerCase().includes(query)) continue;
        const row = node("div");
        row.className = "row";
        row.toggleAttribute("data-locked", locks.isActive(key));
        row.appendChild(node("label", text));
        const remove = node("button", locks.isActive(key) ? t("unlock") : t("lock_remove"));
        if (!locks.isActive(key)) {
          const enable = node("button", t("lock_restore"));
          enable.onclick = () => {
            try {
              locks.restore(key);
              row.toggleAttribute("data-locked", true);
              enable.remove();
              remove.textContent = t("unlock");
              remove.focus();
              refreshCount();
            } catch (_) {
              enable.textContent = t("lock_unavailable");
            }
          };
          row.appendChild(enable);
        }
        remove.onclick = () => {
          locks.remove(key);
          const next = row.nextElementSibling || row.previousElementSibling;
          row.remove();
          refreshCount();
          if (!locks.entries().length) {
            clear.remove();
            saved.focus();
          } else {
            (next.querySelector("button") || next).focus();
          }
        };
        row.appendChild(remove);
        rows.appendChild(row);
      }
    }

    function render() {
      rows.replaceChildren();
      const query = search.value.toLowerCase();
      let count = 0;
      const matches = (name) =>
        String(name).toLowerCase().includes(query) && count++ < 200;
      refreshCount();
      if (category === "locks") {
        savedRows(query);
      } else if (category === "party") {
        if (matches(t("gold"))) editable("gold");
        $gameParty.members().forEach((a) => {
          if (!matches(a.name())) return;
          for (const stat of ["level", "hp", "mp", "tp"]) editable(stat + ":" + a.actorId());
        });
        const heal = node("button", t("heal_party"));
        heal.onclick = () => {
          $gameParty.members().forEach((a) => a.recoverAll());
          locks.enforce();
          render();
          message.textContent = t("party_healed");
        };
        rows.appendChild(heal);
      } else if (["items", "weapons", "armors"].includes(category)) {
        const db = category === "items" ? $dataItems : category === "weapons" ? $dataWeapons : $dataArmors;
        db.forEach((item) => {
          if (item?.name && matches(item.id + " " + item.name)) editable(category + ":" + item.id);
        });
      } else {
        $dataSystem[category].forEach((name, id) => {
          if (!id || !matches(id + " " + name)) return;
          if (category === "switches") toggle(id);
          else editable("variables:" + id);
        });
      }
      if (count > 200) rows.appendChild(node("p", t("limit_results")));
    }
    ["party", "items", "weapons", "armors", "switches", "variables"].forEach(
      (name) => {
        const b = node("button", t(name));
        b.onclick = () => {
          category = name;
          render();
        };
        nav.appendChild(b);
      },
    );
    saved.onclick = () => {
      category = "locks";
      search.value = "";
      render();
    };
    nav.appendChild(saved);
    section.append(nav, search, rows);
    search.oninput = render;
    render();
    done.focus();
  }
  window.PlayerTools = { openCheats, close, navigate, promptLocks };
})();
