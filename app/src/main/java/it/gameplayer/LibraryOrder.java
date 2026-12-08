package it.gameplayer;

import java.text.Collator;
import java.util.*;

enum LibraryOrder {
  TITLE_ASC(R.string.sort_title_asc, R.string.sort_short_title_asc),
  TITLE_DESC(R.string.sort_title_desc, R.string.sort_short_title_desc),
  ADDED_NEWEST(R.string.sort_added_newest, R.string.sort_short_added_newest),
  ADDED_OLDEST(R.string.sort_added_oldest, R.string.sort_short_added_oldest),
  PLAYED_NEWEST(R.string.sort_played_newest, R.string.sort_short_played_newest),
  SAVED_NEWEST(R.string.sort_saved_newest, R.string.sort_short_saved_newest),
  SAVED_OLDEST(R.string.sort_saved_oldest, R.string.sort_short_saved_oldest),
  ENGINE(R.string.sort_engine, R.string.sort_short_engine);
  final int label, shortLabel;

  LibraryOrder(int label, int shortLabel) {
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
    Collator collator = Collator.getInstance(Locale.getDefault());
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

  String detail(android.content.Context context, Game game) {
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
          ? context.getString(R.string.never_played)
          : usesSaveDate()
              ? context.getString(R.string.no_save_date)
              : context.getString(R.string.no_date);
    return java.text.DateFormat.getDateTimeInstance(
            java.text.DateFormat.MEDIUM,
            java.text.DateFormat.SHORT,
            context.getResources().getConfiguration().getLocales().get(0))
        .format(new Date(time));
  }
}
