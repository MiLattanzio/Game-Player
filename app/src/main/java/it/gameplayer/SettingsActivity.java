package it.gameplayer;

import android.app.*;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.util.*;

public final class SettingsActivity extends ControllerActivity {
  private LinearLayout body;
  private InputMapping mapping;
  private KeyboardKeys keyboard;
  private Game game;
  private ScrollView scroll;

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    String gameId = getIntent().getStringExtra("game");
    if (gameId != null) {
      game = new Library(this).find(gameId);
      if (game == null) {
        finish();
        return;
      }
    }
    mapping = new InputMapping(this, gameId);
    keyboard = new KeyboardKeys(this);
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (mapping != null) render();
  }

  private String optionLabel(String value) {
    switch (value) {
      case "Automatici":
        return getString(R.string.touch_auto);
      case "Sempre visibili":
        return getString(R.string.touch_always);
      case "Nascosti":
        return getString(R.string.touch_hidden);
      case "Automatico":
        return getString(R.string.automatic);
      case "Orizzontale":
        return getString(R.string.landscape);
      case "Verticale":
        return getString(R.string.portrait);
      case "Puntatore":
        return getString(R.string.pointer);
      case "Pulsanti rimappabili":
        return getString(R.string.mapped_buttons);
      default:
        return value;
    }
  }

  private String[] labels(String[] values) {
    return java.util.Arrays.stream(values).map(this::optionLabel).toArray(String[]::new);
  }

  private void render() {
    int position = scroll == null ? 0 : scroll.getScrollY();
    Object focus = getCurrentFocus() == null ? null : getCurrentFocus().getTag();
    LinearLayout root =
        Ui.screen(
            this,
            game == null ? getString(R.string.settings_title) : game.title,
            game == null
                ? getString(R.string.settings_hint)
                : Ui.engine(game) + " · " + getString(R.string.game_controls));
    scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = Ui.column(this);
    scroll.addView(body);
    SharedPreferences p = getSharedPreferences("settings", 0);
    if (game == null) {
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.themes),
              () -> startActivity(new Intent(this, ThemesActivity.class))));
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.tutorial),
              () -> startActivity(new Intent(this, OnboardingActivity.class))));
      Ui.add(
          body,
          Ui.button(
              this,
              getString(
                  R.string.desktop_setting,
                  getString(
                      p.getBoolean("desktopCompatibility", false)
                          ? R.string.enabled
                          : R.string.disabled)),
              () ->
                  new PadDialog.Builder(this)
                      .setTitle(getString(R.string.desktop_title))
                      .setMessage(getString(R.string.desktop_body))
                      .setPositiveButton(
                          getString(R.string.enable),
                          (d, w) -> {
                            p.edit().putBoolean("desktopCompatibility", true).apply();
                            render();
                          })
                      .setNeutralButton(
                          getString(R.string.disable),
                          (d, w) -> {
                            p.edit().putBoolean("desktopCompatibility", false).apply();
                            render();
                          })
                      .setNegativeButton(getString(R.string.cancel), null)
                      .show()));
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.touch_setting, optionLabel(p.getString("touch", "Automatici"))),
              () -> {
                String[] options = {"Automatici", "Sempre visibili", "Nascosti"};
                new PadDialog.Builder(this)
                    .setTitle(getString(R.string.touch_title))
                    .setItems(
                        labels(options),
                        (d, i) -> {
                          p.edit().putString("touch", options[i]).apply();
                          render();
                        })
                    .show();
              }));
      Ui.add(
          body,
          Ui.button(
              this,
              getString(
                  R.string.orientation_setting,
                  optionLabel(p.getString("orientation", "Automatico"))),
              () -> {
                String[] options = {"Automatico", "Orizzontale", "Verticale"};
                new PadDialog.Builder(this)
                    .setTitle(getString(R.string.orientation_title))
                    .setItems(
                        labels(options),
                        (d, i) -> {
                          p.edit().putString("orientation", options[i]).apply();
                          render();
                        })
                    .show();
              }));
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.touch_size_setting, p.getInt("touchSize", 58)),
              () -> {
                String[] options = {
                  getString(R.string.touch_compact),
                  getString(R.string.touch_medium),
                  getString(R.string.touch_large)
                };
                new PadDialog.Builder(this)
                    .setTitle(getString(R.string.touch_size_title))
                    .setItems(
                        labels(options),
                        (d, i) -> {
                          p.edit().putInt("touchSize", new int[] {46, 58, 72}[i]).apply();
                          render();
                        })
                    .show();
              }));
    }
    if (game != null)
      Ui.add(
          body,
          Ui.button(
              this,
              getString(R.string.controls_general_settings),
              () -> startActivity(new Intent(this, SettingsActivity.class))));
    Ui.add(
        body,
        Ui.text(
            this,
            getString(game == null ? R.string.controls_general_hint : R.string.controls_game_hint),
            14,
            Ui.GREEN));
    Ui.add(
        body,
        Ui.button(
            this,
            getString(R.string.deadzone_setting, mapping.deadzone()),
            () -> {
              String[] options = {"15%", "25%", "35%", "45%"};
              PadDialog.Builder picker = new PadDialog.Builder(this);
              if (game != null)
                picker.setNeutralButton(
                    R.string.controls_inherit,
                    (d, w) -> {
                      mapping.inheritOption("deadzone");
                      render();
                    });
              picker
                  .setTitle(getString(R.string.deadzone_title))
                  .setItems(
                      labels(options),
                      (d, i) -> {
                        mapping.deadzone(15 + 10 * i);
                        render();
                      })
                  .show();
            }));
    Ui.add(
        body,
        Ui.button(
            this,
            getString(R.string.right_stick_setting, optionLabel(mapping.rightStick())),
            () -> {
              String[] modes = {"Puntatore", "Pulsanti rimappabili"};
              PadDialog.Builder picker = new PadDialog.Builder(this);
              if (game != null)
                picker.setNeutralButton(
                    R.string.controls_inherit,
                    (d, w) -> {
                      mapping.inheritOption("rightStick");
                      render();
                    });
              picker
                  .setTitle(R.string.right_stick)
                  .setItems(
                      labels(modes),
                      (d, i) -> {
                        mapping.rightStick(modes[i]);
                        render();
                      })
                  .show();
            }));
    Ui.add(body, Ui.text(this, getString(R.string.mapping_title), 14, Ui.GREEN));
    for (int i = 0; i < InputMapping.BUTTONS.length; i++) {
      final int n = i;
      int key = InputMapping.BUTTONS[i];
      String label =
          getString(InputMapping.NAMES[i]) + "  →  " + keyboard.label(this, mapping.action(key));
      if (game != null)
        label +=
            " · "
                + getString(
                    mapping.overrides(key)
                        ? R.string.controls_custom
                        : R.string.controls_inherited);
      Ui.add(body, Ui.button(this, label, () -> chooseGroup(n)));
    }
    Ui.add(
        body,
        Ui.button(
            this,
            getString(game == null ? R.string.reset_mapping : R.string.controls_reset_game),
            () -> {
              new PadDialog.Builder(this)
                  .setTitle(game == null ? R.string.reset_mapping : R.string.controls_reset_game)
                  .setMessage(
                      game == null
                          ? R.string.controls_reset_global_body
                          : R.string.controls_reset_game_body)
                  .setPositiveButton(
                      R.string.controls_reset,
                      (d, w) -> {
                        mapping.reset();
                        render();
                      })
                  .setNegativeButton(R.string.cancel, null)
                  .show();
            }));
    Ui.add(body, Ui.button(this, getString(R.string.back), this::finish));
    for (int i = 0; i < body.getChildCount(); i++) body.getChildAt(i).setTag(i);
    if (focus instanceof Integer && (Integer) focus < body.getChildCount()) {
      body.getChildAt((Integer) focus).requestFocus();
      scroll.post(() -> scroll.scrollTo(0, position));
    }
  }

  private void chooseGroup(int button) {
    int key = InputMapping.BUTTONS[button];
    List<String> groups = new ArrayList<>();
    if (game != null)
      groups.add(
          getString(
              R.string.controls_use_general, keyboard.label(this, mapping.generalAction(key))));
    groups.add(getString(R.string.keys_actions));
    for (int label : KeyboardKeys.LABELS) groups.add(getString(label));
    new PadDialog.Builder(this)
        .setTitle(
            getString(InputMapping.NAMES[button])
                + " → "
                + keyboard.label(this, mapping.action(key)))
        .setItems(
            groups.toArray(new String[0]),
            (d, index) -> {
              if (game != null && index == 0) {
                mapping.inherit(key);
                render();
                return;
              }
              chooseAction(button, index - (game == null ? 0 : 1));
            })
        .setNegativeButton(R.string.cancel, null)
        .show();
  }

  private void chooseAction(int button, int group) {
    List<String> actions = new ArrayList<>();
    if (group == 0) actions.addAll(Arrays.asList(InputMapping.ACTIONS));
    else
      for (KeyboardKeys.Key key : keyboard.keys)
        if (key.group.equals(KeyboardKeys.GROUPS[group - 1])) actions.add(key.action());
    String[] labels =
        actions.stream().map(action -> keyboard.label(this, action)).toArray(String[]::new);
    AlertDialog dialog =
        new PadDialog.Builder(this)
            .setTitle(
                getString(InputMapping.NAMES[button])
                    + " · "
                    + getString(
                        group == 0 ? R.string.keys_actions : KeyboardKeys.LABELS[group - 1]))
            .setSingleChoiceItems(
                labels,
                actions.indexOf(mapping.action(InputMapping.BUTTONS[button])),
                (d, index) -> {
                  mapping.set(InputMapping.BUTTONS[button], actions.get(index));
                  d.dismiss();
                  render();
                })
            .setNegativeButton(R.string.back, (d, w) -> chooseGroup(button))
            .create();
    dialog.setOnCancelListener(d -> chooseGroup(button));
    dialog.show();
  }
}
