package it.gameplayer;

import android.app.Activity;
import android.hardware.input.InputManager;
import android.os.*;
import android.view.*;
import android.widget.*;

public abstract class ControllerActivity extends Activity
    implements InputManager.InputDeviceListener {
  private final Handler navHandler = new Handler(Looper.getMainLooper());
  private int navKey;
  private boolean translating;
  private final Runnable repeat =
      new Runnable() {
        public void run() {
          if (navKey != 0) {
            navigate(navKey);
            navHandler.postDelayed(this, 130);
          }
        }
      };

  @Override
  protected void onCreate(Bundle state) {
    setTheme(MenuTheme.of(this).style);
    super.onCreate(state);
    if (Build.VERSION.SDK_INT >= 33)
      getOnBackInvokedDispatcher()
          .registerOnBackInvokedCallback(
              android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::handleBack);
  }

  protected void handleBack() {
    finish();
  }

  // Android 12 dispatches back through this legacy callback.
  @android.annotation.SuppressLint("GestureBackNavigation")
  @Override
  public void onBackPressed() {
    handleBack();
  }

  static boolean controller(KeyEvent e) {
    return e.isFromSource(InputDevice.SOURCE_GAMEPAD)
        || e.isFromSource(InputDevice.SOURCE_JOYSTICK)
        || (e.getKeyCode() >= KeyEvent.KEYCODE_BUTTON_A
            && e.getKeyCode() <= KeyEvent.KEYCODE_BUTTON_MODE);
  }

  static boolean connected() {
    for (int id : InputDevice.getDeviceIds()) {
      InputDevice d = InputDevice.getDevice(id);
      if (d != null
          && !d.isVirtual()
          && (d.supportsSource(InputDevice.SOURCE_GAMEPAD)
              || d.supportsSource(InputDevice.SOURCE_JOYSTICK))) return true;
    }
    return false;
  }

  @Override
  protected void onResume() {
    super.onResume();
    setTheme(MenuTheme.of(this).style);
    MenuTheme.of(this).applyWindow(this);
    ((InputManager) getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this, navHandler);
  }

  @Override
  protected void onPause() {
    stopNavigation();
    ((InputManager) getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
    super.onPause();
  }

  void stopNavigation() {
    navKey = 0;
    navHandler.removeCallbacks(repeat);
  }

  protected void devicesChanged() {}

  public void onInputDeviceAdded(int id) {
    devicesChanged();
  }

  public void onInputDeviceChanged(int id) {
    devicesChanged();
  }

  public void onInputDeviceRemoved(int id) {
    stopNavigation();
    devicesChanged();
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (!translating && controller(e)) {
      if (e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
        if (e.getAction() == KeyEvent.ACTION_UP) handleBack();
        return true;
      }
      int mapped = e.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A ? KeyEvent.KEYCODE_DPAD_CENTER : 0;
      if (mapped != 0) {
        translating = true;
        boolean result =
            dispatchKeyEvent(
                new KeyEvent(
                    e.getDownTime(), e.getEventTime(), e.getAction(), mapped, e.getRepeatCount()));
        translating = false;
        return result;
      }
    }
    return super.dispatchKeyEvent(e);
  }

  protected void navigate(int key) {
    View focus = getCurrentFocus();
    if (focus instanceof EditText
        && (key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT)) {
      EditText field = (EditText) focus;
      try {
        long n = Long.parseLong(field.getText().toString());
        field.setText(Long.toString(n + (key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1)));
        return;
      } catch (NumberFormatException ignored) {
      }
    }
    dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
    dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
  }

  @Override
  public boolean dispatchGenericMotionEvent(MotionEvent e) {
    if (e.isFromSource(InputDevice.SOURCE_JOYSTICK) && e.getAction() == MotionEvent.ACTION_MOVE) {
      float x = e.getAxisValue(MotionEvent.AXIS_HAT_X), y = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
      if (Math.abs(x) < .3f) x = e.getAxisValue(MotionEvent.AXIS_X);
      if (Math.abs(y) < .3f) y = e.getAxisValue(MotionEvent.AXIS_Y);
      int key =
          Math.max(Math.abs(x), Math.abs(y)) < .45f
              ? 0
              : Math.abs(x) > Math.abs(y)
                  ? (x > 0 ? KeyEvent.KEYCODE_DPAD_RIGHT : KeyEvent.KEYCODE_DPAD_LEFT)
                  : (y > 0 ? KeyEvent.KEYCODE_DPAD_DOWN : KeyEvent.KEYCODE_DPAD_UP);
      if (key != navKey) {
        stopNavigation();
        navKey = key;
        if (key != 0) {
          navigate(key);
          navHandler.postDelayed(repeat, 350);
        }
      }
      return true;
    }
    return super.dispatchGenericMotionEvent(e);
  }
}
