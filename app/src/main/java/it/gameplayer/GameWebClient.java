package it.gameplayer;

import android.content.Context;
import android.net.Uri;
import android.webkit.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

class GameWebClient extends WebViewClient {
  final String host;
  private final Context context;
  private final Game game;
  private final DocumentTree tree;
  private String pluginScript = "";
  private final boolean desktopCompatibility;

  GameWebClient(Context context, Game game) {
    this.context = context;
    this.game = game;
    desktopCompatibility =
        context.getSharedPreferences("settings", 0).getBoolean("desktopCompatibility", false);
    host = "g" + game.id + ".gameplayer.local";
    tree = new DocumentTree(context.getContentResolver(), game.tree);
  }

  String url() {
    return "https://" + host + "/" + Uri.encode(game.entry);
  }

  void preparePlugins() throws IOException {
    GamePlugins catalog = new GamePlugins(context, game);
    Map<String, Boolean> states = catalog.read();
    if (!states.isEmpty()) {
      catalog.load(tree, game);
      pluginScript = catalog.script(states);
    }
  }

  @Override
  public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
    return !host.equals(request.getUrl().getHost())
        || !"https".equals(request.getUrl().getScheme());
  }

  @Override
  public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
    Uri uri = request.getUrl();
    if (!host.equals(uri.getHost()) || !"https".equals(uri.getScheme()))
      return response("text/plain", 403, "Blocked", new byte[0]);
    try {
      String path = Io.safePath(uri.getPath());
      if (path.isEmpty()) path = game.entry;
      if (path.startsWith("__player/")) {
        String asset = path.substring(9);
        if (asset.equals("keyboard.js"))
          return response(
              "application/javascript",
              200,
              "OK",
              ("window.PlayerKeyboard=" + Io.text(context.getAssets().open("keyboard.json")) + ";")
                  .getBytes(StandardCharsets.UTF_8));
        if (asset.equals("locale.js"))
          return response("application/javascript", 200, "OK", Ui.webLocale(context));
        if (!asset.equals("i18n.js")
            && !asset.equals("runtime.js")
            && !asset.equals("cheats.js")
            && !asset.equals("tools.js")
            && !(desktopCompatibility && asset.equals("desktop.js")))
          return response("text/plain", 404, "Not Found", new byte[0]);
        return response(
            "application/javascript",
            200,
            "OK",
            Io.read(context.getAssets().open(asset), Io.MAX_TEXT));
      }
      DocumentTree.Entry entry = tree.resolve(game.folder, path);
      if (entry == null && "MV".equals(game.engine) && path.startsWith("audio/")) {
        String alternate = alternateAudio(path);
        if (alternate != null) entry = tree.resolve(game.folder, alternate);
      }
      if (entry == null || entry.directory())
        return response(
            "text/plain",
            404,
            "Not Found",
            context.getString(R.string.missing_file_path, path).getBytes(StandardCharsets.UTF_8));
      if (desktopCompatibility
          && (path.equalsIgnoreCase("js/rpg_core.js") || path.equalsIgnoreCase("js/rmmz_core.js")))
        return response(
            "application/javascript",
            200,
            "OK",
            (Io.text(tree.open(entry.id))
                    + "\n;if(window.PlayerDesktop)window.PlayerDesktop.keepBrowserMode();\n")
                .getBytes(StandardCharsets.UTF_8));
      if (path.equalsIgnoreCase("js/plugins.js") && !pluginScript.isEmpty())
        return response(
            "application/javascript",
            200,
            "OK",
            (Io.text(tree.open(entry.id)) + pluginScript).getBytes(StandardCharsets.UTF_8));
      if (path.equalsIgnoreCase(game.entry)) {
        String html = Io.text(tree.open(entry.id));
        String security =
            "<meta http-equiv=\"Content-Security-Policy\" content=\"default-src 'self' data: blob:;"
                + " script-src 'self' 'unsafe-inline' 'unsafe-eval' blob:; style-src 'self'"
                + " 'unsafe-inline'; object-src 'none'; frame-src 'self' blob:;\">";
        String boot =
            security
                + "<script src=\"/__player/locale.js\"></script><script"
                + " src=\"/__player/i18n.js\"></script>"
                + (desktopCompatibility ? "<script src=\"/__player/desktop.js\"></script>" : "")
                + "<script src=\"/__player/keyboard.js\"></script>"
                + "<script src=\"/__player/runtime.js\"></script><script"
                + " src=\"/__player/cheats.js\"></script><script"
                + " src=\"/__player/tools.js\"></script>";
        java.util.regex.Matcher head =
            java.util.regex.Pattern.compile("<head[^>]*>", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(html);
        if (head.find()) html = html.substring(0, head.end()) + boot + html.substring(head.end());
        else html = boot + html;
        String ready = "<script>window.GamePlayer.install();</script>";
        java.util.regex.Matcher body =
            java.util.regex.Pattern.compile("</body\\s*>", java.util.regex.Pattern.CASE_INSENSITIVE)
                .matcher(html);
        if (body.find())
          html = html.substring(0, body.start()) + ready + html.substring(body.start());
        else html += ready;
        return response("text/html", 200, "OK", html.getBytes(StandardCharsets.UTF_8));
      }
      String mime = mime(entry.name);
      InputStream in = tree.open(entry.id);
      Map<String, String> headers = new HashMap<>();
      headers.put("Cache-Control", "no-cache");
      headers.put("Accept-Ranges", "bytes");
      String range = request.getRequestHeaders().get("Range");
      if (range == null) range = request.getRequestHeaders().get("range");
      long start = 0, end = entry.size - 1;
      if (range != null && entry.size > 0) {
        java.util.regex.Matcher m =
            java.util.regex.Pattern.compile("bytes=(\\d*)-(\\d*)").matcher(range);
        if (!m.matches() || (m.group(1).isEmpty() && m.group(2).isEmpty())) {
          in.close();
          return response("text/plain", 416, "Range Not Satisfiable", new byte[0]);
        }
        if (m.group(1).isEmpty()) start = Math.max(0, entry.size - Long.parseLong(m.group(2)));
        else {
          start = Long.parseLong(m.group(1));
          if (!m.group(2).isEmpty()) end = Math.min(end, Long.parseLong(m.group(2)));
        }
        if (start > end || start >= entry.size) {
          in.close();
          return response("text/plain", 416, "Range Not Satisfiable", new byte[0]);
        }
        long remaining = start;
        while (remaining > 0) {
          long skipped = in.skip(remaining);
          if (skipped == 0) {
            if (in.read() < 0) throw new EOFException();
            skipped = 1;
          }
          remaining -= skipped;
        }
        headers.put("Content-Range", "bytes " + start + "-" + end + "/" + entry.size);
        headers.put("Content-Length", Long.toString(end - start + 1));
        final long length = end - start + 1;
        InputStream limited =
            new FilterInputStream(in) {
              long left = length;

              @Override
              public int read() throws IOException {
                if (left <= 0) return -1;
                int n = super.read();
                if (n >= 0) left--;
                return n;
              }

              @Override
              public int read(byte[] b, int off, int len) throws IOException {
                if (left <= 0) return -1;
                int n = in.read(b, off, (int) Math.min(left, len));
                if (n > 0) left -= n;
                return n;
              }
            };
        return new WebResourceResponse(mime, null, 206, "Partial Content", headers, limited);
      }
      if (entry.size > 0) headers.put("Content-Length", Long.toString(entry.size));
      return new WebResourceResponse(
          mime,
          mime.startsWith("text/") || mime.contains("javascript") || mime.contains("json")
              ? "UTF-8"
              : null,
          200,
          "OK",
          headers,
          in);
    } catch (Exception e) {
      return response(
          "text/plain",
          404,
          "Not Found",
          String.valueOf(Ui.message(context, e)).getBytes(StandardCharsets.UTF_8));
    }
  }

  static WebResourceResponse response(String mime, int code, String reason, byte[] bytes) {
    Map<String, String> h = new HashMap<>();
    h.put("Cache-Control", "no-store");
    return new WebResourceResponse(mime, "UTF-8", code, reason, h, new ByteArrayInputStream(bytes));
  }

  private static String alternateAudio(String path) {
    String lower = path.toLowerCase(Locale.ROOT);
    String[][] formats = {{".m4a", ".ogg"}, {".rpgmvm", ".rpgmvo"}};
    for (String[] pair : formats) {
      for (int i = 0; i < 2; i++) {
        if (lower.endsWith(pair[i]))
          return path.substring(0, path.length() - pair[i].length()) + pair[1 - i];
      }
    }
    return null;
  }

  static String mime(String path) {
    String ext = path.substring(path.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
    switch (ext) {
      case "js":
      case "mjs":
        return "application/javascript";
      case "json":
        return "application/json";
      case "wasm":
        return "application/wasm";
      case "ogg":
        return "audio/ogg";
      case "m4a":
        return "audio/mp4";
      case "rpgmvp":
      case "rpgmvo":
      case "rpgmvm":
        return "application/octet-stream";
      default:
        String mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime == null ? "application/octet-stream" : mime;
    }
  }
}
