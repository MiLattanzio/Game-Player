package it.gameplayer;

import android.content.Context;
import android.graphics.Rect;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import java.util.*;

/** The editor and the player use the same buttons, labels and hit rectangles. */
@android.annotation.SuppressLint("ViewConstructor") // Created in code with a specific game profile.
final class TouchControls extends ViewGroup {
  private final TouchLayout layout;
  private final Map<TouchLayout.Slot, Button> buttons = new LinkedHashMap<>();
  private final InputMapping mapping;
  private final boolean showPad, editing;

  TouchControls(Context context, TouchLayout layout, InputMapping mapping, boolean showPad,
      boolean editing) {
    super(context);
    this.layout = layout;
    this.mapping = mapping;
    this.showPad = showPad;
    this.editing = editing;
    setDescendantFocusability(FOCUS_BLOCK_DESCENDANTS);
    rebuild();
  }

  void rebuild() {
    removeAllViews();
    buttons.clear();
    Context context = getContext();
    KeyboardKeys keyboard = layout.keyboard;
    for (TouchLayout.Slot slot : layout.slots.values()) {
      if (!showPad && slot != TouchLayout.Slot.MENU) continue;
      if (!layout.visible(slot, true) && !layout.visible(slot, false)) continue;
      String action = slot.action(mapping);
      if (!editing && action.equals("none")) continue;
      Button button = Ui.button(context, slot.label(action, keyboard, context), () -> {});
      button.setTag(slot);
      String label = keyboard.label(context, action);
      button.setContentDescription(slot.added() ? label : slot.symbol + " · " + label);
      button.setPadding(Ui.dp(context, 2), 0, Ui.dp(context, 2), 0);
      button.setMaxLines(1);
      button.setAutoSizeTextTypeUniformWithConfiguration(6, 18, 1, TypedValue.COMPLEX_UNIT_SP);
      button.setFocusable(false);
      if (!editing) button.setAlpha(slot.top() ? .85f : .7f);
      buttons.put(slot, button);
      addView(button);
    }
    button(TouchLayout.Slot.MENU).bringToFront();
  }

  Set<TouchLayout.Slot> slots() {
    return buttons.keySet();
  }

  Button button(TouchLayout.Slot slot) {
    return buttons.get(slot);
  }

  @Override
  protected void onMeasure(int widthSpec, int heightSpec) {
    int width = MeasureSpec.getSize(widthSpec), height = MeasureSpec.getSize(heightSpec);
    setMeasuredDimension(width, height);
    for (int i = 0; i < getChildCount(); i++) {
      View child = getChildAt(i);
      TouchLayout.Slot slot = (TouchLayout.Slot) child.getTag();
      child.setVisibility(layout.visible(slot, width > height) ? VISIBLE : GONE);
      if (child.getVisibility() == GONE) continue;
      Rect r = layout.bounds(slot, width, height);
      child.measure(MeasureSpec.makeMeasureSpec(r.width(), MeasureSpec.EXACTLY),
          MeasureSpec.makeMeasureSpec(r.height(), MeasureSpec.EXACTLY));
    }
  }

  @Override
  protected void onLayout(boolean changed, int l, int t, int r, int b) {
    for (int i = 0; i < getChildCount(); i++) {
      View child = getChildAt(i);
      if (child.getVisibility() == GONE) continue;
      Rect rect = layout.bounds((TouchLayout.Slot) child.getTag(), r - l, b - t);
      child.layout(rect.left, rect.top, rect.right, rect.bottom);
    }
  }
}
