package it.gameplayer;

import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;

public final class ReleaseVersionTest {
  private static void check(boolean value) {
    if (!value) throw new AssertionError();
  }

  public static void main(String[] args) throws Exception {
    check(ReleaseVersion.newer("v0.1.10", "0.1.9"));
    check(ReleaseVersion.newer("v0.10.0", "0.9.99"));
    check(ReleaseVersion.newer("v1.0.0", "0.99.99"));
    check(!ReleaseVersion.newer("v0.1.26", "0.1.27"));
    check(!ReleaseVersion.newer("v0.1.27", "0.1.27"));
    check(!ReleaseVersion.newer("v1.0.0", "unavailable"));
    for (String invalid :
        new String[] {
          null, "", "1.0.0", "v2", "v2.0.0-beta", "v2.0.0/..", "v2.0.0?download=1",
          "v2.00.0", "v999999999999999999999.0.0"
        }) {
      check(!ReleaseVersion.validTag(invalid));
      check(!ReleaseVersion.newer(invalid, "0.1.27"));
    }
    check(ReleaseVersion.apk("v1.2.3").equals(
        "https://github.com/MiLattanzio/Game-Player/releases/download/v1.2.3/GamePlayer-v1.2.3.apk"));
    long day = 86_400_000L;
    check(ReleaseVersion.due(day, 0));
    check(!ReleaseVersion.due(day, 1));
    check(ReleaseVersion.due(day + 1, 1));
    check(ReleaseVersion.due(day, day + 1));
    check(ReleaseDownload.allowed(new URL(ReleaseVersion.apk("v1.2.3"))));
    check(ReleaseDownload.allowed(new URL("https://release-assets.githubusercontent.com/file")));
    for (String invalid : new String[] {
        "http://github.com/file", "https://github.com.example.org/file", "https://example.org/file",
        "https://example.org@github.com/file", "https://github.com:1234/file"
    }) check(!ReleaseDownload.allowed(new URL(invalid)));
    String digest = "sha256:ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    ReleaseDownload release = new ReleaseDownload("v1.0.0", 3, digest);
    for (String data : new String[] {"abc", "ab", "abcd", "xyz"}) {
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      int[] progress = {-1};
      try {
        release.copyVerified(new ByteArrayInputStream(data.getBytes(StandardCharsets.UTF_8)), out,
            percent -> progress[0] = percent);
        check(data.equals("abc") && progress[0] == 100 && out.toString("UTF-8").equals(data));
      } catch (SecurityException e) {
        check(!data.equals("abc"));
      }
    }
    for (String invalid : new String[] {null, "", "sha256:abc", "sha1:abc"}) {
      try {
        new ReleaseDownload("v1.0.0", 3, invalid);
        throw new AssertionError("Invalid digest accepted");
      } catch (IOException expected) {
        // A release without a valid digest cannot be installed.
      }
    }
    Thread.currentThread().interrupt();
    try {
      release.copyVerified(new ByteArrayInputStream(new byte[3]), new ByteArrayOutputStream(), p -> {});
      throw new AssertionError("Cancellation ignored");
    } catch (InterruptedIOException expected) {
      check(Thread.interrupted());
    }
    System.out.println("Download redirects, integrity checks and cancellation passed");
    System.out.println("Release version, download URL and daily check tests passed");
  }
}
