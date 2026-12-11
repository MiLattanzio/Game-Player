package it.gameplayer;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;

public final class FixtureDocumentsProvider extends ContentProvider {
  private final java.util.concurrent.atomic.AtomicInteger concurrentQueries =
      new java.util.concurrent.atomic.AtomicInteger();

  @Override
  public Bundle call(String method, String arg, Bundle extras) {
    Bundle result = new Bundle();
    if (method.equals("reset-queries")) concurrentQueries.set(0);
    result.putInt("queries", concurrentQueries.get());
    return result;
  }

  private static final String[] COLUMNS = {
    "document_id", "_display_name", "mime_type", "_size", "flags"
  };

  @Override
  public boolean onCreate() {
    return true;
  }

  @Override
  public Cursor query(Uri uri, String[] projection, String selection, String[] args, String order) {
    String id = DocumentsContract.getDocumentId(uri);
    return uri.getLastPathSegment().equals("children")
        ? queryChildDocuments(id, projection, order)
        : rows(projection, id);
  }

  @Override
  public String getType(Uri uri) {
    return "text/html";
  }

  @Override
  public Uri insert(Uri uri, ContentValues values) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int update(Uri uri, ContentValues values, String selection, String[] args) {
    throw new UnsupportedOperationException();
  }

  @Override
  public int delete(Uri uri, String selection, String[] args) {
    throw new UnsupportedOperationException();
  }

  private Cursor rows(String[] projection, String... ids) {
    MatrixCursor cursor = new MatrixCursor(projection == null ? COLUMNS : projection);
    for (String id : ids) {
      boolean audio = id.startsWith("audio-file:");
      boolean archive = id.startsWith("archive-file:");
      boolean exe = id.equals("import-exe") || id.endsWith("-file-exe");
      boolean file =
          exe
              || audio
              || archive
              || id.endsWith("index")
              || id.equals("dual-htm")
              || id.endsWith("script")
              || id.startsWith("dated-");
      MatrixCursor.RowBuilder row = cursor.newRow();
      for (String column : cursor.getColumnNames()) {
        Object value = null;
        switch (column) {
          case "document_id":
            value = id;
            break;
          case "_display_name":
            value =
                id.equals("dual-htm")
                    ? "index.htm"
                    : exe
                        ? "Game.exe"
                        : id.equals("import-www")
                            ? "www"
                            : archive
                                ? id.substring("archive-file:".length())
                                : id.equals("archive-dir")
                                    ? "æfì▐"
                                    : audio
                                        ? id.substring("audio-file:".length())
                                        : id.equals("engine-js")
                                            ? "js"
                                            : id.equals("core-script")
                                                ? "rpg_core.js"
                                                : id.equals("main-script")
                                                    ? "main.js"
                                                    : id.equals("save-dates")
                                                        ? "save"
                                                        : id.equals("dated-slot")
                                                            ? "file1.rpgsave"
                                                            : id.equals("dated-config")
                                                                ? "config.rpgsave"
                                                                : id.equals("dated-global")
                                                                    ? "global.rpgsave"
                                                                    : file ? "index.html" : id;
            break;
          case "mime_type":
            value = file ? "text/html" : DocumentsContract.Document.MIME_TYPE_DIR;
            break;
          case "_size":
            value =
                audio || archive ? id.getBytes(java.nio.charset.StandardCharsets.UTF_8).length : 0;
            break;
          case "flags":
            value = 0;
            break;
          case "last_modified":
            value = id.equals("dated-slot") ? 1700000000000L : 1800000000000L;
            break;
        }
        row.add(value);
      }
    }
    return cursor;
  }

  public Cursor queryChildDocuments(String id, String[] projection, String order) {
    switch (id) {
      case "dual-entry":
        return rows(projection, "dual-index", "dual-htm");
      case "import-root":
        return rows(projection, "import-game", "game");
      case "import-game":
        return rows(projection, "import-exe", "import-www");
      case "import-www":
        return rows(projection, "import-index", "hidden");
      case "top-exe":
        return rows(projection, "top-file-exe", "top-index", "hidden");
      case "unsupported-exe":
        return rows(projection, "unsupported-file-exe");
      case "archive-root":
        return rows(projection, "archive-dir");
      case "archive-dir":
        return rows(
            projection,
            "archive-file:ëµæ£.png_",
            "archive-file:ë╣É║.ogg_",
            "archive-file:caf├⌐.png",
            "archive-file:ÄÞ.ogg_");
      case "archive-exact":
        return rows(projection, "archive-file:ëµæ£.png_", "archive-file:画像.png_");
      case "archive-case":
        return rows(projection, "archive-file:ëµæ£.png_", "archive-file:画像.PNG_");
      case "archive-ambiguous":
        return rows(projection, "archive-file:ëµæ£.png_", "archive-file:τö╗σâÅ.png_");
      case "archive-oem-ambiguous":
        return rows(projection, "archive-file:ÄΦ.ogg_", "archive-file:ÄÞ.ogg_");
      case "audio-root":
        return rows(projection, "audio", "audio-file:outside.ogg");
      case "audio":
        return rows(projection, "bgm");
      case "bgm":
        return rows(
            projection,
            "audio-file:ogg-only.ogg",
            "audio-file:m4a-only.m4a",
            "audio-file:encrypted-ogg.rpgmvo",
            "audio-file:encrypted-m4a.rpgmvm",
            "audio-file:both.ogg",
            "audio-file:both.m4a");
      case "incomplete-root":
        return rows(projection, "broken", "game");
      case "broken":
        return rows(projection, "broken-index", "hidden");
      case "ready":
        return rows(projection, "ready-index", "engine-js");
      case "engine-js":
        return rows(projection, "core-script", "main-script");
      case "concurrent":
        concurrentQueries.incrementAndGet();
        SystemClock.sleep(120);
        return rows(projection, "game-index");
      case "dated":
        return rows(projection, "save-dates");
      case "save-dates":
        return rows(projection, "dated-slot", "dated-config", "dated-global");
      case "root":
        return rows(projection, "game", "sibling");
      case "game":
        return rows(projection, "game-index", "hidden");
      case "hidden":
        return rows(projection, "hidden-index");
      case "sibling":
        return rows(projection, "deep");
      case "deep":
        return rows(projection, "second-index");
      default:
        return rows(projection);
    }
  }

  @Override
  public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
    String id = DocumentsContract.getDocumentId(uri);
    if ((!id.endsWith("index")
            && !id.equals("dual-htm")
            && !id.endsWith("script")
            && !id.startsWith("dated-")
            && !id.startsWith("audio-file:")
            && !id.startsWith("archive-file:"))
        || !mode.equals("r")) throw new FileNotFoundException(id);
    try {
      ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
      new Thread(
              () -> {
                try (InputStream in =
                        id.endsWith("script")
                            ? new ByteArrayInputStream(
                                (id.equals("core-script")
                                        ? "window.Utils={RPGMAKER_NAME:'MV',isNwjs:function(){return"
                                              + " typeof require==='function'&&typeof"
                                              + " process==='object'}};window.desktopDuringCore=typeof"
                                              + " require;"
                                        : "window.desktopDuringMain={nw:Utils.isNwjs(),enabled:typeof"
                                              + " require==='function'};if(desktopDuringMain.enabled){desktopDuringMain.text=require('fs').readFileSync(require('path').join(process.cwd(),'index.html'),'utf8');}")
                                    .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                            : id.startsWith("audio-file:") || id.startsWith("archive-file:")
                                ? new ByteArrayInputStream(
                                    id.getBytes(java.nio.charset.StandardCharsets.UTF_8))
                                : id.startsWith("dated-")
                                    ? new ByteArrayInputStream(
                                        "{\"slot\":1}"
                                            .getBytes(java.nio.charset.StandardCharsets.UTF_8))
                                    : getContext()
                                        .getAssets()
                                        .open(
                                            id.equals("broken-index") || id.equals("ready-index")
                                                ? "incomplete/index.html"
                                                : "nested/index.html");
                    OutputStream out = new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                  byte[] buffer = new byte[4096];
                  int n;
                  while ((n = in.read(buffer)) != -1) out.write(buffer, 0, n);
                } catch (IOException ignored) {
                }
              },
              "fixture-stream")
          .start();
      return pipe[0];
    } catch (IOException e) {
      throw new FileNotFoundException(e.getMessage());
    }
  }
}
