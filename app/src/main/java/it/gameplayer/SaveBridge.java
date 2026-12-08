package it.gameplayer;

import android.webkit.JavascriptInterface;
import java.io.*;
import org.json.*;

final class SaveBridge {
  final SaveStore store;
  private final android.content.Context context;

  SaveBridge(android.content.Context context, SaveStore store) {
    this.context = context;
    this.store = store;
  }

  @JavascriptInterface
  public String read(String key) {
    try {
      String value = store.read(key);
      return new JSONObject()
          .put("ok", true)
          .put("value", value == null ? JSONObject.NULL : value)
          .toString();
    } catch (Exception e) {
      return error(e);
    }
  }

  @JavascriptInterface
  public String write(String key, String text) {
    try {
      store.write(key, text);
      return "{\"ok\":true}";
    } catch (Exception e) {
      return error(e);
    }
  }

  @JavascriptInterface
  public String remove(String key) {
    try {
      store.remove(key);
      return "{\"ok\":true}";
    } catch (Exception e) {
      return error(e);
    }
  }

  @JavascriptInterface
  public boolean exists(String key) {
    try {
      return store.exists(key);
    } catch (Exception e) {
      return false;
    }
  }

  @JavascriptInterface
  public String list() {
    return new JSONArray(java.util.Arrays.asList(store.list())).toString();
  }

  @JavascriptInterface
  public String restore(String key) {
    try {
      store.restore(key);
      return "{\"ok\":true}";
    } catch (Exception e) {
      return error(e);
    }
  }

  private String error(Exception e) {
    return "{\"ok\":false,\"error\":" + JSONObject.quote(Ui.message(context, e)) + "}";
  }
}
