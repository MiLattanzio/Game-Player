package it.gameplayer;

import android.app.AlertDialog;
import android.content.Context;
import java.io.IOException;
import java.util.*;
import org.json.*;

final class KeyboardKeys {
  static final String[] GROUPS = {
    "letters", "digits", "function", "navigation", "modifiers", "punctuation", "numpad"
  };
  static final int[] LABELS = {
    R.string.keys_letters, R.string.keys_digits, R.string.keys_function,
    R.string.keys_navigation, R.string.keys_modifiers, R.string.keys_punctuation,
    R.string.keys_numpad
  };

  static final class Key {
    final int code;
    final String group, label;

    Key(JSONObject value) throws JSONException {
      code = value.getInt("keyCode");
      group = value.getString("group");
      label = value.getString("label");
    }

    String action() {
      return "key:" + code;
    }
  }

  final List<Key> keys = new ArrayList<>();

  KeyboardKeys(Context context) {
    try {
      JSONArray values = new JSONArray(Io.text(context.getAssets().open("keyboard.json")));
      for (int i = 0; i < values.length(); i++) keys.add(new Key(values.getJSONObject(i)));
    } catch (IOException | JSONException e) {
      throw new IllegalStateException("Invalid keyboard catalog", e);
    }
  }

  String label(Context context, String action) {
    for (int i = 0; i < InputMapping.ACTIONS.length; i++)
      if (InputMapping.ACTIONS[i].equals(action)) return context.getString(InputMapping.LABELS[i]);
    for (Key key : keys) if (key.action().equals(action)) return key.label;
    return context.getString(R.string.mapping_labels_12);
  }

  void chooseAction(Context context, String title, int group, String current,
      Runnable back, java.util.function.Consumer<String> select) {
    List<String> actions = new ArrayList<>();
    if (group == 0) {
      actions.addAll(Arrays.asList(InputMapping.ACTIONS));
      if (current == null) actions.remove("none");
    } else
      for (Key key : keys)
        if (key.group.equals(KeyboardKeys.GROUPS[group - 1])) actions.add(key.action());
    String[] labels =
        actions.stream().map(action -> label(context, action)).toArray(String[]::new);
    AlertDialog dialog =
        new PadDialog.Builder(context)
            .setTitle(
                title
                    + " · "
                    + context.getString(
                        group == 0 ? R.string.keys_actions : KeyboardKeys.LABELS[group - 1]))
            .setSingleChoiceItems(
                labels,
                actions.indexOf(current),
                (d, index) -> {
                  d.dismiss();
                  select.accept(actions.get(index));
                })
            .setNegativeButton(R.string.back, (d, w) -> back.run())
            .create();
    dialog.setOnCancelListener(d -> back.run());
    dialog.show();
  }
}
