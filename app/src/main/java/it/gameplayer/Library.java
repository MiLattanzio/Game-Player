package it.gameplayer;

import android.content.Context;
import java.io.*;
import java.util.*;
import org.json.*;

final class Library {
  private final File file;
  final List<Game> games = new ArrayList<>();
  final List<String> roots = new ArrayList<>();

  Library(Context context) {
    file = new File(context.getFilesDir(), "library.json");
    if (file.exists())
      try {
        JSONObject o = new JSONObject(Io.text(new FileInputStream(file)));
        JSONArray a = o.optJSONArray("games"), r = o.optJSONArray("roots");
        if (a != null)
          for (int i = 0; i < a.length(); i++) games.add(Game.from(a.getJSONObject(i)));
        if (r != null) for (int i = 0; i < r.length(); i++) roots.add(r.getString(i));
      } catch (Exception e) {
        throw new IllegalStateException(
            "Libreria non leggibile. I dati originali sono conservati.", e);
      }
  }

  Game find(String id) {
    for (Game g : games) if (g.id.equals(id)) return g;
    return null;
  }

  void merge(Game game) {
    games.removeIf(old ->
        !old.id.equals(game.id)
            && old.tree.equals(game.tree)
            && old.location.startsWith(game.location + "/"));
    Game existing = find(game.id);
    if (existing != null) {
      game.favorite = existing.favorite;
      game.lastPlayed = existing.lastPlayed;
      game.addedAt = existing.addedAt;
      game.lastSavedAt = existing.lastSavedAt;
      game.customTitle = existing.customTitle;
      if (existing.customTitle) game.title = existing.title;
      games.remove(existing);
    } else if (game.addedAt == 0) game.addedAt = System.currentTimeMillis();
    games.add(game);
  }

  void save() throws IOException {
    try {
      JSONArray a = new JSONArray();
      for (Game g : games) a.put(g.json());
      Io.atomic(
          file, new JSONObject().put("games", a).put("roots", new JSONArray(roots)).toString());
    } catch (JSONException e) {
      throw new IOException(e);
    }
  }
}
