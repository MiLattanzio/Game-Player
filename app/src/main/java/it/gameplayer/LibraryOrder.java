package it.gameplayer;

import java.text.Collator;
import java.text.SimpleDateFormat;
import java.util.*;

enum LibraryOrder {
  TITLE_ASC("Titolo · A–Z", "A–Z"),
  TITLE_DESC("Titolo · Z–A", "Z–A"),
  ADDED_NEWEST("Aggiunta · più recenti", "Aggiunti ↓"),
  ADDED_OLDEST("Aggiunta · meno recenti", "Aggiunti ↑"),
  PLAYED_NEWEST("Ultimo avvio · più recenti", "Giocati ↓"),
  SAVED_NEWEST("Ultimo salvataggio · più recenti", "Salvati ↓"),
  SAVED_OLDEST("Ultimo salvataggio · meno recenti", "Salvati ↑"),
  ENGINE("Motore · A–Z", "Engine");
  final String label, shortLabel;

  LibraryOrder(String label, String shortLabel) {
    this.label = label;
    this.shortLabel = shortLabel;
  }

  static LibraryOrder parse(String name) {
    try {
      return valueOf(name);
    } catch (Exception e) {
      return TITLE_ASC;
    }
  }

  boolean usesSaveDate() {
    return this == SAVED_NEWEST || this == SAVED_OLDEST;
  }

  Comparator<Game> comparator() {
    Collator collator = Collator.getInstance(Locale.ITALIAN);
    collator.setStrength(Collator.PRIMARY);
    return (a, b) -> {
      int result;
      switch (this) {
        case TITLE_DESC:
          result = collator.compare(b.title, a.title);
          break;
        case ADDED_NEWEST:
          result = date(a.addedAt, b.addedAt, true);
          break;
        case ADDED_OLDEST:
          result = date(a.addedAt, b.addedAt, false);
          break;
        case PLAYED_NEWEST:
          result = date(a.lastPlayed, b.lastPlayed, true);
          break;
        case SAVED_NEWEST:
          result = date(a.lastSavedAt, b.lastSavedAt, true);
          break;
        case SAVED_OLDEST:
          result = date(a.lastSavedAt, b.lastSavedAt, false);
          break;
        case ENGINE:
          result = a.engine.compareToIgnoreCase(b.engine);
          break;
        default:
          result = collator.compare(a.title, b.title);
      }
      if (result == 0) result = collator.compare(a.title, b.title);
      return result == 0 ? a.id.compareTo(b.id) : result;
    };
  }

  private static int date(long a, long b, boolean descending) {
    if (a <= 0 || b <= 0) return a <= 0 ? (b <= 0 ? 0 : 1) : -1;
    return descending ? Long.compare(b, a) : Long.compare(a, b);
  }

  String detail(Game game) {
    long time;
    switch (this) {
      case ADDED_NEWEST:
      case ADDED_OLDEST:
        time = game.addedAt;
        break;
      case PLAYED_NEWEST:
        time = game.lastPlayed;
        break;
      case SAVED_NEWEST:
      case SAVED_OLDEST:
        time = game.lastSavedAt;
        break;
      default:
        return "";
    }
    if (time <= 0)
      return this == PLAYED_NEWEST
          ? "Mai avviato"
          : usesSaveDate() ? "Nessun salvataggio rilevato" : "Data non disponibile";
    return new SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.ITALIAN).format(new Date(time));
  }
}
