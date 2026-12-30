package it.gameplayer;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.os.*;
import android.view.*;
import android.webkit.WebView;
import java.io.*;
import java.lang.reflect.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;

public final class DeviceChecks extends Instrumentation {
  private final StringBuilder log = new StringBuilder();
  private Bundle options;

  @Override
  public void onCreate(Bundle args) {
    options = args;
    start();
  }

  private void check(boolean yes, String message) {
    if (!yes) throw new AssertionError(message);
    log.append("PASS ").append(message).append('\n');
    Bundle b = new Bundle();
    b.putString("stream", "PASS " + message + "\n");
    sendStatus(0, b);
  }

  @Override
  public void onStart() {
    try {
      Context context = getTargetContext();
      if (options != null && "true".equals(options.getString("updatesOnly"))) {
        testUpdates(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("libraryExperienceOnly"))) {
        testLibraryExperience(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("controlsOnly"))) {
        testControls(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("localizationOnly"))) {
        testLocalization(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      Library library = new Library(context);
      check(!library.games.isEmpty(), "persistent library has games");
      testConcurrentDocuments(context);
      if (options != null && "true".equals(options.getString("desktopOnly"))) {
        testDesktopCompatibility(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("archiveNamesOnly"))) {
        testArchiveNames(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("pluginRulesOnly"))) {
        testPluginRules(context);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("audioCheck")))
        testAudioResources(context);
      if (options != null && "true".equals(options.getString("startupOnly"))) {
        testStartupFiles(context, library);
        Game incomplete = library.find(options.getString("gameId"));
        check(incomplete != null, "requested incomplete game exists");
        testIncompleteGame(incomplete);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && options.containsKey("gameId")) {
        Game selected = library.find(options.getString("gameId"));
        check(selected != null, "requested game exists in library");
        if ("true".equals(options.getString("pluginCheck"))
            || "true".equals(options.getString("pluginMenuOnly"))) {
          testPluginRules(context);
          testPluginMenu(selected);
        }
        if ("true".equals(options.getString("spineCheck"))) {
          testPluginRules(context);
          GamePlugins catalog = new GamePlugins(context, selected);
          catalog.load(new DocumentTree(context.getContentResolver(), selected.tree), selected);
          Map<String, Boolean> states = catalog.read();
          check(
              catalog.find("LL_StandingPictureMV").requires.contains("PictureSpine"),
              "configured animated portraits require PictureSpine");
          check(
              catalog.find("PictureSpine").requires.contains("ImageSourceDecrypter"),
              "encrypted Spine images require the supplied decryption plugin");
          check(catalog.issues(states).isEmpty(), "recovered profile has all required plugins");
          List<String> order = catalog.order(states);
          check(
              order.indexOf("ImageSourceDecrypter") < order.indexOf("PictureSpine")
                  && order.indexOf("PictureSpine") < order.indexOf("LL_StandingPictureMV"),
              "decryption and animation plugins precede their dependents");
        }
        if ("true".equals(options.getString("pluginMenuOnly"))) {
          Bundle result = new Bundle();
          result.putString("stream", log.toString());
          finish(Activity.RESULT_OK, result);
          return;
        }
        if ("true".equals(options.getString("pluginSmoke"))) {
          GamePlugins catalog = new GamePlugins(context, selected);
          Map<String, Boolean> before = catalog.read();
          catalog.load(new DocumentTree(context.getContentResolver(), selected.tree), selected);
          Map<String, Boolean> states = new LinkedHashMap<>(before);
          GamePlugins.Plugin enabled =
              catalog.plugins.stream().filter(p -> p.original && p.present).findFirst().get();
          catalog.enable(enabled.name, states);
          catalog.script(states);
          options.putString("pluginName", enabled.name);
          try {
            catalog.save(states);
            testPlayer(selected);
          } finally {
            catalog.save(before);
          }
        } else testPlayer(selected);
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      File dir = new File(context.getCacheDir(), "library-check");
      dir.mkdirs();
      Context isolated =
          new ContextWrapper(context) {
            @Override
            public File getFilesDir() {
              return dir;
            }
          };
      new File(dir, "library.json").delete();
      Library copy = new Library(isolated);
      Game original = Game.from(library.games.get(0).json());
      original.favorite = true;
      original.customTitle = true;
      original.title = "Custom title";
      copy.merge(original);
      long addedAt = copy.games.get(0).addedAt;
      check(addedAt > 0, "first import records addition date");
      for (int i = 0; i < 5; i++) copy.merge(Game.from(library.games.get(0).json()));
      check(copy.games.size() == 1, "repeated imports never duplicate a game");
      check(copy.games.get(0).addedAt == addedAt, "rescans preserve original addition date");
      check(
          copy.games.get(0).favorite && copy.games.get(0).title.equals("Custom title"),
          "rescans preserve favorite and custom title");
      copy.save();
      check(new Library(isolated).games.size() == 1, "deduplication survives reload");
      testOrdering();
      testSaveDates(isolated);
      Game fixture = testScannerFixture(context);
      if (options != null && "true".equals(options.getString("menuOnly"))) {
        testLibraryMenu();
        Bundle result = new Bundle();
        result.putString("stream", log.toString());
        finish(Activity.RESULT_OK, result);
        return;
      }
      if (options != null && "true".equals(options.getString("scan"))) {
        List<String> roots = new ArrayList<>(library.roots);
        roots.addAll(library.roots);
        GameScanner.Result result =
            GameScanner.scan(context, roots, new AtomicBoolean(), (f, g, p) -> {});
        Set<String> ids = new HashSet<>();
        for (Game g : result.games) ids.add(g.id);
        check(ids.size() == result.games.size(), "all scan entries have unique identities");
        check(
            result.games.size() == library.games.size(),
            "overlapping roots return the same game count");
        check(result.errors.isEmpty(), "SD recursive scan completes without errors");
      }
      if (options == null || !"true".equals(options.getString("libraryOnly"))) {
        testDialogs();
        testGeneric(fixture);
        for (String engine : new String[] {"MV", "MZ"}) {
          if (options != null && "true".equals(options.getString("editorOnly"))) break;
          Game selected = null;
          for (Game game : library.games)
            if (game.engine.equals(engine)) {
              selected = game;
              break;
            }
          if (selected == null) continue;
          testPlayer(selected);
        }
        testEditor(library.games.get(0));
      }
      Bundle result = new Bundle();
      result.putString("stream", log.toString());
      finish(Activity.RESULT_OK, result);
    } catch (Throwable e) {
      Bundle result = new Bundle();
      String failure = e.getClass().getSimpleName();
      if (e instanceof AssertionError) failure += ": " + e.getMessage();
      result.putString("stream", log + "FAIL " + failure);
      finish(Activity.RESULT_CANCELED, result);
    }
  }

  private void testDesktopCompatibility(Context context) throws Exception {
    android.content.SharedPreferences preferences = context.getSharedPreferences("settings", 0);
    boolean previous = preferences.getBoolean("desktopCompatibility", false);
    Game game =
        Game.from(
            new JSONObject(
                "{\"id\":\"desktop-check\",\"title\":\"Desktop"
                    + " Lab\",\"tree\":\"content://it.gameplayer.tests.documents/tree/incomplete-root\",\"folder\":\"ready\",\"engine\":\"MV\"}"));
    File directory = new File(context.getFilesDir(), "saves/" + game.id);
    SaveStore store = SaveStore.open(directory);
    DesktopBridge bridge = new DesktopBridge(context, game, store);
    Activity settings = null, player = null;
    try {
      preferences.edit().putBoolean("desktopCompatibility", false).commit();
      check(
          !Io.text(resource(new GameWebClient(context, game), "index.html", null).getData())
              .contains("desktop.js"),
          "disabled desktop mode leaves the browser entry unchanged");
      settings =
          startActivitySync(
              new Intent(context, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      Activity screen = settings;
      waitForIdleSync();
      SystemClock.sleep(700);
      runOnMainSync(() ->
          ((android.widget.LinearLayout) uncheckedField(screen, "body"))
              .getChildAt(0)
              .requestFocusFromTouch());
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          windowContains("Impostazione globale"),
          "Xbox opens global desktop compatibility settings");
      // The dialog initially focuses its positive action; select it with the controller.
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          preferences.getBoolean("desktopCompatibility", false),
          "Xbox enables desktop compatibility globally");
      runOnMainSync(settings::finish);
      settings = null;
      Library library = new Library(context);
      library.merge(game);
      library.save();
      player =
          startActivitySync(
              new Intent(context, PlayerActivity.class)
                  .putExtra("game", game.id)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      WebView web = web(player);
      waitFor(web, "!!window.desktopDuringMain?.enabled");
      check(
          evaluate(
                  web,
                  "desktopDuringCore==='function'&&!desktopDuringMain.nw&&desktopDuringMain.text.includes('rpg_core.js')")
              .equals("true"),
          "compatibility loads before engine plugins and keeps browser mode");
      check(
          evaluate(
                  web,
                  "typeof module==='undefined'&&typeof"
                      + " exports==='undefined'&&process.mainModule.filename==='/game/index.html'")
              .equals("true"),
          "browser libraries and virtual entry path remain correct");
      evaluate(
          web,
          "require('fs').writeFileSync('save/desktop-check.json','{\"ready\":true}','utf8');true");
      check(
          "{\"ready\":true}".equals(store.read("desktop-check.json")),
          "desktop writes reach the private save archive");
      evaluate(
          web,
          "require('fs').writeFileSync('save/desktop-check.json','{\"ready\":false}','utf8');true");
      check(
          "{\"ready\":true}".equals(store.read("desktop-check.json.bak")),
          "desktop replacement preserves the previous save as backup");
      runOnMainSync(web::reload);
      waitFor(web, "!!window.desktopDuringMain?.enabled");
      check(
          evaluate(
                  web,
                  "JSON.parse(require('fs').readFileSync('save/desktop-check.json','utf8')).ready===false")
              .equals("true"),
          "desktop save survives WebView reload");
      for (String invalid :
          new String[] {
            "/game/../outside",
            "/etc/passwd",
            "/game//../outside",
            "/game/save/../../outside",
            "/game/data\\file.json"
          })
        check(
            !new JSONObject(bridge.call("read", invalid, "")).getBoolean("ok"),
            "native file boundary rejects an escaping path");
      check(
          new JSONObject(bridge.call("write", "/game/index.html", "changed"))
              .getString("code")
              .equals("EROFS"),
          "desktop writes cannot alter original game assets");
      check(
          new JSONObject(bridge.call("read", "/game/missing.txt", ""))
              .getString("code")
              .equals("ENOENT"),
          "missing game files remain explicit errors");
      check(
          new JSONObject(bridge.call("read", "/game/js", "")).getString("code").equals("EISDIR"),
          "directory reads are not treated as empty files");
      check(
          new JSONObject(bridge.call("list", "/game/save", "")).getJSONArray("value").length() == 2,
          "private directory listing includes backups");
      check(
          new JSONObject(bridge.call("mkdir", "/game/save", "recursive")).getBoolean("ok"),
          "recursive creation accepts the virtual save directory");
      check(
          new JSONObject(bridge.call("mkdir", "/game/data", "recursive"))
              .getString("code")
              .equals("EROFS"),
          "desktop directory creation cannot change game assets");
      DesktopBridge other =
          new DesktopBridge(
              context, game, SaveStore.open(new File(context.getCacheDir(), "desktop-other")));
      check(
          new JSONObject(other.call("read", "/game/save/desktop-check.json", ""))
              .getString("code")
              .equals("ENOENT"),
          "desktop saves are isolated between archives");
      preferences.edit().putBoolean("desktopCompatibility", false).commit();
      runOnMainSync(player::finish);
      player =
          startActivitySync(
              new Intent(context, PlayerActivity.class)
                  .putExtra("game", game.id)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      WebView disabled = web(player);
      waitFor(disabled, "!!window.desktopDuringMain");
      check(
          evaluate(
                  disabled,
                  "!desktopDuringMain.enabled&&typeof NativeDesktop==='undefined'&&typeof"
                      + " require==='undefined'")
              .equals("true"),
          "disabling compatibility removes both loader and native interface on next launch");
    } finally {
      preferences.edit().putBoolean("desktopCompatibility", previous).commit();
      if (settings != null) {
        Activity activity = settings;
        runOnMainSync(activity::finish);
      }
      if (player != null) {
        Activity activity = player;
        runOnMainSync(activity::finish);
      }
      Library library = new Library(context);
      Game fixture = library.find(game.id);
      if (fixture != null) {
        library.games.remove(fixture);
        library.save();
      }
      if (directory.exists()) {
        for (File file : directory.listFiles()) file.delete();
        directory.delete();
      }
    }
  }

  private Object uncheckedField(Object instance, String name) {
    try {
      return field(instance, name);
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  private void testStartupFiles(Context context, Library library) throws Exception {
    String html =
        "<script src='js/rpg_core.js?v=2&amp;x=1'></script><script SRC=js/main.js></script>";
    check(
        GameFiles.engine(GameFiles.localScripts(html, "index.html")).equals("MV"),
        "engine can be identified from startup script references");
    String ignored =
        "<!--<script src='js/rpg_core.js'></script>--><script>const text='<script"
            + " src=js/rmmz_core.js>';</script><script data-note=\" src=js/rpg_core.js\"></script>";
    check(
        GameFiles.localScripts(ignored, "index.html").isEmpty(),
        "comments and inline script text do not become false dependencies");
    check(
        GameFiles.localScripts(
                "<base href='assets/'><script src='js/rpg_core.js?v=1'></script>", "index.html")
            .get(0)
            .equals("assets/js/rpg_core.js"),
        "local base paths and query strings resolve correctly");
    check(
        GameFiles.localScripts(
                "<script src='https://example.com/rpg_core.js'></script><script"
                    + " src='data:text/javascript,test'></script>",
                "index.html")
            .isEmpty(),
        "remote and inline resources are not treated as missing local files");
    DocumentTree tree =
        new DocumentTree(
            context.getContentResolver(),
            "content://it.gameplayer.tests.documents/tree/incomplete-root");
    try {
      GameFiles.verifyStartup(context, tree, "broken", "index.html", html);
      throw new AssertionError("incomplete game accepted");
    } catch (IOException expected) {
      check(
          expected.getMessage().contains("js/rpg_core.js")
              && expected.getMessage().contains("js/main.js"),
          "startup error identifies the missing engine files");
    }
    GameFiles.verifyStartup(context, tree, "ready", "index.html", html);
    check(true, "present startup scripts pass validation");
    GameFiles.verifyStartup(context, tree, "game", "index.html", tree.read("game", "index.html"));
    check(true, "generic self-contained HTML5 remains supported");
    GameScanner.Result scan =
        GameScanner.scan(
            context,
            Collections.singletonList(tree.tree.toString()),
            new AtomicBoolean(),
            (f, g, p) -> {});
    check(
        scan.games.size() == 1 && scan.games.get(0).title.equals("Controller Lab"),
        "scan skips incomplete backup and retains complete sibling game");
    check(
        scan.errors.size() == 1
            && scan.errors.get(0).contains("js/rpg_core.js")
            && scan.folders == 3,
        "scan reports incomplete copy and stops at its index folder");
    for (String engine : new String[] {"MV", "MZ"}) {
      Game selected = null;
      for (Game game : library.games)
        if (game.engine.equals(engine)) {
          selected = game;
          break;
        }
      if (selected == null) continue;
      DocumentTree real = new DocumentTree(context.getContentResolver(), selected.tree);
      GameFiles.verifyStartup(
          context,
          real,
          selected.folder,
          selected.entry,
          real.read(selected.folder, selected.entry));
      check(true, engine + " complete SD game passes startup validation");
    }
  }

  private void testIncompleteGame(Game game) throws Exception {
    Activity activity =
        startActivitySync(
            new Intent(getTargetContext(), PlayerActivity.class)
                .putExtra("game", game.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    try {
      check(
          windowContains("Cartella RPG Maker MV incompleta"),
          "incomplete SD copy shows a clear error instead of a black screen");
      check(windowContains("js/rpg_core.js"), "error lists the missing RPG Maker runtime");
      check(
          !(Boolean) field(activity, "loaded"),
          "incomplete game is stopped before loading or importing saves");

      key(KeyEvent.KEYCODE_BUTTON_A);
      check(activity.isFinishing(), "Xbox A returns from incomplete-game error");
    } finally {
      runOnMainSync(activity::finish);
    }
  }

  private void testPluginRules(Context context) throws Exception {
    JSONObject portrait =
        new JSONObject()
            .put("name", "LL_StandingPictureMV")
            .put(
                "parameters",
                new JSONObject()
                    .put(
                        "sPictures",
                        new JSONArray()
                            .put(new JSONObject().put("imageName", "Portrait").toString())
                            .toString()));
    check(
        new GamePlugins.Plugin(portrait, true).requires.isEmpty(),
        "ordinary static portraits do not require Spine");
    portrait
        .getJSONObject("parameters")
        .put(
            "sPictures",
            new JSONArray()
                .put(new JSONObject().put("spineDataName", "Character").toString())
                .toString());
    check(
        new GamePlugins.Plugin(portrait, true).requires.contains("PictureSpine"),
        "animated portrait parameters identify the additional dependency");
    check(
        GamePlugins.parse(
                "// $plugins=[0];\n"
                    + "var text='$plugins=[1]'; var"
                    + " $plugins=[{\"name\":\"A]\",\"status\":false,\"parameters\":{\"x\":\"[text]\"}}];"
                    + " other();")
            .getJSONObject(0)
            .getString("name")
            .equals("A]"),
        "plugin parser ignores comments, strings and trailing code");
    try {
      GamePlugins.parse("var $plugins=[");
      throw new AssertionError("broken plugin list accepted");
    } catch (IOException expected) {
      check(true, "malformed plugin data is rejected without execution");
    }
    File dir = new File(context.getCacheDir(), "plugin-check");
    dir.mkdirs();
    Context isolated =
        new ContextWrapper(context) {
          public File getFilesDir() {
            return dir;
          }
        };
    Game first = Game.from(new JSONObject("{\"id\":\"plugin-one\"}"));
    Game second = Game.from(new JSONObject("{\"id\":\"plugin-two\"}"));
    GamePlugins catalog = new GamePlugins(isolated, first);
    GamePlugins.Plugin reinforcements =
        new GamePlugins.Plugin(
            new JSONObject("{\"name\":\"RenamedReinforcements\",\"status\":false}"), true);
    String reinforcementApi = "Game_Troop.prototype.isTroopReinforcementAdded = function() {};";
    GamePlugins.metadata(reinforcements, reinforcementApi);
    check(reinforcements.requires.isEmpty(), "ordinary reinforcements do not require HP gauges");
    GamePlugins.metadata(
        reinforcements,
        reinforcementApi
            + "Spriteset_Battle.prototype.refresh ="
            + " function(){this.removeHPSprites();this.create_HPGauge();};");
    check(
        reinforcements.requires.contains("MOG_HPGauge"),
        "reinforcement variants identify their HP gauge dependency");
    GamePlugins battleCatalog = new GamePlugins(isolated, first);
    battleCatalog.plugins.add(reinforcements);
    battleCatalog.plugins.add(
        new GamePlugins.Plugin(
            new JSONObject("{\"name\":\"MOG_HPGauge\",\"status\":false}"), true));
    Map<String, Boolean> battleStates = new LinkedHashMap<>();
    battleCatalog.enable(reinforcements.name, battleStates);
    check(
        Boolean.TRUE.equals(battleStates.get("MOG_HPGauge"))
            && battleCatalog
                .order(battleStates)
                .equals(Arrays.asList("MOG_HPGauge", reinforcements.name)),
        "enabling renamed reinforcements activates and orders their gauge dependency");
    GamePlugins.Plugin extension =
        new GamePlugins.Plugin(new JSONObject("{\"name\":\"Extension\",\"status\":false}"), true);
    GamePlugins.Plugin core =
        new GamePlugins.Plugin(new JSONObject("{\"name\":\"Core\",\"status\":false}"), true);
    extension.requires.add("Core");
    catalog.plugins.add(extension);
    catalog.plugins.add(core);
    Map<String, Boolean> states = new LinkedHashMap<>();
    catalog.enable("Extension", states);
    check(
        states.size() == 2 && states.get("Core") && states.get("Extension"),
        "enabling a plugin includes its dependency");
    check(
        catalog.order(states).equals(Arrays.asList("Core", "Extension")),
        "dependencies load before their dependents");
    states.put("Core", false);
    check(!catalog.issues(states).isEmpty(), "disabling a required plugin reports the conflict");
    catalog.repair(states);
    check(catalog.issues(states).isEmpty(), "dependency repair restores a consistent set");
    core.requires.add("Missing");
    Map<String, Boolean> previous = new LinkedHashMap<>(states);
    try {
      catalog.enable("Extension", states);
      throw new AssertionError("missing dependency accepted");
    } catch (IOException expected) {
      check(states.equals(previous), "failed dependency activation leaves draft untouched");
    }
    core.requires.clear();
    core.requires.add("Extension");
    try {
      catalog.order(states);
      throw new AssertionError("cycle accepted");
    } catch (IOException expected) {
      check(true, "circular dependencies are rejected");
    }
    core.requires.clear();
    extension.requires.clear();
    extension.requires.add("cOrE");
    states.clear();
    catalog.enable("EXTENSION", states);
    check(
        states.size() == 2
            && Boolean.TRUE.equals(states.get("Core"))
            && Boolean.TRUE.equals(states.get("Extension")),
        "case variants resolve to canonical plugin names in saved states");
    check(
        catalog.issues(states).isEmpty(),
        "case variants do not report installed dependencies as missing");
    check(
        catalog.order(states).equals(Arrays.asList("Core", "Extension")),
        "required dependencies retain canonical load order");
    states.put("Core", false);
    check(!catalog.issues(states).isEmpty(), "disabled canonical dependency remains an error");
    catalog.repair(states);
    check(Boolean.TRUE.equals(states.get("Core")), "repair enables the canonical dependency");
    extension.requires.clear();
    extension.after.add("CORE");
    check(
        catalog.order(states).equals(Arrays.asList("Core", "Extension")),
        "orderAfter resolves case variants");
    extension.after.clear();
    core.before.add("EXTENSION");
    check(
        catalog.order(states).equals(Arrays.asList("Core", "Extension")),
        "orderBefore resolves case variants");
    core.before.clear();
    extension.requires.add("CORE");
    core.requires.add("extension");
    previous = new LinkedHashMap<>(states);
    try {
      catalog.enable("extension", states);
      throw new AssertionError("case-variant dependency cycle accepted");
    } catch (IOException expected) {
      check(states.equals(previous), "case-variant cycles are rejected without changing the draft");
    }
    core.requires.clear();
    GamePlugins.Plugin alternate =
        new GamePlugins.Plugin(new JSONObject("{\"name\":\"CORE\",\"status\":false}"), true);
    catalog.plugins.add(alternate);
    check(
        catalog.find("Core") == core && catalog.find("CORE") == alternate,
        "exact plugin spelling takes precedence when variants coexist");
    check(catalog.find("core") == null, "ambiguous case-insensitive lookup is rejected");
    extension.requires.clear();
    extension.requires.add("core");
    try {
      catalog.enable("Extension", states);
      throw new AssertionError("ambiguous dependency accepted");
    } catch (IOException expected) {
      check(states.equals(previous), "ambiguous dependencies preserve the original draft");
    }
    catalog.plugins.remove(alternate);
    extension.requires.clear();
    extension.requires.add("Core");
    new GamePlugins(isolated, second).save(Collections.emptyMap());
    catalog.save(states);
    check(
        new GamePlugins(isolated, first).read().equals(states)
            && new GamePlugins(isolated, second).read().isEmpty(),
        "plugin choices persist independently for each game");
    catalog.save(Collections.emptyMap());
    check(catalog.read().isEmpty(), "restoring defaults removes all forced states");
  }

  private void testPluginMenu(Game game) throws Exception {
    GamePlugins settings = new GamePlugins(getTargetContext(), game);
    Map<String, Boolean> previous = settings.read();
    settings.save(Collections.emptyMap());
    Activity activity =
        startActivitySync(
            new Intent(getTargetContext(), PluginsActivity.class)
                .putExtra("game", game.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    try {
      for (int i = 0; i < 60 && !(Boolean) field(activity, "ready"); i++) SystemClock.sleep(500);
      check((Boolean) field(activity, "ready"), "per-game plugin menu reads the real catalog");
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          windowContains("Attiva e includi dipendenze"),
          "Xbox A opens actions for the focused plugin");
      key(KeyEvent.KEYCODE_BUTTON_B);
      GamePlugins catalog = (GamePlugins) field(activity, "catalog");
      check(
          catalog.find("DKTools_Localization") != null
              && catalog.find("DKTools_Localization").requires.contains("DKTools"),
          "localization dependency is recognized");
      key(KeyEvent.KEYCODE_BUTTON_X);
      check(windowContains("Cerca plugin"), "Xbox X opens plugin search");
      key(KeyEvent.KEYCODE_BUTTON_B);
      key(KeyEvent.KEYCODE_BUTTON_Y);
      check(windowContains("Filtra plugin"), "Xbox Y opens plugin filters");
      key(KeyEvent.KEYCODE_BUTTON_B);
      key(KeyEvent.KEYCODE_BUTTON_START);
      check(
          windowContains("Attiva localizzazione e dipendenze"),
          "Xbox Start opens localization repair tools");
      for (int i = 0; i < 4; i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_BUTTON_A);
      Map<String, Boolean> draft = (Map<String, Boolean>) field(activity, "draft");
      check(
          Boolean.TRUE.equals(draft.get("DKTools"))
              && Boolean.TRUE.equals(draft.get("DKTools_Localization")),
          "Xbox activates localization together with its required core");
      android.widget.ListView list = (android.widget.ListView) field(activity, "list");
      for (int orientation :
          new int[] {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
          }) {
        runOnMainSync(() -> activity.setRequestedOrientation(orientation));
        SystemClock.sleep(500);
        check(
            ((Map<?, ?>) field(activity, "draft")).equals(draft) && list.getHeight() > 0,
            "plugin draft and usable list survive rotation");
      }

      key(KeyEvent.KEYCODE_BUTTON_B);
      check(
          windowContains("Salvare la configurazione di questo gioco?"),
          "Xbox Back offers save or discard for plugin changes");
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          new GamePlugins(getTargetContext(), game).read().equals(draft),
          "Xbox saves the per-game plugin profile");
    } finally {
      runOnMainSync(activity::finish);
      settings.save(previous);
    }
  }

  private android.webkit.WebResourceResponse resource(
      GameWebClient client, String path, String range) {
    return client.shouldInterceptRequest(
        null,
        new android.webkit.WebResourceRequest() {
          public android.net.Uri getUrl() {
            return android.net.Uri.parse("https://" + client.host + "/" + path);
          }

          public boolean isForMainFrame() {
            return false;
          }

          public boolean isRedirect() {
            return false;
          }

          public boolean hasGesture() {
            return false;
          }

          public String getMethod() {
            return "GET";
          }

          public Map<String, String> getRequestHeaders() {
            return range == null
                ? Collections.emptyMap()
                : Collections.singletonMap("Range", range);
          }
        });
  }

  private void testAudioResources(Context context) throws Exception {
    Game game =
        Game.from(
            new JSONObject(
                "{\"id\":\"audio-check\",\"tree\":\"content://it.gameplayer.tests.documents/tree/audio-root\",\"folder\":\"audio-root\",\"engine\":\"MV\"}"));
    GameWebClient client = new GameWebClient(context, game);
    for (String[] pair :
        new String[][] {
          {"ogg-only.m4a", "ogg-only.ogg", "audio/ogg"},
          {"m4a-only.ogg", "m4a-only.m4a", "audio/mp4"},
          {"encrypted-ogg.rpgmvm", "encrypted-ogg.rpgmvo", "application/octet-stream"},
          {"encrypted-m4a.rpgmvo", "encrypted-m4a.rpgmvm", "application/octet-stream"},
          {"both.m4a", "both.m4a", "audio/mp4"},
          {"both.ogg", "both.ogg", "audio/ogg"}
        }) {
      android.webkit.WebResourceResponse response =
          resource(client, "audio/bgm/" + pair[0] + "?v=1", null);
      check(
          response.getStatusCode() == 200
              && response.getMimeType().equals(pair[2])
              && Io.text(response.getData()).equals("audio-file:" + pair[1]),
          "audio resource resolves with correct bytes and MIME: " + pair[0]);
    }
    android.webkit.WebResourceResponse partial =
        resource(client, "audio/bgm/ogg-only.m4a", "bytes=2-8");
    check(
        partial.getStatusCode() == 206
            && partial.getMimeType().equals("audio/ogg")
            && "7".equals(partial.getResponseHeaders().get("Content-Length"))
            && "bytes 2-8/23".equals(partial.getResponseHeaders().get("Content-Range"))
            && Io.text(partial.getData()).equals("dio-fil"),
        "alternate audio honors byte ranges and original file length");
    for (String path :
        new String[] {"audio/bgm/absent.m4a", "audio/bgm/encrypted-ogg.m4a", "outside.m4a"}) {
      android.webkit.WebResourceResponse response = resource(client, path, null);
      response.getData().close();
      check(
          response.getStatusCode() == 404,
          "missing audio stays an error without a matching format: " + path);
    }
    for (String engine : new String[] {"HTML5", "MZ"}) {
      game.engine = engine;
      android.webkit.WebResourceResponse response =
          resource(client, "audio/bgm/ogg-only.m4a", null);
      response.getData().close();
      check(response.getStatusCode() == 404, "audio fallback leaves " + engine + " unchanged");
    }
  }

  private void testSaveDates(Context context) throws Exception {
    Game game =
        Game.from(
            new JSONObject(
                "{\"id\":\"save-dates\",\"tree\":\"content://it.gameplayer.tests.documents/tree/dated\",\"folder\":\"dated\"}"));
    File directory = new File(context.getFilesDir(), "saves/" + game.id);
    if (directory.isDirectory()) for (File file : directory.listFiles()) file.delete();
    SaveStore store = SaveDates.store(context, game);
    try {
      check(
          SaveDates.readSource(context, game) == 1700000000000L,
          "SAF dates ignore newer config and global index files");
      check(
          SaveImport.fromGame(context, game, store) == 3 && store.lastSavedTime() == 1700000000000L,
          "SAF import retains the original slot modification date");
      new File(directory, "file1.rpgsave").setLastModified(System.currentTimeMillis());
      SaveDates.readSource(context, game);
      check(
          store.lastSavedTime() == 1700000000000L,
          "legacy imported copy recovers original SAF timestamp");
      store.write("file1.rpgsave", "edited");
      long changed = store.lastSavedTime();
      SaveDates.readSource(context, game);
      check(
          changed > 1700000000000L && store.lastSavedTime() == changed,
          "new saves retain their actual date after source refresh");
    } finally {
      if (directory.isDirectory()) for (File file : directory.listFiles()) file.delete();
    }
  }

  private void testArchiveNames(Context context) throws Exception {
    DocumentTree tree =
        new DocumentTree(
            context.getContentResolver(),
            "content://it.gameplayer.tests.documents/tree/archive-root");
    check(
        ArchiveNames.alternatives("画像.png_").contains("ëµæ£.png_"),
        "Android supports reversible legacy ZIP filename conversion");
    check(
        tree.resolve("archive-root", "素材/画像.png_").id.equals("archive-file:ëµæ£.png_"),
        "nested legacy directory and image names resolve through SAF");
    check(
        tree.resolve("archive-root", "素材/音声.ogg_").id.equals("archive-file:ë╣É║.ogg_"),
        "encrypted audio keeps its original file identity");
    check(
        tree.resolve("archive-root", "素材/café.png").id.equals("archive-file:caf├⌐.png"),
        "UTF-8 ZIP filenames resolve through SAF");
    check(
        tree.resolve("archive-root", "素材/手.ogg_").id.equals("archive-file:ÄÞ.ogg_"),
        "Western OEM archive names resolve through SAF");
    check(
        tree.resolve("archive-oem-ambiguous", "手.ogg_") == null,
        "different OEM matches remain ambiguous");
    check(
        tree.resolve("archive-exact", "画像.png_").id.equals("archive-file:画像.png_"),
        "exact resource names take precedence over archive aliases");
    check(
        tree.resolve("archive-case", "画像.png_").id.equals("archive-file:画像.PNG_"),
        "existing case-insensitive lookup precedes archive aliases");
    check(
        tree.resolve("archive-ambiguous", "画像.png_") == null,
        "ambiguous archive aliases do not select an arbitrary file");
    check(
        tree.resolve("archive-root", "素材/missing.png_") == null,
        "missing resources remain missing");
    try {
      tree.resolve("archive-root", "素材/../画像.png_");
      throw new AssertionError("unsafe encoded archive path accepted");
    } catch (IOException expected) {
      check(true, "archive matching preserves traversal rejection");
    }
    String content = tree.read("archive-root", "素材/画像.png_");
    check(
        content.equals("archive-file:ëµæ£.png_"),
        "archive matching streams unchanged file contents");
    Game game =
        Game.from(
            new JSONObject(
                "{\"id\":\"archive-check\",\"tree\":\"content://it.gameplayer.tests.documents/tree/archive-root\",\"folder\":\"archive-root\",\"engine\":\"MZ\"}"));
    String path = android.net.Uri.encode("素材") + "/" + android.net.Uri.encode("画像.png_");
    android.webkit.WebResourceResponse response =
        resource(new GameWebClient(context, game), path, null);
    check(
        response.getStatusCode() == 200 && Io.text(response.getData()).equals(content),
        "percent-encoded web requests reach the original encrypted resource");
    android.webkit.WebResourceResponse partial =
        resource(new GameWebClient(context, game), path, "bytes=0-6");
    check(
        partial.getStatusCode() == 206 && Io.text(partial.getData()).equals("archive"),
        "resolved archive resources preserve byte-range responses");
  }

  private void testConcurrentDocuments(Context context) throws Exception {
    ContentResolver resolver = context.getContentResolver();
    android.net.Uri uri = android.net.Uri.parse("content://it.gameplayer.tests.documents");
    resolver.call(uri, "reset-queries", null, null);
    DocumentTree tree = new DocumentTree(resolver, uri + "/tree/concurrent");
    ExecutorService pool = Executors.newFixedThreadPool(12);
    CountDownLatch ready = new CountDownLatch(12), start = new CountDownLatch(1);
    List<Future<DocumentTree.Entry>> results = new ArrayList<>();
    try {
      for (int i = 0; i < 12; i++)
        results.add(
            pool.submit(() -> {
              ready.countDown();
              start.await();
              return tree.resolve("concurrent", "index.html");
            }));
      if (!ready.await(5, TimeUnit.SECONDS))
        throw new AssertionError("parallel readers did not start");
      start.countDown();
      for (Future<DocumentTree.Entry> result : results)
        if (result.get(10, TimeUnit.SECONDS) == null)
          throw new AssertionError("missing parallel result");
      check(
          resolver.call(uri, "query-count", null, null).getInt("queries") == 1,
          "12 parallel asset requests share one directory query");
      tree.clearCache();
      tree.resolve("concurrent", "index.html");
      check(
          resolver.call(uri, "query-count", null, null).getInt("queries") == 2,
          "clearing directory cache permits a fresh query");
    } finally {
      start.countDown();
      pool.shutdownNow();
    }
  }

  private Object field(Object target, String name) throws Exception {
    Field value = target.getClass().getDeclaredField(name);
    value.setAccessible(true);
    return value.get(target);
  }

  private void testOrdering() throws Exception {
    Game a =
        Game.from(
            new JSONObject(
                "{\"id\":\"a\",\"title\":\"Zeta\",\"addedAt\":100,\"lastSavedAt\":300}"));
    Game b =
        Game.from(
            new JSONObject(
                "{\"id\":\"b\",\"title\":\"Alba\",\"addedAt\":200,\"lastSavedAt\":100}"));
    Game old = Game.from(new JSONObject("{\"id\":\"c\",\"title\":\"Legacy\"}"));
    List<Game> games = new ArrayList<>(Arrays.asList(old, a, b));
    games.sort(LibraryOrder.TITLE_ASC.comparator());
    check(games.get(0) == b && games.get(2) == a, "alphabetical ordering");
    games.sort(LibraryOrder.ADDED_NEWEST.comparator());
    check(
        games.get(0) == b && games.get(2) == old,
        "newest additions first, unknown legacy dates last");
    games.sort(LibraryOrder.ADDED_OLDEST.comparator());
    check(
        games.get(0) == a && games.get(2) == old,
        "oldest additions first, unknown legacy dates last");
    games.sort(LibraryOrder.SAVED_NEWEST.comparator());
    check(
        games.get(0) == a && games.get(2) == old,
        "latest save determines order independently of addition date");
    games.sort(LibraryOrder.SAVED_OLDEST.comparator());
    check(games.get(0) == b && games.get(2) == old, "oldest saves first, unsaved games last");
    check(
        Game.from(a.json()).lastSavedAt == 300 && old.addedAt == 0,
        "save date persists and legacy addition date is not invented");
  }

  private void key(int code) {
    key(code, 120);
  }

  private void key(int code, long holdMillis) {
    for (int action : new int[] {0, 1}) {
      sendKeySync(
          new KeyEvent(
              0,
              SystemClock.uptimeMillis(),
              action,
              code,
              0,
              0,
              0,
              0,
              0,
              InputDevice.SOURCE_GAMEPAD));
      if (action == KeyEvent.ACTION_DOWN) SystemClock.sleep(holdMillis);
    }
    waitForIdleSync();
    SystemClock.sleep(120);
  }

  private boolean windowContains(String text) {
    boolean[] found = {false};
    for (int i = 0; i < 20; i++) {
      runOnMainSync(() -> {
        List<View> windows = android.view.inspector.WindowInspector.getGlobalWindowViews();
        if (!windows.isEmpty()) found[0] = containsText(windows.get(windows.size() - 1), text);
      });
      if (found[0]) return true;
      SystemClock.sleep(100);
    }
    return false;
  }

  private boolean containsText(View view, String text) {
    if (view instanceof android.widget.TextView
        && ((android.widget.TextView) view).getText().toString().contains(text)) return true;
    if (view instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) view).getChildCount(); i++)
        if (containsText(((ViewGroup) view).getChildAt(i), text)) return true;
    return false;
  }

  private void testApkDownload(Context context) throws Exception {
    ReleaseDownload release = AppUpdates.fetch();
    File file = File.createTempFile("update-test-", ".apk", context.getCacheDir());
    try {
      int[] progress = {-1};
      release.download(file, percent -> progress[0] = percent);
      check(file.length() == release.size && progress[0] == 100,
          "direct APK download from GitHub matches size and SHA-256");
      android.content.pm.PackageManager pm = context.getPackageManager();
      int flags = android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES;
      android.content.pm.PackageInfo current = pm.getPackageInfo(context.getPackageName(), flags);
      android.content.pm.PackageInfo archive = pm.getPackageArchiveInfo(file.getPath(), flags);
      check(archive != null && archive.packageName.equals(current.packageName)
              && release.tag.equals("v" + archive.versionName),
          "Android reads the expected package and release version");
      if (archive.getLongVersionCode() <= current.getLongVersionCode()) {
        try {
          UpdateInstaller.verify(current, archive, release.tag);
          throw new AssertionError("Reinstall or downgrade accepted");
        } catch (SecurityException expected) {
          check(true, "same or older APK is rejected");
        }
      }
      // Simulate an older installation in memory, without changing the device package.
      current.setLongVersionCode(1);
      current.versionName = "0.0.0";
      UpdateInstaller.verify(current, archive, release.tag);
      check(true, "published APK matches the installed signing certificate");
      current.signingInfo = pm.getPackageInfo("android", flags).signingInfo;
      try {
        UpdateInstaller.verify(current, archive, release.tag);
        throw new AssertionError("Unrelated signing certificate accepted");
      } catch (SecurityException expected) {
        check(true, "unrelated signing certificate is rejected");
      }
      int id = UpdateInstaller.stage(context, file);
      try {
        check(pm.getPackageInstaller().getSessionInfo(id) != null,
            "Android accepts the staged bytes without committing the test session");
      } finally {
        UpdateInstaller.abandon(context, id);
      }
    } finally {
      file.delete();
    }
  }

  private void testUpdates(Context context) throws Exception {
    String tag = "v999.0.0";
    JSONObject asset = new JSONObject().put("browser_download_url", ReleaseVersion.apk(tag))
        .put("state", "uploaded").put("size", 128)
        .put("digest", "sha256:0000000000000000000000000000000000000000000000000000000000000000");
    JSONObject release = new JSONObject().put("draft", false).put("prerelease", false)
        .put("tag_name", tag).put("assets", new JSONArray().put(asset));
    check(AppUpdates.publishedRelease(release.toString()).tag.equals(tag), "stable release has an APK");
    for (String invalid : new String[] {"draft", "prerelease", "otherHost", "incomplete"}) {
      JSONObject candidate = new JSONObject(release.toString());
      JSONObject file = candidate.getJSONArray("assets").getJSONObject(0);
      if (invalid.equals("otherHost")) file.put("browser_download_url", "https://example.org/app.apk");
      else if (invalid.equals("incomplete")) file.put("state", "open");
      else candidate.put(invalid, true);
      try {
        AppUpdates.publishedRelease(candidate.toString());
        throw new AssertionError("accepted " + invalid);
      } catch (IOException expected) {
        check(true, "rejects " + invalid);
      }
    }
    SharedPreferences prefs = context.getSharedPreferences("updates", 0);
    Map<String, ?> before = prefs.getAll();
    MainActivity main = null;
    try {
      prefs.edit().clear().putBoolean("automatic", false).putString("tag", tag).commit();
      main = (MainActivity) startActivitySync(new Intent(context, MainActivity.class)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      MainActivity screen = main;
      AppUpdates updates = (AppUpdates) field(main, "updates");
      for (int orientation : new int[] {ActivityInfo.SCREEN_ORIENTATION_PORTRAIT,
          ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE}) {
        runOnMainSync(() -> screen.setRequestedOrientation(orientation));
        SystemClock.sleep(500);
        waitForIdleSync();
        check(windowContains(main.getString(R.string.updates_hint_available, tag)),
            "library shows the cached update in orientation " + orientation);
        key(KeyEvent.KEYCODE_BUTTON_START);
        for (int i = 0; i < 8; i++) key(KeyEvent.KEYCODE_DPAD_DOWN, 20);
        key(KeyEvent.KEYCODE_BUTTON_A);
        check(windowContains(main.getString(R.string.updates_download, tag)),
            "Xbox opens the update panel in orientation " + orientation);
        if (!context.getPackageManager().canRequestPackageInstalls()) {
          key(KeyEvent.KEYCODE_DPAD_DOWN);
          check(((AlertDialog) field(updates, "dialog")).getCurrentFocus() == field(updates, "download"),
              "Xbox moves from Check now to Download and install");
          key(KeyEvent.KEYCODE_BUTTON_A);
          check(windowContains(main.getString(R.string.updates_permission_title)),
              "Xbox opens the installer permission explanation");
          key(KeyEvent.KEYCODE_BUTTON_B);
        }
        key(KeyEvent.KEYCODE_BUTTON_B);
      }
      check(!prefs.contains("attempt"), "disabled automatic checks do not contact GitHub");
      runOnMainSync(updates::show);
      waitForIdleSync();
      key(KeyEvent.KEYCODE_BUTTON_A);
      for (int i = 0; i < 180 && (Boolean) field(updates, "checking"); i++) SystemClock.sleep(100);
      waitForIdleSync();
      check(prefs.getLong("attempt", 0) > 0 && !(Boolean) field(updates, "checking"),
          "manual update check completes with automatic checks off");
      if (prefs.getBoolean("failed", false)) {
        check(tag.equals(updates.available()) && windowContains(main.getString(R.string.updates_failed)),
            "network errors keep the cached download available");
      } else {
        check(!tag.equals(prefs.getString("tag", "")) && ReleaseVersion.validTag(prefs.getString("tag", "")),
            "GitHub returned a published release");
      }
      key(KeyEvent.KEYCODE_BUTTON_B);
      if ("true".equals(options.getString("testDownload"))) testApkDownload(context);
    } finally {
      if (main != null) {
        Activity active = main;
        runOnMainSync(active::finish);
        waitForIdleSync();
      }
      SharedPreferences.Editor restore = prefs.edit().clear();
      for (Map.Entry<String, ?> entry : before.entrySet()) {
        Object value = entry.getValue();
        if (value instanceof Boolean) restore.putBoolean(entry.getKey(), (Boolean) value);
        if (value instanceof Long) restore.putLong(entry.getKey(), (Long) value);
        if (value instanceof String) restore.putString(entry.getKey(), (String) value);
      }
      restore.commit();
    }
  }

  private void testLibraryMenu() throws Exception {
    MainActivity activity =
        (MainActivity)
            startActivitySync(
                new Intent(getTargetContext(), MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    String previous = activity.getPreferences(0).getString("order", "TITLE_ASC");
    try {
      runOnMainSync(
          () -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      SystemClock.sleep(700);
      waitForIdleSync();
      android.widget.GridView grid = (android.widget.GridView) field(activity, "grid");
      int cols = (Integer) field(activity, "columns");
      check(
          grid.hasFocus() && grid.getChildCount() > 0,
          "library starts with a visible controller selection");
      check(cols >= 2, "landscape library uses a multi-column grid");
      View root = grid.getRootView();
      check(
          grid.getHeight() > root.getHeight() * 0.65,
          "game grid receives most of the landscape height");
      int before = (Integer) field(activity, "selectedIndex");
      key(KeyEvent.KEYCODE_DPAD_RIGHT);
      check(
          (Integer) field(activity, "selectedIndex") == before + 1,
          "Xbox d-pad moves between game cards");
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      check(
          (Integer) field(activity, "selectedIndex") == before + 1 + cols,
          "Xbox down moves one grid row");
      key(KeyEvent.KEYCODE_DPAD_UP);
      key(KeyEvent.KEYCODE_DPAD_LEFT);
      key(KeyEvent.KEYCODE_DPAD_UP);
      check(
          !grid.hasFocus() && activity.getCurrentFocus() instanceof android.widget.Button,
          "Xbox up reaches toolbar");
      key(KeyEvent.KEYCODE_DPAD_RIGHT);
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      check(grid.hasFocus(), "Xbox returns from toolbar to games");
      int stickBefore = (Integer) field(activity, "selectedIndex");
      runOnMainSync(() -> {
        MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
        properties.id = 0;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        for (float value : new float[] {1, 0}) {
          coords.setAxisValue(MotionEvent.AXIS_Y, value);
          MotionEvent motion =
              MotionEvent.obtain(
                  0,
                  SystemClock.uptimeMillis(),
                  MotionEvent.ACTION_MOVE,
                  1,
                  new MotionEvent.PointerProperties[] {properties},
                  new MotionEvent.PointerCoords[] {coords},
                  0,
                  0,
                  1,
                  1,
                  0,
                  0,
                  InputDevice.SOURCE_JOYSTICK,
                  0);
          activity.dispatchGenericMotionEvent(motion);
          motion.recycle();
        }
      });
      waitForIdleSync();
      check(
          (Integer) field(activity, "selectedIndex") == stickBefore + cols,
          "Xbox analog stick navigates the library grid");
      key(KeyEvent.KEYCODE_DPAD_UP);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(windowContains("Gioca"), "Xbox A opens game actions");
      key(KeyEvent.KEYCODE_BUTTON_B);
      key(KeyEvent.KEYCODE_BUTTON_Y);
      check(windowContains("Ordina la libreria"), "Xbox Y opens sorting menu");
      // Select a deterministic sort through the dialog, then check persistence.
      for (int i = 0; i < 10; i++) key(KeyEvent.KEYCODE_DPAD_UP);
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          field(activity, "order") == LibraryOrder.TITLE_DESC,
          "Xbox A applies descending alphabetical sort");
      check(
          activity.getPreferences(0).getString("order", "").equals("TITLE_DESC"),
          "sort choice is persisted");
      key(KeyEvent.KEYCODE_BUTTON_R1);
      check(field(activity, "category").equals("Preferiti"), "Xbox RB changes library filter");
      key(KeyEvent.KEYCODE_BUTTON_L1);
      check(field(activity, "category").equals("Tutti"), "Xbox LB returns to all games");
      key(KeyEvent.KEYCODE_BUTTON_START);
      check(windowContains("Aggiungi cartella"), "Xbox Start opens library tools");
      key(KeyEvent.KEYCODE_BUTTON_B);
      key(KeyEvent.KEYCODE_BUTTON_X);
      check(windowContains("Cerca nella libreria"), "Xbox X opens search");
      key(KeyEvent.KEYCODE_BUTTON_B);
      String selected = (String) field(activity, "selectedId");
      runOnMainSync(
          () -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
      SystemClock.sleep(800);
      waitForIdleSync();
      grid = (android.widget.GridView) field(activity, "grid");
      check(
          (Integer) field(activity, "columns") == 1 && grid.getChildCount() > 0,
          "portrait uses full-width compact cards");
      check(
          selected.equals(field(activity, "selectedId")) && grid.hasFocus(),
          "rotation preserves selected game and controller focus");
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      check(
          grid.getSelectedItemPosition() == (Integer) field(activity, "selectedIndex"),
          "portrait controller selection remains synchronized");

      runOnMainSync(
          () -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      SystemClock.sleep(800);
      waitForIdleSync();

      key(KeyEvent.KEYCODE_BUTTON_Y);
      for (int i = 0; i < 10; i++) key(KeyEvent.KEYCODE_DPAD_UP);
      for (int i = 0; i < 5; i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
      Library menuLibrary = (Library) field(activity, "library");
      runOnMainSync(() -> {
        for (Game game : menuLibrary.games) game.lastSavedAt = 0;
      });
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          field(activity, "order") == LibraryOrder.SAVED_NEWEST,
          "last-save ordering is selectable with Xbox");
      for (int i = 0; i < 60 && (Boolean) field(activity, "readingDates"); i++)
        SystemClock.sleep(500);
      check(
          !(Boolean) field(activity, "readingDates"),
          "save-date refresh finishes on the SD library");
      check(
          (Integer) field(activity, "selectedIndex") == 0,
          "first save-date scan starts at the top of the new order");
      GameGridAdapter adapter = (GameGridAdapter) field(activity, "adapter");
      for (int i = 1; i < adapter.getCount(); i++)
        checkOrder(adapter.getItem(i - 1), adapter.getItem(i));
      check(true, "real library follows last-save timestamps with unknown dates last");
    } finally {
      activity.getPreferences(0).edit().putString("order", previous).commit();
      runOnMainSync(activity::finish);
    }
  }

  private void checkOrder(Game previous, Game next) {
    if (LibraryOrder.SAVED_NEWEST.comparator().compare(previous, next) > 0)
      throw new AssertionError("save-date library order");
  }

  private WebView web(Activity activity) throws Exception {
    Field field = activity.getClass().getDeclaredField("web");
    field.setAccessible(true);
    return (WebView) field.get(activity);
  }

  private Game testScannerFixture(Context context) {
    String root = "content://it.gameplayer.tests.documents/tree/root";
    GameScanner.Result scan =
        GameScanner.scan(
            context,
            Arrays.asList(root, root, "content://it.gameplayer.tests.documents/tree/game"),
            new AtomicBoolean(),
            (f, g, p) -> {});
    check(scan.errors.isEmpty(), "SAF fixture reads without errors: " + scan.errors);
    check(scan.games.size() == 2, "recursive scan finds sibling games without duplicates");
    check(scan.folders == 4, "scan does not descend below a folder containing index.html");
    check(scan.games.get(0).title.equals("Controller Lab"), "scanner extracts the HTML game title");
    return scan.games.get(0);
  }

  private void testLibraryExperience(Context context) throws Exception {
    String authority = "it.gameplayer.tests.documents";
    String root = "content://" + authority + "/tree/import-root";
    android.net.Uri exe =
        android.provider.DocumentsContract.buildDocumentUri(authority, "import-exe");
    GameScanner.Result single =
        SingleGameImport.scan(context, root, exe, new AtomicBoolean(), (f, g, p) -> {});
    check(
        single.games.size() == 1 && single.errors.isEmpty(),
        "EXE locates one web game in www without scanning sibling games");
    check(single.folders == 2, "EXE discovery stops below the first index.html");
    GameScanner.Result html =
        SingleGameImport.scan(
            context,
            root,
            android.provider.DocumentsContract.buildDocumentUri(authority, "import-index"),
            new AtomicBoolean(),
            (f, g, p) -> {});
    GameScanner.Result folder =
        SingleGameImport.scan(
            context,
            "content://" + authority + "/tree/import-game",
            null,
            new AtomicBoolean(),
            (f, g, p) -> {});
    check(
        html.games.size() == 1
            && single.games.get(0).id.equals(html.games.get(0).id)
            && single.games.get(0).id.equals(folder.games.get(0).id),
        "EXE, HTML and nested tree grants produce the same game identity");
    GameScanner.Result dual =
        SingleGameImport.scan(
            context,
            "content://" + authority + "/tree/dual-entry",
            android.provider.DocumentsContract.buildDocumentUri(authority, "dual-htm"),
            new AtomicBoolean(),
            (f, g, p) -> {});
    check(
        dual.games.size() == 1 && dual.games.get(0).entry.equals("index.html"),
        "HTML and HTM aliases in one folder keep the canonical scan identity");
    GameScanner.Result top =
        SingleGameImport.scan(
            context,
            "content://" + authority + "/tree/top-exe",
            android.provider.DocumentsContract.buildDocumentUri(authority, "top-file-exe"),
            new AtomicBoolean(),
            (f, g, p) -> {});
    check(
        top.games.size() == 1 && top.folders == 1,
        "top-level index prevents unnecessary EXE subfolder scans");
    GameScanner.Result many =
        SingleGameImport.scan(context, root, null, new AtomicBoolean(), (f, g, p) -> {});
    check(
        many.games.size() == 2,
        "ambiguous single-game folder returns choices instead of adding all games");
    boolean wrong = false;
    try {
      SingleGameImport.scan(
          context,
          "content://" + authority + "/tree/game",
          exe,
          new AtomicBoolean(),
          (f, g, p) -> {});
    } catch (IllegalArgumentException e) {
      wrong = true;
    }
    check(wrong, "wrong folder cannot silently import an unrelated game");
    check(
        SingleGameImport.scan(context, root, exe, new AtomicBoolean(true), (f, g, p) -> {})
            .cancelled,
        "cancelled import cannot add games");
    check(
        SingleGameImport.supported("GAME.EXE")
            && SingleGameImport.supported("INDEX.HTM")
            && !SingleGameImport.supported("archive.zip"),
        "file validation accepts supported entries case-insensitively");
    File dir = new File(context.getCacheDir(), "import-check");
    dir.mkdirs();
    Context isolated =
        new ContextWrapper(context) {
          @Override
          public File getFilesDir() {
            return dir;
          }
        };
    File isolatedLibrary = new File(dir, "library.json");
    isolatedLibrary.delete();
    Library library = new Library(isolated);
    Game first = single.games.get(0);
    first.favorite = true;
    first.lastPlayed = 123;
    first.customTitle = true;
    first.title = "Custom fixture";
    library.merge(first);
    long added = first.addedAt;
    library.merge(html.games.get(0));
    library.merge(folder.games.get(0));
    library.save();
    check(
        library.games.size() == 1
            && library.games.get(0).favorite
            && library.games.get(0).lastPlayed == 123
            && library.games.get(0).addedAt == added
            && library.games.get(0).title.equals("Custom fixture"),
        "reimport preserves a single entry and all personal metadata");
    isolatedLibrary.delete();
    SharedPreferences prefs = context.getSharedPreferences("settings", 0);
    String oldTheme = prefs.getString("menuTheme", null);
    boolean hadOnboarding = prefs.contains("onboardingCompleted"),
        oldOnboarding = prefs.getBoolean("onboardingCompleted", false);
    Activity guide = null, themes = null, importer = null;
    MainActivity main = null;
    try {
      prefs.edit().remove("onboardingCompleted").commit();
      ActivityMonitor monitor = addMonitor(OnboardingActivity.class.getName(), null, false);
      main =
          (MainActivity)
              startActivitySync(
                  new Intent(context, MainActivity.class)
                      .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
      guide = waitForMonitorWithTimeout(monitor, 5000);
      check(guide != null, "first launch opens the tutorial automatically");
      removeMonitor(monitor);
      Activity activeGuide = guide;
      runOnMainSync(
          () -> activeGuide.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
      SystemClock.sleep(350);
      waitForIdleSync();
      key(KeyEvent.KEYCODE_BUTTON_A);
      check((Integer) field(guide, "step") == 1, "Xbox A advances the tutorial");
      runOnMainSync(
          () -> activeGuide.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      SystemClock.sleep(350);
      waitForIdleSync();
      check((Integer) field(guide, "step") == 1, "tutorial preserves its step across rotation");
      key(KeyEvent.KEYCODE_BUTTON_A);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          OnboardingActivity.completed(context),
          "completing the tutorial persists the first-launch marker");
      guide = null;
      MainActivity activeMain = main;
      runOnMainSync(activeMain::finish);
      main = null;
      monitor = addMonitor(OnboardingActivity.class.getName(), null, false);
      main =
          (MainActivity)
              startActivitySync(
                  new Intent(context, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      check(
          waitForMonitorWithTimeout(monitor, 400) == null,
          "tutorial does not reopen on subsequent launches");
      removeMonitor(monitor);
      activeMain = main;
      MainActivity libraryScreen = main;
      Field libraryField = MainActivity.class.getDeclaredField("library");
      libraryField.setAccessible(true);
      Method render = MainActivity.class.getDeclaredMethod("render");
      render.setAccessible(true);
      Library empty = new Library(isolated);
      for (MenuTheme theme : MenuTheme.values()) {
        theme.save(context);
        for (int orientation :
            new int[] {
              ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }) {
          runOnMainSync(() -> libraryScreen.setRequestedOrientation(orientation));
          SystemClock.sleep(350);
          waitForIdleSync();
          runOnMainSync(() -> {
            try {
              libraryField.set(libraryScreen, empty);
              render.invoke(libraryScreen);
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
          });
          waitForIdleSync();
          View choose =
              findControl(
                  main.getWindow().getDecorView(), context.getString(R.string.choose_scan_folder));
          check(
              choose != null
                  && choose.hasFocus()
                  && choose.getWidth() > 0
                  && choose.getHeight() >= Ui.dp(main, 48),
              theme
                  + " empty library focuses the central scan action in orientation "
                  + orientation);
          key(KeyEvent.KEYCODE_DPAD_DOWN);
          check(
              main.getCurrentFocus() instanceof android.widget.Button
                  && ((android.widget.Button) main.getCurrentFocus())
                      .getText()
                      .equals(context.getString(R.string.add_single_game)),
              theme + " controller reaches single-game import");
          key(KeyEvent.KEYCODE_DPAD_UP);
          check(choose.hasFocus(), theme + " controller returns to folder scan");
          ActivityMonitor picker =
              addMonitor(
                  new IntentFilter(Intent.ACTION_OPEN_DOCUMENT_TREE),
                  new ActivityResult(Activity.RESULT_CANCELED, null),
                  true);
          key(KeyEvent.KEYCODE_BUTTON_A);
          check(picker.getHits() == 1, "central action opens the Android folder picker");
          removeMonitor(picker);
          runOnMainSync(() -> {
            try {
              libraryField.set(libraryScreen, empty);
              render.invoke(libraryScreen);
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
          });
          waitForIdleSync();
          if ("true".equals(options.getString("screenshots"))) {
            android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
            try (FileOutputStream out =
                new FileOutputStream(
                    new File(
                        context.getCacheDir(),
                        "menu-"
                            + theme.name().toLowerCase(java.util.Locale.ROOT)
                            + "-"
                            + orientation
                            + ".png"))) {
              bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
            bitmap.recycle();
          }
        }
      }
      Library showcase = new Library(isolated);
      for (int i = 0; i < 9; i++) {
        Game sample = Game.from(first.json());
        sample.id = "theme-fixture-" + i;
        sample.title =
            new String[] {"Aurora — a long synthetic game title", "Moonlight", "Horizons"}[i % 3]
                + " "
                + (i + 1);
        sample.engine = new String[] {"MV", "MZ", "HTML5"}[i % 3];
        sample.icon = "";
        sample.customTitle = false;
        sample.addedAt = System.currentTimeMillis();
        showcase.games.add(sample);
      }
      for (MenuTheme theme : MenuTheme.values()) {
        theme.save(context);
        for (int orientation :
            new int[] {
              ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }) {
          runOnMainSync(() -> libraryScreen.setRequestedOrientation(orientation));
          SystemClock.sleep(350);
          waitForIdleSync();
          runOnMainSync(() -> {
            try {
              libraryField.set(libraryScreen, showcase);
              render.invoke(libraryScreen);
            } catch (Exception e) {
              throw new RuntimeException(e);
            }
          });
          waitForIdleSync();
          android.widget.GridView grid = (android.widget.GridView) field(main, "grid");
          check(
              grid.getChildCount() > 0 && grid.hasFocus(),
              theme + " renders populated cards in orientation " + orientation);
          key(KeyEvent.KEYCODE_DPAD_DOWN);
          check(
              (Integer) field(main, "selectedIndex") > 0,
              theme + " controller navigates populated cards");
          if ("true".equals(options.getString("screenshots"))) {
            android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
            try (FileOutputStream out =
                new FileOutputStream(
                    new File(
                        context.getCacheDir(),
                        "cards-"
                            + theme.name().toLowerCase(java.util.Locale.ROOT)
                            + "-"
                            + orientation
                            + ".png"))) {
              bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
            }
            bitmap.recycle();
          }
        }
      }
      themes =
          startActivitySync(
              new Intent(context, ThemesActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      MenuTheme before = MenuTheme.of(context);
      key(KeyEvent.KEYCODE_DPAD_LEFT);
      key(KeyEvent.KEYCODE_DPAD_UP);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          MenuTheme.of(context) != before, "Xbox selects a different theme from the preview menu");
      Activity themeScreen = themes;
      runOnMainSync(themeScreen::finish);
      themes = null;
      importer =
          startActivitySync(
              new Intent(context, ImportActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      waitForIdleSync();
      IntentFilter fileFilter = new IntentFilter(Intent.ACTION_OPEN_DOCUMENT);
      fileFilter.addCategory(Intent.CATEGORY_OPENABLE);
      fileFilter.addDataType("*/*");
      ActivityMonitor files =
          addMonitor(fileFilter, new ActivityResult(Activity.RESULT_CANCELED, null), true);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(files.getHits() == 1, "Xbox opens the EXE/HTML picker from single-game import");
      removeMonitor(files);
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      ActivityMonitor folders =
          addMonitor(
              new IntentFilter(Intent.ACTION_OPEN_DOCUMENT_TREE),
              new ActivityResult(Activity.RESULT_CANCELED, null),
              true);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(folders.getHits() == 1, "Xbox can choose a game folder as an alternative");
      removeMonitor(folders);
    } finally {
      for (Activity activity : new Activity[] {importer, themes, guide, main})
        if (activity != null) runOnMainSync(activity::finish);
      SharedPreferences.Editor restore = prefs.edit();
      if (oldTheme == null) restore.remove("menuTheme");
      else restore.putString("menuTheme", oldTheme);
      if (hadOnboarding) restore.putBoolean("onboardingCompleted", oldOnboarding);
      else restore.remove("onboardingCompleted");
      restore.commit();
      isolatedLibrary.delete();
      dir.delete();
    }
  }

  private void testLayoutProfiles(Context context) {
    TouchLayout.Slot a = TouchLayout.Slot.A, b = TouchLayout.Slot.B;
    TouchLayout general = new TouchLayout(context, null, null);
    general.move(a, 1600, 900, 200, 125);
    general.save();
    TouchLayout first = new TouchLayout(context, "fixture-one", null);
    android.graphics.Rect portrait = first.bounds(a, 900, 1600);
    first.resize(a, 1600, 900, 72);
    first.move(a, 1600, 900, 350, 240);
    check(new TouchLayout(context, "fixture-one", null).bounds(a, 1600, 900).left == 200,
        "unsaved layout changes are private to the editor");
    first = new TouchLayout(context, "fixture-one", first.snapshot());
    first.save();
    general.move(a, 1600, 900, 120, 25);
    general.move(b, 1600, 900, 40, 35);
    general.save();
    first = new TouchLayout(context, "fixture-one", null);
    TouchLayout second = new TouchLayout(context, "fixture-two", null);
    check(first.bounds(a, 1600, 900).left == 350 && first.size(a, 1600, 900) == 72
            && second.bounds(a, 1600, 900).left == 120
            && first.bounds(b, 1600, 900).left == 40,
        "saved positions and sizes override only the customized buttons of one game");
    check(first.bounds(a, 900, 1600).equals(portrait), "portrait has its own layout");
    for (TouchLayout.Slot slot : TouchLayout.Slot.STANDARD) {
      first.resize(slot, 900, 1600, 10000);
      first.move(slot, 900, 1600, 10000, -40);
      android.graphics.Rect r = first.bounds(slot, 320, 520);
      if (r.left < 0 || r.right != 320 || r.top != 0 || r.bottom > 520)
        throw new AssertionError("offscreen control " + slot);
    }
    first.reset(a, true);
    check(first.bounds(a, 1600, 900).equals(general.bounds(a, 1600, 900))
            && !first.bounds(a, 900, 1600).equals(portrait),
        "reset restores inheritance for just the selected orientation");
    general.add(general.slots.get("key:70"), 1600, 900);
    general.remove(b, true);
    general.save();
    TouchLayout.Slot extra = first.slots.get("key:70");
    check(first.visible(extra, true) && !first.visible(extra, false) && !first.visible(b, true),
        "general additions and removals are inherited per orientation");
    first.remove(extra, true);
    first.add(b, 1600, 900);
    first.remove(TouchLayout.Slot.MENU, true);
    first.save();
    first = new TouchLayout(context, "fixture-one", null);
    check(!first.visible(extra, true) && first.visible(b, true)
            && first.visible(TouchLayout.Slot.MENU, true) && !second.visible(b, true),
        "game-specific removal, restoration and the pause button survive a reload");
    first.resetAll(true);
    check(first.visible(extra, true) && !first.visible(b, true), "reset restores inherited visibility");
  }

  private void touch(long start, int action, float x, float y) {
    MotionEvent event = MotionEvent.obtain(start, SystemClock.uptimeMillis(), action, x, y, 0);
    event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
    sendPointerSync(event);
    event.recycle();
  }

  private void testTouchEditor(Context context, Game game, Activity settings) throws Exception {
    ActivityMonitor monitor = addMonitor(TouchLayoutActivity.class.getName(), null, false);
    runOnMainSync(() ->
        findControl(settings.getWindow().getDecorView(), settings.getString(R.string.touch_layout))
            .requestFocusFromTouch());
    key(KeyEvent.KEYCODE_BUTTON_A);
    Activity editor = monitor.waitForActivityWithTimeout(5000);
    removeMonitor(monitor);
    check(editor != null, "Xbox opens the touch editor from the game profile");
    try {
      runOnMainSync(() -> editor.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      SystemClock.sleep(600);
      waitForIdleSync();
      TouchControls preview = (TouchControls) field(editor, "preview");
      android.widget.Button button = preview.button(TouchLayout.Slot.A);
      check("Z".contentEquals(button.getText()), "the editor shows the assigned key Z");
      int width = preview.getWidth(), height = preview.getHeight(), original = button.getHeight();
      int[] origin = new int[2];
      runOnMainSync(() -> preview.getLocationOnScreen(origin));
      long start = SystemClock.uptimeMillis();
      touch(start, MotionEvent.ACTION_DOWN, origin[0] + button.getLeft() + button.getWidth() / 2f,
          origin[1] + button.getTop() + button.getHeight() / 2f);
      touch(start, MotionEvent.ACTION_MOVE, origin[0] + width / 2f, origin[1] + height / 2f);
      touch(start, MotionEvent.ACTION_UP, origin[0] + width / 2f, origin[1] + height / 2f);
      waitForIdleSync();
      int left = button.getLeft();
      check(Math.abs(left + button.getWidth() / 2f - width / 2f) <= 1
              && Math.abs(button.getTop() + button.getHeight() / 2f - height / 2f) <= 1,
          "dragging the button moves its hit area");
      android.graphics.Rect dock = new android.graphics.Rect();
      ((View) field(editor, "tools")).getHitRect(dock);
      check(!dock.contains(width / 2, height / 2), "the panel moves away from the button");
      key(KeyEvent.KEYCODE_DPAD_RIGHT);
      int shifted = button.getLeft();
      key(KeyEvent.KEYCODE_BUTTON_Y);
      check(shifted > left && button.getHeight() > original,
          "Xbox moves and enlarges the selected button (" + left + " → " + shifted
              + ", " + original + " → " + button.getHeight() + ")");
      left = button.getLeft();
      int size = button.getHeight();
      key(KeyEvent.KEYCODE_BUTTON_R1);
      key(KeyEvent.KEYCODE_BUTTON_X);
      key(KeyEvent.KEYCODE_BUTTON_L1);
      check(button.getHeight() == size && preview.button(TouchLayout.Slot.B).getHeight() < original,
          "Xbox selects and resizes individual buttons");
      for (boolean landscape : new boolean[] {false, true}) {
        key(KeyEvent.KEYCODE_BUTTON_THUMBR);
        SystemClock.sleep(650);
        waitForIdleSync();
        check((preview.getWidth() > preview.getHeight()) == landscape
                && (landscape ? button.getLeft() == left : button.getLeft() > preview.getWidth() / 2),
            "rotation preserves independent touch layouts in " + (landscape ? "landscape" : "portrait"));
        if ("true".equals(options.getString("screenshots"))) {
          android.graphics.Bitmap bitmap = getUiAutomation().takeScreenshot();
          try (FileOutputStream out = new FileOutputStream(
              new File(context.getCacheDir(), landscape ? "touch-wide.png" : "touch-tall.png"))) {
            bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, out);
          }
          bitmap.recycle();
        }
      }
      key(KeyEvent.KEYCODE_BUTTON_R1);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(windowContains(editor.getString(R.string.touch_select)), "Xbox opens the button list");
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(!preview.button(TouchLayout.Slot.B).isShown(), "Xbox removes the selected touch button");
      key(KeyEvent.KEYCODE_BUTTON_A);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(windowContains(editor.getString(R.string.keys_letters)), "Xbox opens Add button");
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_DPAD_DOWN);
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(windowContains("A") && windowContains("B"), "touch-only buttons include letters");
      key(KeyEvent.KEYCODE_BUTTON_A);
      TouchLayout.Slot added = (TouchLayout.Slot) field(editor, "selected");
      check(added.id.equals("key:65") && preview.button(added).isShown(),
          "Xbox adds an independent keyboard button");
      key(KeyEvent.KEYCODE_BUTTON_START);
      android.graphics.Rect saved =
          new TouchLayout(context, game.id, null).bounds(TouchLayout.Slot.A, width, height);
      check(saved.left == left && saved.height() == size, "Start saves the edited layout");
    } finally {
      if (!editor.isFinishing()) runOnMainSync(editor::finish);
    }
  }

  private void testControls(Context context) throws Exception {
    Set<String> used = new HashSet<>();
    Context isolated =
        new ContextWrapper(context) {
          @Override
          public SharedPreferences getSharedPreferences(String name, int mode) {
            used.add(name);
            return context.getSharedPreferences("controls_check_" + name, mode);
          }
        };
    try {
      isolated
          .getSharedPreferences("controls", 0)
          .edit()
          .clear()
          .putString("key_96", "menu")
          .commit();
      testLayoutProfiles(isolated);
      InputMapping general = new InputMapping(isolated);
      InputMapping first = new InputMapping(isolated, "fixture-one");
      InputMapping second = new InputMapping(isolated, "fixture-two");
      first.reset();
      second.reset();
      check(
          first.action(96).equals("menu"),
          "existing general mappings are inherited without migration");
      first.set(96, "key:90");
      check(
          first.action(96).equals("key:90") && second.action(96).equals("menu"),
          "per-game mapping does not affect another game");
      check(
          new InputMapping(isolated, "fixture-one").action(96).equals("key:90"),
          "per-game controls persist across instances");
      general.set(96, "key:65");
      check(
          first.action(96).equals("key:90") && second.action(96).equals("key:65"),
          "only inherited buttons follow general profile updates");
      first.set(97, "none");
      first.inherit(96);
      check(
          first.action(96).equals("key:65")
              && !first.overrides(96)
              && first.action(97).equals("none"),
          "individual inheritance preserves other overrides including disabled buttons");
      general.deadzone(35);
      general.rightStick("Pulsanti rimappabili");
      first.deadzone(15);
      first.rightStick("Puntatore");
      check(
          first.deadzone() == 15
              && second.deadzone() == 35
              && first.rightStick().equals("Puntatore")
              && second.rightStick().equals("Pulsanti rimappabili"),
          "stick mode and deadzone are isolated per game");
      first.reset();
      check(
          !first.overrides(97)
              && first.deadzone() == 35
              && first.rightStick().equals(second.rightStick()),
          "resetting game controls restores full inheritance");
      first.set(96, "key:90");
      general.reset();
      check(
          first.action(96).equals("key:90")
              && second.action(96).equals("ok")
              && second.deadzone() == 25,
          "Xbox reset preserves per-game overrides");
      List<KeyboardKeys.Key> keys = new KeyboardKeys(context).keys;
      check(
          keys.stream().allMatch(key -> InputMapping.webKey(key.action()) == key.code),
          "all " + keys.size() + " keyboard targets resolve to web key codes");
      check(
          InputMapping.webKey("key:bad") == 0 && InputMapping.webKey("key:256") == 0,
          "invalid stored keyboard targets are ignored");
    } finally {
      for (String name : used)
        context.getSharedPreferences("controls_check_" + name, 0).edit().clear().commit();
    }
    Game fixture = testScannerFixture(context);
    Library baseline = new Library(context);
    baseline.games.removeIf(entry -> entry.id.equals(fixture.id));
    baseline.save();
    SharedPreferences settingsPreferences = context.getSharedPreferences("settings", 0);
    String touchBefore = settingsPreferences.getString("touch", null);
    File libraryFile = new File(context.getFilesDir(), "library.json");
    String originalLibrary =
        libraryFile.exists() ? Io.text(new FileInputStream(libraryFile)) : null;
    Map<String, ?> generalBefore =
        new HashMap<>(context.getSharedPreferences("controls", 0).getAll());
    InputMapping profile = new InputMapping(context, fixture.id);
    profile.reset();
    Activity settings = null, player = null;
    try {
      Library library = new Library(context);
      library.merge(fixture);
      library.save();
      settings =
          startActivitySync(
              new Intent(context, SettingsActivity.class)
                  .putExtra("game", fixture.id)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      Activity screen = settings;
      for (int orientation :
          new int[] {
            ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
          }) {
        runOnMainSync(() -> screen.setRequestedOrientation(orientation));
        SystemClock.sleep(500);
        waitForIdleSync();
        runOnMainSync(() ->
            findControl(
                    screen.getWindow().getDecorView(),
                    screen.getString(R.string.mapping_names_0) + "  →")
                .requestFocusFromTouch());
        key(KeyEvent.KEYCODE_BUTTON_A);
        check(
            windowContains(screen.getString(R.string.keys_letters)),
            "Xbox opens keyboard groups in orientation " + orientation);
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_BUTTON_A);
        check(windowContains("A") && windowContains("B"), "Xbox opens A-Z keyboard picker");
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_BUTTON_A);
        check(profile.action(96).equals("key:66"), "Xbox assigns B to physical A in game profile");
        check(
            screen.getCurrentFocus() != null
                && ((android.widget.TextView) screen.getCurrentFocus())
                    .getText()
                    .toString()
                    .contains("→  B"),
            "mapping update preserves controller focus");
        profile.inherit(96);
      }
      profile.set(96, "key:90");
      TouchLayout.clearGame(context, fixture.id);
      testTouchEditor(context, fixture, settings);
      runOnMainSync(settings::finish);
      settings = null;
      settingsPreferences.edit().putString("touch", "Sempre visibili").commit();
      player =
          startActivitySync(
              new Intent(context, PlayerActivity.class)
                  .putExtra("game", fixture.id)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      WebView web = web(player);
      waitFor(web, "!!document.getElementById('last')");
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          evaluate(web, "document.getElementById('last').textContent==='z / 90'").equals("true"),
          "HTML5 receives the per-game keyboard mapping from Xbox A");
      Activity active = player;
      evaluate(web, "document.getElementById('last').textContent='';true");
      AtomicReference<View> touchButton = new AtomicReference<>();
      runOnMainSync(() -> touchButton.set(
          active.getWindow().getDecorView().findViewWithTag(TouchLayout.Slot.A)));
      check(touchButton.get() != null
              && "Z".contentEquals(((android.widget.Button) touchButton.get()).getText()),
          "the running game displays Z on the remapped A button");
      ViewGroup pad = (ViewGroup) touchButton.get().getParent();
      android.graphics.Rect actual = new android.graphics.Rect();
      touchButton.get().getHitRect(actual);
      check(actual.equals(new TouchLayout(context, fixture.id, null)
              .bounds(TouchLayout.Slot.A, pad.getWidth(), pad.getHeight())),
          "the game uses the saved touch area");
      int[] origin = new int[2];
      runOnMainSync(() -> pad.getLocationOnScreen(origin));
      long start = SystemClock.uptimeMillis();
      for (int action : new int[] {MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP})
        touch(start, action, origin[0] + actual.centerX(), origin[1] + actual.centerY());
      waitForIdleSync();
      check(
          evaluate(web, "document.getElementById('last').textContent==='z / 90'").equals("true"),
          "touch A uses the same game profile");
      if (pad.getWidth() > pad.getHeight()) {
        runOnMainSync(() -> findControl(pad, "A").performClick());
        check(evaluate(web, "document.getElementById('last').textContent==='a / 65'").equals("true")
                && !pad.findViewWithTag(TouchLayout.Slot.B).isShown()
                && profile.action(96).equals("key:90"),
            "added touch keys work independently of the physical controller");
      }
      ActivityMonitor monitor = addMonitor(SettingsActivity.class.getName(), null, false);
      key(KeyEvent.KEYCODE_BUTTON_START);
      for (int i = 0; i < 8; i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
      for (int i = 0; i < 3; i++) key(KeyEvent.KEYCODE_DPAD_UP);
      key(KeyEvent.KEYCODE_BUTTON_A);
      settings = monitor.waitForActivityWithTimeout(5000);
      removeMonitor(monitor);
      check(
          settings != null && fixture.id.equals(settings.getIntent().getStringExtra("game")),
          "pause menu opens controls for the running game");
      profile.set(96, "key:65");
      key(KeyEvent.KEYCODE_BUTTON_B);
      settings = null;
      waitFor(web, "document.hasFocus()");
      key(KeyEvent.KEYCODE_BUTTON_A);
      check(
          evaluate(web, "document.getElementById('last').textContent==='a / 65'").equals("true"),
          "returning from settings applies new controls without restarting WebView");
      evaluate(web, "document.getElementById('last').textContent='';true");
      runOnMainSync(() -> touchButton.set(
          active.getWindow().getDecorView().findViewWithTag(TouchLayout.Slot.A)));
      check("A".contentEquals(((android.widget.Button) touchButton.get()).getText()),
          "touch label refreshes after settings");
      runOnMainSync(() -> touchButton.get().performClick());
      check(
          evaluate(web, "document.getElementById('last').textContent==='a / 65'").equals("true"),
          "touch mapping refreshes after settings");
      check(
          generalBefore.equals(context.getSharedPreferences("controls", 0).getAll()),
          "per-game edits preserve real general controls");
    } finally {
      if (touchBefore == null) settingsPreferences.edit().remove("touch").commit();
      else settingsPreferences.edit().putString("touch", touchBefore).commit();
      if (settings != null) {
        Activity a = settings;
        runOnMainSync(a::finish);
      }
      if (player != null) {
        Activity a = player;
        runOnMainSync(a::finish);
      }
      profile.reset();
      TouchLayout.clearGame(context, fixture.id);
      if (originalLibrary == null) libraryFile.delete();
      else Io.atomic(libraryFile, originalLibrary);
    }
  }

  private View findControl(View root, String text) {
    if (root instanceof android.widget.Button
        && ((android.widget.Button) root).getText().toString().startsWith(text)) return root;
    if (root instanceof ViewGroup)
      for (int i = 0; i < ((ViewGroup) root).getChildCount(); i++) {
        View found = findControl(((ViewGroup) root).getChildAt(i), text);
        if (found != null) return found;
      }
    return null;
  }

  private void testLocalization(Context context) throws Exception {
    for (String language : new String[] {"en", "it", "fr"}) {
      android.content.res.Configuration config =
          new android.content.res.Configuration(context.getResources().getConfiguration());
      config.setLocales(LocaleList.forLanguageTags(language));
      Context localized = context.createConfigurationContext(config);
      boolean italian = language.equals("it");
      check(
          localized.getString(R.string.back).equals(italian ? "Indietro" : "Back"),
          language + " native resources resolve with English fallback");
      check(
          Ui.message(localized, new UserError("error_no_backup"))
              .equals(italian ? "Nessun backup disponibile" : "No backup available"),
          language + " storage errors use the presentation locale");
      check(
          new String(Ui.webLocale(localized), java.nio.charset.StandardCharsets.UTF_8)
              .contains(italian ? "\"it\"" : "\"en\""),
          language + " web bootstrap follows native resources");
      check(
          localized
              .getResources()
              .getQuantityString(R.plurals.games_count, 1, 1)
              .equals(italian ? "1 gioco" : "1 game"),
          language + " singular game count");
      check(
          localized
              .getResources()
              .getQuantityString(R.plurals.games_count, 2, 2)
              .equals(italian ? "2 giochi" : "2 games"),
          language + " plural game count");
    }
    String language = context.getString(R.string.app_language);
    Map<String, ?> preferences =
        new HashMap<>(context.getSharedPreferences("settings", 0).getAll());
    Activity settings =
        startActivitySync(
            new Intent(context, SettingsActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    try {
      check(
          settings
              .getString(R.string.settings_title)
              .equals(
                  language.equals("it") ? "Controlli e preferenze" : "Controls and preferences"),
          "settings activity uses the selected app language");
      waitForIdleSync();
      sendKeyDownUpSync(KeyEvent.KEYCODE_DPAD_DOWN);
      waitForIdleSync();
      check(settings.getCurrentFocus() != null, "localized settings accept directional focus");
      check(
          preferences.equals(context.getSharedPreferences("settings", 0).getAll()),
          "rendering translated settings preserves legacy preference values");
    } finally {
      runOnMainSync(settings::finish);
    }
    testDialogs();
    File libraryFile = new File(context.getFilesDir(), "library.json");
    String originalLibrary =
        libraryFile.exists() ? Io.text(new FileInputStream(libraryFile)) : null;
    Game fixture = testScannerFixture(context);
    try {
      testGeneric(fixture);
      Library library = new Library(context);
      library.merge(fixture);
      library.save();
      testEditor(fixture);
      SharedPreferences locks = context.getSharedPreferences("cheat_locks", 0);
      String originalLocks = locks.getString(fixture.id, null);
      locks.edit().remove(fixture.id).commit();
      Activity player =
          startActivitySync(
              new Intent(context, PlayerActivity.class)
                  .putExtra("game", fixture.id)
                  .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
      try {
        WebView web = web(player);
        waitFor(web, "!!window.PlayerTools");
        check(
            evaluate(web, "PlayerI18n.language===" + JSONObject.quote(language)).equals("true"),
            "game tools follow the selected app language");
        evaluate(
            web,
            "window.$dataSystem={switches:[],variables:[]};"
                + "window.$gameParty={gold:()=>12,maxGold:()=>999,members:()=>[],numItems:()=>0,maxItems:()=>99};window.$dataItems=[null,{id:1,name:'Fixture"
                + " potion'}];window.$dataWeapons=[];window.$dataArmors=[];"
                + "PlayerTools.openCheats();true");
        String shadow = "[...document.querySelectorAll('div')].find(e=>e.shadowRoot)?.shadowRoot";
        check(
            evaluate(
                    web,
                    "("
                        + shadow
                        + ").querySelector('input[type=number]').getAttribute('aria-label')===PlayerI18n.t('gold')")
                .equals("true"),
            "cheat labels are localized without changing game values");
        evaluate(web, "(" + shadow + ").querySelectorAll('nav button')[1].click();true");
        check(
            evaluate(
                    web,
                    "("
                        + shadow
                        + ").querySelector('#rows').textContent.includes('Fixture potion')")
                .equals("true"),
            "translated cheat categories preserve game item names");
        check(
            evaluate(
                    web,
                    "("
                        + shadow
                        + ").querySelector('button').focus();PlayerTools.navigate(40);"
                        + "("
                        + shadow
                        + ").activeElement.textContent===PlayerI18n.t('party')")
                .equals("true"),
            "cheat controller navigation uses translated buttons");
        testCheatInput(web, shadow);
        testCheatLocks(web, shadow);
      } finally {
        locks.edit().putString(fixture.id, originalLocks).commit();
        runOnMainSync(player::finish);
      }
    } finally {
      if (originalLibrary == null) libraryFile.delete();
      else Io.atomic(libraryFile, originalLibrary);
    }
  }

  private void testGeneric(Game game) throws Exception {
    Library library = new Library(getTargetContext());
    library.merge(game);
    library.save();
    InputMapping mapping = new InputMapping(getTargetContext(), game.id);
    String previous = mapping.overrides(96) ? mapping.action(96) : null;
    Activity activity =
        startActivitySync(
            new Intent(getTargetContext(), PlayerActivity.class)
                .putExtra("game", game.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    WebView web = web(activity);
    try {
      mapping.set(96, "ok");
      waitFor(web, "!!document.getElementById('counter')");
      evaluate(web, "localStorage.setItem('counter','0');window.beforeReload=true");
      runOnMainSync(web::reload);
      waitFor(web, "!window.beforeReload && document.readyState==='complete'"
          + " && document.getElementById('counter')?.textContent==='0'");
      runOnMainSync(() -> {
        for (int action : new int[] {0, 1})
          activity.dispatchKeyEvent(
              new KeyEvent(
                  0,
                  SystemClock.uptimeMillis(),
                  action,
                  96,
                  0,
                  0,
                  0,
                  0,
                  0,
                  InputDevice.SOURCE_GAMEPAD));
      });
      check(
          evaluate(web, "document.getElementById('counter').textContent==='1'").equals("true"),
          "generic HTML5 responds to Xbox A");
      evaluate(web, "window.beforeReload=true");
      runOnMainSync(web::reload);
      waitFor(web, "!window.beforeReload && document.readyState==='complete'"
          + " && document.getElementById('counter')?.textContent==='1'");
      check(true, "generic HTML5 localStorage survives reload");
    } finally {
      if (previous == null) mapping.inherit(96);
      else mapping.set(96, previous);
      runOnMainSync(activity::finish);
      Library clean = new Library(getTargetContext());
      Game entry = clean.find(game.id);
      if (entry != null) clean.games.remove(entry);
      clean.save();
    }
  }

  private void testCheatInput(WebView web, String shadow) throws Exception {
    // Reproduce the document listeners that stay active while the game is paused.
    evaluate(
        web,
        "window.panelRoot=" + shadow + ";window.panelLeaks=0;"
            + "for(const type of ['touchstart','touchmove','keydown','keyup'])"
            + "document.addEventListener(type,e=>{panelLeaks++;e.preventDefault()},"
            + "{passive:false});"
            + "window.itemCount=12;$gameParty.numItems=()=>itemCount;"
            + "$gameParty.gainItem=(_,delta)=>itemCount+=delta;"
            + "$dataItems=Array.from({length:50},(_,id)=>({id,name:'Potion'}));"
            + "panelRoot.querySelectorAll('nav button')[1].click();"
            + "window.panelList=panelRoot.querySelector('section');panelList.scrollTop=0;true");
    waitForIdleSync();
    int[] origin = new int[2];
    runOnMainSync(() -> web.getLocationOnScreen(origin));
    float x = origin[0] + web.getWidth() * .5f;
    float y = origin[1] + web.getHeight() * .8f;
    long start = SystemClock.uptimeMillis();
    touch(start, MotionEvent.ACTION_DOWN, x, y);
    for (int i = 0; i < 10; i++) {
      SystemClock.sleep(20);
      y -= web.getHeight() * .05f;
      touch(start, MotionEvent.ACTION_MOVE, x, y);
    }
    SystemClock.sleep(100);
    touch(start, MotionEvent.ACTION_UP, x, y);
    SystemClock.sleep(300);
    check(
        evaluate(web, "panelList.scrollTop>0 && panelLeaks===0").equals("true"),
        "touch scrolls cheat rows without triggering game input");
    evaluate(
        web,
        "window.itemField=panelRoot.querySelector('#rows input');"
            + "window.applyItem=itemField.closest('.row').querySelector('button');"
            + "itemField.focus();true");
    sendKeyDownUpSync(KeyEvent.KEYCODE_MOVE_END);
    sendKeyDownUpSync(KeyEvent.KEYCODE_DEL);
    sendKeyDownUpSync(KeyEvent.KEYCODE_DEL);
    check(
        evaluate(web, "applyItem.click();itemField.value==='' && itemCount===12").equals("true"),
        "Backspace clears the cheat field and applying a blank leaves the value intact");
    sendKeyDownUpSync(KeyEvent.KEYCODE_7);
    check(
        evaluate(web, "applyItem.click();itemCount===7 && panelLeaks===0").equals("true"),
        "the edited number applies without leaking keys to the game");
  }

  private void testCheatLocks(WebView web, String shadow) throws Exception {
    check(
        evaluate(web, "applyItem.focus();PlayerTools.navigate(40);PlayerTools.navigate(13);"
            + "$gameParty.gainItem($dataItems[0],-2);"
            + "panelRoot.activeElement.textContent===PlayerI18n.t('unlock') && itemCount===7")
            .equals("true"),
        "controller locks the edited value and prevents item consumption");
    evaluate(web, "PlayerTools.close();window.beforeReload=true");
    runOnMainSync(web::reload);
    waitFor(web, "!window.beforeReload && !!window.PlayerTools && document.readyState==='complete'");
    String load = "window.itemCount=2;window.$gameParty={gold:()=>12,maxGold:()=>999,"
        + "members:()=>[],numItems:()=>itemCount,maxItems:()=>99,"
        + "gainItem:(_,delta)=>itemCount+=delta};SceneManager.updateMain();true";
    evaluate(web, "window.$dataItems=[{id:0,name:'Potion'}];window.$dataSystem={};"
        + "window.Scene_Map=class{isActive(){return true}};"
        + "window.SceneManager={_scene:new Scene_Map(),updateMain(){}};GamePlayer.install();" + load);
    evaluate(web, "document.getElementById('counter').focus();true");
    waitForIdleSync();
    SystemClock.sleep(120);
    check(
        evaluate(web, "GamePlayer.paused && itemCount===2 && (" + shadow
            + ").activeElement?.textContent===PlayerI18n.t('lock_skip')").equals("true"),
        "loading offers saved locks without applying them");
    key(KeyEvent.KEYCODE_BUTTON_A);
    check(
        evaluate(web, "SceneManager.updateMain();!GamePlayer.paused && itemCount===2").equals("true"),
        "declining keeps the loaded value and does not prompt again on the next frame");
    evaluate(web, "PlayerTools.openCheats();window.panelRoot=" + shadow + ";"
        + "panelRoot.querySelector('nav button:last-child').click();"
        + "panelRoot.querySelector('#rows .row button').click();PlayerTools.close();true");
    check(evaluate(web, "itemCount===7").equals("true"), "saved locks can be restored individually");
    evaluate(web, load);
    key(KeyEvent.KEYCODE_DPAD_DOWN);
    key(KeyEvent.KEYCODE_BUTTON_A);
    check(
        evaluate(web, "!GamePlayer.paused && itemCount===7 && PlayerCheats.count()===1")
            .equals("true"),
        "Xbox accepts the restore prompt after loading a new session");
    check(
        evaluate(web, "PlayerTools.openCheats();window.panelRoot=" + shadow + ";"
            + "panelRoot.querySelector('nav button:last-child').click();"
            + "panelRoot.querySelector('#rows .row button').click();PlayerTools.close();"
            + "$gameParty.gainItem($dataItems[0],-2);itemCount===5 && NativePlayer.readCheatLocks()==='[]'")
            .equals("true"),
        "unlocking restores game controls and removes the saved entry");
  }

  private String evaluate(WebView web, String script) throws Exception {
    CountDownLatch latch = new CountDownLatch(1);
    String[] value = {"null"};
    runOnMainSync(() ->
        web.evaluateJavascript(
            script,
            v -> {
              value[0] = v;
              latch.countDown();
            }));
    if (!latch.await(10, TimeUnit.SECONDS))
      throw new AssertionError("JavaScript callback timed out");
    return value[0];
  }

  private void waitFor(WebView web, String condition) throws Exception {
    for (int i = 0; i < 45; i++) {
      if ("true".equals(evaluate(web, condition))) return;
      Thread.sleep(1000);
    }
    throw new AssertionError(
        "Runtime timeout: "
            + evaluate(
                web,
                "JSON.stringify({error:!!document.getElementById('errorPrinter')?.textContent,stopped:!!window.SceneManager?._stopped,focused:document.hasFocus()})"));
  }

  private void testPlayer(Game game) throws Exception {
    boolean soundCheck = options != null && "true".equals(options.getString("soundCheck"));
    SaveStore soundStore =
        soundCheck
            ? SaveStore.open(new File(getTargetContext().getFilesDir(), "saves/" + game.id))
            : null;
    String originalConfig = soundCheck ? soundStore.read("config.rpgsave") : null;
    String originalSoundTest = soundCheck ? soundStore.read("SoundTest.rpgsave") : null;
    Intent intent =
        new Intent(getTargetContext(), PlayerActivity.class)
            .putExtra("game", game.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
    Activity activity = startActivitySync(intent);
    WebView web = web(activity);
    try {
      waitFor(
          web,
          "!!(window.StorageManager&&StorageManager._playerStorage&&window.$dataSystem&&window.SceneManager&&SceneManager._scene&&SceneManager._scene.constructor.name!=='Scene_Boot'&&!SceneManager._stopped)");
      check(true, game.engine + " real game reaches a scene with persistent save adapter");
      if (soundCheck) {
        testSoundStorage(web, soundStore, originalConfig, originalSoundTest);
        return;
      }
      if (options != null && "true".equals(options.getString("pluginSmoke"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._scene.isStarted()");
        check(
            evaluate(
                    web,
                    "PluginManager._scripts.includes("
                        + JSONObject.quote(options.getString("pluginName"))
                        + ")")
                .equals("true"),
            "MZ dynamic startup executes the configured plugin");
        check(
            evaluate(web, "document.hasFocus()&&!SceneManager._stopped").equals("true"),
            "MZ plugin profile preserves a responsive title");
        return;
      }
      if (options != null && "true".equals(options.getString("inspectOnly"))) {
        for (int i = 0;
            i < 180 && !evaluate(web, "window.__inspectionDone===true").equals("true");
            i++) SystemClock.sleep(1000);
        return;
      }
      if (options != null && "true".equals(options.getString("textureCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!!PIXI.spine");
        evaluate(
            web,
            "window.findAnimatedCharacter=function(n){if(n instanceof PIXI.spine.Spine)return"
                + " n;for(var c of n.children||[]){var"
                + " found=findAnimatedCharacter(c);if(found)return found;}return null;}");
        waitFor(
            web,
            "!!findAnimatedCharacter(SceneManager._scene)?.state.tracks.some(t=>t&&t.trackTime>0)");
        evaluate(
            web,
            "window.textureLimit=Graphics._renderer.gl.getParameter(Graphics._renderer.gl.MAX_TEXTURE_SIZE);window.largeTextures=Graphics._renderer.textureManager._managedTextures.filter(t=>!t._glRenderTargets&&(t.realWidth>textureLimit||t.realHeight>textureLimit));true;");
        check(
            evaluate(web, "largeTextures.length>0").equals("true"),
            "animated title uses real textures exceeding the GPU limit");
        check(
            evaluate(
                    web,
                    "largeTextures.every(t=>{var"
                        + " g=t._glTextures[Graphics._renderer.CONTEXT_UID];return"
                        + " g&&g.width<=textureLimit&&g.height<=textureLimit;})")
                .equals("true"),
            "every active oversized texture fits the GPU after upload");
        check(
            evaluate(
                    web,
                    "largeTextures.every(t=>t.source instanceof"
                        + " HTMLImageElement&&t.width===t.source.naturalWidth&&t.height===t.source.naturalHeight)")
                .equals("true"),
            "atlas sources and logical dimensions remain unchanged");
        double animationTime =
            Double.parseDouble(
                evaluate(
                    web,
                    "findAnimatedCharacter(SceneManager._scene).state.tracks.find(Boolean).trackTime"));
        SystemClock.sleep(1200);
        check(
            Double.parseDouble(
                    evaluate(
                        web,
                        "findAnimatedCharacter(SceneManager._scene).state.tracks.find(Boolean).trackTime"))
                > animationTime,
            "animated character keeps playing after texture adaptation");
        evaluate(
            web,
            "window.textureProbe=(function(){var"
                + " c=document.createElement('canvas');c.width=64;c.height=textureLimit+64;var"
                + " ctx=c.getContext('2d');ctx.fillStyle='#ff0000';ctx.fillRect(0,0,64,c.height/4);ctx.fillStyle='#00ff00';ctx.fillRect(0,c.height*3/4,64,c.height/4);var"
                + " s=new PIXI.Sprite(PIXI.Texture.fromCanvas(c));s.scale.y=64/c.height;var"
                + " root=new PIXI.Container();root.addChild(s);var"
                + " pixels=Graphics._renderer.extract.pixels(root);function at(y){return"
                + " Array.from(pixels.slice((y*64+32)*4,(y*64+32)*4+4));}var"
                + " result={top:at(8),middle:at(32),bottom:at(56),height:s.texture.baseTexture.height};root.destroy({children:true,texture:true,baseTexture:true});return"
                + " result;})()");
        check(
            evaluate(
                    web,
                    "textureProbe.top[0]>250&&textureProbe.top[1]<5&&textureProbe.top[3]===255&&textureProbe.bottom[0]<5&&textureProbe.bottom[1]>250&&textureProbe.bottom[3]===255")
                .equals("true"),
            "GPU sampling preserves top and bottom positions and colors of a large image");
        check(
            evaluate(web, "textureProbe.middle[3]===0&&textureProbe.height===textureLimit+64")
                .equals("true"),
            "resized upload preserves transparency and logical geometry");
        check(
            evaluate(web, "!SceneManager._stopped&&!Graphics._errorPrinter.textContent")
                .equals("true"),
            "title remains responsive without a runtime error");

        return;
      }
      if (options != null && "true".equals(options.getString("pauseCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&(SceneManager._sceneStarted||SceneManager._scene.isStarted?.())");
        for (int cycle = 0; cycle < 3; cycle++) {
          key(KeyEvent.KEYCODE_BUTTON_START);
          waitFor(web, "GamePlayer.paused===true");
          SystemClock.sleep(300);
          long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
          SystemClock.sleep(600);
          check(
              Long.parseLong(evaluate(web, "Graphics.frameCount")) == frame,
              game.engine + " pause freezes game frames, cycle " + (cycle + 1));
          key(KeyEvent.KEYCODE_BUTTON_B);
          waitFor(
              web, "!GamePlayer.paused&&document.hasFocus()&&Graphics.frameCount>" + (frame + 5));
          check(true, game.engine + " Xbox B resumes advancing frames, cycle " + (cycle + 1));
        }
        ActivityMonitor monitor = addMonitor(SettingsActivity.class.getName(), null, false);
        key(KeyEvent.KEYCODE_BUTTON_START);
        for (int i = 0; i < 8; i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
        for (int i = 0; i < 3; i++) key(KeyEvent.KEYCODE_DPAD_UP);
        key(KeyEvent.KEYCODE_BUTTON_A);
        Activity settings = monitor.waitForActivityWithTimeout(5000);
        removeMonitor(monitor);
        check(settings != null, "Xbox opens native settings from the running game");
        SystemClock.sleep(600);
        long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
        key(KeyEvent.KEYCODE_BUTTON_B);
        waitFor(web, "!GamePlayer.paused&&document.hasFocus()&&Graphics.frameCount>" + (frame + 5));
        check(web(activity) == web, "return from native settings resumes the same game WebView");
        int selected =
            Integer.parseInt(evaluate(web, "SceneManager._scene._commandWindow.index()"));
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        check(
            Integer.parseInt(evaluate(web, "SceneManager._scene._commandWindow.index()"))
                != selected,
            "Xbox direction changes the game's title selection after resuming");
        key(KeyEvent.KEYCODE_DPAD_UP);
        for (int i = 0;
            i < 10
                && !evaluate(web, "SceneManager._scene._commandWindow.currentSymbol()==='options'")
                    .equals("true");
            i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
        check(
            evaluate(web, "SceneManager._scene._commandWindow.currentSymbol()==='options'")
                .equals("true"),
            "Xbox selects the game's options command");
        SystemClock.sleep(500);
        key(KeyEvent.KEYCODE_BUTTON_A, 300);
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Options'&&(SceneManager._sceneStarted||SceneManager._scene.isStarted?.())");
        check(true, "Xbox A opens the in-game options screen after resuming");
        key(KeyEvent.KEYCODE_BUTTON_B);
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&(SceneManager._sceneStarted||SceneManager._scene.isStarted?.())&&!SceneManager._stopped");
        check(true, "Xbox B returns to a responsive title");
        return;
      }
      if (options != null && "true".equals(options.getString("iconCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted");
        evaluate(web, "window.iconAtlas=ImageManager.loadSystem('IconSet')");
        waitFor(web, "iconAtlas.isReady()");
        evaluate(web, "window.iconAtlasHeightBefore=iconAtlas.height;true");
        check(
            evaluate(
                    web,
                    "iconAtlas.height>Graphics._renderer.gl.getParameter(Graphics._renderer.gl.MAX_TEXTURE_SIZE)")
                .equals("true"),
            "real encrypted icon atlas exceeds this device's texture limit");
        evaluate(
            web,
            "window.iconProbe=new"
                + " Sprite_StateIcon();iconProbe._iconIndex=0;iconProbe.updateFrame();");
        check(
            evaluate(
                    web,
                    "iconProbe.bitmap.width===32&&iconProbe.bitmap.height===32&&iconAtlas.height===iconAtlasHeightBefore")
                .equals("true"),
            "only the current icon is uploaded while the original atlas stays intact");
        check(
            evaluate(
                    web,
                    "Graphics._renderer.extract.pixels(iconProbe).every((v,i)=>i%4!==3||v===0)")
                .equals("true"),
            "GPU renders an empty status icon transparently instead of a black square");
        evaluate(
            web,
            "window.iconIndexBeyondLimit=0;for(var"
                + " i=2048;i<Math.floor(iconAtlas.height/32)*16;i++){var"
                + " p=iconAtlas._context.getImageData(i%16*32,Math.floor(i/16)*32,32,32).data;if(p.some((v,n)=>n%4===3&&v)){iconIndexBeyondLimit=i;break;}}iconProbe._iconIndex=iconIndexBeyondLimit;iconProbe.updateFrame();");
        check(
            evaluate(
                    web,
                    "iconIndexBeyondLimit>=2048&&Graphics._renderer.extract.pixels(iconProbe).some((v,i)=>i%4===3&&v>0)")
                .equals("true"),
            "GPU displays a real icon located beyond row 4096 of the atlas");
        check(
            evaluate(
                    web,
                    "(function(){var"
                        + " source=iconAtlas._context.getImageData(iconIndexBeyondLimit%16*32,Math.floor(iconIndexBeyondLimit/16)*32,32,32).data;var"
                        + " tile=iconProbe.bitmap._context.getImageData(0,0,32,32).data;return"
                        + " source.every((v,i)=>v===tile[i]);})()")
                .equals("true"),
            "icon crop preserves every original color and alpha pixel");
        evaluate(web, "iconProbe._iconIndex=0;iconProbe.updateFrame();");
        check(
            evaluate(
                    web,
                    "Graphics._renderer.extract.pixels(iconProbe).every((v,i)=>i%4!==3||v===0)")
                .equals("true"),
            "cycling back to no status removes the previous icon completely");
        check(
            evaluate(web, "!SceneManager._stopped&&!Graphics._errorPrinter.textContent")
                .equals("true"),
            "game keeps rendering after the icon checks");
        return;
      }
      if (options != null && "true".equals(options.getString("spineCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!!PIXI.spine");
        String snapshot =
            Io.text(
                new FileInputStream(
                    new File(getTargetContext().getCacheDir(), "spine-scene.json")));
        evaluate(
            web,
            "(function(){var state=JsonEx.parse("
                + JSONObject.quote(snapshot)
                + ");DataManager.extractSaveContents(state.contents);$gameMessage=state.message;SceneManager.goto(Scene_Map);})()");
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Map'&&SceneManager._sceneStarted&&!SceneManager._stopped");
        check(
            evaluate(web, "typeof $gameScreen.spine==='function'").equals("true"),
            "previously failing scene has the required Spine API");
        evaluate(
            web,
            "window.findPortrait=function(n){if(n instanceof PIXI.spine.Spine)return n;for(var c of"
                + " n.children||[]){var found=findPortrait(c);if(found)return found;}return"
                + " null;}");
        waitFor(web, "!!findPortrait(SceneManager._scene)?.state.tracks.some(t=>t&&t.trackTime>0)");
        check(
            evaluate(
                    web,
                    "(function(){var all=[];function"
                        + " visit(n){if(n.texture)all.push(n.texture);(n.children||[]).forEach(visit);}visit(findPortrait(SceneManager._scene));return"
                        + " all.length>0&&all.every(t=>t.valid&&t.baseTexture.hasLoaded);})()")
                .equals("true"),
            "portrait atlas loads valid textures from encrypted game images");
        double animationTime =
            Double.parseDouble(
                evaluate(
                    web, "findPortrait(SceneManager._scene).state.tracks.find(Boolean).trackTime"));
        SystemClock.sleep(1500);
        check(
            Double.parseDouble(
                    evaluate(
                        web,
                        "findPortrait(SceneManager._scene).state.tracks.find(Boolean).trackTime"))
                > animationTime,
            "portrait animation continues updating");
        String message = evaluate(web, "$gameMessage.allText()");
        for (int i = 0; i < 5 && evaluate(web, "$gameMessage.allText()").equals(message); i++) {
          key(KeyEvent.KEYCODE_BUTTON_A);
          SystemClock.sleep(600);
        }
        check(
            !evaluate(web, "$gameMessage.allText()").equals(message),
            "Xbox A advances past the dialogue that previously crashed");
        SystemClock.sleep(2500);
        check(
            evaluate(
                    web,
                    "!SceneManager._stopped&&!Graphics._errorPrinter.textContent&&document.hasFocus()")
                .equals("true"),
            "next dialogue stays responsive without a runtime error");

        return;
      }
      if (options != null && "true".equals(options.getString("restoreCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!!window.DKTools");
        check(true, "restored plugin set reaches the title without stopping");
        check(
            evaluate(web, "DKTools.Localization.locale==='en'").equals("true"),
            "language choice persists after restarting");
        evaluate(web, "DataManager.setupNewGame();SceneManager.goto(Scene_Map);true");
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Map'&&SceneManager._sceneStarted&&$gameMessage.hasText()");
        check(
            evaluate(web, "!$gameMessage.allText().match(/\\{[a-z0-9_]+\\}/i)").equals("true"),
            "opening dialogue contains translated text instead of placeholders");
        long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
        SystemClock.sleep(3000);
        check(
            evaluate(web, "!SceneManager._stopped&&ImageManager.isReady()").equals("true")
                && Long.parseLong(evaluate(web, "Graphics.frameCount")) > frame + 20,
            "opening scene loads its images and keeps rendering");
        ActivityMonitor monitor = addMonitor(PluginsActivity.class.getName(), null, false);
        key(KeyEvent.KEYCODE_BUTTON_START);
        check(windowContains("Plugin del gioco"), "pause menu offers plugins for the running game");
        for (int i = 0; i < 7; i++) key(KeyEvent.KEYCODE_DPAD_DOWN);
        key(KeyEvent.KEYCODE_DPAD_UP);
        key(KeyEvent.KEYCODE_BUTTON_A);
        Activity plugins = monitor.waitForActivityWithTimeout(5000);
        removeMonitor(monitor);
        check(plugins != null, "Xbox opens plugin settings from the running game");
        for (int i = 0; i < 60 && !(Boolean) field(plugins, "ready"); i++) SystemClock.sleep(300);
        check(
            (Boolean) field(plugins, "ready"),
            "running game opens its own persisted plugin profile");

        key(KeyEvent.KEYCODE_BUTTON_B);
        waitFor(
            web,
            "!GamePlayer.paused&&document.hasFocus()&&SceneManager._scene.constructor.name==='Scene_Map'");
        check(true, "Xbox returns from plugins to the same running scene");

        return;
      }
      if (options != null && "true".equals(options.getString("pluginCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!!window.DKTools?.Localization");
        check(true, "enabled localization plugins reach the title");
        check(
            evaluate(
                    web,
                    "PluginManager._scripts.includes('DKTools')&&PluginManager._scripts.includes('DKTools_Localization')")
                .equals("true"),
            "chosen plugins are actually executed by the game");
        String locale = JSONObject.quote(options.getString("locale", "en"));
        evaluate(
            web,
            "window.pluginParametersBefore=JSON.stringify($plugins.find(p=>p.name==='DKTools_Localization').parameters);DKTools.Localization.selectLocale("
                + locale
                + ");true");
        waitFor(web, "DKTools.Localization.locale===" + locale);
        if (options.containsKey("localizationKey")) {
          String tag = JSONObject.quote(options.getString("localizationKey"));
          waitFor(
              web,
              "!!DKTools.Localization.getText("
                  + tag
                  + ")&&DKTools.Localization.getText("
                  + tag
                  + ")!=="
                  + tag);
          check(true, "supplied localization key resolves without exposing dialogue content");
        }
        check(
            evaluate(
                    web,
                    "JSON.stringify($plugins.find(p=>p.name==='DKTools_Localization').parameters)===pluginParametersBefore")
                .equals("true"),
            "plugin parameters remain unchanged");
        long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
        SystemClock.sleep(2000);
        check(
            Long.parseLong(evaluate(web, "Graphics.frameCount")) > frame + 20,
            "localized game continues rendering");

        return;
      }
      if (options != null && "true".equals(options.getString("audioCheck"))) {
        waitFor(
            web,
            "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!SceneManager._stopped&&AudioManager._bgmBuffer&&AudioManager._bgmBuffer.isReady()&&AudioManager._bgmBuffer.isPlaying()");
        check(true, "MV title music loads and plays from the available audio format");
        check(
            evaluate(
                    web,
                    "!!AudioManager._bgmBuffer.url.match(/\\.(m4a|ogg|rpgmvm|rpgmvo)(?:[?#]|$)/i)")
                .equals("true"),
            "engine audio URL loads a supported format without changing game scripts");
        long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
        double position = Double.parseDouble(evaluate(web, "AudioManager._bgmBuffer.seek()"));
        SystemClock.sleep(3000);
        check(
            evaluate(web, "!SceneManager._stopped&&!AudioManager._bgmBuffer.isError()")
                    .equals("true")
                && Long.parseLong(evaluate(web, "Graphics.frameCount")) > frame + 30
                && Double.parseDouble(evaluate(web, "AudioManager._bgmBuffer.seek()"))
                    > position + 1,
            "title keeps rendering while audio playback advances");
        String selection = evaluate(web, "SceneManager._scene._commandWindow.index()");
        key(KeyEvent.KEYCODE_DPAD_DOWN);
        check(
            !evaluate(web, "SceneManager._scene._commandWindow.index()").equals(selection),
            "Xbox D-pad navigates the title while audio is playing");

        return;
      }
      if (options != null && "true".equals(options.getString("focusCheck"))) {
        waitFor(
            web,
            "document.hasFocus()&&SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._scene.isStarted()");
        check(true, "MZ reaches title on cold launch without opening the player menu");
        check(
            !(Boolean) field(activity, "menuOpen"),
            "startup focus is independent of the pause menu");
        for (int orientation :
            new int[] {
              ActivityInfo.SCREEN_ORIENTATION_PORTRAIT, ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
            }) {
          runOnMainSync(() -> activity.setRequestedOrientation(orientation));
          SystemClock.sleep(600);
          waitFor(web, "document.hasFocus()&&!GamePlayer.paused");
          check(web(activity) == web, "rotation preserves focused game WebView");
        }
        key(KeyEvent.KEYCODE_BUTTON_START);
        check(windowContains("Riprendi"), "Xbox Start opens the player menu");
        check(evaluate(web, "GamePlayer.paused").equals("true"), "native menu pauses the engine");
        key(KeyEvent.KEYCODE_BUTTON_B);
        waitFor(web, "document.hasFocus()&&!GamePlayer.paused");
        check(true, "closing the menu restores focus and resumes the engine");
        long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
        SystemClock.sleep(1200);
        check(
            Long.parseLong(evaluate(web, "Graphics.frameCount")) > frame + 10,
            "game remains responsive after focus restoration");

        return;
      }
      if (options != null && "true".equals(options.getString("bootOnly"))) {
        waitFor(
            web,
            "SceneManager._scene.isReady()&&SceneManager._sceneStarted&&!SceneManager._stopped&&Graphics.frameCount>60");
        check(true, "game finishes scene loading and renders frames");
        if ("true".equals(options.getString("titleCheck"))) {
          waitFor(
              web,
              "SceneManager._scene.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&SceneManager._scene.isReady()");
          long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
          for (int i = 0; i < 15; i++) {
            SystemClock.sleep(1000);
            if (!"true"
                .equals(
                    evaluate(
                        web,
                        "SceneManager._scene.constructor.name==='Scene_Title'&&!SceneManager._stopped")))
              throw new AssertionError("title stopped responding");
          }
          check(
              Long.parseLong(evaluate(web, "Graphics.frameCount")) > frame + 30,
              "title remains responsive during sustained rendering");
          check(
              evaluate(web, "$gameTemp._drill_COAS_preloadTank.length===0").equals("true"),
              "global animation preload is replaced by on-demand loading");
        }
        SystemClock.sleep(1200);

        if ("true".equals(options.getString("rendererCheck"))) {
          runOnMainSync(() -> web.getWebViewRenderProcess().terminate());
          check(
              windowContains("Il motore web si è arrestato"),
              "renderer termination displays a recoverable dialog");
          check(!activity.isFinishing(), "renderer termination keeps the app alive");
        }
        return;
      }
      if (options != null && "true".equals(options.getString("commonSave"))) {
        check(
            evaluate(web, "!!(window.$common_save&&typeof $common_save._data==='object')")
                .equals("true"),
            "CommonSave initialized without JSON parse error");
        check(
            evaluate(
                    web,
                    "JSON.stringify($common_save._data)===JSON.stringify(JSON.parse(LZString.decompressFromBase64(JSON.parse(NativeSaves.read(PluginManager.parameters('CommonSave').SaveKey+'.rpgsave')).value)))")
                .equals("true"),
            "CommonSave loaded the original imported progress");
      }
      evaluate(
          web,
          "window.__controlEvents=[];document.addEventListener('keydown',e=>__controlEvents.push(e.keyCode));true");
      runOnMainSync(() -> {
        for (int action : new int[] {0, 1})
          activity.dispatchKeyEvent(
              new KeyEvent(
                  0,
                  SystemClock.uptimeMillis(),
                  action,
                  KeyEvent.KEYCODE_BUTTON_X,
                  0,
                  0,
                  0,
                  0,
                  0,
                  InputDevice.SOURCE_GAMEPAD));
      });
      check(
          evaluate(web, "__controlEvents.includes(16)").equals("true"),
          game.engine + " Xbox button maps to keyboard input");
      runOnMainSync(
          () -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_PORTRAIT));
      Thread.sleep(600);
      check(web(activity) == web, game.engine + " portrait rotation retains running WebView");
      runOnMainSync(
          () -> activity.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
      Thread.sleep(600);
      check(web(activity) == web, game.engine + " landscape rotation retains running WebView");
      check(
          evaluate(web, "!!document.querySelector('canvas')").equals("true"),
          game.engine + " rendering canvas is present");
      evaluate(web, "DataManager.setupNewGame();PlayerTools.openCheats();true");
      check(
          evaluate(web, "GamePlayer.panel&&GamePlayer.paused").equals("true"),
          game.engine + " cheat panel pauses the game");
      evaluate(
          web,
          "window.__cheatRoot=Array.from(document.querySelectorAll('div')).map(e=>e.shadowRoot).find(Boolean);var"
              + " row=__cheatRoot.querySelector('#rows"
              + " .row');row.querySelector('input').value='2468';row.querySelector('button').click();true");
      check(
          evaluate(web, "$gameParty.gold()===2468").equals("true"),
          game.engine + " live cheat applies gold using engine API");
      evaluate(web, "PlayerTools.navigate(40);true");
      check(
          evaluate(web, "!!__cheatRoot.activeElement").equals("true"),
          game.engine + " cheat menu accepts controller navigation");
      evaluate(web, "PlayerTools.close();true");
      check(
          evaluate(web, "!GamePlayer.panel&&!GamePlayer.paused").equals("true"),
          game.engine + " closing cheats resumes the game");
    } finally {
      runOnMainSync(activity::finish);
      waitForIdleSync();
    }
  }

  private void testSoundStorage(
      WebView web, SaveStore store, String originalConfig, String originalSoundTest)
      throws Exception {
    check(
        originalConfig != null && originalSoundTest != null,
        "imported settings and music archive exist");
    for (int cycle = 0; cycle < 2; cycle++) {
      waitFor(
          web,
          "!!window.SceneManager&&SceneManager._scene?.constructor.name==='Scene_Title'&&SceneManager._sceneStarted&&!SceneManager._stopped");
      check(
          evaluate(
                  web,
                  "$gameSoundTest instanceof Game_SoundTest&&typeof"
                      + " $gameSoundTest.onLoad==='function'")
              .equals("true"),
          "music archive retains its plugin class, launch " + (cycle + 1));
      check(
          evaluate(web, "JsonEx.parse(StorageManager.load(-5684)) instanceof Game_SoundTest")
              .equals("true"),
          "custom negative save identifier loads the music archive, launch " + (cycle + 1));
      check(
          evaluate(
                  web,
                  "StorageManager.load(-1)===LZString.decompressFromBase64("
                      + JSONObject.quote(originalConfig)
                      + ")")
              .equals("true"),
          "standard settings remain independent of plugin data, launch " + (cycle + 1));
      check(
          evaluate(
                  web,
                  "(function(){var old=JsonEx.parse(LZString.decompressFromBase64("
                      + JSONObject.quote(originalSoundTest)
                      + "));return"
                      + " ['_playedList','_playedBgsList','_playedMeList','_playedSeList'].every(k=>Object.keys(old[k]||{}).every(n=>JSON.stringify(old[k][n])===JSON.stringify($gameSoundTest[k][n])));})()")
              .equals("true"),
          "previously unlocked music remains available, launch " + (cycle + 1));
      if (cycle == 0) {
        String origin = evaluate(web, "performance.timeOrigin");
        runOnMainSync(web::reload);
        waitFor(
            web,
            "performance.timeOrigin!=="
                + origin
                + "&&!!window.GamePlayer&&!!window.SceneManager&&SceneManager._scene?.constructor.name==='Scene_Title'&&SceneManager._sceneStarted");
      }
    }
    key(KeyEvent.KEYCODE_BUTTON_START);
    waitFor(web, "GamePlayer.paused===true");
    long frame = Long.parseLong(evaluate(web, "Graphics.frameCount"));
    key(KeyEvent.KEYCODE_BUTTON_B);
    waitFor(web, "!GamePlayer.paused&&Graphics.frameCount>" + (frame + 5));
    check(true, "Xbox pause and resume keep the music-enabled title responsive");
    waitFor(
        web,
        "SceneManager._scene._commandWindow.active&&SceneManager._scene._commandWindow.isOpen()&&!SceneManager._scene.isBusy()");
    int selected = Integer.parseInt(evaluate(web, "SceneManager._scene._commandWindow.index()"));
    key(KeyEvent.KEYCODE_DPAD_DOWN, 300);
    check(
        Integer.parseInt(evaluate(web, "SceneManager._scene._commandWindow.index()")) != selected,
        "Xbox direction changes title selection");
    check(
        originalConfig.equals(store.read("config.rpgsave")),
        "settings file remains byte-identical after plugin saves and reload");
    check(
        evaluate(web, "!SceneManager._stopped&&!Graphics._errorPrinter.textContent").equals("true"),
        "reloaded title has no runtime error");
  }

  private void testEditor(Game game) throws Exception {
    SaveStore store =
        SaveStore.open(new File(getTargetContext().getFilesDir(), "saves/" + game.id));
    String key = "verification.json";
    store.write(key, "{\"party\":{\"_gold\":12},\"plugin\":{\"keep\":[true,\"hello\"]}}");
    Activity activity =
        startActivitySync(
            new Intent(getTargetContext(), EditorActivity.class)
                .putExtra("game", game.id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    WebView web = web(activity);
    try {
      waitFor(web, "!!window.SaveEditor");
      check(
          evaluate(web, "document.documentElement.lang===PlayerI18n.language").equals("true"),
          "save editor declares its selected language");
      check(
          evaluate(web, "document.getElementById('back').textContent===PlayerI18n.t('back')")
              .equals("true"),
          "save editor translates static markup");
      check(
          evaluate(web, "!SaveEditor.isDirty()").equals("true"),
          "empty editor has no unsaved changes");
      evaluate(
          web,
          "document.getElementById('slots').value='verification.json';document.getElementById('open').click();true");
      String gold = evaluate(web, "document.querySelector('#fields input')?.value");
      check(
          evaluate(
                  web,
                  "document.querySelector('#fields"
                      + " label').textContent.startsWith(PlayerI18n.t('gold'))")
              .equals("true"),
          "save editor translates dynamic field labels");
      check(
          evaluate(
                  web,
                  "document.querySelector('[data-tab=advanced]').click();"
                      + "document.querySelector('#tabs button.active').dataset.tab==='advanced'")
              .equals("true"),
          "translated tabs retain stable selected category IDs");
      evaluate(web, "document.querySelector('[data-tab=party]').click();true");
      check(
          gold.equals("\"12\""),
          "save editor loads typed gold field: "
              + gold
              + " / "
              + evaluate(web, "document.getElementById('status').textContent"));
      evaluate(
          web,
          "var field=document.querySelector('#fields"
              + " input');field.value='345';field.dispatchEvent(new"
              + " Event('change'));document.getElementById('save').click();true");
      check(
          new JSONObject(store.read(key)).getJSONObject("party").getInt("_gold") == 345,
          "save editor writes edited value");
      check(
          new JSONObject(store.read(key + ".bak")).getJSONObject("party").getInt("_gold") == 12,
          "save editor retains original backup");
      check(
          new JSONObject(store.read(key))
              .getJSONObject("plugin")
              .getJSONArray("keep")
              .getBoolean(0),
          "save editor preserves plugin data");
      runOnMainSync(() -> activity.dispatchKeyEvent(new KeyEvent(0, 0, 0, 20, 0)));
      check(
          evaluate(web, "document.activeElement.tagName !== 'BODY'").equals("true"),
          "editor accepts directional navigation");
    } finally {
      runOnMainSync(activity::finish);
      store.remove(key);
      store.remove(key + ".bak");
    }
  }

  private void testDialogs() throws Exception {
    Activity activity =
        startActivitySync(
            new Intent(getTargetContext(), SettingsActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
    AlertDialog[] dialog = {null};
    int[] selected = {-1};
    try {
      runOnMainSync(() -> {
        dialog[0] =
            new PadDialog.Builder(activity)
                .setTitle("Controller check")
                .setItems(new String[] {"First", "Second", "Third"}, (d, i) -> selected[0] = i)
                .create();
        dialog[0].show();
        dialog[0].getListView().requestFocus();
        dialog[0].getListView().setSelection(0);
      });
      waitForIdleSync();
      int[] initial = {-1}, after = {-1};
      runOnMainSync(() -> {
        initial[0] = dialog[0].getListView().getSelectedItemPosition();
        MotionEvent.PointerProperties properties = new MotionEvent.PointerProperties();
        properties.id = 0;
        MotionEvent.PointerCoords coords = new MotionEvent.PointerCoords();
        coords.setAxisValue(MotionEvent.AXIS_HAT_Y, 1);
        MotionEvent motion =
            MotionEvent.obtain(
                0,
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_MOVE,
                1,
                new MotionEvent.PointerProperties[] {properties},
                new MotionEvent.PointerCoords[] {coords},
                0,
                0,
                1,
                1,
                0,
                0,
                InputDevice.SOURCE_JOYSTICK,
                0);
        dialog[0].getWindow().getCallback().dispatchGenericMotionEvent(motion);
        after[0] = dialog[0].getListView().getSelectedItemPosition();
        motion.recycle();
        for (int action : new int[] {0, 1})
          dialog[0]
              .getWindow()
              .getCallback()
              .dispatchKeyEvent(
                  new KeyEvent(
                      0, SystemClock.uptimeMillis(), action, KeyEvent.KEYCODE_BUTTON_A, 0));
      });
      waitForIdleSync();
      int expected = initial[0] < 0 ? 0 : Math.min(2, initial[0] + 1);
      check(
          selected[0] == expected,
          "native menus accept joystick direction and Xbox A: "
              + initial[0]
              + " -> "
              + after[0]
              + " -> "
              + selected[0]);
      runOnMainSync(() -> {
        dialog[0] =
            new PadDialog.Builder(activity)
                .setMessage("Close check")
                .setPositiveButton("OK", null)
                .create();
        dialog[0].show();
        dialog[0]
            .getWindow()
            .getCallback()
            .dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_B));
      });
      check(!dialog[0].isShowing(), "native confirmations close with Xbox B");
    } finally {
      runOnMainSync(() -> {
        if (dialog[0] != null) dialog[0].dismiss();
        activity.finish();
      });
    }
  }
}
