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
  static final int[] LABELS = {
    R.string.mapping_labels_0,
    R.string.mapping_labels_1,
    R.string.mapping_labels_2,
    R.string.mapping_labels_3,
    R.string.mapping_labels_4,
    R.string.mapping_labels_5,
    R.string.mapping_labels_6,
    R.string.mapping_labels_7,
    R.string.mapping_labels_8,
    R.string.mapping_labels_9,
    R.string.mapping_labels_10,
    R.string.mapping_labels_11,
    R.string.mapping_labels_12
  };
  static final int[] BUTTONS = {
    96, 97, 99, 100, 102, 103, 104, 105, 106, 107, 108, 109, 19, 20, 21, 22, 1001, 1002, 1003, 1004,
    1005, 1006, 1007, 1008
  };
  static final int[] NAMES = {
    R.string.mapping_names_0,
    R.string.mapping_names_1,
    R.string.mapping_names_2,
    R.string.mapping_names_3,
    R.string.mapping_names_4,
    R.string.mapping_names_5,
    R.string.mapping_names_6,
    R.string.mapping_names_7,
    R.string.mapping_names_8,
    R.string.mapping_names_9,
    R.string.mapping_names_10,
    R.string.mapping_names_11,
    R.string.mapping_names_12,
    R.string.mapping_names_13,
    R.string.mapping_names_14,
    R.string.mapping_names_15,
    R.string.mapping_names_16,
    R.string.mapping_names_17,
    R.string.mapping_names_18,
    R.string.mapping_names_19,
    R.string.mapping_names_20,
    R.string.mapping_names_21,
    R.string.mapping_names_22,
    R.string.mapping_names_23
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
  private final SharedPreferences general;
  private final SharedPreferences settings;
  private final boolean perGame;

  InputMapping(Context c) {
    this(c, null);
  }

  InputMapping(Context c, String gameId) {
    general = c.getSharedPreferences("controls", 0);
    settings = c.getSharedPreferences("settings", 0);
    perGame = gameId != null && !gameId.isEmpty();
    preferences = perGame ? c.getSharedPreferences("controls_game_" + Io.hash(gameId), 0) : general;
  }

  String action(int key) {
    return preferences.getString("key_" + key, generalAction(key));
  }

  String generalAction(int key) {
    return general.getString("key_" + key, defaultAction(key));
  }

  static String defaultAction(int key) {
    for (int i = 0; i < BUTTONS.length; i++)
      if (BUTTONS[i] == key) return DEFAULTS[i];
    return "none";
  }

  boolean overrides(int key) {
    return perGame && preferences.contains("key_" + key);
  }

  void inherit(int key) {
    if (perGame) preferences.edit().remove("key_" + key).apply();
  }

  void set(int key, String action) {
    preferences.edit().putString("key_" + key, action).apply();
  }

  void reset() {
    preferences.edit().clear().apply();
    if (!perGame)
      settings.edit().putString("rightStick", "Puntatore").putInt("deadzone", 25).apply();
  }

  String rightStick() {
    String value = settings.getString("rightStick", "Puntatore");
    return perGame ? preferences.getString("rightStick", value) : value;
  }

  int deadzone() {
    int value = settings.getInt("deadzone", 25);
    return perGame ? preferences.getInt("deadzone", value) : value;
  }

  void rightStick(String value) {
    (perGame ? preferences : settings).edit().putString("rightStick", value).apply();
  }

  void deadzone(int value) {
    (perGame ? preferences : settings).edit().putInt("deadzone", value).apply();
  }

  void inheritOption(String name) {
    if (perGame) preferences.edit().remove(name).apply();
  }

  static int webKey(String action) {
    if (action == null) return 0;
    if (action.startsWith("key:")) {
      try {
        int key = Integer.parseInt(action.substring(4));
        return key > 0 && key < 256 ? key : 0;
      } catch (NumberFormatException ignored) {
        return 0;
      }
    }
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
