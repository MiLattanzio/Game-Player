package it.gameplayer;

import android.content.Context;
import java.io.File;

final class SaveDates {
  static SaveStore store(Context context, Game game) {
    return SaveStore.open(new File(context.getFilesDir(), "saves/" + game.id));
  }

  static long readSource(Context context, Game game) throws Exception {
    SaveStore store = store(context, game);
    DocumentTree tree = new DocumentTree(context.getContentResolver(), game.tree);
    DocumentTree.Entry folder = tree.resolve(game.folder, "save");
    long latest = 0;
    boolean migrate = store.needsDateMigration();
    if (folder != null && folder.directory()) {
      for (DocumentTree.Entry entry : tree.children(folder.id)) {
        if (entry.directory() || !SaveStore.isProgressFile(entry.name)) continue;
        latest = Math.max(latest, entry.modified);
        if (migrate && store.exists(entry.name) && !store.exists(entry.name + ".bak"))
          store.alignImportedDate(entry.name, Io.text(tree.open(entry.id)), entry.modified);
      }
    }
    if (migrate) store.finishDateMigration();
    return latest;
  }
}
