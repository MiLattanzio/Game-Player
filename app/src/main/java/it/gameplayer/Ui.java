package it.gameplayer;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

final class Ui {
  static final int BG = Color.rgb(17, 21, 28),
      SURFACE = Color.rgb(29, 35, 45),
      TEXT = Color.rgb(237, 242, 249),
      MUTED = Color.rgb(158, 172, 192),
      GREEN = Color.rgb(169, 240, 120);

  static int dp(Context c, float n) {
    return Math.round(n * c.getResources().getDisplayMetrics().density);
  }

  static GradientDrawable shape(int color, int stroke) {
    GradientDrawable d = new GradientDrawable();
    d.setColor(color);
    d.setCornerRadius(18);
    if (stroke != 0) d.setStroke(3, stroke);
    return d;
  }

  static StateListDrawable background() {
    StateListDrawable d = new StateListDrawable();
    d.addState(new int[] {android.R.attr.state_pressed}, shape(0xff3d513a, GREEN));
    d.addState(new int[] {android.R.attr.state_focused}, shape(0xff2e3c33, GREEN));
    d.addState(new int[] {}, shape(SURFACE, 0));
    return d;
  }

  static LinearLayout column(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.VERTICAL);
    return l;
  }

  static LinearLayout row(Context c) {
    LinearLayout l = new LinearLayout(c);
    l.setOrientation(LinearLayout.HORIZONTAL);
    l.setGravity(Gravity.CENTER_VERTICAL);
    return l;
  }

  static TextView text(Context c, String text, int size, int color) {
    TextView t = new TextView(c);
    t.setText(text);
    t.setTextSize(size);
    t.setTextColor(MenuTheme.of(c).color(color));
    return t;
  }

  static Button button(Context c, String label, Runnable click) {
    Button b = new Button(c);
    b.setText(label);
    b.setTextColor(MenuTheme.of(c).text);
    b.setTextSize(13);
    b.setAllCaps(false);
    b.setMinHeight(dp(c, 48));
    b.setMinimumHeight(dp(c, 48));
    b.setPadding(dp(c, 14), dp(c, 8), dp(c, 14), dp(c, 8));
    b.setBackground(MenuTheme.of(c).button(c));
    b.setOnClickListener(v -> click.run());
    b.setFocusable(true);
    b.setFocusableInTouchMode(true);
    return b;
  }

  static void add(LinearLayout parent, View view) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.setMargins(0, 0, 0, dp(parent.getContext(), 10));
    parent.addView(view, lp);
  }

  static void weighted(LinearLayout row, View view) {
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -2, 1);
    lp.setMargins(dp(row.getContext(), 3), 0, dp(row.getContext(), 3), 0);
    row.addView(view, lp);
  }

  static LinearLayout screen(Activity activity, String title, String subtitle) {
    LinearLayout root = column(activity);
    root.setBackground(MenuTheme.of(activity).backdrop());
    root.setPadding(dp(activity, 18), dp(activity, 16), dp(activity, 18), dp(activity, 12));
    root.setOnApplyWindowInsetsListener((v, insets) -> {
      android.graphics.Insets edges =
          insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
      v.setPadding(
          dp(activity, 18) + edges.left,
          dp(activity, 12) + edges.top,
          dp(activity, 18) + edges.right,
          dp(activity, 10) + edges.bottom);
      return insets;
    });
    TextView h = text(activity, title, 28, TEXT);
    h.setTypeface(null, Typeface.BOLD);
    add(root, h);
    if (!subtitle.isEmpty()) add(root, text(activity, subtitle, 13, MUTED));
    activity.setContentView(root);
    root.requestApplyInsets();
    return root;
  }

  static String message(Context context, Exception error) {
    if (error instanceof UserError) {
      switch (((UserError) error).messageKey) {
        case "error_create_folder":
          return context.getString(R.string.error_create_folder);
        case "error_file_large":
          return context.getString(R.string.error_file_large);
        case "error_file_unavailable":
          return context.getString(R.string.error_file_unavailable);
        case "error_folder":
          return context.getString(R.string.error_folder);
        case "error_folder_permission":
          return context.getString(R.string.error_folder_permission);
        case "error_no_backup":
          return context.getString(R.string.error_no_backup);
        case "error_path":
          return context.getString(R.string.error_path);
        case "error_plugin_incomplete":
          return context.getString(R.string.error_plugin_incomplete);
        case "error_plugin_list":
          return context.getString(R.string.error_plugin_list);
        case "error_plugin_unreadable":
          return context.getString(R.string.error_plugin_unreadable);
        case "error_save_large":
          return context.getString(R.string.error_save_large);
        case "error_save_name":
          return context.getString(R.string.error_save_name);
      }
    }
    return error.getMessage() == null
        ? context.getString(R.string.operation_failed)
        : error.getMessage();
  }

  static void error(Activity a, Exception e) {
    new PadDialog.Builder(a)
        .setTitle(a.getString(R.string.operation_failed))
        .setMessage(message(a, e))
        .setPositiveButton("OK", null)
        .show();
  }

  static void toast(Context c, String text) {
    Toast.makeText(c, text, Toast.LENGTH_LONG).show();
  }

  static byte[] webLocale(Context context) {
    return ("window.PlayerLanguage="
            + org.json.JSONObject.quote(context.getString(R.string.app_language))
            + ";")
        .getBytes(java.nio.charset.StandardCharsets.UTF_8);
  }

  static String engine(Game game) {
    return game.engine.equals("HTML5") ? "HTML5" : "RPG Maker " + game.engine;
  }

  static View gameHeading(Context c, Game game) {
    LinearLayout title = column(c);
    title.setPadding(dp(c, 24), dp(c, 20), dp(c, 24), dp(c, 12));
    add(title, text(c, game.title, 23, TEXT));
    add(title, text(c, engine(game), 14, GREEN));
    return title;
  }
}
