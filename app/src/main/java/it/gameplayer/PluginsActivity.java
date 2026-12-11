package it.gameplayer;

import android.app.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class PluginsActivity extends ControllerActivity {
  private Game game;
  private GamePlugins catalog;
  private Map<String, Boolean> saved = new LinkedHashMap<>(), draft = new LinkedHashMap<>();
  private final List<GamePlugins.Plugin> visible = new ArrayList<>();
  private ListView list;
  private TextView status;
  private BaseAdapter adapter;
  private String query = "";
  private int filter;
  private boolean ready;
  private String[] FILTERS;

  private String[] filtersLabels() {
    return new String[] {
      getString(R.string.all),
      getString(R.string.plugins_active),
      getString(R.string.plugins_disabled),
      getString(R.string.plugins_modified),
      getString(R.string.plugins_missing)
    };
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    FILTERS = filtersLabels();
    game = new Library(this).find(getIntent().getStringExtra("game"));
    if (game == null) {
      finish();
      return;
    }
    catalog = new GamePlugins(this, game);
    LinearLayout root =
        Ui.screen(this, game.title, Ui.engine(game) + " · " + getString(R.string.plugins));
    ((TextView) root.getChildAt(0)).setTextSize(22);
    for (int i = 0; i < 2; i++)
      ((LinearLayout.LayoutParams) root.getChildAt(i).getLayoutParams()).bottomMargin =
          Ui.dp(this, 4);
    LinearLayout bar = Ui.row(this);
    Ui.weighted(bar, Ui.button(this, getString(R.string.search_shortcut), this::search));
    Ui.weighted(bar, Ui.button(this, getString(R.string.filter_shortcut), this::filters));
    Ui.weighted(bar, Ui.button(this, getString(R.string.tools_shortcut), this::tools));
    Ui.weighted(bar, Ui.button(this, getString(R.string.save), this::save));
    Ui.add(root, bar);
    status = Ui.text(this, getString(R.string.reading_plugins), 13, Ui.MUTED);
    Ui.add(root, status);
    list = new ListView(this);
    list.setDividerHeight(Ui.dp(this, 1));
    list.setSelector(
        MenuTheme.of(this).shape(this, MenuTheme.of(this).selected, MenuTheme.of(this).accent));
    list.setCacheColorHint(MenuTheme.of(this).bg);
    adapter =
        new BaseAdapter() {
          public int getCount() {
            return visible.size();
          }

          public Object getItem(int position) {
            return visible.get(position);
          }

          public long getItemId(int position) {
            return position;
          }

          public View getView(int position, View recycled, ViewGroup parent) {
            LinearLayout row;
            if (recycled instanceof LinearLayout) row = (LinearLayout) recycled;
            else {
              row = Ui.column(PluginsActivity.this);
              row.setPadding(
                  Ui.dp(PluginsActivity.this, 12),
                  Ui.dp(PluginsActivity.this, 8),
                  Ui.dp(PluginsActivity.this, 12),
                  Ui.dp(PluginsActivity.this, 8));
              row.addView(Ui.text(PluginsActivity.this, "", 16, Ui.TEXT));
              row.addView(Ui.text(PluginsActivity.this, "", 12, Ui.MUTED));
            }
            GamePlugins.Plugin plugin = visible.get(position);
            TextView title = (TextView) row.getChildAt(0), detail = (TextView) row.getChildAt(1);
            title.setText(plugin.name);
            title.setTextColor(
                MenuTheme.of(PluginsActivity.this)
                    .color(catalog.enabled(plugin, draft) ? Ui.GREEN : Ui.TEXT));
            String text =
                (catalog.enabled(plugin, draft)
                        ? getString(R.string.plugin_on)
                        : getString(R.string.plugin_off))
                    + getString(R.string.plugin_original)
                    + (plugin.original
                        ? getString(R.string.plugin_original_on)
                        : getString(R.string.plugin_original_off))
                    + (draft.containsKey(plugin.name) ? getString(R.string.plugin_customized) : "")
                    + (!plugin.present ? getString(R.string.plugin_file_missing) : "")
                    + (plugin.requires.isEmpty()
                        ? ""
                        : getString(R.string.plugin_requires) + String.join(", ", plugin.requires));
            detail.setText(text);
            detail.setMaxLines(2);
            return row;
          }
        };
    list.setAdapter(adapter);
    list.setOnItemClickListener((parent, view, position, id) -> actions(visible.get(position)));
    root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
    new Thread(
            () -> {
              try {
                Map<String, Boolean> settings = catalog.read();
                DocumentTree tree = new DocumentTree(getContentResolver(), game.tree);
                if (tree.resolve(game.folder, "js/plugins.js") == null)
                  throw new java.io.IOException(getString(R.string.no_plugin_list));
                catalog.load(tree, game);
                runOnUiThread(() -> {
                  if (isDestroyed()) return;
                  saved = settings;
                  draft = new LinkedHashMap<>(saved);
                  ready = true;
                  refresh();
                  list.requestFocusFromTouch();
                  list.setSelection(0);
                });
              } catch (Exception e) {
                runOnUiThread(() -> {
                  if (!isDestroyed()) status.setText(Ui.message(PluginsActivity.this, e));
                });
              }
            },
            "plugin-catalog")
        .start();
  }

  private void refresh() {
    int selection = Math.max(0, list.getSelectedItemPosition());
    visible.clear();
    int active = 0;
    for (GamePlugins.Plugin plugin : catalog.plugins) {
      boolean enabled = catalog.enabled(plugin, draft);
      if (enabled) active++;
      if (!plugin.name.toLowerCase(Locale.ROOT).contains(query.toLowerCase(Locale.ROOT))) continue;
      if (filter == 1 && !enabled
          || filter == 2 && enabled
          || filter == 3 && !draft.containsKey(plugin.name)
          || filter == 4 && plugin.present) continue;
      visible.add(plugin);
    }
    int problems = catalog.issues(draft).size();
    status.setText(
        getString(R.string.plugins_count, catalog.plugins.size(), active, FILTERS[filter])
            + (query.isEmpty() ? "" : " · “" + query + "”")
            + (problems == 0
                ? ""
                : getResources()
                    .getQuantityString(R.plurals.plugin_problem_count, problems, problems))
            + (draft.equals(saved) ? "" : getString(R.string.plugins_unsaved))
            + getString(R.string.plugins_next_start));
    adapter.notifyDataSetChanged();
    if (!visible.isEmpty()) list.setSelection(Math.min(selection, visible.size() - 1));
  }

  private void actions(GamePlugins.Plugin plugin) {
    new PadDialog.Builder(this)
        .setTitle(plugin.name)
        .setItems(
            new String[] {
              getString(R.string.enable_dependencies),
              getString(R.string.disable),
              getString(R.string.use_original),
              getString(R.string.details)
            },
            (d, n) -> {
              try {
                if (n == 0) catalog.enable(plugin.name, draft);
                if (n == 1) draft.put(plugin.name, false);
                if (n == 2) draft.remove(plugin.name);
                if (n == 3) {
                  new PadDialog.Builder(this)
                      .setTitle(plugin.name)
                      .setMessage(
                          plugin.description
                              + "\n\n"
                              + (plugin.present
                                  ? getString(R.string.file_available)
                                  : getString(R.string.file_missing))
                              + getString(R.string.recognized_dependencies)
                              + (plugin.requires.isEmpty()
                                  ? getString(R.string.no_dependencies)
                                  : String.join(", ", plugin.requires)))
                      .setPositiveButton(getString(R.string.close), null)
                      .show();
                }
                refresh();
              } catch (Exception e) {
                Ui.error(this, e);
              }
            })
        .setNegativeButton(getString(R.string.close), null)
        .show();
  }

  private void search() {
    if (!ready) return;
    EditText input = new EditText(this);
    input.setSingleLine(true);
    input.setText(query);
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.search_plugins))
        .setView(input)
        .setPositiveButton(
            getString(R.string.search),
            (d, w) -> {
              query = input.getText().toString().trim();
              refresh();
            })
        .setNeutralButton(
            getString(R.string.all),
            (d, w) -> {
              query = "";
              refresh();
            })
        .setNegativeButton(getString(R.string.cancel), null)
        .show();
  }

  private void filters() {
    if (!ready) return;
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.filter_plugins))
        .setItems(
            FILTERS,
            (d, n) -> {
              filter = n;
              refresh();
            })
        .show();
  }

  private void tools() {
    if (!ready) return;
    List<String> labels =
        new ArrayList<>(
            Arrays.asList(
                getString(R.string.check_dependencies),
                getString(R.string.repair_dependencies),
                getString(R.string.restore_plugin_config)));
    if (catalog.find("DKTools_Localization") != null)
      labels.add(getString(R.string.enable_localization));
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.plugin_tools))
        .setItems(
            labels.toArray(new String[0]),
            (d, n) -> {
              try {
                if (n == 0) {
                  List<String> issues = catalog.issues(draft);
                  new PadDialog.Builder(this)
                      .setTitle(getString(R.string.check_plugins))
                      .setMessage(
                          issues.isEmpty()
                              ? getString(R.string.plugins_valid)
                              : String.join("\n", issues))
                      .setPositiveButton("OK", null)
                      .show();
                }
                if (n == 1) catalog.repair(draft);
                if (n == 2) {
                  new PadDialog.Builder(this)
                      .setTitle(getString(R.string.restore_plugin_confirm))
                      .setMessage(getString(R.string.restore_plugin_body))
                      .setPositiveButton(
                          getString(R.string.restore),
                          (x, y) -> {
                            draft.clear();
                            refresh();
                          })
                      .setNegativeButton(getString(R.string.cancel), null)
                      .show();
                }
                if (n == 3) catalog.enable("DKTools_Localization", draft);
                refresh();
              } catch (Exception e) {
                Ui.error(this, e);
              }
            })
        .setNegativeButton(getString(R.string.close), null)
        .show();
  }

  private void save() {
    if (!ready) return;
    try {
      if (!draft.isEmpty()) catalog.script(draft);
      catalog.save(draft);
      saved = new LinkedHashMap<>(draft);
      Ui.toast(this, getString(R.string.plugins_saved));
      finish();
    } catch (Exception e) {
      Ui.error(this, e);
    }
  }

  @Override
  protected void handleBack() {
    if (draft.equals(saved)) {
      finish();
      return;
    }
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.plugin_changes))
        .setMessage(getString(R.string.save_plugin_confirm))
        .setPositiveButton(getString(R.string.save), (d, w) -> save())
        .setNegativeButton(getString(R.string.discard), (d, w) -> finish())
        .setNeutralButton(getString(R.string.continue_action), null)
        .show();
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent event) {
    if (controller(event)) {
      int key = event.getKeyCode();
      if (key == KeyEvent.KEYCODE_BUTTON_A && ready && list.hasFocus() && !visible.isEmpty()) {
        if (event.getAction() == KeyEvent.ACTION_UP)
          actions(visible.get(Math.max(0, list.getSelectedItemPosition())));
        return true;
      }
      if (key == KeyEvent.KEYCODE_BUTTON_X
          || key == KeyEvent.KEYCODE_BUTTON_Y
          || key == KeyEvent.KEYCODE_BUTTON_START) {
        if (event.getAction() == KeyEvent.ACTION_UP) {
          if (key == KeyEvent.KEYCODE_BUTTON_X) search();
          else if (key == KeyEvent.KEYCODE_BUTTON_Y) filters();
          else tools();
        }
        return true;
      }
    }
    return super.dispatchKeyEvent(event);
  }
}
