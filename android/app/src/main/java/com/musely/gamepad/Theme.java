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
    static final List<Theme> ALL;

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

    private Theme(String id, String name, String group, int bgDeep, int bg, int card, int accent,
            int text, int[] spriteColors, String[] sprite) {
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

    private static int c(int rgb) {
        return 0xFF000000 | rgb;
    }

    private static Theme color(String id, String name, int bgDeep, int bg, int card, int accent,
            int text) {
        return new Theme(id, name, "COLORS", c(bgDeep), c(bg), c(card), c(accent), c(text), null,
                null);
    }

    private static Theme game(String id, String name, int bgDeep, int bg, int card, int accent,
            int text, int[] sprite, String[] art) {
        int[] colors = new int[sprite.length];
        for (int i = 0; i < sprite.length; i++) {
            colors[i] = c(sprite[i]);
        }
        return new Theme(id, name, "GAMES", c(bgDeep), c(bg), c(card), c(accent), c(text), colors,
                art);
    }

    static {
        List<Theme> list = new ArrayList<>();
        list.add(color("steam", "Steam Blue", 0x171A21, 0x1B2838, 0x223144, 0x66C0F4, 0xC7D5E0));
        list.add(color("midnight", "Midnight", 0x000000, 0x0A0A0A, 0x161616, 0x5EA1FF, 0xE6E6E6));
        list.add(color("ember", "Ember", 0x1A1210, 0x241815, 0x33221D, 0xFF7A3D, 0xF1DED3));
        list.add(color("forest", "Forest", 0x0E1712, 0x14221A, 0x1E3326, 0x5FD38D, 0xD5E8DA));
        list.add(color("violet", "Violet", 0x14111F, 0x1C1830, 0x2A2445, 0xB084FF, 0xE2DCF5));

        // Sprite colour slots: 1, 2, 3 and 4 in the art strings below.
        list.add(game("halo", "Halo", 0x0C1418, 0x14232A, 0x1F3640, 0x9AD14B, 0xDCE8D0,
                new int[] {0x6F8F3A, 0xC9A227, 0xFFC83D, 0x2B3B22},
                new String[] {
                    "..111111..",
                    ".11111111.",
                    "1111111111",
                    "1133333311",
                    "1333333331",
                    "1333333331",
                    "1133333311",
                    ".11111111.",
                    ".14111141.",
                    "..44..44.."}));
        list.add(game("pokemon", "Pokémon", 0x141A2E, 0x1D2646, 0x2A3560, 0xFFCB05, 0xF0F2FA,
                new int[] {0xFFCB05, 0xE3350D, 0x3B5CA8, 0x2A2A2A},
                new String[] {
                    "......111.",
                    ".....111..",
                    "....111...",
                    "...111111.",
                    "......111.",
                    ".....111..",
                    "....11....",
                    "...11.....",
                    "..11......",
                    "..1......."}));
        list.add(game("creed", "Assassin's Creed", 0x0D0D0F, 0x17181C, 0x25262C, 0xE03A3E,
                0xEDEDED,
                new int[] {0xE8E8E8, 0xE03A3E, 0x9A9A9A, 0x1A1A1A},
                new String[] {
                    "...1111...",
                    "..111111..",
                    ".11111111.",
                    ".11444411.",
                    "1144444411",
                    "1144444411",
                    "1114444111",
                    "1111441111",
                    "1111221111",
                    ".11122111."}));
        list.add(game("witcher", "The Witcher", 0x101112, 0x1A1C1E, 0x2A2D30, 0xE0B040, 0xE4E4E0,
                new int[] {0xC8CDD2, 0xE0B040, 0x7C838A, 0x3A3E42},
                new String[] {
                    ".......11.",
                    "......11..",
                    ".....11...",
                    "....11....",
                    ".2.11.....",
                    "..211.....",
                    "...22.....",
                    "..2.22....",
                    ".2...2....",
                    "2........."}));
        list.add(game("gundam", "Gundam", 0x0E1424, 0x15203A, 0x20305A, 0x4A86FF, 0xE8EEFA,
                new int[] {0xF2F2F2, 0xE5323B, 0xF5C518, 0x4A86FF},
                new String[] {
                    "2........2",
                    ".2......2.",
                    "..2....2..",
                    "...2..2...",
                    "..111111..",
                    ".11111111.",
                    ".11433411.",
                    ".11111111.",
                    "..131131..",
                    "...1111..."}));
        list.add(game("fortnite", "Fortnite", 0x130A2A, 0x1C1140, 0x2B1C5E, 0xA66BFF, 0xF0E8FF,
                new int[] {0xA66BFF, 0x28D7FF, 0xFFE14A, 0x1C1140},
                new String[] {
                    "..222222..",
                    ".22222222.",
                    "2222222222",
                    "..........",
                    ".....3....",
                    ".....3....",
                    ".....3....",
                    ".....3....",
                    ".....3....",
                    "....333..."}));
        list.add(game("expedition", "Expedition 33", 0x0F1620, 0x18232F, 0x253445, 0xE8C77A,
                0xF0E6D2,
                new int[] {0xE8C77A, 0x6E8FB8, 0xF7EFE0, 0x2B3A4D},
                new String[] {
                    "....11....",
                    "..11111.1.",
                    ".1111111..",
                    "111333111.",
                    "113333311.",
                    "111333111.",
                    ".1111111..",
                    "..1111.1..",
                    "....22....",
                    "....22...."}));
        list.add(game("hyrule", "Hyrule", 0x0C171A, 0x12252A, 0x1D3A40, 0x4DD7E8, 0xE4F2F0,
                new int[] {0x4DD7E8, 0xE8D9A8, 0x9AF0F8, 0x16494F},
                new String[] {
                    "....11....",
                    "...1331...",
                    "..133331..",
                    ".13333331.",
                    "1333333331",
                    ".13333331.",
                    "..133331..",
                    "...1331...",
                    "....11....",
                    ".........."}));
        list.add(game("neon", "Neon City", 0x0A0A12, 0x12121E, 0x1E1E30, 0xFCEE0A, 0xF4F4F4,
                new int[] {0xFCEE0A, 0x00F0FF, 0xFF2A6D, 0x1E1E30},
                new String[] {
                    "..........",
                    ".......1..",
                    "..1....1..",
                    "..1.11.1.2",
                    ".11.11.1.2",
                    ".11.11.112",
                    ".11.11.112",
                    "311.11.112",
                    "311.11.112",
                    "3333333333"}));
        list.add(game("elden", "Elden Ring", 0x0A0907, 0x15120D, 0x241F16, 0xD8B25A, 0xE8DCC0,
                new int[] {0xD8B25A, 0x8A6E2F, 0xF3DC9A, 0x15120D},
                new String[] {
                    "...1111...",
                    "..113311..",
                    ".11....11.",
                    "11......11",
                    "13......31",
                    "13......31",
                    "11......11",
                    ".11....11.",
                    "..112211..",
                    "...1111..."}));
        list.add(game("blocks", "Blocks", 0x1A1410, 0x2A211A, 0x3B2F25, 0x5DBB3B, 0xEDE6DC,
                new int[] {0x5DBB3B, 0x8B5A2B, 0x8B8B8B, 0x3E7A25},
                new String[] {
                    "..444444..",
                    ".41111114.",
                    "4111111114",
                    "4444444444",
                    "4222222224",
                    "4222222224",
                    "4222332224",
                    "4222222224",
                    ".42222224.",
                    "..444444.."}));
        ALL = Collections.unmodifiableList(list);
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
}
