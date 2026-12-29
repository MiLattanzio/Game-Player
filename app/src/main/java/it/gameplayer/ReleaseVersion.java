package it.gameplayer;

import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

final class ReleaseVersion {
  private static final Pattern VERSION =
      Pattern.compile("(?:0|[1-9][0-9]{0,8})(?:\\.(?:0|[1-9][0-9]{0,8})){2}");
  static final String REPOSITORY = "MiLattanzio/Game-Player";
  static final String RELEASES = "https://github.com/" + REPOSITORY + "/releases";
  static final String LATEST = "https://api.github.com/repos/" + REPOSITORY + "/releases/latest";

  static boolean due(long now, long lastAttempt) {
    return lastAttempt <= 0 || lastAttempt > now || now - lastAttempt >= TimeUnit.DAYS.toMillis(1);
  }

  static boolean validTag(String tag) {
    return tag != null && tag.startsWith("v") && VERSION.matcher(tag.substring(1)).matches();
  }

  static boolean newer(String tag, String installed) {
    if (!validTag(tag) || installed == null || !VERSION.matcher(installed).matches()) return false;
    String[] remote = tag.substring(1).split("\\.");
    String[] local = installed.split("\\.");
    for (int i = 0; i < remote.length; i++) {
      int result = Integer.compare(Integer.parseInt(remote[i]), Integer.parseInt(local[i]));
      if (result != 0) return result > 0;
    }
    return false;
  }

  static String apk(String tag) {
    if (!validTag(tag)) throw new IllegalArgumentException();
    return RELEASES + "/download/" + tag + "/GamePlayer-" + tag + ".apk";
  }
}
