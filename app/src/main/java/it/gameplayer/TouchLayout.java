package it.gameplayer;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Rect;
import android.os.Bundle;
import android.view.KeyEvent;
import java.util.*;

/** Positions use the available travel of each button, excluding its own width and height. */
final class TouchLayout {
  static final class Slot {
    static final Slot A = new Slot(KeyEvent.KEYCODE_BUTTON_A, "A", 1, 2);
    static final Slot B = new Slot(KeyEvent.KEYCODE_BUTTON_B, "B", 2, 1);
    static final Slot MENU = new Slot(KeyEvent.KEYCODE_MENU, "☰", 0, 0);
    static final Slot[] STANDARD = {
        A, B,
        new Slot(KeyEvent.KEYCODE_BUTTON_X, "X", 0, 1),
        new Slot(KeyEvent.KEYCODE_BUTTON_Y, "Y", 1, 0),
        new Slot(KeyEvent.KEYCODE_DPAD_UP, "↑", 1, 0),
        new Slot(KeyEvent.KEYCODE_DPAD_LEFT, "←", 0, 1),
        new Slot(KeyEvent.KEYCODE_DPAD_DOWN, "↓", 1, 2),
        new Slot(KeyEvent.KEYCODE_DPAD_RIGHT, "→", 2, 1),
        new Slot(KeyEvent.KEYCODE_BUTTON_L1, "LB", 0, 0),
        new Slot(KeyEvent.KEYCODE_BUTTON_R1, "RB", 1, 0),
        MENU
    };
    final int key, column, row;
    final String id, symbol;

    Slot(int key, String symbol, int column, int row) {
      this.key = key;
      this.id = "pad:" + key;
      this.symbol = symbol;
      this.column = column;
      this.row = row;
    }

    Slot(String action) {
      id = action;
      symbol = null;
      key = column = row = 0;
    }

    boolean added() {
      return symbol == null;
    }

    String action(InputMapping mapping) {
      if (added()) return id;
      return this == MENU ? "overlay" : mapping.action(key);
    }

    String label(String action, KeyboardKeys keyboard, Context context) {
      if (this == MENU || (!added() && action.equals(InputMapping.defaultAction(key)))) return symbol;
      if (action.equals("overlay")) return MENU.symbol;
      if (action.equals("click")) return "◉";
      if (action.equals("none")) return "—";
      return keyboard.label(context, "key:" + InputMapping.webKey(action));
    }

    boolean top() {
      return key == KeyEvent.KEYCODE_BUTTON_L1 || key == KeyEvent.KEYCODE_BUTTON_R1 || this == MENU;
    }
  }

  static final int MIN_DP = 24;
  final KeyboardKeys keyboard;
  final Map<String, Slot> slots = new LinkedHashMap<>();
  private final SharedPreferences preferences, general;
  private final float density;
  private final int spacing;
  private final Bundle draft;

  private static SharedPreferences preferences(Context context, String gameId) {
    return context.getSharedPreferences(
        gameId == null ? "touch_layout" : "touch_layout_game_" + Io.hash(gameId), 0);
  }

  static void clearGame(Context context, String gameId) {
    if (gameId != null) preferences(context, gameId).edit().clear().apply();
  }

  TouchLayout(Context context, String gameId, Bundle pending) {
    keyboard = new KeyboardKeys(context);
    for (Slot slot : Slot.STANDARD) slots.put(slot.id, slot);
    for (String action : InputMapping.ACTIONS)
      if (!action.equals("none")) slots.put(action, new Slot(action));
    for (KeyboardKeys.Key key : keyboard.keys) slots.put(key.action(), new Slot(key.action()));
    preferences = preferences(context, gameId);
    general = gameId == null ? null : preferences(context, null);
    density = context.getResources().getDisplayMetrics().density;
    spacing = context.getSharedPreferences("settings", 0).getInt("touchSize", 58);
    draft = pending == null ? new Bundle() : new Bundle(pending);
    if (pending == null)
      for (Map.Entry<String, ?> entry : preferences.getAll().entrySet())
        if (entry.getValue() instanceof Float)
          draft.putFloat(entry.getKey(), (Float) entry.getValue());
  }

  Bundle snapshot() {
    return new Bundle(draft);
  }

  void save() {
    SharedPreferences.Editor editor = preferences.edit().clear();
    for (String key : draft.keySet()) editor.putFloat(key, draft.getFloat(key));
    editor.apply();
  }

  private static String key(Slot slot, boolean wide) {
    return (wide ? "land." : "port.") + slot.id + ".";
  }

  private float value(String name, float fallback) {
    float result = draft.containsKey(name) ? draft.getFloat(name)
        : general != null ? general.getFloat(name, fallback) : fallback;
    return Float.isFinite(result) ? result : fallback;
  }

  void reset(Slot slot, boolean wide) {
    String prefix = key(slot, wide);
    draft.remove(prefix + "x");
    draft.remove(prefix + "y");
    draft.remove(prefix + "size");
  }

  void resetAll(boolean wide) {
    String prefix = wide ? "land." : "port.";
    for (String name : new ArrayList<>(draft.keySet()))
      if (name.startsWith(prefix)) draft.remove(name);
  }

  boolean visible(Slot slot, boolean wide) {
    return slot == Slot.MENU || value(key(slot, wide) + "visible", slot.added() ? 0 : 1) != 0;
  }

  void remove(Slot slot, boolean wide) {
    if (slot != Slot.MENU) draft.putFloat(key(slot, wide) + "visible", 0);
  }

  void add(Slot slot, int width, int height) {
    boolean wide = width > height;
    if (visible(slot, wide)) return;
    String prefix = key(slot, wide);
    draft.putFloat(prefix + "visible", 1);
    if (!slot.added() || value(prefix + "x", -1) >= 0) return;
    List<Rect> used = new ArrayList<>();
    for (Slot other : slots.values())
      if (slot != other && visible(other, wide)) used.add(bounds(other, width, height));
    Rect target = bounds(slot, width, height);
    int step = target.width() + Math.round(4 * density);
    int center = (width - target.width()) / 2;
    for (int y = step; y + target.height() <= height; y += step) {
      for (int i = 0; i <= width / step; i++) {
        int x = center + (i % 2 == 0 ? i / 2 : -(i + 1) / 2) * step;
        if (x < 0 || x + target.width() > width) continue;
        target.offsetTo(x, y);
        if (used.stream().noneMatch(r -> Rect.intersects(r, target))) {
          move(slot, width, height, x, y);
          return;
        }
      }
    }
  }

  private static float aspect(Slot slot) {
    return slot == Slot.MENU ? 52f / 46 : slot.top() ? 60f / 46 : 1;
  }

  int maxSize(Slot slot, int width, int height) {
    return Math.max(MIN_DP, (int) (Math.min(width / aspect(slot), height) / density));
  }

  private float step(int width, int height) {
    return Math.min(spacing * density, Math.min((width - 8 * density) / 6f, height / 4f));
  }

  int size(Slot slot, int width, int height) {
    float standard = slot.top() ? 46 : step(width, height) / density - 4;
    int dp = Math.round(value(key(slot, width > height) + "size", standard));
    return Math.max(MIN_DP, Math.min(dp, maxSize(slot, width, height)));
  }

  private static int clamp(float position, int travel) {
    return Math.max(0, Math.min(travel, Math.round(position)));
  }

  Rect bounds(Slot slot, int width, int height) {
    String prefix = key(slot, width > height);
    float size = size(slot, width, height) * density;
    int w = Math.min(width, Math.round(size * aspect(slot)));
    int h = Math.min(height, Math.round(size));
    float inset = 4 * density;
    float step = step(width, height);
    boolean left = slot.key >= KeyEvent.KEYCODE_DPAD_UP && slot.key <= KeyEvent.KEYCODE_DPAD_RIGHT;
    float x = slot.top() ? (slot == Slot.MENU ? width - inset - w : inset + slot.column * 62 * density)
        : (left ? inset : width - inset - 3 * step) + slot.column * step;
    float y = slot.top() ? inset : height - inset - (3 - slot.row) * step;
    if (slot.added()) {
      x = (width - w) / 2f;
      y = (height - h) / 2f;
    }
    int travelX = width - w, travelY = height - h;
    int l = clamp(value(prefix + "x", x / Math.max(1, travelX)) * travelX, travelX);
    int t = clamp(value(prefix + "y", y / Math.max(1, travelY)) * travelY, travelY);
    return new Rect(l, t, l + w, t + h);
  }

  void move(Slot slot, int width, int height, float left, float top) {
    Rect rect = bounds(slot, width, height);
    String prefix = key(slot, width > height);
    int dx = width - rect.width(), dy = height - rect.height();
    if (dx > 0) draft.putFloat(prefix + "x", clamp(left, dx) / (float) dx);
    if (dy > 0) draft.putFloat(prefix + "y", clamp(top, dy) / (float) dy);
  }

  void resize(Slot slot, int width, int height, int dp) {
    Rect before = bounds(slot, width, height);
    draft.putFloat(key(slot, width > height) + "size",
        Math.max(MIN_DP, Math.min(dp, maxSize(slot, width, height))));
    Rect after = bounds(slot, width, height);
    move(slot, width, height, before.exactCenterX() - after.width() / 2f,
        before.exactCenterY() - after.height() / 2f);
  }
}
