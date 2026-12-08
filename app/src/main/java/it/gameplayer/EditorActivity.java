package it.gameplayer;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.OpenableColumns;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

public final class EditorActivity extends ControllerActivity {
  private Game game;
  private SaveStore store;
  private WebView web;
  private String exportKey;
  private volatile String metadata = "{}";
  private final java.util.concurrent.ExecutorService worker =
      java.util.concurrent.Executors.newSingleThreadExecutor();

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    game = new Library(this).find(getIntent().getStringExtra("game"));
    if (game == null) {
      finish();
      return;
    }
    store = SaveStore.open(new File(getFilesDir(), "saves/" + game.id));
    LinearLayout root = Ui.screen(this, "", "");
    root.removeAllViews();
    web = new WebView(this);
    web.setBackgroundColor(Ui.BG);
    root.addView(web, new LinearLayout.LayoutParams(-1, -1));
    web.getSettings().setJavaScriptEnabled(true);
    web.getSettings().setAllowFileAccess(false);
    web.getSettings().setAllowContentAccess(false);
    web.addJavascriptInterface(new SaveBridge(this, store), "NativeSaves");
    web.addJavascriptInterface(new EditorBridge(), "NativeEditor");
    web.setWebViewClient(
        new WebViewClient() {
          @Override
          public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
            return !"editor.gameplayer.local".equals(r.getUrl().getHost());
          }

          @Override
          public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest r) {
            try {
              if (!"https".equals(r.getUrl().getScheme())
                  || !"editor.gameplayer.local".equals(r.getUrl().getHost()))
                throw new IOException();
              String path = Io.safePath(r.getUrl().getPath());
              if (path.equals("locale.js"))
                return GameWebClient.response(
                    "application/javascript", 200, "OK", Ui.webLocale(EditorActivity.this));
              if (!path.equals("i18n.js")
                  && !path.startsWith("editor/")
                  && !path.startsWith("vendor/")) throw new IOException();
              return GameWebClient.response(
                  GameWebClient.mime(path),
                  200,
                  "OK",
                  Io.read(getAssets().open(path), Io.MAX_TEXT));
            } catch (Exception e) {
              return GameWebClient.response("text/plain", 404, "Not Found", new byte[0]);
            }
          }
        });
    worker.execute(() -> {
      try {
        JSONObject db = new JSONObject();
        DocumentTree tree = new DocumentTree(getContentResolver(), game.tree);
        for (String name : new String[] {"System", "Items", "Weapons", "Armors"})
          try {
            db.put(
                name,
                new JSONTokener(tree.read(game.folder, "data/" + name + ".json")).nextValue());
          } catch (Exception ignored) {
          }
        metadata =
            new JSONObject()
                .put("title", game.title)
                .put("engine", Ui.engine(game))
                .put("data", db)
                .toString();
      } catch (Exception ignored) {
      }
      runOnUiThread(() -> {
        if (!isDestroyed()) web.loadUrl("https://editor.gameplayer.local/editor/index.html");
      });
    });
  }

  private void js(String script) {
    if (web != null && !isDestroyed()) web.evaluateJavascript(script, null);
  }

  private void report(String message, boolean error) {
    runOnUiThread(() -> js("SaveEditor.notify(" + JSONObject.quote(message) + "," + error + ")"));
  }

  public final class EditorBridge {
    @JavascriptInterface
    public String metadata() {
      return metadata;
    }

    @JavascriptInterface
    public void importFile() {
      runOnUiThread(() -> {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, 31);
      });
    }

    @JavascriptInterface
    public void importFolder() {
      worker.execute(() -> {
        try {
          int count = SaveImport.fromGame(EditorActivity.this, game, store);
          runOnUiThread(() -> js("SaveEditor.refresh()"));
          report(getResources().getQuantityString(R.plurals.saves_imported, count, count), false);
        } catch (Exception e) {
          report(Ui.message(EditorActivity.this, e), true);
        }
      });
    }

    @JavascriptInterface
    public void exportFile(String key) {
      runOnUiThread(() -> {
        try {
          if (!store.exists(key)) throw new IOException(getString(R.string.select_save));
          exportKey = key;
          Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
          i.setType("application/octet-stream");
          i.addCategory(Intent.CATEGORY_OPENABLE);
          i.putExtra(Intent.EXTRA_TITLE, key);
          startActivityForResult(i, 32);
        } catch (Exception e) {
          Ui.error(EditorActivity.this, e);
        }
      });
    }

    @JavascriptInterface
    public void close(boolean dirty) {
      runOnUiThread(() -> closeEditor(dirty));
    }
  }

  private void closeEditor(boolean dirty) {
    if (!dirty) {
      finish();
      return;
    }
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.unsaved_changes))
        .setMessage(getString(R.string.discard_confirm))
        .setPositiveButton(getString(R.string.discard_exit), (d, w) -> finish())
        .setNegativeButton(getString(R.string.keep_editing), null)
        .show();
  }

  @Override
  protected void onActivityResult(int request, int result, Intent data) {
    super.onActivityResult(request, result, data);
    if (result != RESULT_OK || data == null || data.getData() == null) return;
    Uri uri = data.getData();
    if (request == 31)
      worker.execute(() -> {
        try {
          String name = "";
          try (Cursor c =
              getContentResolver()
                  .query(uri, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) name = c.getString(0);
          }
          if (!name.matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)"))
            throw new IOException(getString(R.string.save_file_hint));
          String text = Io.text(getContentResolver().openInputStream(uri));
          final String key = name;
          long sourceTime = 0;
          try (Cursor c =
              getContentResolver()
                  .query(
                      uri,
                      new String[] {
                        android.provider.DocumentsContract.Document.COLUMN_LAST_MODIFIED
                      },
                      null,
                      null,
                      null)) {
            if (c != null && c.moveToFirst()) sourceTime = c.getLong(0);
          } catch (Exception ignored) {
          }
          final long modified = sourceTime;
          // Validate in the same codec used by the editor before replacing an existing slot.
          runOnUiThread(() ->
              web.evaluateJavascript(
                  "(function(){try{SaveCodec.decode("
                      + JSONObject.quote(text)
                      + ","
                      + JSONObject.quote(key)
                      + ");return true;}catch(e){return e.message;}})()",
                  validation -> {
                    if (!"true".equals(validation)) {
                      report(getString(R.string.import_rejected, validation), true);
                      return;
                    }
                    worker.execute(() -> {
                      try {
                        store.importFile(key, text, modified);
                        runOnUiThread(
                            () -> js("SaveEditor.refresh(" + JSONObject.quote(key) + ")"));
                        report(getString(R.string.imported_file, key), false);
                      } catch (Exception e) {
                        report(Ui.message(EditorActivity.this, e), true);
                      }
                    });
                  }));
        } catch (Exception e) {
          report(Ui.message(EditorActivity.this, e), true);
        }
      });
    if (request == 32) {
      final String key = exportKey;
      worker.execute(() -> {
        try {
          String text = store.read(key);
          if (text == null) throw new IOException(getString(R.string.save_missing));
          try (OutputStream out = getContentResolver().openOutputStream(uri, "wt")) {
            if (out == null) throw new IOException(getString(R.string.destination_unavailable));
            out.write(text.getBytes(StandardCharsets.UTF_8));
          }
          report(getString(R.string.exported_file, key), false);
        } catch (Exception e) {
          report(Ui.message(EditorActivity.this, e), true);
        }
      });
    }
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    int key = e.getKeyCode(), code = 0;
    if (key == KeyEvent.KEYCODE_BUTTON_A || key == KeyEvent.KEYCODE_DPAD_CENTER) code = 13;
    if (key == KeyEvent.KEYCODE_BUTTON_B) code = 27;
    if (key == 19) code = 38;
    if (key == 20) code = 40;
    if (key == 21) code = 37;
    if (key == 22) code = 39;
    if (code != 0 && web != null) {
      if (e.getAction() == KeyEvent.ACTION_DOWN)
        js("window.SaveEditor&&SaveEditor.navigate(" + code + ")");
      return true;
    }
    return super.dispatchKeyEvent(e);
  }

  @Override
  protected void handleBack() {
    if (web != null)
      web.evaluateJavascript(
          "!!(window.SaveEditor&&SaveEditor.isDirty())",
          value -> closeEditor("true".equals(value)));
    else finish();
  }

  @Override
  protected void onDestroy() {
    worker.shutdown();
    if (web != null) {
      web.removeJavascriptInterface("NativeEditor");
      web.removeJavascriptInterface("NativeSaves");
      web.destroy();
    }
    super.onDestroy();
  }
}
