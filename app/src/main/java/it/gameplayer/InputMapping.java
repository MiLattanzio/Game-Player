package it.gameplayer;

import android.content.*;
import java.util.*;

final class InputMapping {
  static final String[] ACTIONS = {
    "ok",
    "cancel",
    "shift",
    "menu",
    "pageup",
    "pagedown",
    "up",
    "down",
    "left",
    "right",
    "overlay",
    "click",
    "none"
  };
  static final String[] LABELS = {
    "Conferma / Invio",
    "Annulla / Esc",
    "Scatto / Shift",
    "Menu gioco / X",
    "Pagina su / Q",
    "Pagina giù / W",
    "Su",
    "Giù",
    "Sinistra",
    "Destra",
    "Menu del player",
    "Clic puntatore",
    "Nessuna azione"
  };
  static final int[] BUTTONS = {
    96, 97, 99, 100, 102, 103, 104, 105, 106, 107, 108, 109, 19, 20, 21, 22, 1001, 1002, 1003, 1004,
    1005, 1006, 1007, 1008
  };
  static final String[] NAMES = {
    "A",
    "B",
    "X",
    "Y",
    "LB",
    "RB",
    "LT",
    "RT",
    "Stick sinistro",
    "Stick destro",
    "Start / Menu",
    "Select / View",
    "D-pad su",
    "D-pad giù",
    "D-pad sinistra",
    "D-pad destra",
    "Stick sinistro su",
    "Stick sinistro giù",
    "Stick sinistro sinistra",
    "Stick sinistro destra",
    "Stick destro su (modalità pulsanti)",
    "Stick destro giù (modalità pulsanti)",
    "Stick destro sinistra (modalità pulsanti)",
    "Stick destro destra (modalità pulsanti)"
  };
  static final String[] DEFAULTS = {
    "ok",
    "cancel",
    "shift",
    "menu",
    "pageup",
    "pagedown",
    "pageup",
    "pagedown",
    "shift",
    "click",
    "overlay",
    "overlay",
    "up",
    "down",
    "left",
    "right",
    "up",
    "down",
    "left",
    "right",
    "up",
    "down",
    "left",
    "right"
  };
  private final SharedPreferences preferences;

  InputMapping(Context c) {
    preferences = c.getSharedPreferences("controls", 0);
  }

  String action(int key) {
    for (int i = 0; i < BUTTONS.length; i++)
      if (BUTTONS[i] == key) return preferences.getString("key_" + key, DEFAULTS[i]);
    return "none";
  }

  void set(int key, String action) {
    preferences.edit().putString("key_" + key, action).apply();
  }

  void reset() {
    preferences.edit().clear().apply();
  }

  static int webKey(String action) {
    switch (action) {
      case "ok":
        return 13;
      case "cancel":
        return 27;
      case "shift":
        return 16;
      case "menu":
        return 88;
      case "pageup":
        return 81;
      case "pagedown":
        return 87;
      case "up":
        return 38;
      case "down":
        return 40;
      case "left":
        return 37;
      case "right":
        return 39;
      default:
        return 0;
    }
  }
}
