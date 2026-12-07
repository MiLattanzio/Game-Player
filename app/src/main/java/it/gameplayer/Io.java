package it.gameplayer;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;

final class Io {
  static final int MAX_TEXT = 32 * 1024 * 1024;

  static byte[] read(InputStream input, int limit) throws IOException {
    if (input == null) throw new IOException("File non disponibile");
    try (InputStream in = input;
        ByteArrayOutputStream out = new ByteArrayOutputStream()) {
      byte[] buffer = new byte[16384];
      int n;
      while ((n = in.read(buffer)) != -1) {
        if (out.size() + n > limit) throw new IOException("File troppo grande");
        out.write(buffer, 0, n);
      }
      return out.toByteArray();
    }
  }

  static String text(InputStream in) throws IOException {
    return new String(read(in, MAX_TEXT), StandardCharsets.UTF_8);
  }

  static String hash(String value) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
      StringBuilder result = new StringBuilder();
      for (int i = 0; i < 16; i++) result.append(String.format("%02x", digest[i]));
      return result.toString();
    } catch (Exception e) {
      throw new IllegalStateException(e);
    }
  }

  static void atomic(File file, String text) throws IOException {
    File parent = file.getParentFile();
    if (!parent.isDirectory() && !parent.mkdirs())
      throw new IOException("Impossibile creare la cartella");
    File pending = new File(parent, file.getName() + ".pending");
    try (FileOutputStream stream = new FileOutputStream(pending)) {
      stream.write(text.getBytes(StandardCharsets.UTF_8));
      stream.getFD().sync();
    }
    Files.move(pending.toPath(), file.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING);
  }

  static String safePath(String path) throws IOException {
    String p = path.startsWith("/") ? path.substring(1) : path;
    if (p.indexOf('\0') >= 0 || p.indexOf('\\') >= 0) throw new IOException("Percorso non valido");
    for (String segment : p.split("/", -1))
      if (segment.equals("..") || segment.equals(".")) throw new IOException("Percorso non valido");
    return p;
  }
}
