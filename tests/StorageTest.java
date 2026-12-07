package it.gameplayer;

import java.io.*;
import java.nio.file.*;

public final class StorageTest {
  static void check(boolean yes, String message) {
    if (!yes) throw new AssertionError(message);
  }

  public static void main(String[] args) throws Exception {
    File root = Files.createTempDirectory("gameplayer-storage-").toFile();
    SaveStore store = SaveStore.open(root);
    store.write("file1.rpgsave", "first");
    store.write("file1.rpgsave", "second");
    check(store.read("file1.rpgsave").equals("second"), "write");
    check(store.read("file1.rpgsave.bak").equals("first"), "backup");
    store.restore("file1.rpgsave");
    check(store.read("file1.rpgsave").equals("first"), "restore");
    check(store.read("file1.rpgsave.bak").equals("second"), "undo restore");
    check(store.list().length == 1, "backup excluded from slots");
    for (String name :
        new String[] {"../file1.rpgsave", "/file1.rpgsave", "x.json/../../data", ".rpgsave"}) {
      try {
        store.write(name, "bad");
        throw new AssertionError("unsafe name accepted");
      } catch (IOException expected) {
      }
    }
    for (String path : new String[] {"../data", "a/../data", "%/../x", "a\\b", "a\0b"}) {
      try {
        Io.safePath(path);
        throw new AssertionError("unsafe path accepted");
      } catch (IOException expected) {
      }
    }
    check(Io.safePath("/img/characters/é.png").equals("img/characters/é.png"), "unicode path");
    check(
        Io.hash("authority:primary:Games/A/index.html")
            .equals(Io.hash("authority:primary:Games/A/index.html")),
        "stable identity");
    check(
        !Io.hash("authority:primary:Games/A/index.html")
            .equals(Io.hash("authority:primary:Games/B/index.html")),
        "different game identity");
    store.remove("file1.rpgsave");
    check(!store.exists("file1.rpgsave"), "remove");
    check(store.exists("file1.rpgsave.bak"), "remove backup");
    store.importFile("file0.rmmzsave", "unknown date", 0);
    check(store.lastSavedTime() == 0, "unknown import date is not replaced by import time");
    store.importFile("file2.rpgsave", "original", 1700000000000L);
    store.write("config.rpgsave", "settings");
    store.write("global.rmmzsave", "index");
    store.write("shared.rpgsave", "shared");
    check(
        store.lastSavedTime() == 1700000000000L,
        "import preserves original date and ignores metadata and backups");
    store.write("file2.rpgsave", "edited");
    long edited = store.lastSavedTime();
    store.alignImportedDate("file2.rpgsave", "edited", 1600000000000L);
    check(
        store.lastSavedTime() == edited && edited > 1700000000000L,
        "edited saves keep their actual modification date");
    store.write("file3.rpgsave", "unchanged");
    store.alignImportedDate("file3.rpgsave", "different", 1600000000000L);
    check(
        new File(root, "file3.rpgsave").lastModified() > 1600000000000L,
        "migration never backdates different content");
    store.alignImportedDate("file3.rpgsave", "unchanged", 1600000000000L);
    check(
        new File(root, "file3.rpgsave").lastModified() == 1600000000000L,
        "legacy unmodified imports recover source date");
    check(
        SaveStore.isProgressFile("file0.rmmzsave") && SaveStore.isProgressFile("autosave.rpgsave"),
        "autosave counts as progress");
    store.finishDateMigration();
    check(!store.needsDateMigration(), "migration marker is persistent and excluded from saves");
    java.util.concurrent.ExecutorService writers =
        java.util.concurrent.Executors.newFixedThreadPool(3);
    java.util.List<java.util.concurrent.Future<?>> pending = new java.util.ArrayList<>();
    for (int i = 0; i < 18; i++) {
      final int value = i;
      pending.add(
          writers.submit(() -> {
            try {
              SaveStore.open(root).write("parallel.json", "writer-" + value + "-complete");
            } catch (IOException e) {
              throw new RuntimeException(e);
            }
          }));
    }
    for (java.util.concurrent.Future<?> write : pending) write.get();
    writers.shutdown();
    check(
        store.read("parallel.json").matches("writer-\\d+-complete"),
        "concurrent write remains complete");
    check(
        store.read("parallel.json.bak").matches("writer-\\d+-complete"),
        "concurrent backup remains complete");
    for (File f : root.listFiles()) Files.delete(f.toPath());
    Files.delete(root.toPath());
    System.out.println("Storage, backup, concurrent writes, path and identity checks passed");
  }
}
