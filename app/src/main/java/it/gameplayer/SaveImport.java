package it.gameplayer;

import android.content.Context;

final class SaveImport {
  static int fromGame(Context context, Game game, SaveStore store) throws Exception {
    DocumentTree tree = new DocumentTree(context.getContentResolver(), game.tree);
    DocumentTree.Entry dir = tree.resolve(game.folder, "save");
    if (dir == null || !dir.directory()) return 0;
    int count = 0;
    for (DocumentTree.Entry e : tree.children(dir.id)) {
      if (!e.directory()
          && e.name.matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)")
          && !store.exists(e.name)) {
        store.importFile(e.name, Io.text(tree.open(e.id)), e.modified);
        count++;
      }
    }
    return count;
  }
}
