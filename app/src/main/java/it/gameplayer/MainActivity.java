package it.gameplayer;

import android.app.*;
import android.content.*;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.*;
import android.text.TextUtils;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class MainActivity extends ControllerActivity {
  private static final int PICK_FOLDER = 20;
  private static final String[] CATEGORIES = {"Tutti", "Preferiti", "Recenti"};
  private static final int[] CATEGORY_LABELS = {R.string.all, R.string.favorites, R.string.recent};

  private String categoryLabel(String category) {
    return getString(CATEGORY_LABELS[Arrays.asList(CATEGORIES).indexOf(category)]);
  }

  private Library library;
  private AppUpdates updates;
  private GridView grid;
  private GameGridAdapter adapter;
  private TextView status, footer;
  private LinearLayout empty;
  private ScrollView emptyScroll;
  private MenuTheme renderedTheme;
  private final List<Button> emptyButtons = new ArrayList<>();
  private final List<Button> toolbar = new ArrayList<>();
  private final List<Button> tabs = new ArrayList<>();
  private String filter = "", category = "Tutti", selectedId = "";
  private LibraryOrder order = LibraryOrder.TITLE_ASC;
  private int selectedIndex, columns;
  private volatile int dateGeneration;
  private boolean scanning, readingDates;
  private final AtomicBoolean cancel = new AtomicBoolean();
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final ExecutorService dates = Executors.newSingleThreadExecutor();
  private ProgressDialog progress;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    updates = new AppUpdates(this, this::updateHint);
    getWindow().setDecorFitsSystemWindows(false);
    getWindow().setStatusBarColor(Ui.BG);
    getWindow().setNavigationBarColor(Ui.BG);
    order = LibraryOrder.parse(getPreferences(MODE_PRIVATE).getString("order", "TITLE_ASC"));
    if (state != null) {
      filter = state.getString("filter", "");
      category = state.getString("category", "Tutti");
      selectedId = state.getString("selectedId", "");
    }
    adapter = new GameGridAdapter(this);
    load();
    if (library != null) render();
    if (state == null && !OnboardingActivity.completed(this))
      startActivity(new Intent(this, OnboardingActivity.class));
  }

  private void load() {
    try {
      library = new Library(this);
    } catch (Exception e) {
      Ui.error(this, e);
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    updates.resume();
    if (library != null && !scanning) {
      load();
      if (renderedTheme != MenuTheme.of(this)) render();
      else renderCards();
      refreshSaveDates();
      if (OnboardingActivity.completed(this)) updates.checkIfDue();
    }
  }

  @Override
  protected void onPause() {
    updates.pause();
    dateGeneration++;
    readingDates = false;
    super.onPause();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putString("filter", filter);
    state.putString("category", category);
    state.putString("selectedId", selectedId);
    super.onSaveInstanceState(state);
  }

  @Override
  public void onConfigurationChanged(Configuration configuration) {
    super.onConfigurationChanged(configuration);
    if (library != null) render();
  }

  private void render() {
    boolean landscape = getResources().getConfiguration().screenWidthDp >= 700;
    renderedTheme = MenuTheme.of(this);
    renderedTheme.applyWindow(this);
    columns =
        Math.max(1, getResources().getConfiguration().screenWidthDp / renderedTheme.columnWidth);
    LinearLayout root = Ui.column(this);
    root.setBackground(renderedTheme.backdrop());
    root.setOnApplyWindowInsetsListener((view, insets) -> {
      android.graphics.Insets edges =
          insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      view.setPadding(
          Ui.dp(this, 12) + edges.left,
          Ui.dp(this, 6) + edges.top,
          Ui.dp(this, 12) + edges.right,
          Ui.dp(this, 4) + edges.bottom);
      return insets;
    });
    toolbar.clear();
    tabs.clear();
    LinearLayout header = Ui.row(this);
    LinearLayout brand = Ui.column(this);
    TextView title = Ui.text(this, "GamePlayer", 20, Ui.TEXT);
    title.setTypeface(null, Typeface.BOLD);
    brand.addView(title);
    status = Ui.text(this, "", 11, Ui.MUTED);
    status.setSingleLine();
    status.setEllipsize(TextUtils.TruncateAt.END);
    brand.addView(status);
    header.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
    LinearLayout filters = Ui.row(this);
    for (String label : CATEGORIES) {
      Button tab =
          smallButton(
              categoryLabel(label),
              getString(R.string.filter_label, categoryLabel(label)),
              () -> chooseCategory(label));
      tabs.add(tab);
      LinearLayout.LayoutParams params =
          new LinearLayout.LayoutParams(
              landscape ? Ui.dp(this, label.equals("Preferiti") ? 83 : 64) : 0,
              Ui.dp(this, 44),
              landscape ? 0 : 1);
      params.setMargins(Ui.dp(this, 3), 0, Ui.dp(this, 3), 0);
      filters.addView(tab, params);
    }
    if (landscape) header.addView(filters);
    Button search = smallButton("⌕", getString(R.string.search_games), this::search);
    search.setTextSize(27);
    addTool(header, search, 48);
    addTool(
        header,
        smallButton(getString(R.string.sort), getString(R.string.sort_games), this::sort),
        76);
    addTool(header, smallButton("+", getString(R.string.add_games), this::addMenu), 44);
    Button more = smallButton("⋮", getString(R.string.library_menu), this::menu);
    more.setTextSize(25);
    addTool(header, more, 48);
    root.addView(header, new LinearLayout.LayoutParams(-1, Ui.dp(this, 52)));
    if (!landscape) {
      toolbar.removeAll(tabs);
      toolbar.addAll(tabs);
      LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, Ui.dp(this, 48));
      params.topMargin = Ui.dp(this, 4);
      root.addView(filters, params);
    }
    FrameLayout content = new FrameLayout(this);
    LinearLayout.LayoutParams contentParams = new LinearLayout.LayoutParams(-1, 0, 1);
    contentParams.topMargin = Ui.dp(this, 8);
    root.addView(content, contentParams);
    grid = new GridView(this);
    grid.setNumColumns(columns);
    grid.setHorizontalSpacing(Ui.dp(this, 8));
    grid.setVerticalSpacing(Ui.dp(this, 8));
    grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
    grid.setSelector(new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT));
    grid.setDrawSelectorOnTop(false);
    grid.setClipToPadding(false);
    grid.setFocusableInTouchMode(true);
    grid.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    grid.setAdapter(adapter);
    grid.setOnItemClickListener((parent, view, position, id) -> {
      selectGame(position, false);
      details(adapter.getItem(position));
    });
    grid.setOnItemSelectedListener(
        new AdapterView.OnItemSelectedListener() {
          public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
            if (position >= 0 && position < adapter.getCount()) {
              selectedIndex = position;
              selectedId = adapter.getItem(position).id;
              highlight();
            }
          }

          public void onNothingSelected(AdapterView<?> parent) {}
        });
    grid.setOnFocusChangeListener((view, focused) -> highlight());
    content.addView(grid, new FrameLayout.LayoutParams(-1, -1));
    emptyScroll = new ScrollView(this);
    emptyScroll.setFillViewport(true);
    emptyScroll.setFocusable(false);
    empty = Ui.column(this);
    empty.setGravity(Gravity.CENTER);
    empty.setPadding(Ui.dp(this, 24), Ui.dp(this, 12), Ui.dp(this, 24), Ui.dp(this, 12));
    emptyScroll.addView(empty, new ScrollView.LayoutParams(-1, -1));
    content.addView(emptyScroll, new FrameLayout.LayoutParams(-1, -1));
    footer = Ui.text(this, "", 11, Ui.MUTED);
    footer.setOnClickListener(v -> updates.show());
    footer.setFocusable(false);
    footer.setSingleLine();
    footer.setEllipsize(TextUtils.TruncateAt.END);
    footer.setGravity(Gravity.CENTER_VERTICAL);
    root.addView(footer, new LinearLayout.LayoutParams(-1, Ui.dp(this, 26)));
    setContentView(root);
    root.requestApplyInsets();
    renderCards();
    grid.post(() -> {
      if (adapter.getCount() > 0) selectGame(selectedIndex, true);
      else focusGames();
    });
  }

  private Button smallButton(String label, String description, Runnable click) {
    Button button = Ui.button(this, label, click);
    button.setContentDescription(description);
    button.setPadding(Ui.dp(this, 6), 0, Ui.dp(this, 6), 0);
    button.setMinWidth(0);
    button.setMinimumWidth(0);
    button.setMinHeight(0);
    button.setMinimumHeight(0);
    button.setTextSize(12);
    button.setSingleLine();
    button.setFocusableInTouchMode(true);
    button.setBackground(renderedTheme.button(this));
    button.setOnFocusChangeListener((view, focused) -> {
      highlight();
    });
    toolbar.add(button);
    return button;
  }

  private void addTool(LinearLayout row, Button button, int width) {
    LinearLayout.LayoutParams params =
        new LinearLayout.LayoutParams(Ui.dp(this, width), Ui.dp(this, 44));
    params.leftMargin = Ui.dp(this, 6);
    row.addView(button, params);
  }

  private void renderCards() {
    if (grid == null) return;
    adapter.games.clear();
    adapter.order = order;
    for (Game game : library.games)
      if (game.title.toLowerCase(Locale.ROOT).contains(filter.toLowerCase(Locale.ROOT))
          && (!category.equals("Preferiti") || game.favorite)
          && (!category.equals("Recenti") || game.lastPlayed > 0)) adapter.games.add(game);
    adapter.games.sort(order.comparator());
    selectedIndex = 0;
    for (int i = 0; i < adapter.getCount(); i++)
      if (adapter.getItem(i).id.equals(selectedId)) {
        selectedIndex = i;
        break;
      }
    selectedId = adapter.getCount() == 0 ? "" : adapter.getItem(selectedIndex).id;
    adapter.selected = selectedIndex;
    adapter.active = grid.hasFocus();
    adapter.notifyDataSetChanged();
    grid.setVisibility(adapter.getCount() == 0 ? View.GONE : View.VISIBLE);
    emptyScroll.setVisibility(adapter.getCount() == 0 ? View.VISIBLE : View.GONE);
    if (adapter.getCount() == 0) {
      int focused = emptyButtons.indexOf(getCurrentFocus());
      emptyButtons.clear();
      empty.removeAllViews();
      boolean noLibrary = library.games.isEmpty();
      LinearLayout card = Ui.column(this);
      card.setGravity(Gravity.CENTER_HORIZONTAL);
      empty.addView(
          card,
          new LinearLayout.LayoutParams(
              Math.min(
                  Ui.dp(this, 520),
                  getResources().getDisplayMetrics().widthPixels - Ui.dp(this, 72)),
              -2));
      TextView symbol = Ui.text(this, noLibrary ? "+" : "⌕", 44, Ui.GREEN);
      symbol.setGravity(Gravity.CENTER);
      Ui.add(card, symbol);
      TextView title =
          Ui.text(
              this,
              getString(noLibrary ? R.string.empty_library_title : R.string.no_games),
              24,
              Ui.TEXT);
      title.setTypeface(null, Typeface.BOLD);
      title.setGravity(Gravity.CENTER);
      Ui.add(card, title);
      TextView hint =
          Ui.text(
              this,
              getString(noLibrary ? R.string.empty_library_intro : R.string.empty_filter),
              14,
              Ui.MUTED);
      hint.setGravity(Gravity.CENTER);
      Ui.add(card, hint);
      Button primary =
          Ui.button(
              this,
              getString(noLibrary ? R.string.choose_scan_folder : R.string.show_all),
              () -> {
                if (noLibrary) pick();
                else {
                  filter = "";
                  category = "Tutti";
                  renderCards();
                  focusGames();
                }
              });
      primary.setTextSize(16);
      primary.setTypeface(null, Typeface.BOLD);
      // A persistent outline makes the main action visible before a controller is used.
      android.graphics.drawable.StateListDrawable callToAction =
          new android.graphics.drawable.StateListDrawable();
      callToAction.addState(
          new int[] {android.R.attr.state_focused},
          renderedTheme.shape(this, renderedTheme.accent, renderedTheme.text));
      callToAction.addState(
          new int[] {android.R.attr.state_pressed},
          renderedTheme.shape(this, renderedTheme.accent, renderedTheme.text));
      callToAction.addState(
          new int[] {}, renderedTheme.shape(this, renderedTheme.selected, renderedTheme.accent));
      primary.setBackground(callToAction);
      primary.setTextColor(
          new android.content.res.ColorStateList(
              new int[][] {
                new int[] {android.R.attr.state_focused},
                new int[] {android.R.attr.state_pressed},
                new int[] {}
              },
              new int[] {renderedTheme.bg, renderedTheme.bg, renderedTheme.text}));
      Ui.add(card, primary);
      emptyButtons.add(primary);
      if (noLibrary) {
        Button single = Ui.button(this, getString(R.string.add_single_game), this::addSingle);
        Ui.add(card, single);
        emptyButtons.add(single);
        Button help =
            Ui.button(
                this,
                getString(R.string.tutorial),
                () -> startActivity(new Intent(this, OnboardingActivity.class)));
        Ui.add(card, help);
        emptyButtons.add(help);
      }
      if (focused >= 0)
        emptyButtons.get(Math.min(focused, emptyButtons.size() - 1)).requestFocusFromTouch();
    }
    for (int i = 0; i < tabs.size(); i++) tabs.get(i).setSelected(CATEGORIES[i].equals(category));
    updateStatus();
    grid.setSelection(selectedIndex);
    highlight();
  }

  private void updateStatus() {
    status.setText(
        getResources()
                .getQuantityString(R.plurals.games_count, adapter.getCount(), adapter.getCount())
            + " · "
            + getString(order.shortLabel)
            + (filter.isEmpty() ? "" : " · “" + filter + "”")
            + (readingDates ? getString(R.string.reading_dates) : ""));
    status.setContentDescription(status.getText() + " · " + getString(order.label));
  }

  private void highlight() {
    if (grid == null || adapter == null) return;
    adapter.selected = selectedIndex;
    adapter.active = grid.hasFocus();
    for (int i = 0; i < grid.getChildCount(); i++)
      grid.getChildAt(i)
          .setSelected(adapter.active && grid.getFirstVisiblePosition() + i == selectedIndex);
    updateHint();
  }

  private void updateHint() {
    if (footer == null) return;
    String tag = updates.available();
    footer.setClickable(tag != null);
    footer.setTextColor(tag == null ? renderedTheme.muted : renderedTheme.accent);
    if (tag != null) footer.setText(getString(R.string.updates_hint_available, tag));
    else footer.setText(connected() ? R.string.library_controller_hint : R.string.library_touch_hint);
  }

  private void selectGame(int position, boolean focus) {
    if (adapter.getCount() == 0) return;
    selectedIndex = Math.max(0, Math.min(position, adapter.getCount() - 1));
    selectedId = adapter.getItem(selectedIndex).id;
    if (focus) grid.requestFocusFromTouch();
    grid.setSelection(selectedIndex);
    highlight();
  }

  private void focusGames() {
    if (adapter.getCount() > 0) selectGame(selectedIndex, true);
    else if (!emptyButtons.isEmpty()) emptyButtons.get(0).requestFocusFromTouch();
  }

  private void chooseCategory(String label) {
    category = label;
    selectedId = "";
    renderCards();
    focusGames();
  }

  private void search() {
    EditText input = new EditText(this);
    input.setSingleLine();
    input.setText(filter);
    input.setSelectAllOnFocus(true);
    input.setHint(getString(R.string.game_title));
    input.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
    AlertDialog dialog =
        new PadDialog.Builder(this)
            .setTitle(getString(R.string.search_library))
            .setView(input)
            .setPositiveButton(
                getString(R.string.search),
                (d, w) -> {
                  filter = input.getText().toString().trim();
                  selectedId = "";
                  renderCards();
                  focusGames();
                })
            .setNeutralButton(
                getString(R.string.clear_filter),
                (d, w) -> {
                  filter = "";
                  selectedId = "";
                  renderCards();
                  focusGames();
                })
            .setNegativeButton(getString(R.string.cancel), null)
            .create();
    input.setOnEditorActionListener((view, action, event) -> {
      if (action == EditorInfo.IME_ACTION_SEARCH) {
        dialog.getButton(-1).performClick();
        return true;
      }
      return false;
    });
    dialog.show();
  }

  private void sort() {
    String[] labels =
        Arrays.stream(LibraryOrder.values())
            .map(value -> getString(value.label))
            .toArray(String[]::new);
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.sort_library))
        .setSingleChoiceItems(
            labels,
            order.ordinal(),
            (dialog, index) -> {
              order = LibraryOrder.values()[index];
              getPreferences(MODE_PRIVATE).edit().putString("order", order.name()).apply();
              selectedId = "";
              renderCards();
              focusGames();
              dialog.dismiss();
              refreshSaveDates(true);
            })
        .setNegativeButton(getString(R.string.cancel), null)
        .show();
  }

  private void addSingle() {
    startActivity(new Intent(this, ImportActivity.class));
  }

  private void addMenu() {
    new PadDialog.Builder(this)
        .setTitle(R.string.add_games)
        .setItems(
            new String[] {
              getString(R.string.choose_scan_folder), getString(R.string.add_single_game)
            },
            (d, index) -> {
              if (index == 0) pick();
              else addSingle();
            })
        .setNegativeButton(R.string.cancel, null)
        .show();
  }

  private void menu() {
    String tag = updates.available();
    new PadDialog.Builder(this)
        .setTitle(R.string.library)
        .setItems(
            new String[] {
              getString(R.string.choose_scan_folder),
              getString(R.string.add_single_game),
              getString(R.string.rescan),
              getString(R.string.themes),
              getString(R.string.tutorial),
              getString(R.string.settings_controller),
              tag == null ? getString(R.string.updates_title) : getString(R.string.updates_available, tag)
            },
            (dialog, index) -> {
              if (index == 0) pick();
              else if (index == 1) addSingle();
              else if (index == 2) {
                if (library.roots.isEmpty()) pick();
                else scan();
              } else if (index == 3) startActivity(new Intent(this, ThemesActivity.class));
              else if (index == 4) startActivity(new Intent(this, OnboardingActivity.class));
              else if (index == 5) startActivity(new Intent(this, SettingsActivity.class));
              else updates.show();
            })
        .setNegativeButton(R.string.close, null)
        .show();
  }

  private void refreshSaveDates() {
    refreshSaveDates(false);
  }

  private void refreshSaveDates(boolean selectFirst) {
    if (!order.usesSaveDate()) return;
    String initialSelection = selectedId;
    LibraryOrder requestedOrder = order;
    int generation = ++dateGeneration;
    readingDates = true;
    updateStatus();
    List<Game> snapshot = new ArrayList<>(library.games);
    dates.execute(() -> {
      Map<String, Long> times = new HashMap<>();
      int unreadable = 0;
      for (Game game : snapshot) {
        if (isDestroyed() || generation != dateGeneration) return;
        try {
          times.put(
              game.id,
              Math.max(
                  SaveDates.readSource(this, game), SaveDates.store(this, game).lastSavedTime()));
        } catch (Exception e) {
          unreadable++;
          times.put(
              game.id, Math.max(game.lastSavedAt, SaveDates.store(this, game).lastSavedTime()));
        }
      }
      int errors = unreadable;
      runOnUiThread(() -> {
        if (isDestroyed() || generation != dateGeneration) return;
        readingDates = false;
        for (Game game : library.games)
          if (times.containsKey(game.id)) game.lastSavedAt = times.get(game.id);
        persist();
        if (selectFirst && order == requestedOrder && selectedId.equals(initialSelection))
          selectedId = "";
        renderCards();
        if (errors > 0)
          Ui.toast(
              this, getResources().getQuantityString(R.plurals.unreadable_dates, errors, errors));
      });
    });
  }

  @Override
  protected void devicesChanged() {
    highlight();
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (grid == null) return super.dispatchKeyEvent(event);
    int key = event.getKeyCode();
    boolean down = event.getAction() == KeyEvent.ACTION_DOWN;
    if (key == KeyEvent.KEYCODE_BUTTON_X
        || key == KeyEvent.KEYCODE_BUTTON_Y
        || key == KeyEvent.KEYCODE_BUTTON_START
        || key == KeyEvent.KEYCODE_BUTTON_SELECT
        || key == KeyEvent.KEYCODE_BUTTON_L1
        || key == KeyEvent.KEYCODE_BUTTON_R1) {
      if (down && event.getRepeatCount() == 0) {
        stopNavigation();
        if (key == KeyEvent.KEYCODE_BUTTON_X) search();
        else if (key == KeyEvent.KEYCODE_BUTTON_Y) sort();
        else if (key == KeyEvent.KEYCODE_BUTTON_START || key == KeyEvent.KEYCODE_BUTTON_SELECT)
          menu();
        else
          chooseCategory(
              CATEGORIES[
                  (Arrays.asList(CATEGORIES).indexOf(category)
                          + (key == KeyEvent.KEYCODE_BUTTON_R1 ? 1 : 2))
                      % 3]);
      }
      return true;
    }
    if (key == KeyEvent.KEYCODE_BUTTON_A
        || key == KeyEvent.KEYCODE_DPAD_CENTER
        || key == KeyEvent.KEYCODE_ENTER) {
      if (!down) {
        stopNavigation();
        if (grid.hasFocus() && adapter.getCount() > 0) details(adapter.getItem(selectedIndex));
        else if (getCurrentFocus() != null) getCurrentFocus().performClick();
      }
      return true;
    }
    if (key >= KeyEvent.KEYCODE_DPAD_UP && key <= KeyEvent.KEYCODE_DPAD_RIGHT) {
      if (down) moveFocus(key);
      return true;
    }
    return super.dispatchKeyEvent(event);
  }

  private void moveFocus(int key) {
    boolean up = key == KeyEvent.KEYCODE_DPAD_UP, down = key == KeyEvent.KEYCODE_DPAD_DOWN;
    if (grid.hasFocus() && adapter.getCount() > 0) {
      if (up && selectedIndex < columns) toolbar.get(0).requestFocusFromTouch();
      else {
        int next =
            selectedIndex
                + (up ? -columns : down ? columns : key == KeyEvent.KEYCODE_DPAD_LEFT ? -1 : 1);
        if (down
            && next >= adapter.getCount()
            && selectedIndex / columns < (adapter.getCount() - 1) / columns)
          next = adapter.getCount() - 1;
        if (next >= 0 && next < adapter.getCount()) selectGame(next, true);
      }
      return;
    }
    int emptyIndex = emptyButtons.indexOf(getCurrentFocus());
    if (adapter.getCount() == 0 && emptyIndex >= 0) {
      if (up && emptyIndex == 0) toolbar.get(0).requestFocusFromTouch();
      else if (up || down)
        emptyButtons
            .get(Math.max(0, Math.min(emptyButtons.size() - 1, emptyIndex + (down ? 1 : -1))))
            .requestFocusFromTouch();
      return;
    }
    int index = toolbar.indexOf(getCurrentFocus());
    if (down && adapter.getCount() > 0) focusGames();
    else if (!up && !down && index >= 0)
      toolbar
          .get(
              (index + (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : toolbar.size() - 1))
                  % toolbar.size())
          .requestFocusFromTouch();
    else if (down && !emptyButtons.isEmpty()) emptyButtons.get(0).requestFocusFromTouch();
    else if (index < 0) toolbar.get(0).requestFocusFromTouch();
  }

  @Override
  protected void handleBack() {
    if (!filter.isEmpty()) {
      filter = "";
      renderCards();
      focusGames();
    } else if (!category.equals("Tutti")) chooseCategory("Tutti");
    else if (!grid.hasFocus() && adapter.getCount() > 0) focusGames();
    else super.handleBack();
  }

  private void pick() {
    if (scanning) return;
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    intent.addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    startActivityForResult(intent, PICK_FOLDER);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (request != PICK_FOLDER || result != RESULT_OK || data == null || data.getData() == null)
      return;
    try {
      getContentResolver()
          .takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
      String root = data.getData().toString();
      if (!library.roots.contains(root)) library.roots.add(root);
      library.save();
      scan();
    } catch (Exception e) {
      Ui.error(this, e);
    }
  }

  private void scan() {
    if (scanning) return;
    scanning = true;
    cancel.set(false);
    progress = new ProgressDialog(this);
    progress.setTitle(getString(R.string.scanning));
    progress.setMessage(getString(R.string.reading_folders));
    progress.setCancelable(false);
    progress.setButton(
        DialogInterface.BUTTON_NEGATIVE, getString(R.string.stop), (d, w) -> cancel.set(true));
    progress.setOnCancelListener(d -> cancel.set(true));
    PadDialog.attach(progress);
    progress.show();
    List<String> roots = new ArrayList<>(library.roots);
    worker.execute(() -> {
      long[] last = {0};
      GameScanner.Result result =
          GameScanner.scan(
              this,
              roots,
              cancel,
              (folders, games, path) -> {
                long now = System.currentTimeMillis();
                if (now - last[0] < 180) return;
                last[0] = now;
                runOnUiThread(() -> {
                  if (progress != null && progress.isShowing())
                    progress.setMessage(getString(R.string.scan_progress, folders, games, path));
                });
              });
      runOnUiThread(() -> {
        if (isDestroyed()) return;
        scanning = false;
        if (progress != null) progress.dismiss();
        int added = 0;
        Set<String> imported = new HashSet<>();
        for (Game g : result.games) {
          if (!imported.add(g.id)) continue;
          if (library.find(g.id) == null) added++;
          library.merge(g);
        }
        try {
          library.save();
        } catch (Exception e) {
          Ui.error(this, e);
        }
        render();
        refreshSaveDates();
        String message =
            getString(R.string.scan_result, added, imported.size() - added, result.folders);
        if (result.cancelled) message += getString(R.string.scan_cancelled);
        if (!result.errors.isEmpty())
          message += getString(R.string.scan_errors, result.errors.size(), result.errors.get(0));
        new PadDialog.Builder(this)
            .setTitle(getString(R.string.scan_complete))
            .setMessage(message)
            .setPositiveButton("OK", null)
            .show();
      });
    });
  }

  private void details(Game g) {
    String[] items = {
      getString(R.string.play),
      getString(R.string.manage_saves),
      g.favorite ? getString(R.string.unfavorite) : getString(R.string.favorite),
      getString(R.string.rename),
      getString(R.string.game_plugins),
      getString(R.string.game_controls),
      getString(R.string.remove_library)
    };
    new PadDialog.Builder(this)
        .setCustomTitle(Ui.gameHeading(this, g))
        .setItems(
            items,
            (d, n) -> {
              if (n == 0) {
                g.lastPlayed = System.currentTimeMillis();
                persist();
                startActivity(new Intent(this, PlayerActivity.class).putExtra("game", g.id));
              } else if (n == 1)
                startActivity(new Intent(this, EditorActivity.class).putExtra("game", g.id));
              else if (n == 2) {
                g.favorite = !g.favorite;
                persist();
                renderCards();
              } else if (n == 3) {
                EditText name = new EditText(this);
                name.setText(g.title);
                new PadDialog.Builder(this)
                    .setTitle(getString(R.string.game_name))
                    .setView(name)
                    .setPositiveButton(
                        getString(R.string.save),
                        (x, y) -> {
                          if (!name.getText().toString().trim().isEmpty()) {
                            g.title = name.getText().toString().trim();
                            g.customTitle = true;
                            persist();
                            renderCards();
                          }
                        })
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show();
              } else if (n == 4)
                startActivity(new Intent(this, PluginsActivity.class).putExtra("game", g.id));
              else if (n == 5)
                startActivity(new Intent(this, SettingsActivity.class).putExtra("game", g.id));
              else
                new PadDialog.Builder(this)
                    .setTitle(getString(R.string.remove_confirm))
                    .setMessage(getString(R.string.remove_body))
                    .setPositiveButton(
                        getString(R.string.remove),
                        (x, y) -> {
                          library.games.remove(g);
                          persist();
                          renderCards();
                        })
                    .setNegativeButton(getString(R.string.cancel), null)
                    .show();
            })
        .setNegativeButton(getString(R.string.close), null)
        .show();
  }

  private void persist() {
    try {
      library.save();
    } catch (Exception e) {
      Ui.error(this, e);
    }
  }

  @Override
  protected void onDestroy() {
    updates.close();
    cancel.set(true);
    worker.shutdownNow();
    dateGeneration++;
    dates.shutdownNow();
    if (adapter != null) adapter.close();
    if (progress != null) progress.dismiss();
    super.onDestroy();
  }
}
