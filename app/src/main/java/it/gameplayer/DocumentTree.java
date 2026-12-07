package it.gameplayer;

import android.content.ContentResolver;
import android.database.Cursor;
import android.net.Uri;
import android.provider.DocumentsContract;
import java.io.*;
import java.util.*;

final class DocumentTree {
  static final class Entry {
    final String id, name, mime;
    final long size, modified;

    Entry(String id, String name, String mime, long size, long modified) {
      this.id = id;
      this.name = name;
      this.mime = mime;
      this.size = size;
      this.modified = modified;
    }

    boolean directory() {
      return DocumentsContract.Document.MIME_TYPE_DIR.equals(mime);
    }
  }

  final ContentResolver resolver;
  final Uri tree;
  private final Map<String, List<Entry>> cache = new HashMap<>();

  DocumentTree(ContentResolver resolver, String tree) {
    this.resolver = resolver;
    this.tree = Uri.parse(tree);
  }

  String root() {
    return DocumentsContract.getTreeDocumentId(tree);
  }

  synchronized void clearCache() {
    cache.clear();
  }

  Uri uri(String id) {
    return DocumentsContract.buildDocumentUriUsingTree(tree, id);
  }

  synchronized List<Entry> children(String id) throws IOException {
    // Parallel asset requests must share one completed query, including cursor cleanup.
    if (cache.containsKey(id)) return cache.get(id);
    List<Entry> list = new ArrayList<>();
    String[] columns = {
      DocumentsContract.Document.COLUMN_DOCUMENT_ID,
      DocumentsContract.Document.COLUMN_DISPLAY_NAME,
      DocumentsContract.Document.COLUMN_MIME_TYPE,
      DocumentsContract.Document.COLUMN_SIZE,
      DocumentsContract.Document.COLUMN_LAST_MODIFIED
    };
    try (Cursor cursor =
        resolver.query(
            DocumentsContract.buildChildDocumentsUriUsingTree(tree, id),
            columns,
            null,
            null,
            null)) {
      if (cursor == null) throw new IOException("Cartella non disponibile");
      while (cursor.moveToNext())
        list.add(
            new Entry(
                cursor.getString(0),
                cursor.getString(1),
                cursor.getString(2),
                cursor.getLong(3),
                cursor.getLong(4)));
    } catch (SecurityException | IllegalArgumentException e) {
      throw new IOException("Accesso alla cartella scaduto: selezionala di nuovo", e);
    }
    cache.put(id, list);
    return list;
  }

  Entry resolve(String root, String path) throws IOException {
    String clean = Io.safePath(path);
    String current = root;
    Entry found = null;
    for (String segment : clean.split("/")) {
      if (segment.isEmpty()) continue;
      found = null;
      List<Entry> items = children(current);
      for (Entry e : items)
        if (e.name.equals(segment)) {
          found = e;
          break;
        }
      if (found == null)
        for (Entry e : items)
          if (e.name.equalsIgnoreCase(segment)) {
            found = e;
            break;
          }
      if (found == null) {
        Set<String> alternatives = ArchiveNames.alternatives(segment);
        for (Entry e : items)
          if (alternatives.contains(e.name)) {
            if (found != null && !found.id.equals(e.id)) return null;
            found = e;
          }
      }
      if (found == null) return null;
      current = found.id;
    }
    return found;
  }

  InputStream open(String id) throws IOException {
    return resolver.openInputStream(uri(id));
  }

  String read(String folder, String path) throws IOException {
    Entry entry = resolve(folder, path);
    if (entry == null || entry.directory()) throw new FileNotFoundException(path);
    return Io.text(open(entry.id));
  }
}
