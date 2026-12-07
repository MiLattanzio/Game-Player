package it.gameplayer;

import android.net.Uri;
import android.text.Html;
import java.io.IOException;
import java.net.URI;
import java.util.*;
import java.util.regex.*;

final class GameFiles {
  private static final String ATTRIBUTES = "((?:\"[^\"]*\"|'[^']*'|[^'\">])*)";
  private static final Pattern SCRIPTS =
      Pattern.compile(
          "<script\\b" + ATTRIBUTES + ">.*?</script\\s*>",
          Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern BASE =
      Pattern.compile("<base\\b" + ATTRIBUTES + ">", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
  private static final Pattern ATTRIBUTE =
      Pattern.compile(
          "([a-z_:][a-z0-9_:.-]*)(?:\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s\"'=<>`]+)))?",
          Pattern.CASE_INSENSITIVE);

  private static String attribute(String text, String name) {
    Matcher match = ATTRIBUTE.matcher(text);
    while (match.find()) {
      if (!name.equalsIgnoreCase(match.group(1))) continue;
      String value =
          match.group(2) != null
              ? match.group(2)
              : match.group(3) != null ? match.group(3) : match.group(4);
      return value == null
          ? ""
          : Html.fromHtml(value, Html.FROM_HTML_MODE_LEGACY).toString().trim();
    }
    return "";
  }

  static List<String> localScripts(String html, String entry) {
    String clean = html.replaceAll("(?s)<!--.*?-->", "");
    URI base = URI.create("https://game.local/" + Uri.encode(entry, "/"));
    Matcher baseTag = BASE.matcher(SCRIPTS.matcher(clean).replaceAll(""));
    if (baseTag.find()) {
      try {
        base = base.resolve(attribute(baseTag.group(1), "href").replace(" ", "%20"));
      } catch (IllegalArgumentException ignored) {
        return Collections.emptyList();
      }
    }
    Set<String> paths = new LinkedHashSet<>();
    Matcher scripts = SCRIPTS.matcher(clean);
    while (scripts.find()) {
      String source = attribute(scripts.group(1), "src");
      if (source.isEmpty()) continue;
      try {
        URI uri = base.resolve(source.replace(" ", "%20")).normalize();
        if (!"https".equalsIgnoreCase(uri.getScheme())
            || !"game.local".equalsIgnoreCase(uri.getHost())
            || uri.getPort() != -1) continue;
        paths.add(Io.safePath(uri.getPath()));
      } catch (IllegalArgumentException | IOException ignored) {
      }
    }
    return new ArrayList<>(paths);
  }

  static String engine(List<String> scripts) {
    for (String path : scripts) {
      String name = path.substring(path.lastIndexOf('/') + 1);
      if (name.equalsIgnoreCase("rmmz_core.js")) return "MZ";
      if (name.equalsIgnoreCase("rpg_core.js")) return "MV";
    }
    return "HTML5";
  }

  static void verifyStartup(DocumentTree tree, String folder, String entry, String html)
      throws IOException {
    List<String> scripts = localScripts(html, entry);
    String engine = engine(scripts);
    if (engine.equals("HTML5")) return;
    List<String> missing = new ArrayList<>();
    for (String path : scripts) {
      DocumentTree.Entry file = tree.resolve(folder, path);
      if (file == null || file.directory()) missing.add(path);
    }
    if (missing.isEmpty()) return;
    missing.sort(
        Comparator.comparingInt(path -> {
          String name = path.substring(path.lastIndexOf('/') + 1).toLowerCase(Locale.ROOT);
          return name.equals("rpg_core.js") || name.equals("rmmz_core.js")
              ? 0
              : name.equals("main.js") ? 1 : 2;
        }));
    StringBuilder message =
        new StringBuilder(
            "Cartella RPG Maker " + engine + " incompleta.\n\nMancano file necessari all’avvio:\n");
    for (String path : missing.subList(0, Math.min(5, missing.size())))
      message.append("• ").append(path).append('\n');
    if (missing.size() > 5)
      message.append("… e altri ").append(missing.size() - 5).append(" file.\n");
    message.append(
        "\n"
            + "Seleziona la cartella completa del gioco, con index.html e tutte le sue risorse. Un"
            + " backup parziale dei dati non è avviabile.");
    throw new IOException(message.toString());
  }
}
