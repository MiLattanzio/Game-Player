package it.gameplayer;

import android.content.Context;
import android.util.Base64;
import android.webkit.JavascriptInterface;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.json.*;

/** Limited desktop file operations within the current game and its private saves. */
final class DesktopBridge {
  private final DocumentTree tree;
  private final Context context;
  private final Game game;
  private final SaveStore saves;

  DesktopBridge(Context context, Game game, SaveStore saves) {
    this.game = game;
    this.context = context;
    this.saves = saves;
    tree = new DocumentTree(context.getContentResolver(), game.tree);
  }

  private static final class Failure extends IOException {
    final String code;

    Failure(String code, String message) {
      super(message);
      this.code = code;
    }
  }

  private String relative(String path) throws IOException {
    if (path == null || (!path.equals("/game") && !path.startsWith("/game/")))
      throw new Failure("EACCES", context.getString(R.string.desktop_access));
    String relative = path.equals("/game") ? "" : path.substring(6);
    try {
      if (relative.startsWith("/")) throw new IOException();
      return Io.safePath(relative);
    } catch (IOException e) {
      throw new Failure("EACCES", context.getString(R.string.desktop_path));
    }
  }

  private String saveKey(String path) throws IOException {
    if (!path.startsWith("save/")
        || !path.substring(5).matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)(\\.bak)?"))
      throw new Failure("EROFS", context.getString(R.string.desktop_write));
    return path.substring(5);
  }

  private DocumentTree.Entry entry(String path) throws IOException {
    DocumentTree.Entry entry = tree.resolve(game.folder, path);
    if (entry == null) throw new Failure("ENOENT", context.getString(R.string.game_file_missing));
    return entry;
  }

  private byte[] read(String path) throws IOException {
    if (path.startsWith("save/")) {
      String value = saves.read(saveKey(path));
      if (value == null) throw new Failure("ENOENT", context.getString(R.string.save_missing));
      return value.getBytes(StandardCharsets.UTF_8);
    }
    if (path.isEmpty() || path.equals("save"))
      throw new Failure("EISDIR", context.getString(R.string.path_directory));
    DocumentTree.Entry entry = entry(path);
    if (entry.directory()) throw new Failure("EISDIR", context.getString(R.string.path_directory));
    return Io.read(tree.open(entry.id), Io.MAX_TEXT);
  }

  private JSONObject stat(String path) throws IOException, JSONException {
    boolean directory = path.isEmpty() || path.equals("save");
    long size = 0, modified = 0;
    if (path.startsWith("save/")) {
      String key = saveKey(path), value = saves.read(key);
      if (value == null) throw new Failure("ENOENT", context.getString(R.string.save_missing));
      size = value.getBytes(StandardCharsets.UTF_8).length;
      modified = saves.modifiedTime(key);
    } else if (!directory) {
      DocumentTree.Entry entry = entry(path);
      directory = entry.directory();
      size = entry.size;
      modified = entry.modified;
    }
    return new JSONObject().put("directory", directory).put("size", size).put("mtimeMs", modified);
  }

  private JSONArray list(String path) throws IOException {
    if (path.equals("save")) return new JSONArray(java.util.Arrays.asList(saves.listAll()));
    String id = game.folder;
    if (!path.isEmpty()) {
      DocumentTree.Entry entry = entry(path);
      if (!entry.directory())
        throw new Failure("ENOTDIR", context.getString(R.string.path_not_directory));
      id = entry.id;
    }
    java.util.Set<String> names = new java.util.TreeSet<>();
    for (DocumentTree.Entry entry : tree.children(id)) names.add(entry.name);
    if (path.isEmpty()) names.add("save");
    return new JSONArray(names);
  }

  @JavascriptInterface
  public String call(String operation, String path, String data) {
    try {
      String relative = relative(path);
      Object value = JSONObject.NULL;
      switch (operation) {
        case "read":
          value = Base64.encodeToString(read(relative), Base64.NO_WRAP);
          break;
        case "stat":
          value = stat(relative);
          break;
        case "list":
          value = list(relative);
          break;
        case "write":
          saves.write(saveKey(relative), data);
          break;
        case "unlink":
          String key = saveKey(relative);
          if (!saves.exists(key))
            throw new Failure("ENOENT", context.getString(R.string.save_missing));
          saves.remove(key);
          break;
        case "mkdir":
          if (!relative.equals("save"))
            throw new Failure("EROFS", context.getString(R.string.save_folder_only));
          if (!"recursive".equals(data))
            throw new Failure("EEXIST", context.getString(R.string.folder_exists));
          break;
        default:
          throw new Failure("ENOSYS", context.getString(R.string.desktop_operation));
      }
      return new JSONObject().put("ok", true).put("value", value).toString();
    } catch (Exception e) {
      String code = e instanceof Failure ? ((Failure) e).code : "EIO";
      return "{\"ok\":false,\"code\":"
          + JSONObject.quote(code)
          + ",\"error\":"
          + JSONObject.quote(Ui.message(context, e))
          + "}";
    }
  }
}
