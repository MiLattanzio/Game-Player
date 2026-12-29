package it.gameplayer;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.provider.Settings;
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
  static final int INSTALL_PERMISSION = 28;
  private final Activity activity;
  private final Runnable changed;
  private final SharedPreferences preferences;
  private final String installed;
  private AlertDialog dialog;
  private TextView status;
  private Button download, automatic, checkButton;
  private boolean checking;
  private boolean foreground;
  private Thread transfer;
  private String permissionTag;
  private int session = -1;
  private int percent;
  private int notice;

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

  static ReleaseDownload publishedRelease(String json) throws JSONException, IOException {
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
          && asset.optLong("size") > 0)
        return new ReleaseDownload(tag, asset.getLong("size"), asset.optString("digest"));
    }
    throw new IOException();
  }

  static ReleaseDownload fetch() throws IOException, JSONException {
    HttpURLConnection request = (HttpURLConnection) new URL(ReleaseVersion.LATEST).openConnection();
    try {
      request.setInstanceFollowRedirects(false);
      request.setUseCaches(false);
      request.setConnectTimeout(6000);
      request.setReadTimeout(8000);
      request.setRequestProperty("Accept", "application/vnd.github+json");
      request.setRequestProperty("User-Agent", "GamePlayer-Android");
      if (request.getResponseCode() != HttpURLConnection.HTTP_OK) throw new IOException();
      byte[] json = Io.read(request.getInputStream(), 512 * 1024);
      return publishedRelease(new String(json, StandardCharsets.UTF_8));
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
    if (checking || transfer != null || session >= 0 || permissionTag != null) return;
    notice = 0;
    checking = true;
    preferences.edit().putLong("attempt", System.currentTimeMillis()).apply();
    refresh();
    new Thread(
            () -> {
              String tag = null;
              try {
                tag = fetch().tag;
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

  private void requestUpdate() {
    if (transfer != null) {
      cancelTransfer();
      refresh();
      return;
    }
    String tag = available();
    if (checking || session >= 0 || tag == null || permissionTag != null) return;
    if (activity.getPackageManager().canRequestPackageInstalls()) {
      startDownload(tag);
      return;
    }
    new PadDialog.Builder(activity)
        .setTitle(R.string.updates_permission_title)
        .setMessage(R.string.updates_permission_body)
        .setPositiveButton(R.string.updates_settings, (d, w) -> {
          Intent intent = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
              Uri.fromParts("package", activity.getPackageName(), null));
          try {
            permissionTag = tag;
            activity.startActivityForResult(intent, INSTALL_PERMISSION);
          } catch (ActivityNotFoundException | SecurityException e) {
            permissionTag = null;
            notice = R.string.updates_permission_denied;
            refresh();
          }
        })
        .setNegativeButton(R.string.cancel, null)
        .show();
  }

  void resume() {
    foreground = true;
    String tag = permissionTag;
    if (tag == null || dialog == null) return;
    permissionTag = null;
    if (activity.getPackageManager().canRequestPackageInstalls() && tag.equals(available())) {
      startDownload(tag);
    } else {
      notice = R.string.updates_permission_denied;
      refresh();
    }
  }

  void pause() {
    foreground = false;
  }

  private void startDownload(String tag) {
    notice = 0;
    percent = 0;
    transfer = new Thread(() -> {
      Thread task = Thread.currentThread();
      try {
        ReleaseDownload release = fetch();
        if (!release.tag.equals(tag)) throw new IOException();
        if (task.isInterrupted()) return;
        int id = UpdateInstaller.prepare(activity, release, progress -> activity.runOnUiThread(() -> {
          if (transfer != task) return;
          percent = progress;
          refresh();
        }));
        activity.runOnUiThread(() -> prepared(task, id));
      } catch (Exception e) {
        activity.runOnUiThread(() -> {
          if (transfer != task) return;
          transfer = null;
          notice = e instanceof SecurityException
              ? R.string.updates_invalid : R.string.updates_download_failed;
          refresh();
        });
      }
    }, "ReleaseDownload");
    refresh();
    transfer.start();
  }

  private void cancelTransfer() {
    if (transfer == null) return;
    transfer.interrupt();
    transfer = null;
    notice = R.string.updates_cancelled;
  }

  private void prepared(Thread task, int id) {
    if (task != transfer) {
      UpdateInstaller.abandon(activity, id);
      return;
    }
    transfer = null;
    session = id;
    if (!foreground || dialog == null) {
      cancelInstall();
      return;
    }
    try {
      UpdateInstaller.commit(activity, id, this);
      refresh();
    } catch (IOException | RuntimeException e) {
      cancelInstall();
    }
  }

  private void cancelInstall() {
    if (session >= 0) UpdateInstaller.abandon(activity, session);
    session = -1;
    notice = R.string.updates_install_failed;
    refresh();
  }

  boolean accepts(int id) {
    return session == id;
  }

  void installResult(int result, Intent confirmation) {
    if (result == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      if (foreground && dialog != null && confirmation != null) {
        try {
          activity.startActivity(confirmation);
          return;
        } catch (ActivityNotFoundException | SecurityException ignored) {
          // The system installer may be unavailable on managed devices.
        }
      }
      cancelInstall();
      return;
    }
    session = -1;
    if (result == PackageInstaller.STATUS_FAILURE_ABORTED) notice = R.string.updates_cancelled;
    else if (result != PackageInstaller.STATUS_SUCCESS) notice = R.string.updates_install_failed;
    refresh();
  }

  void show() {
    if (dialog != null) return;
    LinearLayout body = Ui.column(activity);
    int pad = Ui.dp(activity, 18);
    body.setPadding(pad, pad, pad, 0);
    Ui.add(body, Ui.text(activity, activity.getString(R.string.updates_installed, installed), 18, Ui.TEXT));
    status = Ui.text(activity, "", 14, Ui.GREEN);
    Ui.add(body, status);
    checkButton = Ui.button(activity, activity.getString(R.string.updates_check), this::check);
    Ui.add(body, checkButton);
    download = Ui.button(activity, "", this::requestUpdate);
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
      cancelTransfer();
      permissionTag = null;
      notice = 0;
      dialog = null;
      status = null;
      checkButton = download = automatic = null;
    });
    refresh();
    dialog.show();
    checkButton.requestFocusFromTouch();
  }

  private void refresh() {
    if (dialog == null) return;
    String tag = available();
    if (transfer != null)
      status.setText(percent == 100 ? activity.getString(R.string.updates_verifying)
          : activity.getString(R.string.updates_progress, percent));
    else if (session >= 0) status.setText(R.string.updates_installing);
    else if (notice != 0) status.setText(notice);
    else if (checking) status.setText(R.string.updates_checking);
    else if (preferences.getBoolean("failed", false)) status.setText(R.string.updates_failed);
    else if (tag != null) status.setText(activity.getString(R.string.updates_available, tag));
    else if (preferences.contains("tag")) status.setText(R.string.updates_current);
    else status.setText(R.string.updates_hint);
    download.setVisibility(tag == null ? View.GONE : View.VISIBLE);
    download.setEnabled(!checking && session < 0);
    checkButton.setEnabled(transfer == null && session < 0);
    if (transfer != null) download.setText(R.string.updates_cancel_download);
    else if (tag != null) download.setText(activity.getString(R.string.updates_download, tag));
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
    cancelTransfer();
    if (session >= 0) cancelInstall();
    if (dialog != null) dialog.dismiss();
  }
}
