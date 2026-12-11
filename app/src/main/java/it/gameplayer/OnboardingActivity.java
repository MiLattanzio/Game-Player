package it.gameplayer;

import android.content.Context;
import android.content.res.Configuration;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;

public final class OnboardingActivity extends ControllerActivity {
  private int step;

  static boolean completed(Context context) {
    return context.getSharedPreferences("settings", 0).getBoolean("onboardingCompleted", false);
  }

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    if (state != null) step = state.getInt("step");
    render();
  }

  @Override
  protected void onSaveInstanceState(Bundle state) {
    state.putInt("step", step);
    super.onSaveInstanceState(state);
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    render();
  }

  @Override
  protected void handleBack() {
    if (step > 0) {
      step--;
      render();
    } else complete();
  }

  private void complete() {
    getSharedPreferences("settings", 0).edit().putBoolean("onboardingCompleted", true).apply();
    finish();
  }

  private void render() {
    int[] titles = {
      R.string.welcome_library, R.string.welcome_controls, R.string.welcome_personalize
    };
    int[] bodies = {
      R.string.welcome_library_body,
      R.string.welcome_controls_body,
      R.string.welcome_personalize_body
    };
    LinearLayout root =
        Ui.screen(this, getString(R.string.welcome), getString(R.string.welcome_step, step + 1, 3));
    ScrollView scroll = new ScrollView(this);
    scroll.setFillViewport(true);
    root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
    LinearLayout body = Ui.column(this);
    body.setGravity(Gravity.CENTER_VERTICAL);
    body.setPadding(Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12), Ui.dp(this, 12));
    scroll.addView(body);
    Ui.add(body, Ui.text(this, "0" + (step + 1), 42, Ui.GREEN));
    Ui.add(body, Ui.text(this, getString(titles[step]), 24, Ui.TEXT));
    Ui.add(body, Ui.text(this, getString(bodies[step]), 16, Ui.MUTED));
    LinearLayout actions = Ui.row(this);
    Ui.weighted(
        actions,
        Ui.button(
            this,
            getString(step == 0 ? R.string.skip : R.string.back),
            () -> {
              if (step == 0) complete();
              else {
                step--;
                render();
              }
            }));
    Button next =
        Ui.button(
            this,
            getString(step == 2 ? R.string.get_started : R.string.next),
            () -> {
              if (step == 2) complete();
              else {
                step++;
                render();
              }
            });
    Ui.weighted(actions, next);
    Ui.add(root, actions);
    next.post(() -> next.requestFocusFromTouch());
  }
}
