package it.gameplayer;

import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.content.pm.Signature;
import java.io.*;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.function.IntConsumer;

public final class UpdateInstaller extends BroadcastReceiver {
  private static WeakReference<AppUpdates> owner = new WeakReference<>(null);

  static void verify(PackageInfo current, PackageInfo update, String tag) {
    if (update == null
        || !current.packageName.equals(update.packageName)
        || !ReleaseVersion.newer(tag, current.versionName)
        || !tag.equals("v" + update.versionName)
        || update.getLongVersionCode() <= current.getLongVersionCode()
        || current.signingInfo == null
        || update.signingInfo == null) throw new SecurityException();
    Signature[] installed = current.signingInfo.getApkContentsSigners();
    Signature[] incoming = update.signingInfo.getApkContentsSigners();
    if (installed == null || installed.length == 0 || !Arrays.equals(installed, incoming))
      throw new SecurityException();
  }

  static int prepare(Context context, ReleaseDownload release, IntConsumer progress)
      throws IOException, PackageManager.NameNotFoundException {
    File file = File.createTempFile("update-", ".apk", context.getCacheDir());
    try {
      release.download(file, progress);
      PackageManager pm = context.getPackageManager();
      PackageInfo current =
          pm.getPackageInfo(context.getPackageName(), PackageManager.GET_SIGNING_CERTIFICATES);
      PackageInfo update =
          pm.getPackageArchiveInfo(file.getPath(), PackageManager.GET_SIGNING_CERTIFICATES);
      verify(current, update, release.tag);
      return stage(context, file);
    } finally {
      file.delete();
    }
  }

  static int stage(Context context, File file) throws IOException {
    PackageInstaller installer = context.getPackageManager().getPackageInstaller();
    PackageInstaller.SessionParams params =
        new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
    params.setAppPackageName(context.getPackageName());
    params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED);
    params.setSize(file.length());
    int id = installer.createSession(params);
    try (PackageInstaller.Session session = installer.openSession(id);
        InputStream in = new FileInputStream(file);
        OutputStream out = session.openWrite("base.apk", 0, file.length())) {
      byte[] bytes = new byte[65536];
      for (int n; (n = in.read(bytes)) != -1; ) {
        if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
        out.write(bytes, 0, n);
      }
      session.fsync(out);
      return id;
    } catch (IOException | RuntimeException e) {
      abandon(context, id);
      throw e;
    }
  }

  static void commit(Context context, int id, AppUpdates updates) throws IOException {
    PackageInstaller installer = context.getPackageManager().getPackageInstaller();
    try (PackageInstaller.Session session = installer.openSession(id)) {
      // Android supplies the result extras. Only this private receiver can receive the callback.
      PendingIntent result =
          PendingIntent.getBroadcast(
              context, id, new Intent(context, UpdateInstaller.class),
              PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_MUTABLE);
      owner = new WeakReference<>(updates);
      session.commit(result.getIntentSender());
    }
  }

  static void abandon(Context context, int id) {
    try {
      context.getPackageManager().getPackageInstaller().abandonSession(id);
    } catch (SecurityException | IllegalStateException ignored) {
      // Android may already have finished the session.
    }
  }

  @Override
  public void onReceive(Context context, Intent result) {
    int id = result.getIntExtra(PackageInstaller.EXTRA_SESSION_ID, -1);
    int status = result.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
    AppUpdates updates = owner.get();
    if (updates != null && id >= 0 && updates.accepts(id)) {
      Intent confirmation = result.getParcelableExtra(Intent.EXTRA_INTENT);
      updates.installResult(status, confirmation);
    } else if (id >= 0 && status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
      abandon(context, id);
    }
  }
}
