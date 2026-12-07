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
  private static final String[] FILTERS = {
    "Tutti", "Attivi", "Disattivati", "Modificati", "File mancanti"
  };

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    game = new Library(this).find(getIntent().getStringExtra("game"));
    if (game == null) {
      finish();
      return;
    }
    catalog = new GamePlugins(this, game);
    LinearLayout root = Ui.screen(this, game.title, Ui.engine(game) + " · Plugin");
    ((TextView) root.getChildAt(0)).setTextSize(22);
    for (int i = 0; i < 2; i++)
      ((LinearLayout.LayoutParams) root.getChildAt(i).getLayoutParams()).bottomMargin =
          Ui.dp(this, 4);
    LinearLayout bar = Ui.row(this);
    Ui.weighted(bar, Ui.button(this, "Cerca · X", this::search));
    Ui.weighted(bar, Ui.button(this, "Filtra · Y", this::filters));
    Ui.weighted(bar, Ui.button(this, "Strumenti · ☰", this::tools));
    Ui.weighted(bar, Ui.button(this, "Salva", this::save));
    Ui.add(root, bar);
    status = Ui.text(this, "Lettura dei plugin…", 13, Ui.MUTED);
    Ui.add(root, status);
    list = new ListView(this);
    list.setDividerHeight(Ui.dp(this, 1));
    list.setSelector(Ui.shape(0xff2e3c33, Ui.GREEN));
    list.setCacheColorHint(Ui.BG);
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
            title.setTextColor(catalog.enabled(plugin, draft) ? Ui.GREEN : Ui.TEXT);
            String text =
                (catalog.enabled(plugin, draft) ? "Attivo" : "Disattivato")
                    + " · Originale: "
                    + (plugin.original ? "attivo" : "disattivato")
                    + (draft.containsKey(plugin.name) ? " · Personalizzato" : "")
                    + (!plugin.present ? " · FILE ASSENTE" : "")
                    + (plugin.requires.isEmpty()
                        ? ""
                        : " · Richiede: " + String.join(", ", plugin.requires));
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
                  throw new java.io.IOException(
                      "Questo gioco non contiene un elenco plugin RPG Maker (js/plugins.js).");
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
                  if (!isDestroyed()) status.setText(e.getMessage());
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
        catalog.plugins.size()
            + " plugin · "
            + active
            + " attivi · "
            + FILTERS[filter]
            + (query.isEmpty() ? "" : " · “" + query + "”")
            + (problems == 0 ? "" : " · " + problems + " dipendenze/file da verificare")
            + (draft.equals(saved) ? "" : " · Modifiche non salvate")
            + "\nLe modifiche valgono dal prossimo avvio. I file originali restano invariati.");
    adapter.notifyDataSetChanged();
    if (!visible.isEmpty()) list.setSelection(Math.min(selection, visible.size() - 1));
  }

  private void actions(GamePlugins.Plugin plugin) {
    new PadDialog.Builder(this)
        .setTitle(plugin.name)
        .setItems(
            new String[] {
              "Attiva e includi dipendenze", "Disattiva", "Usa lo stato originale", "Dettagli"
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
                              + (plugin.present ? "File disponibile" : "File non trovato")
                              + "\nDipendenze riconosciute: "
                              + (plugin.requires.isEmpty()
                                  ? "nessuna dichiarata"
                                  : String.join(", ", plugin.requires)))
                      .setPositiveButton("Chiudi", null)
                      .show();
                }
                refresh();
              } catch (Exception e) {
                Ui.error(this, e);
              }
            })
        .setNegativeButton("Chiudi", null)
        .show();
  }

  private void search() {
    if (!ready) return;
    EditText input = new EditText(this);
    input.setSingleLine(true);
    input.setText(query);
    new PadDialog.Builder(this)
        .setTitle("Cerca plugin")
        .setView(input)
        .setPositiveButton(
            "Cerca",
            (d, w) -> {
              query = input.getText().toString().trim();
              refresh();
            })
        .setNeutralButton(
            "Tutti",
            (d, w) -> {
              query = "";
              refresh();
            })
        .setNegativeButton("Annulla", null)
        .show();
  }

  private void filters() {
    if (!ready) return;
    new PadDialog.Builder(this)
        .setTitle("Filtra plugin")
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
                "Verifica dipendenze",
                "Ripara dipendenze dei plugin attivi",
                "Ripristina configurazione originale"));
    if (catalog.find("DKTools_Localization") != null)
      labels.add("Attiva localizzazione e dipendenze");
    new PadDialog.Builder(this)
        .setTitle("Plugin · Strumenti")
        .setItems(
            labels.toArray(new String[0]),
            (d, n) -> {
              try {
                if (n == 0) {
                  List<String> issues = catalog.issues(draft);
                  new PadDialog.Builder(this)
                      .setTitle("Verifica plugin")
                      .setMessage(
                          issues.isEmpty()
                              ? "File presenti e dipendenze riconosciute attive. I plugin possono"
                                  + " richiedere altre funzioni specifiche del gioco."
                              : String.join("\n", issues))
                      .setPositiveButton("OK", null)
                      .show();
                }
                if (n == 1) catalog.repair(draft);
                if (n == 2) {
                  new PadDialog.Builder(this)
                      .setTitle("Ripristinare gli stati originali?")
                      .setMessage(
                          "Le personalizzazioni di questo gioco saranno rimosse quando premi"
                              + " Salva.")
                      .setPositiveButton(
                          "Ripristina",
                          (x, y) -> {
                            draft.clear();
                            refresh();
                          })
                      .setNegativeButton("Annulla", null)
                      .show();
                }
                if (n == 3) catalog.enable("DKTools_Localization", draft);
                refresh();
              } catch (Exception e) {
                Ui.error(this, e);
              }
            })
        .setNegativeButton("Chiudi", null)
        .show();
  }

  private void save() {
    if (!ready) return;
    try {
      if (!draft.isEmpty()) catalog.script(draft);
      catalog.save(draft);
      saved = new LinkedHashMap<>(draft);
      Ui.toast(this, "Plugin salvati per questo gioco. Si applicano al prossimo avvio.");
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
        .setTitle("Modifiche ai plugin")
        .setMessage("Salvare la configurazione di questo gioco?")
        .setPositiveButton("Salva", (d, w) -> save())
        .setNegativeButton("Scarta", (d, w) -> finish())
        .setNeutralButton("Continua", null)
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
