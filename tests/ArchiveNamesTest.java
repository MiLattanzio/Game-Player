package it.gameplayer;

import java.nio.*;
import java.nio.charset.*;
import java.util.*;

public final class ArchiveNamesTest {
  private static void check(boolean yes, String message) {
    if (!yes) throw new AssertionError(message);
  }

  public static void main(String[] args) {
    byte[] alphabet = new byte[256];
    for (int i = 0; i < alphabet.length; i++) alphabet[i] = (byte) i;
    check(
        ArchiveNames.zipNames(ByteBuffer.wrap(alphabet))
            .equals(
                new LinkedHashSet<>(
                    Arrays.asList(
                        new String(alphabet, Charset.forName("IBM437")),
                        new String(alphabet, Charset.forName("IBM850"))))),
        "embedded ZIP tables match all byte values");
    Set<String> image = ArchiveNames.alternatives("画像.png_");
    check(image.contains("ëµæ£.png_"), "Japanese legacy archive filename");
    check(image.contains("τö╗σâÅ.png_"), "UTF-8 archive filename");
    check(image.size() == 3, "identical legacy encodings are deduplicated");
    check(image.contains("þö╗ÕâÅ.png_"), "Western OEM UTF-8 archive filename");
    check(
        ArchiveNames.alternatives("手.ogg_").contains("ÄÞ.ogg_"),
        "Western OEM legacy audio filename");
    check(!image.contains("画像.png_"), "original name is separate from alternatives");
    check(image.stream().allMatch(n -> n.endsWith(".png_")), "encrypted extension is preserved");
    check(ArchiveNames.alternatives("素材").contains("æfì▐"), "directory names are supported");
    check(ArchiveNames.alternatives("音声.ogg_").contains("ë╣É║.ogg_"), "audio names are supported");
    check(
        ArchiveNames.alternatives("café.png")
            .equals(new LinkedHashSet<>(Arrays.asList("caf├⌐.png", "caf├®.png"))),
        "unrepresentable legacy characters do not become question marks");
    check(ArchiveNames.alternatives("plain.PNG_").isEmpty(), "ASCII filenames have no aliases");
    check(ArchiveNames.alternatives("bad\uD800.png").isEmpty(), "malformed Unicode is rejected");
    check(
        ArchiveNames.alternatives("🙂.png").stream().noneMatch(n -> n.contains("?")),
        "unmappable characters are never replaced");
    System.out.println("Archive filename encoding checks passed");
  }
}
