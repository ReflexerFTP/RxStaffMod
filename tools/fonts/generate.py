"""Rebuild RxStaff's Nunito MTSDF atlases. Requires Python 3 and fonttools."""

import argparse
import json
import subprocess
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib import instancer


def pair_kerning(font, glyphs):
    """Export the font's horizontal GPOS kern feature for Glintwein's pair renderer."""
    cmap = font.getBestCmap()
    units = font["head"].unitsPerEm
    pairs = {}
    if "GPOS" not in font:
        raise ValueError("Expected a GPOS kerning table")
    gpos = font["GPOS"].table
    indices = sorted({
        index
        for feature in gpos.FeatureList.FeatureRecord
        if feature.FeatureTag == "kern"
        for index in feature.Feature.LookupListIndex
    })
    mapped = [(glyph["unicode"], cmap.get(glyph["unicode"])) for glyph in glyphs]
    for index in indices:
        lookup = gpos.LookupList.Lookup[index]
        subtables = []
        for raw in lookup.SubTable:
            kind = lookup.LookupType
            table = raw
            if kind == 9:
                kind = raw.ExtensionLookupType
                table = raw.ExtSubTable
            if kind != 2:
                raise ValueError(f"Unsupported kern lookup type: {kind}")
            subtables.append((table, {name: i for i, name in enumerate(table.Coverage.glyphs)}))
        for first, left in mapped:
            if left is None:
                continue
            for second, right in mapped:
                if right is None:
                    continue
                for table, coverage in subtables:
                    if left not in coverage:
                        continue
                    record = None
                    if table.Format == 1:
                        record = next((pair for pair in table.PairSet[coverage[left]].PairValueRecord
                                       if pair.SecondGlyph == right), None)
                    elif table.Format == 2:
                        c1 = table.ClassDef1.classDefs.get(left, 0)
                        c2 = table.ClassDef2.classDefs.get(right, 0)
                        record = table.Class1Record[c1].Class2Record[c2]
                    else:
                        raise ValueError(f"Unsupported pair format: {table.Format}")
                    if record is None:
                        continue
                    value = record.Value1
                    value2 = record.Value2
                    if value2 is not None and any(getattr(value2, key, 0)
                                                  for key in ("XAdvance", "YAdvance", "XPlacement", "YPlacement")):
                        raise ValueError("This font requires shaping beyond pair advance kerning")
                    if value is not None:
                        if any(getattr(value, key, 0) for key in ("YAdvance", "XPlacement", "YPlacement")):
                            raise ValueError("This font requires shaping beyond pair advance kerning")
                        adjustment = getattr(value, "XAdvance", 0)
                        if adjustment:
                            key = (first, second)
                            pairs[key] = pairs.get(key, 0) + adjustment
                    # OpenType uses the first matching subtable within a lookup.
                    break
    return [{"unicode1": left, "unicode2": right, "advance": value / units}
            for (left, right), value in sorted(pairs.items()) if value]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--font", required=True, type=Path,
                        help="Nunito variable font, ofl/nunito/Nunito[wght].ttf from github.com/google/fonts")
    parser.add_argument("--generator", required=True, type=Path,
                        help="msdf-atlas-gen executable (version 1.3.0)")
    args = parser.parse_args()
    project = Path(__file__).resolve().parents[2]
    destination = project / "src/main/resources/assets/rxgui/fonts"
    destination.mkdir(parents=True, exist_ok=True)
    work = project / "build/font-instances"
    work.mkdir(parents=True, exist_ok=True)
    for weight, stem in ((400, "rx-regular-v3"), (500, "rx-medium-v3"), (650, "rx-semibold-v3")):
        # Static instance of the variable font; the atlas generator and kerning export read one weight.
        font_path = work / f"Nunito-{weight}.ttf"
        with TTFont(args.font.resolve()) as variable:
            instancer.instantiateVariableFont(variable, {"wght": weight}, inplace=True)
            variable.save(font_path)
        atlas_path = destination / f"{stem}.json"
        subprocess.run([
            str(args.generator.resolve()), "-font", str(font_path),
            "-charset", str(Path(__file__).with_name("charset.txt")),
            "-type", "mtsdf", "-size", "96", "-pxrange", "12",
            "-pxpadding", "6", "-format", "png",
            "-imageout", str(destination / f"{stem}.png"), "-json", str(atlas_path),
        ], check=True)
        atlas = json.loads(atlas_path.read_text(encoding="utf-8"))
        with TTFont(font_path) as font:
            atlas["kerning"] = pair_kerning(font, atlas["glyphs"])
        atlas_path.write_text(json.dumps(atlas, ensure_ascii=False, separators=(",", ":")) + "\n",
                              encoding="utf-8")
        print(f"{stem}: {len(atlas['glyphs'])} glyphs, {len(atlas['kerning'])} kerning pairs")


if __name__ == "__main__":
    main()
