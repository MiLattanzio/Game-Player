package it.gameplayer;

import android.content.res.Configuration;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class ThemesActivity extends ControllerActivity {
  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    render();
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    render();
  }

  private void render() {
    MenuTheme current = MenuTheme.of(this);
    setTheme(current.style);
    current.applyWindow(this);
    LinearLayout root =
        Ui.screen(this, getString(R.string.themes), getString(R.string.themes_hint));
    ScrollView scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout body = Ui.column(this);
    scroll.addView(body);
    boolean wide = getResources().getConfiguration().screenWidthDp >= 700;
    LinearLayout row = null;
    View selected = null;
    for (MenuTheme theme : MenuTheme.values()) {
      if (row == null || !wide || theme.ordinal() % 2 == 0) {
        row = Ui.row(this);
        Ui.add(body, row);
      }
      LinearLayout card = Ui.column(this);
      card.setBackground(theme.button(this));
      card.setPadding(Ui.dp(this, 18), Ui.dp(this, 16), Ui.dp(this, 18), Ui.dp(this, 16));
      card.setFocusable(true);
      card.setFocusableInTouchMode(true);
      card.setContentDescription(
          getString(theme.label)
              + ". "
              + getString(theme.hint)
              + (theme == current ? ". " + getString(R.string.theme_active) : ""));
      TextView name = new TextView(this);
      name.setText(
          theme == current
              ? getString(R.string.theme_selected_name, getString(theme.label))
              : getString(theme.label));
      name.setTextColor(theme.accent);
      name.setTextSize(21);
      name.setTypeface(null, Typeface.BOLD);
      Ui.add(card, name);
      TextView hint = new TextView(this);
      hint.setText(theme.hint);
      hint.setTextColor(theme.text);
      hint.setTextSize(14);
      Ui.add(card, hint);
      LinearLayout preview = theme == MenuTheme.AURORA ? Ui.column(this) : Ui.row(this);
      preview.setBackground(theme.backdrop());
      preview.setPadding(Ui.dp(this, 10), Ui.dp(this, 8), Ui.dp(this, 10), Ui.dp(this, 8));
      TextView icon = new TextView(this);
      icon.setText("▶");
      icon.setTextSize(24);
      icon.setTextColor(theme.accent);
      icon.setGravity(Gravity.CENTER);
      preview.addView(icon, new LinearLayout.LayoutParams(Ui.dp(this, 44), Ui.dp(this, 38)));
      TextView sample = new TextView(this);
      sample.setText(getString(R.string.theme_preview));
      sample.setTextColor(theme.text);
      sample.setTextSize(14);
      preview.addView(sample);
      card.addView(
          preview,
          new LinearLayout.LayoutParams(-1, Ui.dp(this, theme == MenuTheme.AURORA ? 96 : 78)));
      card.setOnClickListener(v -> {
        theme.save(this);
        render();
      });
      card.setSelected(theme == current);
      Ui.weighted(row, card);
      if (theme == current) selected = card;
    }
    Ui.add(root, Ui.button(this, getString(R.string.back), this::finish));
    View focus = selected;
    if (focus != null) focus.post(() -> focus.requestFocusFromTouch());
  }
}
