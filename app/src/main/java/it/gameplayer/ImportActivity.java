package it.gameplayer;

import android.content.*;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.provider.DocumentsContract;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

public final class ImportActivity extends ControllerActivity {
  private static final int PICK_FILE = 31, PICK_TREE = 32;
  private final ExecutorService worker = Executors.newSingleThreadExecutor();
  private final AtomicBoolean cancel = new AtomicBoolean();
  private Uri anchor;
  private String root = "", message = "";
  private boolean scanning, choosingFolder;
  private GameScanner.Result candidates;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) {
      String value = state.getString("anchor", "");
      anchor = value.isEmpty() ? null : Uri.parse(value);
      root = state.getString("root", "");
      choosingFolder = state.getBoolean("choosingFolder");
      message = state.getString("message", "");
      String results = state.getString("candidates");
      if (results != null)
        try {
          candidates = new GameScanner.Result();
          org.json.JSONArray games = new org.json.JSONArray(results);
          for (int i = 0; i < games.length(); i++)
            candidates.games.add(Game.from(games.getJSONObject(i)));
        } catch (Exception ignored) {
          candidates = null;
        }
    }
    render();
    if (state != null && state.getBoolean("scanning")) search();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putString("anchor", anchor == null ? "" : anchor.toString());
    state.putString("root", root);
    state.putString("message", message);
    state.putBoolean("scanning", scanning);
    state.putBoolean("choosingFolder", choosingFolder);
    if (candidates != null)
      try {
        org.json.JSONArray games = new org.json.JSONArray();
        for (Game game : candidates.games) games.put(game.json());
        state.putString("candidates", games.toString());
      } catch (Exception ignored) {
      }
    super.onSaveInstanceState(state);
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    render();
  }

  @Override
  protected void handleBack() {
    cancel.set(true);
    finish();
  }

  @Override
  protected void onDestroy() {
    cancel.set(true);
    worker.shutdownNow();
    super.onDestroy();
  }

  private void render() {
    LinearLayout page =
        Ui.screen(this, getString(R.string.add_single_game), getString(R.string.import_hint));
    ScrollView scroll = new ScrollView(this);
    page.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout body = Ui.column(this);
    scroll.addView(body);
    if (!message.isEmpty()) Ui.add(body, Ui.text(this, message, 15, Ui.GREEN));
    Button first;
    if (scanning) {
      Ui.add(body, new ProgressBar(this));
      Ui.add(body, Ui.text(this, getString(R.string.scanning), 18, Ui.TEXT));
      first =
          Ui.button(
              this,
              getString(R.string.stop),
              () -> {
                cancel.set(true);
              });
      Ui.add(body, first);
    } else if (choosingFolder) {
      Ui.add(body, Ui.text(this, getString(R.string.import_folder_access), 17, Ui.TEXT));
      first = Ui.button(this, getString(R.string.import_grant_folder), this::pickTree);
      Ui.add(body, first);
    } else if (candidates != null && !candidates.games.isEmpty()) {
      Ui.add(body, Ui.text(this, getString(R.string.import_choose_one), 17, Ui.TEXT));
      first = null;
      for (Game game : candidates.games) {
        Button button =
            Ui.button(
                this,
                game.title
                    + "\n"
                    + Ui.engine(game)
                    + " · "
                    + (game.location.isEmpty() ? game.entry : game.location),
                () -> add(game));
        Ui.add(body, button);
        if (first == null) first = button;
      }
    } else {
      first = Ui.button(this, getString(R.string.import_file), this::pickFile);
      Ui.add(body, first);
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.import_game_folder),
              () -> {
                anchor = null;
                pickTree();
              }));
    }
    Ui.add(page, Ui.button(this, getString(R.string.cancel), this::handleBack));
    Button focus = first;
    if (focus != null) focus.post(() -> focus.requestFocusFromTouch());
  }

  private void pickFile() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*");
    intent.addCategory(Intent.CATEGORY_OPENABLE);
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
    startActivityForResult(intent, PICK_FILE);
  }

  private void pickTree() {
    Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
    intent.addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
    if (anchor != null)
      intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, SingleGameImport.parentHint(anchor));
    startActivityForResult(intent, PICK_TREE);
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    try {
      if (request == PICK_FILE) {
        Uri file = data.getData();
        // Metadata and directory traversal run off the UI thread, including cloud providers.
        anchor = file;
        root = "";
        choosingFolder = false;
        search();
      } else if (request == PICK_TREE) {
        getContentResolver()
            .takePersistableUriPermission(data.getData(), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        root = data.getData().toString();
        choosingFolder = false;
        search();
      }
    } catch (Exception e) {
      message = Ui.message(this, e);
      render();
    }
  }

  private void search() {
    if (scanning) return;
    scanning = true;
    cancel.set(false);
    candidates = null;
    message = "";
    render();
    String requestedRoot = root;
    Uri requestedAnchor = anchor;
    worker.execute(() -> {
      GameScanner.Result result = null;
      Exception error = null;
      String accessible = requestedRoot;
      try {
        if (accessible.isEmpty() && requestedAnchor != null) {
          if (!SingleGameImport.supported(SingleGameImport.fileName(this, requestedAnchor)))
            throw new IllegalArgumentException(getString(R.string.import_unsupported));
          for (UriPermission permission : getContentResolver().getPersistedUriPermissions()) {
            if (cancel.get()) break;
            if (!permission.isReadPermission() || !DocumentsContract.isTreeUri(permission.getUri()))
              continue;
            DocumentTree tree =
                new DocumentTree(getContentResolver(), permission.getUri().toString());
            try {
              if (SingleGameImport.parent(tree, requestedAnchor, cancel) != null) {
                accessible = permission.getUri().toString();
                break;
              }
            } catch (Exception ignored) {
            }
          }
        }
        if (!accessible.isEmpty() && !cancel.get())
          result =
              SingleGameImport.scan(
                  this, accessible, requestedAnchor, cancel, (folders, games, path) -> {});
      } catch (Exception e) {
        error = e;
      }
      GameScanner.Result found = result;
      Exception failure = error;
      String usedRoot = accessible;
      runOnUiThread(() -> {
        if (isDestroyed() || isFinishing()) return;
        scanning = false;
        if (cancel.get()) {
          message = getString(R.string.import_stopped);
          render();
          return;
        }
        root = usedRoot;
        if (failure != null) {
          message = Ui.message(this, failure);
          root = "";
          choosingFolder = requestedAnchor != null && !usedRoot.isEmpty();
          render();
          return;
        }
        if (found == null) {
          choosingFolder = true;
          render();
          return;
        }
        candidates = found;
        if (found.games.size() == 1) {
          render();
          add(found.games.get(0));
          return;
        }
        if (found.games.isEmpty())
          message =
              getString(R.string.import_no_game)
                  + (found.errors.isEmpty() ? "" : "\n\n" + found.errors.get(0));
        render();
      });
    });
  }

  private void add(Game game) {
    try {
      Library library = new Library(this);
      boolean exists = library.find(game.id) != null;
      if (!exists) {
        library.merge(game);
        library.save();
      }
      new PadDialog.Builder(this)
          .setTitle(exists ? R.string.import_already_present : R.string.import_added)
          .setMessage(game.title + "\n" + Ui.engine(game))
          .setPositiveButton(R.string.back_library, (d, w) -> finish())
          .setOnCancelListener(d -> finish())
          .show();
    } catch (Exception e) {
      Ui.error(this, e);
    }
  }
}
