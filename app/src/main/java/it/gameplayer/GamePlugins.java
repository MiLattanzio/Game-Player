package it.gameplayer;

import android.content.Context;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.*;

final class GamePlugins {
  static final class Plugin {
    final String name, description;
    final boolean original, present;
    final List<String> requires = new ArrayList<>();
    final List<String> after = new ArrayList<>();
    final List<String> before = new ArrayList<>();

    Plugin(JSONObject data, boolean present) {
      name = data.optString("name");
      description = data.optString("description");
      original = data.optBoolean("status");
      this.present = present;
      if (name.equals("LL_StandingPictureMV") && usesSpine(data.optJSONObject("parameters")))
        requires.add("PictureSpine");
    }
  }

  private static boolean usesSpine(JSONObject parameters) {
    if (parameters == null) return false;
    try {
      JSONArray pictures = new JSONArray(parameters.optString("sPictures", "[]"));
      for (int i = 0; i < pictures.length(); i++) {
        Object value = pictures.get(i);
        JSONObject picture =
            value instanceof JSONObject
                ? (JSONObject) value
                : new JSONObject(String.valueOf(value));
        if (!picture.optString("spineDataName").trim().isEmpty()) return true;
      }
    } catch (JSONException ignored) {
      // Invalid picture parameters are left for the game's own validation.
    }
    return false;
  }

  final List<Plugin> plugins = new ArrayList<>();
  private final File profile;
  private final Context context;

  GamePlugins(Context context, Game game) {
    this.context = context;
    profile = new File(context.getFilesDir(), "plugins/" + Io.hash(game.id) + ".json");
  }

  Map<String, Boolean> read() throws IOException {
    Map<String, Boolean> result = new LinkedHashMap<>();
    if (!profile.exists()) return result;
    try {
      JSONObject json = new JSONObject(Io.text(new FileInputStream(profile)));
      Iterator<String> keys = json.keys();
      while (keys.hasNext()) {
        String key = keys.next();
        if (!(json.get(key) instanceof Boolean))
          throw new JSONException(context.getString(R.string.plugin_invalid_state));
        result.put(key, json.getBoolean(key));
      }
      return result;
    } catch (JSONException e) {
      throw new IOException(context.getString(R.string.plugin_config_unreadable), e);
    }
  }

  void save(Map<String, Boolean> states) throws IOException {
    Io.atomic(profile, new JSONObject(states).toString());
  }

  void load(DocumentTree tree, Game game) throws IOException {
    plugins.clear();
    JSONArray array = parse(tree.read(game.folder, "js/plugins.js"));
    Set<String> names = new HashSet<>();
    for (int i = 0; i < array.length(); i++) {
      JSONObject data = array.optJSONObject(i);
      if (data == null || data.optString("name").isEmpty()) continue;
      String name = data.optString("name");
      if (!names.add(name))
        throw new IOException(context.getString(R.string.plugin_duplicate) + name);
      DocumentTree.Entry file =
          tree.resolve(game.folder, "js/plugins/" + Io.safePath(name) + ".js");
      Plugin plugin = new Plugin(data, file != null && !file.directory());
      if (plugin.present) {
        byte[] buffer = new byte[65536];
        int size = 0;
        try (InputStream input = tree.open(file.id)) {
          int n;
          while (size < buffer.length && (n = input.read(buffer, size, buffer.length - size)) > 0)
            size += n;
        }
        metadata(plugin, new String(buffer, 0, size, StandardCharsets.UTF_8));
      }
      if (name.equals("DKTools_Localization")) plugin.requires.add("DKTools");
      if (name.equals("DKTools_Localization"))
        plugin.after.addAll(
            Arrays.asList(
                "YEP_MessageCore", "YEP_OptionsCore", "YEP_QuestJournal", "CGMV_Encyclopedia"));
      if (name.startsWith("BMSP_")) plugin.requires.add("BMSP");
      if (name.equals("YEP_X_SkillCooldowns")) plugin.requires.add("YEP_SkillCore");
      if (name.equals("XPB-EtherTheme")) plugin.requires.add("XPStyleBattleMV");
      if (name.equals("SceneGlossaryMapButton")) plugin.requires.add("SceneGlossary");
      if (name.equals("NUUN_StateTurn")) plugin.requires.add("NUUN_Base");
      if (name.equals("StackBattleLog_MPPIntegrated"))
        plugin.requires.addAll(Arrays.asList("StackBattleLog", "MPP_SmoothBattleLog"));
      if (name.equals("Chimaki_MultiLangImage")
          || name.equals("MultiLangAudio")
          || name.equals("SteamLangInit")) plugin.requires.add("DKTools_Localization");
      plugins.add(plugin);
    }
    Plugin spine = find("PictureSpine");
    if (spine != null && find("ImageSourceDecrypter") != null) {
      try {
        JSONObject system = new JSONObject(tree.read(game.folder, "data/System.json"));
        if (system.optBoolean("hasEncryptedImages")) spine.requires.add("ImageSourceDecrypter");
      } catch (JSONException e) {
        throw new IOException(context.getString(R.string.system_unreadable), e);
      }
    }
  }

  static void metadata(Plugin plugin, String script) {
    Matcher blocks = Pattern.compile("/\\*:[\\s\\S]*?\\*/").matcher(script);
    while (blocks.find()) {
      Matcher tags =
          Pattern.compile("(?m)^\\s*\\*\\s*@(base|orderAfter|orderBefore)\\s+([^\\s]+)")
              .matcher(blocks.group());
      while (tags.find()) {
        String name = tags.group(2).replaceFirst("\\.js$", "");
        (tags.group(1).equals("base")
                ? plugin.requires
                : tags.group(1).equals("orderBefore") ? plugin.before : plugin.after)
            .add(name);
      }
    }
    // Some reinforcement variants refresh HP gauges directly and require their provider.
    if (script.contains("Game_Troop.prototype.isTroopReinforcementAdded")
        && script.contains("this.removeHPSprites(")
        && script.contains("this.create_HPGauge(")) plugin.requires.add("MOG_HPGauge");
  }

  // Read the generated data array without executing the game's JavaScript.
  static JSONArray parse(String script) throws IOException {
    StringBuilder clean = new StringBuilder(script);
    boolean quoted = false, escaped = false;
    char quote = 0;
    for (int i = 0; i < script.length(); i++) {
      char c = script.charAt(i);
      if (quoted) {
        clean.setCharAt(i, ' ');
        if (escaped) escaped = false;
        else if (c == '\\') escaped = true;
        else if (c == quote) quoted = false;
      } else if (c == '\'' || c == '"' || c == '`') {
        quoted = true;
        quote = c;
        clean.setCharAt(i, ' ');
      } else if (c == '/'
          && i + 1 < script.length()
          && (script.charAt(i + 1) == '/' || script.charAt(i + 1) == '*')) {
        boolean line = script.charAt(i + 1) == '/';
        int end = line ? script.indexOf('\n', i + 2) : script.indexOf("*/", i + 2);
        end = end < 0 ? script.length() : line ? end : end + 2;
        while (i < end) clean.setCharAt(i++, ' ');
        i--;
      }
    }
    Matcher assignment = Pattern.compile("(?<![\\w$])\\$plugins\\s*=\\s*\\[").matcher(clean);
    if (!assignment.find()) throw new UserError("error_plugin_list");
    int start = assignment.end() - 1, depth = 0;
    for (int i = start; i < clean.length(); i++) {
      if (clean.charAt(i) == '[') depth++;
      if (clean.charAt(i) == ']' && --depth == 0) {
        try {
          return new JSONArray(script.substring(start, i + 1));
        } catch (JSONException e) {
          throw new UserError("error_plugin_unreadable", e);
        }
      }
    }
    throw new UserError("error_plugin_incomplete");
  }

  Plugin find(String name) {
    for (Plugin plugin : plugins) if (plugin.name.equals(name)) return plugin;
    Plugin match = null;
    for (Plugin plugin : plugins)
      if (plugin.name.equalsIgnoreCase(name)) {
        if (match != null) return null;
        match = plugin;
      }
    return match;
  }

  boolean enabled(Plugin plugin, Map<String, Boolean> states) {
    return states.getOrDefault(plugin.name, plugin.original);
  }

  void enable(String name, Map<String, Boolean> states) throws IOException {
    Map<String, Boolean> copy = new LinkedHashMap<>(states);
    enable(name, copy, new HashSet<>());
    states.clear();
    states.putAll(copy);
  }

  private void enable(String name, Map<String, Boolean> states, Set<String> visiting)
      throws IOException {
    Plugin plugin = find(name);
    if (plugin == null || !plugin.present)
      throw new IOException(context.getString(R.string.plugin_unavailable) + name);
    if (!visiting.add(plugin.name))
      throw new IOException(context.getString(R.string.plugin_cycle) + plugin.name);
    for (String required : plugin.requires) enable(required, states, visiting);
    visiting.remove(plugin.name);
    states.put(plugin.name, true);
  }

  void repair(Map<String, Boolean> states) throws IOException {
    Map<String, Boolean> copy = new LinkedHashMap<>(states);
    for (Plugin plugin : plugins) if (enabled(plugin, states)) enable(plugin.name, copy);
    states.clear();
    states.putAll(copy);
  }

  List<String> issues(Map<String, Boolean> states) {
    List<String> result = new ArrayList<>();
    for (Plugin plugin : plugins)
      if (enabled(plugin, states)) {
        if (!plugin.present)
          result.add(context.getString(R.string.plugin_missing_issue, plugin.name));
        for (String name : plugin.requires) {
          Plugin required = find(name);
          if (required == null || !required.present || !enabled(required, states))
            result.add(context.getString(R.string.plugin_requires_issue, plugin.name, name));
        }
      }
    return result;
  }

  List<String> order(Map<String, Boolean> states) throws IOException {
    List<String> result = new ArrayList<>();
    for (Plugin plugin : plugins)
      if (enabled(plugin, states)) order(plugin, states, result, new HashSet<>());
    return result;
  }

  private void order(
      Plugin plugin, Map<String, Boolean> states, List<String> result, Set<String> visiting)
      throws IOException {
    if (result.contains(plugin.name)) return;
    if (!visiting.add(plugin.name))
      throw new IOException(context.getString(R.string.plugin_order_cycle) + plugin.name);
    List<String> before = new ArrayList<>(plugin.requires);
    before.addAll(plugin.after);
    for (Plugin other : plugins)
      for (String name : other.before)
        if (find(name) == plugin) {
          before.add(other.name);
          break;
        }
    for (String name : before) {
      Plugin dependency = find(name);
      if (dependency != null && enabled(dependency, states))
        order(dependency, states, result, visiting);
    }
    visiting.remove(plugin.name);
    result.add(plugin.name);
  }

  String script(Map<String, Boolean> states) throws IOException {
    List<String> issues = issues(states);
    if (!issues.isEmpty()) throw new IOException(String.join("\n", issues));
    return "\n;(function(){var states="
        + new JSONObject(states)
        + ",order="
        + new JSONArray(order(states))
        + ";$plugins.forEach(function(p){if(Object.prototype.hasOwnProperty.call(states,p.name))p.status=states[p.name];});var"
        + " active=order.map(function(n){return $plugins.find(function(p){return"
        + " p.name===n;});});var index=0;$plugins=$plugins.map(function(p){return"
        + " p.status?active[index++]:p;});})();\n";
  }
}
