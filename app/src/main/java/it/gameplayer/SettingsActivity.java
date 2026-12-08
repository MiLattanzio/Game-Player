package it.gameplayer;

import android.app.*;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

public final class SettingsActivity extends ControllerActivity {
  private LinearLayout body;
  private InputMapping mapping;

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    mapping = new InputMapping(this);
    render();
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
    LinearLayout root =
        Ui.screen(this, getString(R.string.settings_title), getString(R.string.settings_hint));
    ScrollView scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = Ui.column(this);
    scroll.addView(body);
    SharedPreferences p = getSharedPreferences("settings", 0);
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
    Ui.add(
        body,
        Ui.button(
            this,
            getString(R.string.deadzone_setting, p.getInt("deadzone", 25)),
            () -> {
              String[] options = {"15%", "25%", "35%", "45%"};
              new PadDialog.Builder(this)
                  .setTitle(getString(R.string.deadzone_title))
                  .setItems(
                      labels(options),
                      (d, i) -> {
                        p.edit().putInt("deadzone", 15 + 10 * i).apply();
                        render();
                      })
                  .show();
            }));
    Ui.add(
        body,
        Ui.button(
            this,
            getString(
                R.string.right_stick_setting, optionLabel(p.getString("rightStick", "Puntatore"))),
            () -> {
              String[] modes = {"Puntatore", "Pulsanti rimappabili"};
              new PadDialog.Builder(this)
                  .setTitle(R.string.right_stick)
                  .setItems(
                      labels(modes),
                      (d, i) -> {
                        p.edit().putString("rightStick", modes[i]).apply();
                        render();
                      })
                  .show();
            }));
    Ui.add(body, Ui.text(this, getString(R.string.mapping_title), 14, Ui.GREEN));
    for (int i = 0; i < InputMapping.BUTTONS.length; i++) {
      final int n = i;
      String action = mapping.action(InputMapping.BUTTONS[i]);
      int index = java.util.Arrays.asList(InputMapping.ACTIONS).indexOf(action);
      Ui.add(
          body,
          Ui.button(
              this,
              getString(InputMapping.NAMES[i])
                  + "  →  "
                  + getString(InputMapping.LABELS[Math.max(0, index)]),
              () -> {
                new PadDialog.Builder(this)
                    .setTitle(InputMapping.NAMES[n])
                    .setItems(
                        java.util.Arrays.stream(InputMapping.LABELS)
                            .mapToObj(this::getString)
                            .toArray(String[]::new),
                        (d, k) -> {
                          mapping.set(InputMapping.BUTTONS[n], InputMapping.ACTIONS[k]);
                          render();
                        })
                    .show();
              }));
    }
    Ui.add(
        body,
        Ui.button(
            this,
            getString(R.string.reset_mapping),
            () -> {
              mapping.reset();
              p.edit().putString("rightStick", "Puntatore").apply();
              render();
            }));
    Ui.add(body, Ui.button(this, getString(R.string.back), this::finish));
  }
}
