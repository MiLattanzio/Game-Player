package it.gameplayer;

import android.app.AlertDialog;
import android.content.Context;
import android.os.*;
import android.view.*;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import java.lang.reflect.*;

final class PadDialog {
  static final class Builder extends AlertDialog.Builder {
    Builder(Context context) {
      super(context);
    }

    @Override
    public AlertDialog create() {
      AlertDialog dialog = super.create();
      attach(dialog);
      return dialog;
    }

    @Override
    public AlertDialog show() {
      AlertDialog dialog = create();
      dialog.show();
      return dialog;
    }
  }

  static void attach(AlertDialog dialog) {
    Window window = dialog.getWindow();
    if (window == null) return;
    Window.Callback original = window.getCallback();
    Handler handler = new Handler(Looper.getMainLooper());
    int[] direction = {0};
    Runnable[] repeat = {null};
    java.util.function.IntConsumer move =
        key -> {
          View focus = dialog.getCurrentFocus();
          ListView list = dialog.getListView();
          if (list != null && (key == 19 || key == 20) && !(focus instanceof Button)) {
            int current = list.getSelectedItemPosition();
            int next =
                current < 0
                    ? (key == 20 ? 0 : list.getCount() - 1)
                    : Math.max(0, Math.min(list.getCount() - 1, current + (key == 20 ? 1 : -1)));
            list.requestFocusFromTouch();
            list.setSelection(next);
            return;
          }
          if (list == null && focus instanceof Button
              && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
            int way = key == KeyEvent.KEYCODE_DPAD_UP ? View.FOCUS_UP : View.FOCUS_DOWN;
            View next = focus.focusSearch(way);
            if (next instanceof Button && next.requestFocusFromTouch()) return;
          }
          if (focus instanceof EditText && (key == 21 || key == 22))
            try {
              EditText input = (EditText) focus;
              input.setText(
                  Long.toString(Long.parseLong(input.getText().toString()) + (key == 22 ? 1 : -1)));
              return;
            } catch (NumberFormatException ignored) {
            }
          original.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN, key));
          original.dispatchKeyEvent(new KeyEvent(KeyEvent.ACTION_UP, key));
        };
    repeat[0] =
        () -> {
          if (direction[0] != 0 && dialog.isShowing()) {
            move.accept(direction[0]);
            handler.postDelayed(repeat[0], 130);
          }
        };
    window.setCallback(
        (Window.Callback)
            Proxy.newProxyInstance(
                Window.Callback.class.getClassLoader(),
                new Class<?>[] {Window.Callback.class},
                (proxy, method, args) -> {
                  if (method.getName().equals("dispatchKeyEvent")) {
                    KeyEvent event = (KeyEvent) args[0];
                    if (event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_A) {
                      if (event.getAction() == KeyEvent.ACTION_UP) {
                        View focus = dialog.getCurrentFocus();
                        ListView list = dialog.getListView();
                        if (list != null && !(focus instanceof Button) && list.getCount() > 0) {
                          int index = Math.max(0, list.getSelectedItemPosition());
                          list.performItemClick(
                              list.getChildAt(index - list.getFirstVisiblePosition()),
                              index,
                              list.getAdapter().getItemId(index));
                        } else if (focus != null) focus.performClick();
                        else if (dialog.getButton(AlertDialog.BUTTON_POSITIVE) != null)
                          dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
                      }
                      return true;
                    }
                    if (ControllerActivity.controller(event)
                        && (event.getKeyCode() == 19 || event.getKeyCode() == 20)) {
                      if (event.getAction() == KeyEvent.ACTION_DOWN)
                        move.accept(event.getKeyCode());
                      return true;
                    }
                    if (event.getKeyCode() == KeyEvent.KEYCODE_BUTTON_B) {
                      if (event.getAction() == KeyEvent.ACTION_UP) dialog.cancel();
                      return true;
                    }
                  }
                  if (method.getName().equals("dispatchGenericMotionEvent")) {
                    MotionEvent event = (MotionEvent) args[0];
                    if (event.isFromSource(InputDevice.SOURCE_JOYSTICK)) {
                      float x = event.getAxisValue(MotionEvent.AXIS_HAT_X),
                          y = event.getAxisValue(MotionEvent.AXIS_HAT_Y);
                      if (Math.abs(x) < .3) x = event.getAxisValue(MotionEvent.AXIS_X);
                      if (Math.abs(y) < .3) y = event.getAxisValue(MotionEvent.AXIS_Y);
                      int key =
                          Math.max(Math.abs(x), Math.abs(y)) < .45
                              ? 0
                              : Math.abs(x) > Math.abs(y) ? (x > 0 ? 22 : 21) : (y > 0 ? 20 : 19);
                      if (key != direction[0]) {
                        handler.removeCallbacks(repeat[0]);
                        direction[0] = key;
                        if (key != 0) {
                          move.accept(key);
                          handler.postDelayed(repeat[0], 350);
                        }
                      }
                      return true;
                    }
                  }
                  try {
                    return method.invoke(original, args);
                  } catch (InvocationTargetException e) {
                    throw e.getCause();
                  }
                }));
    window
        .getDecorView()
        .addOnAttachStateChangeListener(
            new View.OnAttachStateChangeListener() {
              public void onViewAttachedToWindow(View v) {}

              public void onViewDetachedFromWindow(View v) {
                direction[0] = 0;
                handler.removeCallbacksAndMessages(null);
              }
            });
  }
}
