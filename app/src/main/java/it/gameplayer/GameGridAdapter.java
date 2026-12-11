package it.gameplayer;

import android.app.Activity;
import android.graphics.*;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.LruCache;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

final class GameGridAdapter extends BaseAdapter {
  private final Activity activity;
  private final ExecutorService images = Executors.newFixedThreadPool(2);
  private final LruCache<String, Bitmap> cache =
      new LruCache<String, Bitmap>(12 * 1024 * 1024) {
        @Override
        protected int sizeOf(String key, Bitmap value) {
          return value.getByteCount();
        }
      };
  private final Set<String> pending = new HashSet<>();
  private final Set<String> failed = new HashSet<>();
  final List<Game> games = new ArrayList<>();
  LibraryOrder order = LibraryOrder.TITLE_ASC;
  int selected = 0;
  boolean active;

  GameGridAdapter(Activity activity) {
    this.activity = activity;
  }

  @Override
  public int getCount() {
    return games.size();
  }

  @Override
  public Game getItem(int position) {
    return games.get(position);
  }

  @Override
  public long getItemId(int position) {
    return position;
  }

  private StateListDrawable background(MenuTheme theme) {
    StateListDrawable d = new StateListDrawable();
    d.addState(
        new int[] {android.R.attr.state_pressed},
        theme.shape(activity, theme.selected, theme.accent));
    d.addState(
        new int[] {android.R.attr.state_selected},
        theme.shape(activity, theme.selected, theme.accent));
    d.addState(new int[] {}, theme.shape(activity, theme.surface, 0));
    return d;
  }

  private static final class Holder {
    MenuTheme theme;
    ImageView image;
    TextView title, engine, date;
  }

  @Override
  public View getView(int position, View recycled, ViewGroup parent) {
    MenuTheme theme = MenuTheme.of(activity);
    Holder holder;
    if (recycled == null || ((Holder) recycled.getTag()).theme != theme) {
      LinearLayout card = theme == MenuTheme.AURORA ? Ui.column(activity) : Ui.row(activity);
      card.setBackground(background(theme));
      card.setPadding(
          Ui.dp(activity, 12), Ui.dp(activity, 10), Ui.dp(activity, 12), Ui.dp(activity, 10));
      card.setLayoutParams(new AbsListView.LayoutParams(-1, Ui.dp(activity, theme.cardHeight)));
      card.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
      holder = new Holder();
      holder.theme = theme;
      holder.image = new ImageView(activity);
      holder.image.setScaleType(
          theme == MenuTheme.AURORA
              ? ImageView.ScaleType.FIT_CENTER
              : ImageView.ScaleType.CENTER_CROP);
      if (theme == MenuTheme.AURORA) {
        holder.image.setBackground(theme.shape(activity, theme.bg, 0));
        holder.image.setClipToOutline(true);
      }
      card.addView(
          holder.image,
          new LinearLayout.LayoutParams(
              theme == MenuTheme.AURORA
                  ? -1
                  : Ui.dp(activity, theme == MenuTheme.CONSOLE ? 72 : 54),
              Ui.dp(
                  activity,
                  theme == MenuTheme.AURORA ? 86 : theme == MenuTheme.CONSOLE ? 72 : 54)));
      LinearLayout text = Ui.column(activity);
      LinearLayout.LayoutParams textParams =
          theme == MenuTheme.AURORA
              ? new LinearLayout.LayoutParams(-1, 0, 1)
              : new LinearLayout.LayoutParams(0, -2, 1);
      textParams.leftMargin = Ui.dp(activity, theme == MenuTheme.AURORA ? 0 : 12);
      textParams.topMargin = Ui.dp(activity, theme == MenuTheme.AURORA ? 8 : 0);
      card.addView(text, textParams);
      holder.title = Ui.text(activity, "", 15, Ui.TEXT);
      holder.title.setTypeface(null, Typeface.BOLD);
      holder.title.setMaxLines(2);
      holder.title.setEllipsize(TextUtils.TruncateAt.END);
      text.addView(holder.title);
      holder.engine = Ui.text(activity, "", 12, Ui.GREEN);
      holder.engine.setSingleLine();
      holder.engine.setEllipsize(TextUtils.TruncateAt.END);
      text.addView(holder.engine);
      holder.date = Ui.text(activity, "", 11, Ui.MUTED);
      holder.date.setSingleLine();
      holder.date.setEllipsize(TextUtils.TruncateAt.END);
      text.addView(holder.date);
      card.setTag(holder);
      recycled = card;
    } else holder = (Holder) recycled.getTag();
    Game game = getItem(position);
    holder.title.setText(game.title);
    holder.engine.setText((game.favorite ? "★  " : "") + Ui.engine(game));
    String detail = order.detail(activity, game);
    holder.date.setText(detail);
    holder.date.setVisibility(detail.isEmpty() ? View.GONE : View.VISIBLE);
    recycled.setContentDescription(
        game.title + ", " + Ui.engine(game) + (detail.isEmpty() ? "" : ", " + detail));
    recycled.setSelected(active && position == selected);
    Bitmap bitmap = cache.get(game.id);
    if (bitmap != null) holder.image.setImageBitmap(bitmap);
    else {
      holder.image.setImageResource(R.drawable.ic_launcher);
      if (!game.icon.isEmpty() && !failed.contains(game.id) && pending.add(game.id))
        loadImage(game);
    }
    return recycled;
  }

  private void loadImage(Game game) {
    images.execute(() -> {
      Bitmap bitmap = null;
      try {
        DocumentTree tree = new DocumentTree(activity.getContentResolver(), game.tree);
        DocumentTree.Entry entry = tree.resolve(game.folder, game.icon);
        if (entry != null) {
          byte[] data = Io.read(tree.open(entry.id), 8 * 1024 * 1024);
          BitmapFactory.Options size = new BitmapFactory.Options();
          size.inJustDecodeBounds = true;
          BitmapFactory.decodeByteArray(data, 0, data.length, size);
          size.inSampleSize = Math.max(1, Math.max(size.outWidth, size.outHeight) / 192);
          size.inJustDecodeBounds = false;
          bitmap = BitmapFactory.decodeByteArray(data, 0, data.length, size);
        }
      } catch (Exception ignored) {
      }
      Bitmap loaded = bitmap;
      activity.runOnUiThread(() -> {
        pending.remove(game.id);
        if (activity.isDestroyed()) return;
        if (loaded == null) failed.add(game.id);
        else cache.put(game.id, loaded);
        notifyDataSetChanged();
      });
    });
  }

  void close() {
    images.shutdownNow();
    cache.evictAll();
  }
}
