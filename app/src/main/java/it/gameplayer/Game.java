package it.gameplayer;

import org.json.*;

final class Game {
  String id, tree, folder, entry, title, engine, icon = "", version = "", location = "";
  boolean favorite, customTitle;
  long lastPlayed, addedAt, lastSavedAt;

  JSONObject json() {
    JSONObject o = new JSONObject();
    try {
      o.put("id", id)
          .put("tree", tree)
          .put("folder", folder)
          .put("entry", entry)
          .put("title", title)
          .put("engine", engine)
          .put("icon", icon)
          .put("version", version)
          .put("location", location)
          .put("favorite", favorite)
          .put("lastPlayed", lastPlayed)
          .put("addedAt", addedAt)
          .put("lastSavedAt", lastSavedAt)
          .put("customTitle", customTitle);
    } catch (JSONException e) {
      throw new IllegalStateException(e);
    }
    return o;
  }

  static Game from(JSONObject o) {
    Game g = new Game();
    g.id = o.optString("id");
    g.tree = o.optString("tree");
    g.folder = o.optString("folder");
    g.entry = o.optString("entry", "index.html");
    g.title = o.optString("title");
    g.engine = o.optString("engine", "HTML5");
    g.icon = o.optString("icon");
    g.version = o.optString("version");
    g.location = o.optString("location");
    g.favorite = o.optBoolean("favorite");
    g.lastPlayed = o.optLong("lastPlayed");
    g.addedAt = o.optLong("addedAt");
    g.lastSavedAt = o.optLong("lastSavedAt");
    g.customTitle = o.optBoolean("customTitle");
    return g;
  }
}
