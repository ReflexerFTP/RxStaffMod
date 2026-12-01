# RxStaff UI fonts

Since 2.8.0 the interface uses **Nunito** (soft rounded sans) in three weights:
Regular 400, Medium 500 and SemiBold 650, instantiated from the variable font.
Latin, extended Latin and Russian/Ukrainian/Belarusian Cyrillic are covered:
299 glyphs from `charset.txt` (Nunito has no arrow glyphs ← ↑ → ↓).

## Sources and license

- Source: https://github.com/google/fonts/tree/main/ofl/nunito, file `Nunito[wght].ttf`
- License: SIL Open Font License 1.1; the license is packaged at
  `src/main/resources/META-INF/licenses/nunito-OFL.txt`.
- Atlas generator: https://github.com/Chlumsky/msdf-atlas-gen (1.3.0, `msdf-atlas-gen-1.3-win64.zip`).
- Build helper: fontTools 4.60.1 (variable font instancer + kerning export).

The font file itself is not redistributed; only the generated MTSDF textures and metrics are bundled.

## Regenerate

```powershell
python -m pip install fonttools==4.60.1
python tools/fonts/generate.py --font C:/path/to/Nunito[wght].ttf --generator C:/path/to/msdf-atlas-gen.exe
```

The script writes `rx-regular-v3`, `rx-medium-v3` and `rx-semibold-v3` (`.json` + `.png`) to
`src/main/resources/assets/rxgui/fonts`. Atlas settings: `-type mtsdf -size 96 -pxrange 12 -pxpadding 6 -format png`.

The generator does not export GPOS kerning by itself; `generate.py` converts the font's horizontal
`kern` feature into the Unicode pair/advance table that Glintwein reads.
