package it.gameplayer;

import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.function.IntConsumer;

final class ReleaseDownload {
  private static final long MAX_BYTES = 128L * 1024 * 1024;
  final String tag;
  final long size;
  private final String digest;

  ReleaseDownload(String tag, long size, String digest) throws IOException {
    if (!ReleaseVersion.validTag(tag) || size <= 0 || size > MAX_BYTES
        || digest == null || !digest.matches("sha256:[0-9a-f]{64}")) throw new IOException();
    this.tag = tag;
    this.size = size;
    this.digest = digest;
  }

  static boolean allowed(URL url) {
    String host = url.getHost();
    return url.getProtocol().equals("https")
        && url.getUserInfo() == null
        && (url.getPort() == -1 || url.getPort() == 443)
        && (host.equals("github.com")
            || host.equals("release-assets.githubusercontent.com")
            || host.equals("objects.githubusercontent.com"));
  }

  void download(File file, IntConsumer progress) throws IOException {
    URL url = new URL(ReleaseVersion.apk(tag));
    for (int attempt = 0; attempt < 5; attempt++) {
      if (!allowed(url)) throw new SecurityException();
      HttpURLConnection connection = (HttpURLConnection) url.openConnection();
      try {
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setUseCaches(false);
        connection.setRequestProperty("User-Agent", "GamePlayer-Android");
        connection.setRequestProperty("Accept-Encoding", "identity");
        int code = connection.getResponseCode();
        if (code == 301 || code == 302 || code == 303 || code == 307 || code == 308) {
          String location = connection.getHeaderField("Location");
          if (location == null) throw new IOException();
          url = new URL(url, location);
          continue;
        }
        if (code != HttpURLConnection.HTTP_OK) throw new IOException();
        try (InputStream input = connection.getInputStream();
            OutputStream output = new FileOutputStream(file)) {
          copyVerified(input, output, progress);
        }
        return;
      } finally {
        connection.disconnect();
      }
    }
    throw new IOException();
  }

  void copyVerified(InputStream input, OutputStream output, IntConsumer progress) throws IOException {
    MessageDigest sha;
    try {
      sha = MessageDigest.getInstance("SHA-256");
    } catch (NoSuchAlgorithmException e) {
      throw new IOException(e);
    }
    byte[] buffer = new byte[65536];
    long count = 0;
    int last = -1;
    for (int n; (n = input.read(buffer)) != -1; ) {
      if (Thread.currentThread().isInterrupted()) throw new InterruptedIOException();
      count += n;
      if (count > size) throw new SecurityException();
      sha.update(buffer, 0, n);
      output.write(buffer, 0, n);
      int percent = (int) (count * 100 / size);
      if (percent != last) progress.accept(percent);
      last = percent;
    }
    StringBuilder actual = new StringBuilder("sha256:");
    for (byte b : sha.digest()) actual.append(String.format("%02x", b & 255));
    if (count != size || !digest.contentEquals(actual)) throw new SecurityException();
  }
}
