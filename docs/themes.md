# Make a Musely theme

A theme is a small folder of plain text files: a colour palette, an optional 10×10 pixel sprite, and
an optional set of 24×24 pixel icons for the tabs and gameplay buttons. You do not need to know Java
or Android. You need Python 3 and a text editor. Pillow (`pip install pillow`) is only needed for
previews.

## 1. Get the code and scaffold a theme

```bash
git clone https://github.com/cwhite1337-crypto/musely-steam-gamepad
cd musely-steam-gamepad
python3 tools/theme_kit.py new my-theme "My Theme"
```

This creates `android/app/src/main/assets/themes/my-theme/` with:

| File | Required | What it is |
|---|---|---|
| `theme.json` | yes | Name, colours and the sprite |
| `icons.txt` | no | 24×24 pixel icons for tabs and buttons (generated from your palette to start with) |

Use `--colors-only` for a plain colour theme with no sprite or icons.

## 2. Edit `theme.json`

```json
{
  "id": "my-theme",
  "name": "My Theme",
  "order": 1000,
  "colors": {
    "bgDeep": "#101418",
    "bg": "#18202A",
    "card": "#243040",
    "accent": "#4DA3FF",
    "text": "#E6ECF2"
  },
  "sprite": {
    "colors": ["#4DA3FF", "#FFC83D", "#FFFFFF", "#101418"],
    "art": ["..111111..", "...", "(10 rows of 10 characters)"]
  }
}
```

- `id`: lowercase letters, digits and `-`, up to 32 characters. Must match the folder name.
- `name`: shown in Options > Theme, up to 24 characters.
- `colors`: `bgDeep` is the top bar and footer, `bg` the page, `card` the buttons and cards, `accent`
  the highlights and active states, `text` the main text. Dark themes look best when
  `bgDeep` < `bg` < `card` in brightness.
- `sprite.colors`: four colours, used as slots `1` to `4` in the art.
- `sprite.art`: exactly 10 rows of 10 characters. `.` is transparent, `1`–`4` pick a sprite colour.
  The sprite is the swatch in the theme picker and the faint background pattern.
- Themes with a `sprite` are listed under **Game inspired**, the rest under **Colours**. `order`
  sorts within the list (lower first, ties by name).

## 3. Icons (optional, recommended for game themes)

```bash
python3 tools/theme_kit.py icons my-theme
```

writes a starter `icons.txt` using your sprite colours. Open it and redraw any icon by hand to make
it yours. Each icon is `@name` followed by 24 rows of 24 characters:

- `.` transparent
- `1`–`4` your four sprite colours
- `5` / `6` light / dark of colour 1, `7` / `8` light / dark of colour 2 (for bevels and shading)
- `9` near-white highlight

Icon names: `house`, `gamepad`, `users`, `notebook`, `activity`, `keyboard`, `layers`, `camera`,
`book`, `rewind`, `gauge`, `smartphone`. Any you leave out keep the normal line icon.
Tip: a 1-pixel dark outline (colour `4`) keeps icons readable on any background.

## 4. Check and preview

```bash
python3 tools/theme_kit.py check my-theme     # validates everything; the PR check runs this too
python3 tools/theme_kit.py preview my-theme   # writes /tmp/my-theme_preview.png
```

`check` fails on bad JSON, wrong sprite or icon sizes, unknown characters, unreadable text
(contrast under 4.5:1) and accents that vanish into the background (under 3:1).

## 5. Try it on your phone (no build needed)

Connect the phone with USB debugging on, then:

```bash
python3 tools/theme_kit.py push my-theme
```

Fully close and reopen Musely, then choose it in **Options > Theme**. Under the hood this copies the
files to `Android/data/com.musely.gamepad/files/themes/my-theme/` on the phone, so you can also put
them there yourself. A broken drop-in theme is skipped, never a crash. To remove it, delete that
folder.

## 6. Submit it

1. Fork the repo and create a branch.
2. Commit **only** your `themes/<id>/` folder (`theme.json`, `icons.txt`, optionally a `README.md`
   with credits and a `preview.png`).
3. Open a pull request and pick the **theme** template. CI runs `theme_kit.py check` for you.

### Rules for submissions

- **Original art only.** Game-inspired is welcome: colours, moods and simple shapes. Do not trace or
  copy official logos, characters, key art, icons or fonts, and do not imply a theme is official.
  Names like "Halo" are fine as "inspired by" labels; "Official Halo Theme" is not.
- You must have made the art yourself or have the right to share it, and you agree to license it
  under the repo's Apache-2.0 license.
- Nothing offensive, and no personal data.
- Keep it readable: the checker's contrast limits exist for a reason.
- One theme per pull request keeps review quick.

Maintainers may ask for changes to a theme, or decline one that copies someone else's artwork.
