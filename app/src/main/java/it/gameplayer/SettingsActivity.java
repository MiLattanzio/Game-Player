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

  private void render() {
    LinearLayout root =
        Ui.screen(
            this, "Controlli e preferenze", "Xbox, Bluetooth e USB · A conferma · B indietro");
    ScrollView scroll = new ScrollView(this);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    body = Ui.column(this);
    scroll.addView(body);
    SharedPreferences p = getSharedPreferences("settings", 0);
    Ui.add(
        body,
        Ui.button(
            this,
            "Compatibilità plugin desktop: "
                + (p.getBoolean("desktopCompatibility", false) ? "Attiva" : "Disattiva"),
            () ->
                new PadDialog.Builder(this)
                    .setTitle("Compatibilità plugin desktop")
                    .setMessage(
                        "Impostazione globale per tutti i giochi. Supporta le funzioni comuni di"
                            + " require, percorsi e lettura dei file. Le scritture sono limitate ai"
                            + " salvataggi del player. I moduli nativi desktop non sono"
                            + " supportati.\n\n"
                            + "La modifica si applica alla prossima apertura del gioco.")
                    .setPositiveButton(
                        "Attiva",
                        (d, w) -> {
                          p.edit().putBoolean("desktopCompatibility", true).apply();
                          render();
                        })
                    .setNeutralButton(
                        "Disattiva",
                        (d, w) -> {
                          p.edit().putBoolean("desktopCompatibility", false).apply();
                          render();
                        })
                    .setNegativeButton("Annulla", null)
                    .show()));
    Ui.add(
        body,
        Ui.button(
            this,
            "Controlli touch: " + p.getString("touch", "Automatici"),
            () -> {
              String[] options = {"Automatici", "Sempre visibili", "Nascosti"};
              new PadDialog.Builder(this)
                  .setTitle("Controlli su schermo")
                  .setItems(
                      options,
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
            "Orientamento: " + p.getString("orientation", "Automatico"),
            () -> {
              String[] options = {"Automatico", "Orizzontale", "Verticale"};
              new PadDialog.Builder(this)
                  .setTitle("Orientamento del gioco")
                  .setItems(
                      options,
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
            "Dimensione touch: " + p.getInt("touchSize", 58) + " dp",
            () -> {
              String[] options = {"Compatta · 46 dp", "Media · 58 dp", "Grande · 72 dp"};
              new PadDialog.Builder(this)
                  .setTitle("Dimensione pulsanti")
                  .setItems(
                      options,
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
            "Zona morta stick: " + p.getInt("deadzone", 25) + "%",
            () -> {
              String[] options = {"15%", "25%", "35%", "45%"};
              new PadDialog.Builder(this)
                  .setTitle("Zona morta")
                  .setItems(
                      options,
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
            "Stick destro: " + p.getString("rightStick", "Puntatore"),
            () -> {
              String[] modes = {"Puntatore", "Pulsanti rimappabili"};
              new PadDialog.Builder(this)
                  .setTitle("Stick destro")
                  .setItems(
                      modes,
                      (d, i) -> {
                        p.edit().putString("rightStick", modes[i]).apply();
                        render();
                      })
                  .show();
            }));
    Ui.add(body, Ui.text(this, "MAPPATURA PULSANTI · PROFILO XBOX", 14, Ui.GREEN));
    for (int i = 0; i < InputMapping.BUTTONS.length; i++) {
      final int n = i;
      String action = mapping.action(InputMapping.BUTTONS[i]);
      int index = java.util.Arrays.asList(InputMapping.ACTIONS).indexOf(action);
      Ui.add(
          body,
          Ui.button(
              this,
              InputMapping.NAMES[i] + "  →  " + InputMapping.LABELS[Math.max(0, index)],
              () -> {
                new PadDialog.Builder(this)
                    .setTitle(InputMapping.NAMES[n])
                    .setItems(
                        InputMapping.LABELS,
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
            "Ripristina mappatura Xbox",
            () -> {
              mapping.reset();
              p.edit().putString("rightStick", "Puntatore").apply();
              render();
            }));
    Ui.add(body, Ui.button(this, "Indietro", this::finish));
  }
}
