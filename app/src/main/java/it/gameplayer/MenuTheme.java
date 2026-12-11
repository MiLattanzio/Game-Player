package it.gameplayer;

import android.app.Activity;
import android.content.Context;
import android.graphics.drawable.*;
import android.view.WindowInsetsController;

enum MenuTheme {
  CLASSIC(
      R.string.theme_classic,
      R.string.theme_classic_hint,
      R.style.AppTheme,
      0xff11151c,
      0xff1d232d,
      0xffedf2f9,
      0xff9eacc0,
      0xffa9f078,
      0xff2e3c33,
      0xff11151c,
      265,
      100),
  AURORA(
      R.string.theme_aurora,
      R.string.theme_aurora_hint,
      R.style.ThemeAurora,
      0xff101728,
      0xff202d48,
      0xfff0f5ff,
      0xffaebfdb,
      0xff83e4f2,
      0xff354b67,
      0xff26304d,
      200,
      190),
  CONSOLE(
      R.string.theme_console,
      R.string.theme_console_hint,
      R.style.ThemeConsole,
      0xff17191d,
      0xff25282e,
      0xfff8f2e7,
      0xffb5b4b1,
      0xffffce77,
      0xff514531,
      0xff22252b,
      420,
      112),
  PAPER(
      R.string.theme_paper,
      R.string.theme_paper_hint,
      R.style.ThemePaper,
      0xfff3f0e9,
      0xfffffdf7,
      0xff202c35,
      0xff52616c,
      0xff126451,
      0xffd5e8df,
      0xffe6ede7,
      300,
      120);
  final int label,
      hint,
      style,
      bg,
      surface,
      text,
      muted,
      accent,
      selected,
      end,
      columnWidth,
      cardHeight;

  MenuTheme(
      int label,
      int hint,
      int style,
      int bg,
      int surface,
      int text,
      int muted,
      int accent,
      int selected,
      int end,
      int columnWidth,
      int cardHeight) {
    this.label = label;
    this.hint = hint;
    this.style = style;
    this.bg = bg;
    this.surface = surface;
    this.text = text;
    this.muted = muted;
    this.accent = accent;
    this.selected = selected;
    this.end = end;
    this.columnWidth = columnWidth;
    this.cardHeight = cardHeight;
  }

  static MenuTheme of(Context context) {
    if (context instanceof PlayerActivity || context instanceof EditorActivity) return CLASSIC;
    try {
      return valueOf(context.getSharedPreferences("settings", 0).getString("menuTheme", "CLASSIC"));
    } catch (IllegalArgumentException e) {
      return CLASSIC;
    }
  }

  void save(Context context) {
    context.getSharedPreferences("settings", 0).edit().putString("menuTheme", name()).apply();
  }

  int color(int original) {
    if (original == Ui.TEXT) return text;
    if (original == Ui.MUTED) return muted;
    if (original == Ui.GREEN) return accent;
    if (original == Ui.BG) return bg;
    if (original == Ui.SURFACE) return surface;
    return original;
  }

  GradientDrawable backdrop() {
    return new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[] {bg, end});
  }

  GradientDrawable shape(Context context, int color, int stroke) {
    GradientDrawable d = Ui.shape(color, stroke);
    if (this != CLASSIC) {
      d.setCornerRadius(Ui.dp(context, this == CONSOLE ? 6 : this == AURORA ? 22 : 14));
      if (stroke != 0) d.setStroke(Ui.dp(context, 2), stroke);
    }
    return d;
  }

  StateListDrawable button(Context context) {
    StateListDrawable d = new StateListDrawable();
    d.addState(new int[] {android.R.attr.state_pressed}, shape(context, selected, accent));
    d.addState(new int[] {android.R.attr.state_focused}, shape(context, selected, accent));
    d.addState(new int[] {android.R.attr.state_selected}, shape(context, selected, 0));
    d.addState(new int[] {}, shape(context, surface, 0));
    return d;
  }

  void applyWindow(Activity activity) {
    activity.getWindow().setStatusBarColor(bg);
    activity.getWindow().setNavigationBarColor(bg);
    WindowInsetsController controller =
        activity.getWindow().getDecorView().getWindowInsetsController();
    if (controller != null) {
      int bars =
          WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
              | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
      controller.setSystemBarsAppearance(this == PAPER ? bars : 0, bars);
    }
  }
}
