package it.gameplayer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

final class AppUpdates {
  private final Activity activity;
  private final Runnable changed;
  private final SharedPreferences preferences;
  private final String installed;
  private AlertDialog dialog;
  private TextView status;
  private Button download, automatic;
  private boolean checking;

  AppUpdates(Activity activity, Runnable changed) {
    this.activity = activity;
    this.changed = changed;
    preferences = activity.getSharedPreferences("updates", 0);
    try {
      installed = activity.getPackageManager().getPackageInfo(activity.getPackageName(), 0).versionName;
    } catch (PackageManager.NameNotFoundException e) {
      throw new IllegalStateException(e);
    }
  }

  static String publishedTag(String json) throws JSONException, IOException {
    JSONObject release = new JSONObject(json);
    String tag = release.getString("tag_name");
    if (!ReleaseVersion.validTag(tag) || release.getBoolean("draft") || release.getBoolean("prerelease"))
      throw new IOException();
    JSONArray assets = release.getJSONArray("assets");
    String apk = ReleaseVersion.apk(tag);
    for (int i = 0; i < assets.length(); i++) {
      JSONObject asset = assets.getJSONObject(i);
      if (apk.equals(asset.optString("browser_download_url"))
          && "uploaded".equals(asset.optString("state"))
          && asset.optLong("size") > 0) return tag;
    }
    throw new IOException();
  }

  static String fetch() throws IOException, JSONException {
    HttpURLConnection request = (HttpURLConnection) new URL(ReleaseVersion.LATEST).openConnection();
    try {
      request.setInstanceFollowRedirects(false);
      request.setUseCaches(false);
      request.setConnectTimeout(6000);
      request.setReadTimeout(8000);
      request.setRequestProperty("Accept", "application/vnd.github+json");
      request.setRequestProperty("User-Agent", "GamePlayer-Android");
      if (request.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IOException();
      return publishedTag(new String(Io.read(request.getInputStream(), 512 * 1024), StandardCharsets.UTF_8));
    } finally {
      request.disconnect();
    }
  }

  String available() {
    String tag = preferences.getString("tag", "");
    return ReleaseVersion.newer(tag, installed) ? tag : null;
  }

  private boolean enabled() {
    return preferences.getBoolean("automatic", true);
  }

  void checkIfDue() {
    if (enabled() && ReleaseVersion.due(System.currentTimeMillis(), preferences.getLong("attempt", 0)))
      check();
  }

  private void check() {
    if (checking) return;
    checking = true;
    preferences.edit().putLong("attempt", System.currentTimeMillis()).apply();
    refresh();
    new Thread(
            () -> {
              String tag = null;
              try {
                tag = fetch();
              } catch (IOException | JSONException | SecurityException ignored) {
                // A failed check must not discard a previously verified release.
              }
              SharedPreferences.Editor result = preferences.edit().putBoolean("failed", tag == null);
              if (tag != null) result.putString("tag", tag);
              result.apply();
              activity.runOnUiThread(
                  () -> {
                    checking = false;
                    if (activity.isFinishing() || activity.isDestroyed()) return;
                    changed.run();
                    refresh();
                  });
            },
            "ReleaseCheck")
        .start();
  }

  void show() {
    if (dialog != null) return;
    LinearLayout body = Ui.column(activity);
    int pad = Ui.dp(activity, 18);
    body.setPadding(pad, pad, pad, 0);
    Ui.add(body, Ui.text(activity, activity.getString(R.string.updates_installed, installed), 18, Ui.TEXT));
    status = Ui.text(activity, "", 14, Ui.GREEN);
    Ui.add(body, status);
    Button check = Ui.button(activity, activity.getString(R.string.updates_check), this::check);
    Ui.add(body, check);
    download = Ui.button(activity, "", () -> {
      String tag = available();
      if (tag != null) open(ReleaseVersion.apk(tag));
    });
    Ui.add(body, download);
    Ui.add(body, Ui.button(activity, activity.getString(R.string.updates_notes), () -> {
      String tag = available();
      open(ReleaseVersion.RELEASES + (tag == null ? "" : "/tag/" + tag));
    }));
    automatic = Ui.button(activity, "", () -> {
      preferences.edit().putBoolean("automatic", !enabled()).apply();
      refresh();
      checkIfDue();
    });
    Ui.add(body, automatic);
    Ui.add(body, Ui.button(activity, activity.getString(R.string.close), () -> dialog.dismiss()));
    ScrollView scroll = new ScrollView(activity);
    scroll.addView(body);
    dialog = new PadDialog.Builder(activity).setView(scroll).create();
    dialog.setOnDismissListener(d -> {
      dialog = null;
      status = null;
      download = automatic = null;
    });
    refresh();
    dialog.show();
    check.requestFocusFromTouch();
  }

  private void refresh() {
    if (dialog == null) return;
    String tag = available();
    if (checking) status.setText(R.string.updates_checking);
    else if (preferences.getBoolean("failed", false)) status.setText(R.string.updates_failed);
    else if (tag != null) status.setText(activity.getString(R.string.updates_available, tag));
    else if (preferences.contains("tag")) status.setText(R.string.updates_current);
    else status.setText(R.string.updates_hint);
    download.setVisibility(tag == null ? View.GONE : View.VISIBLE);
    if (tag != null) download.setText(activity.getString(R.string.updates_download, tag));
    automatic.setText(enabled() ? R.string.updates_auto_on : R.string.updates_auto_off);
  }

  private void open(String url) {
    try {
      activity.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
    } catch (ActivityNotFoundException e) {
      Ui.toast(activity, activity.getString(R.string.updates_no_browser));
    }
  }

  void close() {
    if (dialog != null) dialog.dismiss();
  }
}
