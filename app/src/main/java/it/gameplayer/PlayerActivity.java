package it.gameplayer;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import org.json.JSONObject;

public final class PlayerActivity extends ControllerActivity {
  private Game game;
  private WebView web;
  private FrameLayout root, touch;
  private InputMapping mapping;
  private boolean menuOpen, loaded;
  private final Map<String, Integer> held = new HashMap<>();
  private final Handler handler = new Handler(Looper.getMainLooper());
  private long lastPanelNav;
  private boolean panel;
  private TextView cursor;
  private float cursorX = -1, cursorY = -1, mouseX, mouseY;
  private long pointerDown;
  private final Runnable movePointer =
      new Runnable() {
        public void run() {
          if (web == null || menuOpen || panel || Math.abs(mouseX) + Math.abs(mouseY) < .01) return;
          if (cursorX < 0) {
            cursorX = web.getWidth() / 2f;
            cursorY = web.getHeight() / 2f;
          }
          cursorX =
              Math.max(
                  0,
                  Math.min(web.getWidth() - 1, cursorX + mouseX * Ui.dp(PlayerActivity.this, 9)));
          cursorY =
              Math.max(
                  0,
                  Math.min(web.getHeight() - 1, cursorY + mouseY * Ui.dp(PlayerActivity.this, 9)));
          if (cursor != null) {
            cursor.setVisibility(View.VISIBLE);
            cursor.setTranslationX(cursorX);
            cursor.setTranslationY(cursorY);
          }
          handler.postDelayed(this, 16);
        }
      };

  @Override
  public void onCreate(Bundle b) {
    super.onCreate(b);
    game = new Library(this).find(getIntent().getStringExtra("game"));
    if (game == null) {
      finish();
      return;
    }
    mapping = new InputMapping(this, game.id);
    getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
    getWindow().setDecorFitsSystemWindows(false);
    root = new FrameLayout(this);
    root.setBackgroundColor(android.graphics.Color.BLACK);
    setContentView(root);
    root.setOnApplyWindowInsetsListener((v, insets) -> {
      android.graphics.Insets edges =
          insets.getInsets(
              WindowInsets.Type.systemBars()
                  | WindowInsets.Type.displayCutout()
                  | WindowInsets.Type.ime());
      v.setPadding(edges.left, edges.top, edges.right, edges.bottom);
      return insets;
    });
    web = new WebView(this);
    web.setBackgroundColor(android.graphics.Color.BLACK);
    web.setFocusable(true);
    web.setFocusableInTouchMode(true);
    WebView.setWebContentsDebuggingEnabled(
        (getApplicationInfo().flags & android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0);
    root.addView(web, new FrameLayout.LayoutParams(-1, -1));
    WebSettings settings = web.getSettings();
    settings.setJavaScriptEnabled(true);
    settings.setDomStorageEnabled(true);
    settings.setMediaPlaybackRequiresUserGesture(false);
    settings.setAllowFileAccess(false);
    settings.setAllowContentAccess(false);
    settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
    settings.setSupportMultipleWindows(false);
    settings.setBuiltInZoomControls(false);
    SaveStore store = SaveStore.open(new File(getFilesDir(), "saves/" + game.id));
    web.addJavascriptInterface(new SaveBridge(this, store), "NativeSaves");
    web.addJavascriptInterface(new PlayerBridge(), "NativePlayer");
    if (getSharedPreferences("settings", 0).getBoolean("desktopCompatibility", false))
      web.addJavascriptInterface(new DesktopBridge(this, game, store), "NativeDesktop");
    GameWebClient client =
        new GameWebClient(this, game) {
          @Override
          public void onPageFinished(WebView view, String url) {
            focusGame();
          }

          @Override
          public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            rendererStopped(view);
            return true;
          }
        };
    web.setWebViewClient(client);
    web.setWebChromeClient(
        new WebChromeClient() {
          @Override
          public boolean onJsAlert(WebView view, String url, String message, JsResult result) {
            new PadDialog.Builder(PlayerActivity.this)
                .setTitle(game.title)
                .setMessage(message)
                .setPositiveButton("OK", (d, w) -> result.confirm())
                .setOnCancelListener(d -> result.cancel())
                .show();
            return true;
          }

          @Override
          public boolean onConsoleMessage(ConsoleMessage message) {
            if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR)
              android.util.Log.e(
                  "GamePlayer",
                  message.message() + " @" + message.sourceId() + ":" + message.lineNumber());
            return true;
          }
        });
    applySettings();
    TextView loading = Ui.text(this, getString(R.string.opening_game, game.title), 18, Ui.TEXT);
    loading.setGravity(Gravity.CENTER);
    root.addView(loading, new FrameLayout.LayoutParams(-1, -1));
    new Thread(
            () -> {
              try {
                DocumentTree tree = new DocumentTree(getContentResolver(), game.tree);
                if (tree.resolve(game.folder, game.entry) == null)
                  throw new java.io.IOException(getString(R.string.game_unavailable));
                GameFiles.verifyStartup(
                    this, tree, game.folder, game.entry, tree.read(game.folder, game.entry));
                client.preparePlugins();
                SaveImport.fromGame(this, game, store);
                runOnUiThread(() -> {
                  if (isDestroyed()) return;
                  root.removeView(loading);
                  web.loadUrl(client.url());
                  loaded = true;
                  buildTouch();
                });
              } catch (Exception e) {
                runOnUiThread(() -> {
                  if (!isDestroyed())
                    new PadDialog.Builder(this)
                        .setTitle(getString(R.string.open_failed))
                        .setMessage(Ui.message(PlayerActivity.this, e))
                        .setPositiveButton(getString(R.string.return_library), (d, w) -> finish())
                        .setOnCancelListener(d -> finish())
                        .show();
                });
              }
            },
            "game-loader")
        .start();
    root.requestApplyInsets();
  }

  private void applySettings() {
    String orientation = getSharedPreferences("settings", 0).getString("orientation", "Automatico");
    setRequestedOrientation(
        orientation.equals("Orizzontale")
            ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            : orientation.equals("Verticale")
                ? ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_FULL_SENSOR);
  }

  private void rendererStopped(WebView failed) {
    if (failed != web) return;
    handler.removeCallbacksAndMessages(null);
    held.clear();
    web = null;
    loaded = false;
    root.removeView(failed);
    failed.destroy();
    if (touch != null) root.removeView(touch);
    new PadDialog.Builder(this)
        .setTitle(getString(R.string.web_crashed))
        .setMessage(getString(R.string.web_crashed_body))
        .setPositiveButton(
            getString(R.string.reopen),
            (d, w) -> {
              startActivity(new Intent(this, PlayerActivity.class).putExtra("game", game.id));
              finish();
            })
        .setNegativeButton(getString(R.string.library), (d, w) -> finish())
        .setOnCancelListener(d -> finish())
        .show();
  }

  private void js(String script) {
    if (web != null) web.evaluateJavascript(script, null);
  }

  private void focusGame() {
    if (web != null && loaded && !menuOpen && hasWindowFocus() && !isFinishing())
      web.requestFocus();
  }

  @Override
  public void onWindowFocusChanged(boolean focused) {
    super.onWindowFocusChanged(focused);
    if (focused) focusGame();
  }

  private void send(String source, int code, boolean down) {
    if (down) {
      if (held.containsKey(source)) return;
      held.put(source, code);
    } else {
      Integer old = held.remove(source);
      if (old == null) return;
      code = old;
    }
    js(
        "window.GamePlayer&&GamePlayer.key("
            + JSONObject.quote(source)
            + ","
            + code
            + ","
            + down
            + ")");
  }

  private void release() {
    if (held.containsValue(0) && web != null) {
      MotionEvent cancel =
          MotionEvent.obtain(
              pointerDown,
              SystemClock.uptimeMillis(),
              MotionEvent.ACTION_CANCEL,
              cursorX,
              cursorY,
              0);
      web.dispatchTouchEvent(cancel);
      cancel.recycle();
    }
    handler.removeCallbacks(movePointer);
    mouseX = mouseY = 0;
    held.clear();
    js("window.GamePlayer&&GamePlayer.release()");
  }

  private void action(String source, String action, boolean down) {
    if (web == null) return;
    if (action.equals("overlay")) {
      if (down) showMenu();
      return;
    }
    if (action.equals("click")) {
      if (cursorX < 0) {
        cursorX = web.getWidth() / 2f;
        cursorY = web.getHeight() / 2f;
      }
      if (down) {
        held.put(source, 0);
        pointerDown = SystemClock.uptimeMillis();
      } else held.remove(source);
      MotionEvent event =
          MotionEvent.obtain(
              pointerDown,
              SystemClock.uptimeMillis(),
              down ? MotionEvent.ACTION_DOWN : MotionEvent.ACTION_UP,
              cursorX,
              cursorY,
              0);
      web.dispatchTouchEvent(event);
      event.recycle();
      return;
    }
    send(source, InputMapping.webKey(action), down);
  }

  private void buildTouch() {
    if (touch != null) root.removeView(touch);
    touch = new FrameLayout(this);
    touch.setFocusable(false);
    touch.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
    root.addView(touch, new FrameLayout.LayoutParams(-1, -1));
    if (panel) touch.setVisibility(View.GONE);
    cursor = Ui.text(this, "＋", 22, Ui.GREEN);
    cursor.setVisibility(View.GONE);
    touch.addView(cursor, new FrameLayout.LayoutParams(Ui.dp(this, 30), Ui.dp(this, 30)));
    String mode = getSharedPreferences("settings", 0).getString("touch", "Automatici");
    boolean showPad = !mode.equals("Nascosti") && !(mode.equals("Automatici") && connected());
    TouchControls controls =
        new TouchControls(this, new TouchLayout(this, game.id, null), mapping, showPad, false);
    for (TouchLayout.Slot slot : controls.slots()) {
      Button button = controls.button(slot);
      if (slot == TouchLayout.Slot.MENU) button.setOnClickListener(v -> showMenu());
      else bindTouch(button, slot);
    }
    touch.addView(controls, new FrameLayout.LayoutParams(-1, -1));
    handler.post(this::focusGame);
  }

  private void bindTouch(Button button, TouchLayout.Slot slot) {
    String source = "touch:" + slot.id;
    String mapped = slot.action(mapping);
    boolean[] fromTouch = {false};
    button.setOnClickListener(v -> {
      if (!fromTouch[0]) {
        action(source, mapped, true);
        action(source, mapped, false);
      }
    });
    button.setOnTouchListener((v, e) -> {
      if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
        action(source, mapped, true);
        v.setPressed(true);
        return true;
      }
      if (e.getActionMasked() == MotionEvent.ACTION_UP
          || e.getActionMasked() == MotionEvent.ACTION_CANCEL) {
        action(source, mapped, false);
        v.setPressed(false);
        if (e.getActionMasked() == MotionEvent.ACTION_UP) {
          fromTouch[0] = true;
          v.performClick();
          fromTouch[0] = false;
        }
        return true;
      }
      return true;
    });
  }

  private void showMenu() {
    if (menuOpen || !loaded) return;
    release();
    panel = false;
    js("window.PlayerTools&&PlayerTools.close();window.GamePlayer&&GamePlayer.pause(true)");
    menuOpen = true;
    String[] options = {
      getString(R.string.resume),
      "Cheat editor",
      getString(R.string.saves),
      getString(R.string.game_controls),
      getString(R.string.return_library),
      getString(R.string.game_plugins),
      getString(R.string.restart_game)
    };
    AlertDialog dialog =
        new PadDialog.Builder(this)
            .setCustomTitle(Ui.gameHeading(this, game))
            .setItems(
                options,
                (d, n) -> {
                  if (n == 1) {
                    panel = true;
                    touch.setVisibility(View.GONE);
                    js("PlayerTools.openCheats()");
                  }
                  if (n == 2)
                    startActivity(new Intent(this, EditorActivity.class).putExtra("game", game.id));
                  if (n == 3)
                    startActivity(
                        new Intent(this, SettingsActivity.class).putExtra("game", game.id));
                  if (n == 4) finish();
                  if (n == 5)
                    startActivity(
                        new Intent(this, PluginsActivity.class).putExtra("game", game.id));
                  if (n == 6)
                    new PadDialog.Builder(this)
                        .setTitle(getString(R.string.restart_confirm))
                        .setMessage(getString(R.string.restart_body))
                        .setPositiveButton(
                            getString(R.string.restart),
                            (x, y) -> {
                              startActivity(
                                  new Intent(this, PlayerActivity.class).putExtra("game", game.id));
                              finish();
                            })
                        .setNegativeButton(getString(R.string.cancel), null)
                        .show();
                })
            .setNegativeButton(getString(R.string.close), null)
            .create();
    dialog.setOnDismissListener(d -> {
      menuOpen = false;
      if (!panel) js("window.GamePlayer&&GamePlayer.pause(false)");
      focusGame();
    });
    dialog.show();
  }

  @Override
  public boolean dispatchKeyEvent(KeyEvent e) {
    if (web != null && !menuOpen && controller(e)) {
      String action = mapping.action(e.getKeyCode());
      if (panel) {
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
          int physical = e.getKeyCode();
          int key =
              physical == 96
                  ? 13
                  : physical == 97
                      ? 27
                      : physical == 19
                          ? 38
                          : physical == 20 ? 40 : physical == 21 ? 37 : physical == 22 ? 39 : 0;
          js("GamePlayer.panel?GamePlayer.nav(" + key + "):null");
          if (physical == 108 || physical == 109) showMenu();
        }
        return true;
      }
      if (e.getRepeatCount() == 0)
        action(
            "key:" + e.getDeviceId() + ":" + e.getKeyCode(),
            action,
            e.getAction() == KeyEvent.ACTION_DOWN);
      return true;
    }
    return super.dispatchKeyEvent(e);
  }

  @Override
  public boolean dispatchGenericMotionEvent(MotionEvent e) {
    if (web != null
        && !menuOpen
        && e.isFromSource(InputDevice.SOURCE_JOYSTICK)
        && e.getAction() == MotionEvent.ACTION_MOVE) {
      float dz = mapping.deadzone() / 100f;
      float x = e.getAxisValue(MotionEvent.AXIS_X),
          y = e.getAxisValue(MotionEvent.AXIS_Y),
          hx = e.getAxisValue(MotionEvent.AXIS_HAT_X),
          hy = e.getAxisValue(MotionEvent.AXIS_HAT_Y);
      mouseX = e.getAxisValue(MotionEvent.AXIS_Z);
      mouseY = e.getAxisValue(MotionEvent.AXIS_RZ);
      if (Math.abs(mouseX) < dz) mouseX = 0;
      if (Math.abs(mouseY) < dz) mouseY = 0;
      boolean rightButtons = mapping.rightStick().equals("Pulsanti rimappabili");
      if (rightButtons && !panel) {
        axis(e, "rx-", 1007, mouseX < -dz);
        axis(e, "rx+", 1008, mouseX > dz);
        axis(e, "ry-", 1005, mouseY < -dz);
        axis(e, "ry+", 1006, mouseY > dz);
        mouseX = mouseY = 0;
      }
      handler.removeCallbacks(movePointer);
      handler.post(movePointer);
      if (panel) {
        long now = SystemClock.uptimeMillis();
        if (now - lastPanelNav > 180) {
          int k =
              (hx < -.5 || x < -dz)
                  ? 37
                  : (hx > .5 || x > dz)
                      ? 39
                      : (hy < -.5 || y < -dz) ? 38 : (hy > .5 || y > dz) ? 40 : 0;
          if (k != 0) {
            js("GamePlayer.nav(" + k + ")");
            lastPanelNav = now;
          }
        }
        return true;
      }
      axis(e, "lx-", 1003, x < -dz);
      axis(e, "lx+", 1004, x > dz);
      axis(e, "ly-", 1001, y < -dz);
      axis(e, "ly+", 1002, y > dz);
      axis(e, "hx-", 21, hx < -.5);
      axis(e, "hx+", 22, hx > .5);
      axis(e, "hy-", 19, hy < -.5);
      axis(e, "hy+", 20, hy > .5);
      axis(
          e,
          "lt",
          104,
          Math.max(
                  e.getAxisValue(MotionEvent.AXIS_LTRIGGER), e.getAxisValue(MotionEvent.AXIS_BRAKE))
              > .5);
      axis(
          e,
          "rt",
          105,
          Math.max(e.getAxisValue(MotionEvent.AXIS_RTRIGGER), e.getAxisValue(MotionEvent.AXIS_GAS))
              > .5);
      return true;
    }
    return super.dispatchGenericMotionEvent(e);
  }

  private void axis(MotionEvent e, String name, int code, boolean down) {
    String source = "axis:" + e.getDeviceId() + ":" + name;
    if (down != held.containsKey(source)) action(source, mapping.action(code), down);
  }

  public final class PlayerBridge {
    @JavascriptInterface
    public String readCheatLocks() {
      return getSharedPreferences("cheat_locks", MODE_PRIVATE).getString(game.id, "[]");
    }

    @JavascriptInterface
    public boolean saveCheatLocks(String json) {
      if (json == null || json.length() > 262144) return false;
      SharedPreferences.Editor editor = getSharedPreferences("cheat_locks", MODE_PRIVATE).edit();
      if ("[]".equals(json)) editor.remove(game.id);
      else editor.putString(game.id, json);
      editor.apply();
      return true;
    }

    @JavascriptInterface
    public void panelOpened() {
      runOnUiThread(() -> {
        if (web == null || menuOpen || isFinishing()) return;
        panel = true;
        release();
        if (touch != null) touch.setVisibility(View.GONE);
        focusGame();
      });
    }

    @JavascriptInterface
    public void panelClosed() {
      runOnUiThread(() -> {
        panel = false;
        WindowInsetsController insets = getWindow().getInsetsController();
        if (insets != null) insets.hide(WindowInsets.Type.ime());
        release();
        if (touch != null) touch.setVisibility(View.VISIBLE);
      });
    }
  }

  @Override
  protected void devicesChanged() {
    release();
    if (loaded) buildTouch();
  }

  @Override
  public void onConfigurationChanged(Configuration c) {
    super.onConfigurationChanged(c);
    release();
    if (loaded) buildTouch();
  }

  @Override
  protected void onPause() {
    release();
    js("window.GamePlayer&&GamePlayer.pause(true)");
    if (web != null) web.onPause();
    super.onPause();
  }

  @Override
  protected void onResume() {
    super.onResume();
    WindowInsetsController insets = getWindow().getInsetsController();
    if (insets != null) {
      insets.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
      insets.hide(WindowInsets.Type.systemBars());
    }
    if (web != null) {
      web.onResume();
      applySettings();
      if (!menuOpen && !panel) js("window.GamePlayer&&GamePlayer.pause(false)");
      if (loaded) buildTouch();
    }
  }

  @Override
  protected void handleBack() {
    showMenu();
  }

  @Override
  protected void onDestroy() {
    handler.removeCallbacksAndMessages(null);
    if (web != null) {
      web.removeJavascriptInterface("NativeSaves");
      web.removeJavascriptInterface("NativePlayer");
      web.removeJavascriptInterface("NativeDesktop");
      web.stopLoading();
      web.destroy();
    }
    super.onDestroy();
  }
}
