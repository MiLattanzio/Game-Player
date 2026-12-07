package it.gameplayer;

import java.io.*;
import java.nio.file.*;
import java.util.*;

final class SaveStore {
  private static final java.util.concurrent.ConcurrentHashMap<String, SaveStore> STORES =
      new java.util.concurrent.ConcurrentHashMap<>();
  private final File directory;

  private SaveStore(File directory) {
    this.directory = directory;
  }

  static SaveStore open(File directory) {
    return STORES.computeIfAbsent(directory.getAbsolutePath(), key -> new SaveStore(directory));
  }

  private File file(String key) throws IOException {
    if (key == null || !key.matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)(\\.bak)?"))
      throw new IOException("Nome salvataggio non valido");
    return new File(directory, key);
  }

  synchronized String read(String key) throws IOException {
    File f = file(key);
    return f.exists() ? Io.text(new FileInputStream(f)) : null;
  }

  synchronized boolean exists(String key) throws IOException {
    return file(key).isFile();
  }

  synchronized void write(String key, String text) throws IOException {
    if (text == null || text.length() > Io.MAX_TEXT)
      throw new IOException("Salvataggio troppo grande");
    File target = file(key);
    if (target.exists() && !key.endsWith(".bak")) Io.atomic(file(key + ".bak"), read(key));
    Io.atomic(target, text);
  }

  synchronized void remove(String key) throws IOException {
    File f = file(key);
    if (f.exists()) {
      if (!key.endsWith(".bak")) Io.atomic(file(key + ".bak"), read(key));
      Files.delete(f.toPath());
    }
  }

  synchronized String[] list() {
    String[] names =
        directory.list(
            (dir, name) -> name.matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)"));
    if (names == null) return new String[0];
    Arrays.sort(names);
    return names;
  }

  synchronized String[] listAll() {
    String[] names =
        directory.list(
            (dir, name) -> name.matches("[A-Za-z0-9_-]{1,100}\\.(rpgsave|rmmzsave|json)(\\.bak)?"));
    if (names == null) return new String[0];
    Arrays.sort(names);
    return names;
  }

  synchronized long modifiedTime(String key) throws IOException {
    return file(key).lastModified();
  }

  synchronized void restore(String key) throws IOException {
    String backup = read(key + ".bak");
    if (backup == null) throw new IOException("Nessun backup disponibile");
    write(key, backup);
  }

  static boolean isProgressFile(String name) {
    return name.matches("(?i)(file[0-9]+|autosave)\\.(rpgsave|rmmzsave)")
        || (name.endsWith(".json")
            && !name.equalsIgnoreCase("config.json")
            && !name.equalsIgnoreCase("global.json"));
  }

  synchronized long lastSavedTime() {
    long latest = 0;
    for (String name : list())
      if (isProgressFile(name)) latest = Math.max(latest, new File(directory, name).lastModified());
    return latest;
  }

  synchronized void importFile(String key, String text, long modified) throws IOException {
    write(key, text);
    Files.setLastModifiedTime(
        file(key).toPath(), java.nio.file.attribute.FileTime.fromMillis(Math.max(0, modified)));
  }

  synchronized boolean needsDateMigration() {
    return !new File(directory, ".save-dates-v1").exists() && list().length > 0;
  }

  synchronized void alignImportedDate(String key, String original, long modified)
      throws IOException {
    if (modified >= 0 && exists(key) && !exists(key + ".bak") && original.equals(read(key)))
      Files.setLastModifiedTime(
          file(key).toPath(), java.nio.file.attribute.FileTime.fromMillis(modified));
  }

  synchronized void finishDateMigration() throws IOException {
    Io.atomic(new File(directory, ".save-dates-v1"), "1");
  }
}
