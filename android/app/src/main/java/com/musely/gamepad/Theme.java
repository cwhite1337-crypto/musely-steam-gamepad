package com.musely.gamepad;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Colour themes. Game themes are fan-made colour palettes with an original pixel sprite in a
 * similar spirit. They use no official logos, characters, fonts or artwork.
 */
final class Theme {
    static final String DEFAULT_ID = "steam";
    static List<Theme> ALL = Collections.emptyList();

    final String id;
    final String name;
    final String group;
    final int bgDeep;
    final int bg;
    final int card;
    final int accent;
    final int text;
    final int[] spriteColors;
    final String[] sprite;
    final int order;
    final String iconsAsset;
    final java.io.File iconsFile;

    private Theme(String id, String name, String group, int bgDeep, int bg, int card, int accent,
            int text, int[] spriteColors, String[] sprite, int order, String iconsAsset,
            java.io.File iconsFile) {
        this.id = id;
        this.name = name;
        this.group = group;
        this.bgDeep = bgDeep;
        this.bg = bg;
        this.card = card;
        this.accent = accent;
        this.text = text;
        this.spriteColors = spriteColors;
        this.sprite = sprite;
        this.order = order;
        this.iconsAsset = iconsAsset;
        this.iconsFile = iconsFile;
    }

    int cardPressed() {
        return mix(card, accent, 0.18f);
    }

    int activeTab() {
        return mix(card, accent, 0.45f);
    }

    int muted() {
        return mix(text, bg, 0.42f);
    }

    static int mix(int from, int to, float amount) {
        return Color.rgb(
                Math.round(Color.red(from) + (Color.red(to) - Color.red(from)) * amount),
                Math.round(Color.green(from) + (Color.green(to) - Color.green(from)) * amount),
                Math.round(Color.blue(from) + (Color.blue(to) - Color.blue(from)) * amount));
    }

    static Theme byId(String id) {
        for (Theme theme : ALL) {
            if (theme.id.equals(id)) {
                return theme;
            }
        }
        return ALL.get(0);
    }

    /** Loads built-in themes from assets/themes and community test themes from app storage. */
    static synchronized void init(android.content.Context context) {
        List<Theme> list = new ArrayList<>();
        try {
            String[] dirs = context.getAssets().list("themes");
            for (String dir : dirs == null ? new String[0] : dirs) {
                Theme theme = parse(readAsset(context, "themes/" + dir + "/theme.json"),
                        "themes/" + dir + "/icons.txt", null);
                if (theme != null) {
                    list.add(theme);
                }
            }
        } catch (java.io.IOException ignored) {
            // Falls through to the built-in fallback below.
        }
        // Drop-in themes: <app files>/themes/<id>/theme.json (+ icons.txt) for testing on a phone.
        java.io.File root = context.getExternalFilesDir("themes");
        java.io.File[] folders = root == null ? null : root.listFiles();
        if (folders != null) {
            for (java.io.File folder : folders) {
                java.io.File json = new java.io.File(folder, "theme.json");
                try (java.io.InputStream in = new java.io.FileInputStream(json)) {
                    Theme theme = parse(readAll(in), null, new java.io.File(folder, "icons.txt"));
                    if (theme != null) {
                        list.removeIf(existing -> existing.id.equals(theme.id));
                        list.add(theme);
                    }
                } catch (java.io.IOException | RuntimeException ignored) {
                    // A broken drop-in theme is skipped, never fatal.
                }
            }
        }
        if (list.isEmpty()) {
            list.add(new Theme("steam", "Steam Blue", "COLORS", c(0x171A21), c(0x1B2838),
                    c(0x223144), c(0x66C0F4), c(0xC7D5E0), null, null, 0, null, null));
        }
        Collections.sort(list, (x, y) -> {
            int byGroup = Integer.compare(x.group.equals("COLORS") ? 0 : 1,
                    y.group.equals("COLORS") ? 0 : 1);
            if (byGroup != 0) {
                return byGroup;
            }
            return x.order != y.order ? Integer.compare(x.order, y.order)
                    : x.name.compareToIgnoreCase(y.name);
        });
        ALL = Collections.unmodifiableList(list);
    }

    private static int c(int rgb) {
        return 0xFF000000 | rgb;
    }

    private static String readAsset(android.content.Context context, String path)
            throws java.io.IOException {
        try (java.io.InputStream in = context.getAssets().open(path)) {
            return readAll(in);
        }
    }

    private static String readAll(java.io.InputStream in) throws java.io.IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        for (int n; (n = in.read(buffer)) > 0; ) {
            out.write(buffer, 0, n);
        }
        return out.toString("UTF-8");
    }

    private static int hex(String value) {
        return c(Integer.parseInt(value.replace("#", ""), 16));
    }

    /** Parses theme.json; returns null when the theme is malformed. */
    private static Theme parse(String json, String iconsAsset, java.io.File iconsFile) {
        try {
            org.json.JSONObject o = new org.json.JSONObject(json);
            org.json.JSONObject col = o.getJSONObject("colors");
            String id = o.getString("id");
            if (!id.matches("[a-z0-9-]{1,32}")) {
                return null;
            }
            int[] spriteColors = null;
            String[] art = null;
            org.json.JSONObject sprite = o.optJSONObject("sprite");
            if (sprite != null) {
                org.json.JSONArray cs = sprite.getJSONArray("colors");
                org.json.JSONArray rows = sprite.getJSONArray("art");
                spriteColors = new int[cs.length()];
                for (int i = 0; i < spriteColors.length; i++) {
                    spriteColors[i] = hex(cs.getString(i));
                }
                art = new String[rows.length()];
                for (int i = 0; i < art.length; i++) {
                    art[i] = rows.getString(i);
                }
                if (spriteColors.length != 4 || art.length == 0) {
                    return null;
                }
            }
            return new Theme(id, o.getString("name"),
                    sprite == null ? "COLORS" : "GAMES",
                    hex(col.getString("bgDeep")), hex(col.getString("bg")),
                    hex(col.getString("card")), hex(col.getString("accent")),
                    hex(col.getString("text")), spriteColors, art, o.optInt("order", 1000),
                    iconsAsset, iconsFile);
        } catch (org.json.JSONException | NumberFormatException bad) {
            return null;
        }
    }

    /** Draws the theme sprite, optionally tiled across the whole drawable as a faint watermark. */
    static final class SpriteDrawable extends Drawable {
        private final Theme theme;
        private final int cell;
        private final int alpha;
        private final boolean tiled;
        private final Paint paint = new Paint();

        SpriteDrawable(Theme theme, int cell, int alpha, boolean tiled) {
            this.theme = theme;
            this.cell = cell;
            this.alpha = alpha;
            this.tiled = tiled;
        }

        @Override
        public void draw(Canvas canvas) {
            if (theme.sprite == null) {
                return;
            }
            int size = theme.sprite.length * cell;
            if (!tiled) {
                drawOne(canvas, getBounds().left + (getBounds().width() - size) / 2,
                        getBounds().top + (getBounds().height() - size) / 2);
                return;
            }
            int step = size * 3;
            int row = 0;
            for (int y = getBounds().top; y < getBounds().bottom; y += step, row++) {
                int offset = row % 2 == 0 ? 0 : step / 2;
                for (int x = getBounds().left + offset; x < getBounds().right; x += step) {
                    drawOne(canvas, x, y);
                }
            }
        }

        private void drawOne(Canvas canvas, int left, int top) {
            for (int y = 0; y < theme.sprite.length; y++) {
                String line = theme.sprite[y];
                for (int x = 0; x < line.length(); x++) {
                    char slot = line.charAt(x);
                    if (slot < '1' || slot > '4') {
                        continue;
                    }
                    paint.setColor(theme.spriteColors[slot - '1']);
                    paint.setAlpha(alpha);
                    canvas.drawRect(left + x * cell, top + y * cell,
                            left + (x + 1) * cell, top + (y + 1) * cell, paint);
                }
            }
        }

        @Override
        public void setAlpha(int value) {
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    /** Loads the per-theme icon sprites from themes/<id>/icons.txt ("@name" then rows). */
    static java.util.Map<String, String[]> loadIcons(android.content.Context context, Theme theme) {
        java.util.Map<String, String[]> icons = new java.util.HashMap<>();
        if (theme == null || theme.sprite == null) {
            return icons;
        }
        try (java.io.BufferedReader reader = new java.io.BufferedReader(
                new java.io.InputStreamReader(theme.iconsFile != null
                        ? new java.io.FileInputStream(theme.iconsFile)
                        : context.getAssets().open(theme.iconsAsset), "UTF-8"))) {
            String name = null;
            List<String> rows = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                line = line.trim();
                if (line.startsWith("@") || line.isEmpty() || line.startsWith("#")) {
                    if (name != null && !rows.isEmpty()) {
                        icons.put(name, rows.toArray(new String[0]));
                        rows.clear();
                    }
                    name = line.startsWith("@") ? line.substring(1) : null;
                } else if (name != null) {
                    rows.add(line);
                }
            }
            if (name != null && !rows.isEmpty()) {
                icons.put(name, rows.toArray(new String[0]));
            }
        } catch (java.io.IOException missing) {
            // A theme without an icon file keeps the standard line icons.
        }
        return icons;
    }

    /** Draws one icon sprite scaled to whole pixels and centred in its bounds. */
    static final class IconDrawable extends Drawable {
        private final String[] rows;
        private final int[] palette = new int[9];
        private final Paint paint = new Paint();
        private int alpha = 255;

        IconDrawable(Theme theme, String[] rows) {
            this.rows = rows;
            paint.setAntiAlias(false);
            System.arraycopy(theme.spriteColors, 0, palette, 0, 4);
            palette[4] = mix(palette[0], Color.WHITE, 0.38f);
            palette[5] = mix(palette[0], Color.BLACK, 0.35f);
            palette[6] = mix(palette[1], Color.WHITE, 0.38f);
            palette[7] = mix(palette[1], Color.BLACK, 0.35f);
            palette[8] = Color.rgb(245, 250, 235);
        }

        @Override
        public void draw(Canvas canvas) {
            int cols = 0;
            for (String row : rows) {
                cols = Math.max(cols, row.length());
            }
            int cell = Math.max(1, Math.min(getBounds().width() / cols,
                    getBounds().height() / rows.length));
            int left = getBounds().left + (getBounds().width() - cols * cell) / 2;
            int top = getBounds().top + (getBounds().height() - rows.length * cell) / 2;
            for (int y = 0; y < rows.length; y++) {
                for (int x = 0; x < rows[y].length(); x++) {
                    char slot = rows[y].charAt(x);
                    if (slot < '1' || slot > '9') {
                        continue;
                    }
                    paint.setColor(palette[slot - '1']);
                    paint.setAlpha(alpha);
                    canvas.drawRect(left + x * cell, top + y * cell,
                            left + (x + 1) * cell, top + (y + 1) * cell, paint);
                }
            }
        }

        @Override
        public int getIntrinsicWidth() {
            return -1;
        }

        @Override
        public void setTint(int color) {
            alpha = color == Color.WHITE ? 255 : 130;
            invalidateSelf();
        }

        @Override
        public void setAlpha(int value) {
            alpha = value;
        }

        @Override
        public void setColorFilter(ColorFilter filter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }
}
