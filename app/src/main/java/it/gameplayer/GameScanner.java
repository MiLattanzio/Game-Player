package it.gameplayer;

import android.text.Html;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.*;
import org.json.*;

final class GameScanner {
  interface Listener {
    void progress(int folders, int games, String path);
  }

  static final class Result {
    final List<Game> games = new ArrayList<>();
    final List<String> errors = new ArrayList<>();
    int folders;
    boolean cancelled;
  }

  static final class Folder {
    final String id, name, path;

    Folder(String id, String name, String path) {
      this.id = id;
      this.name = name;
      this.path = path;
    }
  }

  static Result scan(
      android.content.Context context,
      List<String> roots,
      AtomicBoolean cancel,
      Listener listener) {
    Result result = new Result();
    Set<String> seen = new HashSet<>();
    for (String root : roots) {
      DocumentTree tree = new DocumentTree(context.getContentResolver(), root);
      scanFolder(
          context,
          tree,
          new Folder(tree.root(), rootName(tree), ""),
          cancel,
          listener,
          seen,
          result);
    }
    result.cancelled = cancel.get();
    return result;
  }

  static String rootName(DocumentTree tree) {
    try (android.database.Cursor cursor =
        tree.resolver.query(
            tree.uri(tree.root()),
            new String[] {android.provider.DocumentsContract.Document.COLUMN_DISPLAY_NAME},
            null,
            null,
            null)) {
      if (cursor != null && cursor.moveToFirst() && cursor.getString(0) != null)
        return cursor.getString(0);
    } catch (Exception ignored) {
    }
    return tree.root().substring(tree.root().lastIndexOf('/') + 1);
  }

  static Result scanFrom(
      android.content.Context context,
      DocumentTree tree,
      Folder folder,
      AtomicBoolean cancel,
      Listener listener) {
    Result result = new Result();
    scanFolder(context, tree, folder, cancel, listener, new HashSet<>(), result);
    result.cancelled = cancel.get();
    return result;
  }

  private static void scanFolder(
      android.content.Context context,
      DocumentTree tree,
      Folder first,
      AtomicBoolean cancel,
      Listener listener,
      Set<String> seen,
      Result result) {
    ArrayDeque<Folder> pending = new ArrayDeque<>();
    pending.add(first);
    while (!pending.isEmpty() && !cancel.get()) {
      Folder folder = pending.removeFirst();
      String key = tree.tree.getAuthority() + ":" + folder.id;
      if (!seen.add(key)) continue;
      try {
        List<DocumentTree.Entry> entries = tree.children(folder.id);
        DocumentTree.Entry index = null;
        for (DocumentTree.Entry e : entries)
          if (!e.directory()) {
            if (e.name.equalsIgnoreCase("index.html")) {
              index = e;
              break;
            }
            if (e.name.equalsIgnoreCase("index.htm")) index = e;
          }
        if (index != null) result.games.add(describe(context, tree, folder, index));
        else
          for (DocumentTree.Entry e : entries) {
            if (cancel.get()) break;
            if (e.directory()) pending.add(new Folder(e.id, e.name, folder.path + "/" + e.name));
          }
      } catch (Exception e) {
        result.errors.add(folder.path + ": " + Ui.message(context, e));
      }
      tree.clearCache();
      result.folders++;
      listener.progress(result.folders, result.games.size(), folder.path);
    }
  }

  static Game describe(
      android.content.Context context, DocumentTree tree, Folder folder, DocumentTree.Entry entry)
      throws Exception {
    Game game = new Game();
    game.id = Io.hash(tree.tree.getAuthority() + ":" + entry.id);
    game.tree = tree.tree.toString();
    game.folder = folder.id;
    game.entry = entry.name;
    game.title = folder.name;
    game.location = folder.path;
    game.engine = "HTML5";
    if (tree.resolve(folder.id, "js/rmmz_core.js") != null) game.engine = "MZ";
    else if (tree.resolve(folder.id, "js/rpg_core.js") != null) game.engine = "MV";
    String html = tree.read(folder.id, entry.name);
    GameFiles.verifyStartup(context, tree, folder.id, entry.name, html);
    String declaredEngine = GameFiles.engine(GameFiles.localScripts(html, entry.name));
    if (!declaredEngine.equals("HTML5")) game.engine = declaredEngine;
    try {
      Matcher title =
          Pattern.compile("<title[^>]*>(.*?)</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL)
              .matcher(html);
      if (title.find())
        game.title = Html.fromHtml(title.group(1).trim(), Html.FROM_HTML_MODE_LEGACY).toString();
    } catch (Exception ignored) {
    }
    try {
      JSONObject pkg = new JSONObject(tree.read(folder.id, "package.json"));
      if (!pkg.optString("name").isEmpty()
          && (game.title.trim().isEmpty() || game.title.equals(folder.name)))
        game.title = pkg.optString("name");
      game.version = pkg.optString("version");
      JSONObject window = pkg.optJSONObject("window");
      if (window != null) {
        if (!window.optString("title").isEmpty()) game.title = window.optString("title");
        String icon = window.optString("icon");
        if (!icon.isEmpty() && tree.resolve(folder.id, icon) != null) game.icon = icon;
      }
    } catch (Exception ignored) {
    }
    try {
      String title =
          new JSONObject(tree.read(folder.id, "data/System.json")).optString("gameTitle");
      if (!title.isEmpty()) game.title = title;
    } catch (Exception ignored) {
    }
    for (String icon :
        new String[] {"icon/icon.png", "icon.png", "favicon.png", "img/system/IconSet.png"}) {
      if (!game.icon.isEmpty()) break;
      if (tree.resolve(folder.id, icon) != null && !icon.endsWith("IconSet.png")) game.icon = icon;
    }
    if (game.title.trim().isEmpty()) game.title = folder.name;
    return game;
  }
}
