package it.gameplayer;

import android.content.pm.ActivityInfo;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import it.gameplayer.TouchLayout.Slot;
import java.util.ArrayList;
import java.util.List;

public final class TouchLayoutActivity extends ControllerActivity {
  private final List<Slot> active = new ArrayList<>();
  private TouchLayout layout;
  private TouchControls preview;
  private MenuTheme theme;
  private ScrollView tools;
  private Button picker, rotate, remove;
  private TextView sizeText, hint;
  private SeekBar slider;
  private Slot selected = Slot.A;
  private boolean perGame, dirty, dragging;
  private float startX, startY;
  private Rect startBounds;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    String id = getIntent().getStringExtra("game");
    perGame = id != null;
    theme = MenuTheme.of(this);
    layout = new TouchLayout(this, id, state == null ? null : state.getBundle("draft"));
    if (state != null) {
      selected = layout.slots.getOrDefault(state.getString("slot"), Slot.A);
      dirty = state.getBoolean("dirty");
    }
    getWindow().setDecorFitsSystemWindows(false);
    FrameLayout root = new FrameLayout(this);
    root.setBackground(theme.backdrop());
    root.setOnApplyWindowInsetsListener((v, insets) -> {
      Insets edges = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      v.setPadding(edges.left, edges.top, edges.right, edges.bottom);
      return insets;
    });
    FrameLayout stage = new FrameLayout(this);
    root.addView(stage, new FrameLayout.LayoutParams(-1, -1));
    stage.addView(new View(this) {
      final Paint dots = new Paint(Paint.ANTI_ALIAS_FLAG);
      @Override
      protected void onDraw(Canvas canvas) {
        int step = Ui.dp(getContext(), 24);
        dots.setColor(theme.muted);
        dots.setAlpha(70);
        for (int x = getWidth() / 2 % step; x < getWidth(); x += step)
          for (int y = getHeight() / 2 % step; y < getHeight(); y += step)
            canvas.drawCircle(x, y, Ui.dp(getContext(), 1), dots);
      }
    }, new FrameLayout.LayoutParams(-1, -1));
    preview = new TouchControls(this, layout, new InputMapping(this, id), true, true);
    stage.addView(preview, new FrameLayout.LayoutParams(-1, -1));
    // Keep focus while dragging so the next D-pad press moves the button immediately.
    preview.setFocusableInTouchMode(true);
    preview.requestFocus();
    preview.setOnClickListener(v -> moveTools());
    for (Slot slot : preview.slots()) bindDrag(slot);
    buildTools();
    int margin = Ui.dp(this, 8);
    FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER);
    params.setMargins(margin, margin, margin, margin);
    stage.addView(tools, params);
    preview.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
      if (r - l != or - ol || b - t != ob - ot) {
        tools.setTranslationX(0);
        tools.setTranslationY(0);
        updateSelection(selected);
      }
    });
    tools.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> avoidSelection());
    setContentView(root);
    root.requestApplyInsets();
  }

  private Button compact(String text, Runnable click) {
    Button b = Ui.button(this, text, click);
    b.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
    b.setMinWidth(0);
    b.setMinimumWidth(0);
    b.setMaxLines(1);
    b.setAutoSizeTextTypeUniformWithConfiguration(9, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP);
    return b;
  }

  private void buildTools() {
    int gap = Ui.dp(this, 10), target = Ui.dp(this, 48);
    tools = new ScrollView(this) {
      @Override
      protected void onMeasure(int widthSpec, int heightSpec) {
        int available = MeasureSpec.getSize(widthSpec);
        int width = Math.min(available, Ui.dp(getContext(), 354));
        if (available > MeasureSpec.getSize(heightSpec))
          width = Math.min(width, Math.max(Ui.dp(getContext(), 288), available * 43 / 100));
        super.onMeasure(MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY), heightSpec);
      }
    };
    tools.setBackground(theme.shape(this, theme.surface, theme.selected));
    tools.setElevation(Ui.dp(this, 6));
    tools.setClickable(true);
    tools.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    LinearLayout panel = Ui.column(this);
    panel.setPadding(gap, gap, gap, gap);
    tools.addView(panel, new ScrollView.LayoutParams(-1, -2));
    LinearLayout header = Ui.row(this);
    TextView title = Ui.text(this, getString(perGame ? R.string.touch_game : R.string.touch_general),
        14, Ui.GREEN);
    title.setTypeface(null, Typeface.BOLD);
    title.setPadding(gap, 0, 0, 0);
    header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
    rotate = compact("", this::rotate);
    rotate.setContentDescription(getString(R.string.touch_rotate));
    header.addView(rotate, new LinearLayout.LayoutParams(Ui.dp(this, 122), target));
    panel.addView(header, new LinearLayout.LayoutParams(-1, -2));
    picker = compact("", this::choose);
    picker.setBackground(theme.shape(this, theme.selected, 0));
    panel.addView(picker, new LinearLayout.LayoutParams(-1, target));
    LinearLayout size = Ui.row(this);
    Button smaller = compact("−", () -> resize(currentSize() - 2));
    smaller.setContentDescription(getString(R.string.touch_smaller));
    size.addView(smaller, new LinearLayout.LayoutParams(target, target));
    slider = new SeekBar(this);
    slider.setContentDescription(getString(R.string.touch_size_title));
    slider.setMin(TouchLayout.MIN_DP);
    slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
      public void onProgressChanged(SeekBar bar, int value, boolean user) {
        if (user) resize(value);
      }
      public void onStartTrackingTouch(SeekBar bar) {}
      public void onStopTrackingTouch(SeekBar bar) {
        bar.post(TouchLayoutActivity.this::avoidSelection);
      }
    });
    size.addView(slider, new LinearLayout.LayoutParams(0, target, 1));
    Button larger = compact("+", () -> resize(currentSize() + 2));
    larger.setContentDescription(getString(R.string.touch_larger));
    size.addView(larger, new LinearLayout.LayoutParams(target, target));
    sizeText = Ui.text(this, "", 13, Ui.TEXT);
    sizeText.setGravity(Gravity.CENTER);
    size.addView(sizeText, new LinearLayout.LayoutParams(Ui.dp(this, 64), -2));
    panel.addView(size, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout buttons = Ui.row(this);
    Ui.weighted(buttons, compact(getString(R.string.touch_add), this::chooseNew));
    remove = compact(getString(R.string.touch_remove), this::removeSelected);
    Ui.weighted(buttons, remove);
    panel.addView(buttons, new LinearLayout.LayoutParams(-1, -2));
    hint = Ui.text(this, "", 12, Ui.MUTED);
    hint.setGravity(Gravity.CENTER);
    hint.setPadding(0, 0, 0, gap);
    panel.addView(hint, new LinearLayout.LayoutParams(-1, -2));
    LinearLayout actions = Ui.row(this);
    Ui.weighted(actions, compact(getString(R.string.cancel), this::handleBack));
    Ui.weighted(actions, compact(getString(R.string.controls_reset), this::reset));
    Button save = compact(getString(R.string.save), this::save);
    save.setBackground(theme.shape(this, theme.accent, 0));
    save.setTextColor(theme.bg);
    save.setTypeface(null, Typeface.BOLD);
    Ui.weighted(actions, save);
    panel.addView(actions, new LinearLayout.LayoutParams(-1, -2));
  }

  @Override
  protected void onResume() {
    super.onResume();
    WindowInsetsController bars = getWindow().getInsetsController();
    if (bars != null) {
      bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      bars.hide(WindowInsets.Type.systemBars());
    }
    devicesChanged();
  }

  @Override
  protected void devicesChanged() {
    hint.setText(connected() ? R.string.touch_pad_hint : R.string.touch_drag_hint);
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putBundle("draft", layout.snapshot());
    state.putString("slot", selected.id);
    state.putBoolean("dirty", dirty);
    super.onSaveInstanceState(state);
  }

  private boolean wide() {
    return preview.getWidth() > preview.getHeight();
  }

  private void rotate() {
    setRequestedOrientation(wide() ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
  }

  private int currentSize() {
    return layout.size(selected, preview.getWidth(), preview.getHeight());
  }

  private Rect bounds() {
    return layout.bounds(selected, preview.getWidth(), preview.getHeight());
  }

  private void refresh() {
    int w = preview.getWidth(), h = preview.getHeight();
    if (w == 0 || h == 0) return;
    rotate.setText(getString(R.string.touch_orientation,
        getString(wide() ? R.string.landscape : R.string.portrait)));
    slider.setMax(layout.maxSize(selected, w, h));
    slider.setProgress(currentSize());
    sizeText.setText(getString(R.string.touch_dp, currentSize()));
    preview.requestLayout();
    avoidSelection();
  }

  private void updateSelection(Slot preferred) {
    active.clear();
    for (Slot slot : preview.slots())
      if (layout.visible(slot, wide())) active.add(slot);
    select(active.contains(preferred) ? preferred : active.get(0));
  }

  private void rebuild(Slot preferred) {
    dirty = true;
    preview.rebuild();
    for (Slot slot : preview.slots()) bindDrag(slot);
    updateSelection(preferred);
  }

  private void select(Slot slot) {
    if (preview.button(selected) != null) preview.button(selected).setBackground(theme.button(this));
    selected = slot;
    Button button = preview.button(slot);
    button.setBackground(theme.shape(this, theme.selected, theme.accent));
    button.bringToFront();
    picker.setText(getString(R.string.touch_picker, button.getContentDescription()));
    remove.setEnabled(slot != Slot.MENU);
    remove.setAlpha(remove.isEnabled() ? 1f : .4f);
    refresh();
  }

  private void choose() {
    List<Slot> choices = new ArrayList<>(active);
    List<String> labels = new ArrayList<>();
    labels.add(getString(R.string.touch_add));
    Slot current = selected;
    if (current != Slot.MENU)
      labels.add(getString(R.string.touch_remove_one, preview.button(current).getContentDescription()));
    int start = labels.size();
    for (Slot slot : choices) labels.add(preview.button(slot).getContentDescription().toString());
    new PadDialog.Builder(this).setTitle(R.string.touch_select)
        .setItems(labels.toArray(new String[0]), (dialog, index) -> {
          if (index == 0) chooseNew();
          else if (index < start) {
            if (selected == current) removeSelected();
          } else if (active.contains(choices.get(index - start))) select(choices.get(index - start));
        }).setNegativeButton(R.string.cancel, null).show();
  }

  private void chooseNew() {
    List<String> choices = new ArrayList<>();
    List<Slot> hidden = new ArrayList<>();
    choices.add(getString(R.string.keys_actions));
    for (int label : KeyboardKeys.LABELS) choices.add(getString(label));
    int groups = choices.size();
    for (Slot slot : Slot.STANDARD) {
      if (!layout.visible(slot, wide())) {
        choices.add(getString(R.string.touch_restore_button, slot.symbol));
        hidden.add(slot);
      }
    }
    new PadDialog.Builder(this).setTitle(R.string.touch_add)
        .setItems(choices.toArray(new String[0]), (dialog, index) -> {
          if (index >= groups) add(hidden.get(index - groups));
          else layout.keyboard.chooseAction(this, getString(R.string.touch_add), index, null,
              this::chooseNew, action -> add(layout.slots.get(action)));
        }).setNegativeButton(R.string.cancel, null).show();
  }

  private void add(Slot slot) {
    if (active.contains(slot)) {
      select(slot);
      return;
    }
    layout.add(slot, preview.getWidth(), preview.getHeight());
    rebuild(slot);
  }

  private void removeSelected() {
    if (selected == Slot.MENU) return;
    layout.remove(selected, wide());
    rebuild(active.get((active.indexOf(selected) + 1) % active.size()));
  }

  private void moveTools() {
    dockTools((wide() ? tools.getTranslationX() : tools.getTranslationY()) < 0);
  }

  private void dockTools(boolean end) {
    int margin = Ui.dp(this, 8);
    int direction = end ? 1 : -1;
    tools.setTranslationX(wide() ? direction * Math.max(0, tools.getLeft() - margin) : 0);
    tools.setTranslationY(wide() ? 0 : direction * Math.max(0, tools.getTop() - margin));
  }

  private void avoidSelection() {
    if (dragging || slider.isPressed() || tools.getHeight() == 0) return;
    Rect dock = new Rect();
    tools.getHitRect(dock);
    Rect button = bounds();
    if (Rect.intersects(button, dock)) {
      dockTools(wide() ? button.centerX() <= preview.getWidth() / 2
          : button.centerY() <= preview.getHeight() / 2);
    }
  }

  // Taps go through performClick in drag(). The picker also works without dragging.
  @android.annotation.SuppressLint("ClickableViewAccessibility")
  private void bindDrag(Slot slot) {
    Button button = preview.button(slot);
    button.setOnClickListener(v -> select(slot));
    button.setOnTouchListener((v, e) -> drag(slot, e));
  }

  private boolean drag(Slot slot, MotionEvent event) {
    switch (event.getActionMasked()) {
      case MotionEvent.ACTION_DOWN:
        dragging = true;
        select(slot);
        startBounds = bounds();
        startX = event.getRawX();
        startY = event.getRawY();
        break;
      case MotionEvent.ACTION_MOVE:
      case MotionEvent.ACTION_UP:
        float dx = event.getRawX() - startX, dy = event.getRawY() - startY;
        if (tools.getVisibility() == View.VISIBLE
            && Math.hypot(dx, dy) < ViewConfiguration.get(this).getScaledTouchSlop()) {
          if (event.getActionMasked() == MotionEvent.ACTION_UP) preview.button(slot).performClick();
        } else {
          tools.setVisibility(View.INVISIBLE);
          move(startBounds.left + dx, startBounds.top + dy);
        }
        if (event.getActionMasked() == MotionEvent.ACTION_MOVE) return true;
        break;
      case MotionEvent.ACTION_CANCEL:
        break;
      default:
        return true;
    }
    if (event.getActionMasked() != MotionEvent.ACTION_DOWN) {
      dragging = false;
      tools.setVisibility(View.VISIBLE);
      avoidSelection();
    }
    return true;
  }

  private void move(float left, float top) {
    layout.move(selected, preview.getWidth(), preview.getHeight(), left, top);
    dirty = true;
    preview.requestLayout();
    avoidSelection();
  }

  private void resize(int size) {
    layout.resize(selected, preview.getWidth(), preview.getHeight(), size);
    dirty = true;
    refresh();
  }

  private void reset() {
    Slot current = selected;
    String[] options = {getString(R.string.touch_reset_one, preview.button(current).getText()),
        getString(R.string.touch_reset_all, getString(wide() ? R.string.landscape : R.string.portrait))};
    boolean orientation = wide();
    new PadDialog.Builder(this)
        .setTitle(perGame ? R.string.controls_reset_game : R.string.touch_defaults)
        .setItems(options, (d, index) -> {
          if (index == 1) layout.resetAll(orientation);
          else layout.reset(current, orientation);
          rebuild(selected);
        }).setNegativeButton(R.string.cancel, null).show();
  }

  private void save() {
    layout.save();
    finish();
  }

  @Override
  protected void handleBack() {
    if (!dirty) {
      finish();
      return;
    }
    new PadDialog.Builder(this).setTitle(R.string.touch_discard)
        .setPositiveButton(R.string.keep_editing, null)
        .setNegativeButton(R.string.discard, (d, w) -> finish()).show();
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    int key = event.getKeyCode();
    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
    if (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT) {
      if (down) {
        Rect r = bounds();
        int step = Ui.dp(this, 4);
        move(r.left + (key == KeyEvent.KEYCODE_DPAD_LEFT ? -step :
                key == KeyEvent.KEYCODE_DPAD_RIGHT ? step : 0),
            r.top + (key == KeyEvent.KEYCODE_DPAD_UP ? -step :
                key == KeyEvent.KEYCODE_DPAD_DOWN ? step : 0));
      }
      return true;
    }
    if (!controller(event)) return super.dispatchKeyEvent(event);
    if (key == KeyEvent.KEYCODE_BUTTON_X || key == KeyEvent.KEYCODE_BUTTON_Y) {
      if (down) resize(currentSize() + (key == KeyEvent.KEYCODE_BUTTON_X ? -2 : 2));
      return true;
    }
    if (down) return true;
    stopNavigation();
    switch (key) {
      case KeyEvent.KEYCODE_BUTTON_L1:
      case KeyEvent.KEYCODE_BUTTON_R1:
        int offset = key == KeyEvent.KEYCODE_BUTTON_L1 ? -1 : 1;
        select(active.get((active.indexOf(selected) + offset + active.size()) % active.size()));
        break;
      case KeyEvent.KEYCODE_BUTTON_A: choose(); break;
      case KeyEvent.KEYCODE_BUTTON_B: handleBack(); break;
      case KeyEvent.KEYCODE_BUTTON_START: save(); break;
      case KeyEvent.KEYCODE_BUTTON_SELECT: reset(); break;
      case KeyEvent.KEYCODE_BUTTON_THUMBR: rotate(); break;
    }
    return true;
  }
}
