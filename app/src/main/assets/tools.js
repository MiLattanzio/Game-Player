(function () {
  "use strict";
  const t = window.PlayerI18n.t;
  let host, shadow, focusFrame;
  const style = `:host{all:initial}*{box-sizing:border-box}section{font:16px system-ui;color:#edf2f9;background:#11151c;position:fixed;inset:3%;z-index:2147483647;border:1px solid #53634a;border-radius:20px;overflow:auto;overscroll-behavior:contain;scroll-padding:12px;padding:20px}h2{font-size:24px;margin:0 0 8px}p{color:#9eacc0}button,input,select{font:inherit;color:#edf2f9;background:#252e3a;border:2px solid transparent;border-radius:10px;padding:12px;min-height:46px}button:focus,input:focus,select:focus{outline:3px solid #a9f078}button{cursor:pointer}header,nav,.row{display:flex;gap:12px;align-items:center;flex-wrap:wrap;margin-bottom:12px}header h2{flex:1}label{flex:1;min-width:150px;overflow-wrap:anywhere}input{width:140px;max-width:100%}#rows{display:grid;gap:8px}.row{padding:10px;background:#1d232d;border-radius:12px;margin:0}.row button{color:#a9f078}#message{color:#a9f078}@media(max-height:360px){section{padding:10px;border-radius:12px}h2{font-size:20px}p{margin:8px 0}header,nav{gap:6px;margin-bottom:8px}button,input,select{padding:8px;min-height:40px}}`;
  function node(tag, text) {
    const e = document.createElement(tag);
    if (text !== undefined) e.textContent = text;
    return e;
  }
  function close() {
    const wasOpen = !!host;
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
      shadow.querySelectorAll("button,input,select"),
    ).filter((e) => !e.disabled && e.getClientRects().length);
    const i = elements.indexOf(active),
      step = code === 38 || code === 37 ? -1 : 1;
    if (elements.length) {
      const next = elements[(i + step + elements.length) % elements.length];
      next.focus({ preventScroll: true });
      revealFocus();
    }
  }
  function openCheats() {
    if (host) return;
    GamePlayer.pause(true);
    GamePlayer.panel = true;
    host = document.createElement("div");
    host.style.cssText = "position:fixed;inset:0;z-index:2147483647";
    document.documentElement.appendChild(host);
    shadow = host.attachShadow({ mode: "open" });
    const css = node("style", style);
    shadow.appendChild(css);
    const section = node("section");
    section.lang = window.PlayerI18n.language;
    shadow.appendChild(section);
    shadow.addEventListener("focusin", revealFocus);
    window.addEventListener("resize", revealFocus);
    window.visualViewport?.addEventListener("resize", revealFocus);
    const header = node("header");
    header.appendChild(node("h2", t("cheat_title")));
    const done = node("button", t("back_game"));
    done.onclick = close;
    header.appendChild(done);
    section.appendChild(header);
    section.appendChild(node("p", t("cheat_hint")));
    const message = node("p", "");
    message.id = "message";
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
    function number(label, value, apply, min = 0, max = 999999999) {
      const row = node("div");
      row.className = "row";
      row.appendChild(node("label", label));
      const input = node("input");
      input.type = "number";
      input.step = "1";
      input.min = String(min);
      input.max = String(max);
      input.value = String(value);
      input.setAttribute("aria-label", label);
      row.appendChild(input);
      const button = node("button", t("apply"));
      button.onclick = () => {
        try {
          const n = Number(input.value);
          if (!Number.isSafeInteger(n) || n < min || n > max)
            throw new Error(t("out_of_range"));
          apply(n);
          message.textContent = t("applied", label);
        } catch (e) {
          message.textContent = e.message;
        }
      };
      row.appendChild(button);
      rows.appendChild(row);
    }
    function render() {
      rows.replaceChildren();
      const query = search.value.toLowerCase();
      let count = 0;
      const matches = (name) =>
        String(name).toLowerCase().includes(query) && count++ < 200;
      if (category === "party") {
        if (matches(t("gold")))
          number(
            t("gold"),
            $gameParty.gold(),
            (n) => $gameParty.gainGold(n - $gameParty.gold()),
            0,
            $gameParty.maxGold(),
          );
        $gameParty.members().forEach((a) => {
          if (!matches(a.name())) return;
          number(
            a.name() + " · " + t("level"),
            a.level,
            (n) => a.changeLevel(n, false),
            1,
            a.maxLevel(),
          );
          number(a.name() + " · HP", a.hp, (n) => a.setHp(n), 0, a.mhp);
          number(a.name() + " · MP", a.mp, (n) => a.setMp(n), 0, a.mmp);
          number(a.name() + " · TP", a.tp, (n) => a.setTp(n), 0, a.maxTp());
        });
        const heal = node("button", t("heal_party"));
        heal.onclick = () => {
          $gameParty.members().forEach((a) => a.recoverAll());
          render();
          message.textContent = t("party_healed");
        };
        rows.appendChild(heal);
      } else if (["items", "weapons", "armors"].includes(category)) {
        const db =
          category === "items"
            ? $dataItems
            : category === "weapons"
              ? $dataWeapons
              : $dataArmors;
        db.forEach((item) => {
          if (item && item.name && matches(item.id + " " + item.name))
            number(
              "#" + item.id + " " + item.name,
              $gameParty.numItems(item),
              (n) =>
                $gameParty.gainItem(item, n - $gameParty.numItems(item), false),
              0,
              $gameParty.maxItems(item),
            );
        });
      } else if (category === "switches") {
        $dataSystem.switches.forEach((name, id) => {
          if (!id || !matches(id + " " + name)) return;
          const b = node(
            "button",
            "#" +
              id +
              " " +
              name +
              " · " +
              ($gameSwitches.value(id) ? "ON" : "OFF"),
          );
          b.onclick = () => {
            $gameSwitches.setValue(id, !$gameSwitches.value(id));
            render();
          };
          rows.appendChild(b);
        });
      } else {
        $dataSystem.variables.forEach((name, id) => {
          if (!id || !matches(id + " " + name)) return;
          const value = $gameVariables.value(id);
          if (typeof value === "number")
            number(
              "#" + id + " " + name,
              value,
              (n) => $gameVariables.setValue(id, n),
              -999999999,
            );
          else {
            const row = node("div");
            row.className = "row";
            row.appendChild(node("label", "#" + id + " " + name));
            const input = node("input");
            input.value = JSON.stringify(value);
            const b = node("button", t("apply_json"));
            b.onclick = () => {
              try {
                $gameVariables.setValue(id, JSON.parse(input.value));
                message.textContent = t("variable_updated");
              } catch (e) {
                message.textContent = e.message;
              }
            };
            row.append(input, b);
            rows.appendChild(row);
          }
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
    section.append(nav, search, rows);
    search.oninput = render;
    render();
    done.focus();
    shadow.addEventListener("keydown", (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        close();
      }
    });
  }
  window.PlayerTools = { openCheats, close, navigate };
})();
