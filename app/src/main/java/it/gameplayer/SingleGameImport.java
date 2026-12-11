package it.gameplayer;

import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class SingleGameImport {
  static String fileName(Context context, Uri file) throws Exception {
    try (Cursor cursor =
        context
            .getContentResolver()
            .query(file, new String[] {OpenableColumns.DISPLAY_NAME}, null, null, null)) {
      if (cursor != null && cursor.moveToFirst()) return cursor.getString(0);
    }
    return "";
  }

  static boolean supported(String name) {
    if (name == null) return false;
    String lower = name.toLowerCase(Locale.ROOT);
    return lower.endsWith(".exe") || lower.equals("index.html") || lower.equals("index.htm");
  }

  static Uri parentHint(Uri file) {
    if (!"com.android.externalstorage.documents".equals(file.getAuthority())) return file;
    try {
      String id = DocumentsContract.getDocumentId(file);
      int split = id.lastIndexOf('/');
      String parent = split >= 0 ? id.substring(0, split) : id.substring(0, id.indexOf(':') + 1);
      return DocumentsContract.buildDocumentUri(file.getAuthority(), parent);
    } catch (IllegalArgumentException e) {
      return file;
    }
  }

  static GameScanner.Folder parent(DocumentTree tree, Uri file, AtomicBoolean cancel)
      throws Exception {
    if (!Objects.equals(tree.tree.getAuthority(), file.getAuthority())) return null;
    String target = DocumentsContract.getDocumentId(file);
    GameScanner.Folder root = new GameScanner.Folder(tree.root(), GameScanner.rootName(tree), "");
    // ExternalStorageProvider documents use volume:path IDs. Other providers may use opaque IDs.
    if ("com.android.externalstorage.documents".equals(file.getAuthority())) {
      String prefix = tree.root() + (tree.root().endsWith(":") ? "" : "/");
      if (!target.startsWith(prefix)) return null;
      String relative = target.substring(prefix.length());
      int slash = relative.lastIndexOf('/');
      if (slash < 0) return contains(tree, root, target) ? root : null;
      String path = relative.substring(0, slash);
      DocumentTree.Entry folder = tree.resolve(tree.root(), path);
      if (folder == null || !folder.directory()) return null;
      GameScanner.Folder found = new GameScanner.Folder(folder.id, folder.name, "/" + path);
      return contains(tree, found, target) ? found : null;
    }
    try {
      DocumentsContract.Path path =
          DocumentsContract.findDocumentPath(tree.resolver, tree.uri(target));
      List<String> ids = path == null ? Collections.emptyList() : path.getPath();
      int start = ids.indexOf(tree.root());
      if (start >= 0 && ids.size() > start + 1 && ids.get(ids.size() - 1).equals(target)) {
        GameScanner.Folder folder = root;
        for (int i = start + 1; i < ids.size() - 1 && !cancel.get(); i++) {
          DocumentTree.Entry next = null;
          for (DocumentTree.Entry e : tree.children(folder.id))
            if (e.directory() && e.id.equals(ids.get(i))) next = e;
          if (next == null) return null;
          folder = new GameScanner.Folder(next.id, next.name, folder.path + "/" + next.name);
        }
        return !cancel.get() && contains(tree, folder, target) ? folder : null;
      }
    } catch (Exception ignored) {
    }
    ArrayDeque<GameScanner.Folder> pending = new ArrayDeque<>();
    Set<String> seen = new HashSet<>();
    pending.add(root);
    while (!pending.isEmpty() && !cancel.get()) {
      GameScanner.Folder folder = pending.removeFirst();
      if (!seen.add(folder.id)) continue;
      for (DocumentTree.Entry entry : tree.children(folder.id)) {
        if (entry.id.equals(target) && !entry.directory()) return folder;
        if (entry.directory())
          pending.add(new GameScanner.Folder(entry.id, entry.name, folder.path + "/" + entry.name));
      }
      tree.clearCache();
    }
    return null;
  }

  private static boolean contains(DocumentTree tree, GameScanner.Folder folder, String target)
      throws Exception {
    for (DocumentTree.Entry e : tree.children(folder.id))
      if (!e.directory() && e.id.equals(target)) return true;
    return false;
  }

  static GameScanner.Result scan(
      Context context, String root, Uri anchor, AtomicBoolean cancel, GameScanner.Listener listener)
      throws Exception {
    DocumentTree tree = new DocumentTree(context.getContentResolver(), root);
    GameScanner.Folder folder =
        anchor == null
            ? new GameScanner.Folder(tree.root(), GameScanner.rootName(tree), "")
            : parent(tree, anchor, cancel);
    if (cancel.get()) {
      GameScanner.Result result = new GameScanner.Result();
      result.cancelled = true;
      return result;
    }
    if (folder == null)
      throw new IllegalArgumentException(context.getString(R.string.import_wrong_folder));
    return GameScanner.scanFrom(context, tree, folder, cancel, listener);
  }
}
