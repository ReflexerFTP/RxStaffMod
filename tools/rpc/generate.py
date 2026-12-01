"""Discord Rich Presence images for RxStaff: the RxS logo and one round icon per staff group.

    python tools/rpc/generate.py --logo path/to/rxs.png --font path/to/Nunito[wght].ttf

Writes docs/rpc/rxs.png (1024 px) and docs/rpc/rank-<id>.png (512 px). The mod links them by their raw GitHub URL,
so they do not have to be uploaded in the Discord Developer Portal. Requires Pillow and fontTools.
"""

import argparse
from pathlib import Path

from fontTools.ttLib import TTFont
from fontTools.varLib import instancer
from PIL import Image, ImageDraw, ImageFilter, ImageFont

# id, letters, main colour, light colour (top of the gradient)
RANKS = [
    ("trainee", "С", (52, 211, 153), (167, 243, 208)),
    ("senior-trainee", "СС", (20, 184, 166), (153, 246, 228)),
    ("helper", "Х", (56, 189, 248), (186, 230, 253)),
    ("moder", "М", (139, 92, 246), (221, 214, 254)),
    ("senior-moder", "СМ", (124, 58, 237), (196, 181, 253)),
    ("curator", "К", (245, 158, 11), (253, 230, 138)),
    ("deputy-curator", "ДК", (249, 115, 22), (254, 215, 170)),
    ("admin", "А", (244, 63, 94), (254, 205, 211)),
    ("staff", "RX", (113, 113, 122), (228, 228, 231)),
]
SIZE = 512


def gradient_disc(main, light):
    """A disc lit from the top: light colour at the top fading to the main colour, darker at the bottom edge."""
    disc = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
    pixels = disc.load()
    r = SIZE / 2
    for y in range(SIZE):
        t = y / (SIZE - 1)
        top = [light[i] + (main[i] - light[i]) * min(1, t * 1.6) for i in range(3)]
        shade = max(0, t - 0.6) / 0.4 * 0.35
        colour = tuple(int(c * (1 - shade)) for c in top)
        for x in range(SIZE):
            if (x - r + .5) ** 2 + (y - r + .5) ** 2 <= r * r:
                pixels[x, y] = colour + (255,)
    return disc


def icon(letters, main, light, font_path):
    big = SIZE * 2  # draw at 2x, scale down for smooth edges
    image = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    disc = gradient_disc(main, light).resize((big, big), Image.LANCZOS)
    image.alpha_composite(disc)
    # Soft inner ring for depth, blended on its own layer (drawing directly would replace the colour).
    ring = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    inset = big * 0.045
    ImageDraw.Draw(ring).ellipse((inset, inset, big - inset, big - inset), outline=(255, 255, 255, 80), width=int(big * 0.016))
    image.alpha_composite(ring)
    draw = ImageDraw.Draw(image)
    size = int(big * (0.52 if len(letters) == 1 else 0.40))
    font = ImageFont.truetype(str(font_path), size)
    box = draw.textbbox((0, 0), letters, font=font)
    w, h = box[2] - box[0], box[3] - box[1]
    x, y = (big - w) / 2 - box[0], (big - h) / 2 - box[1]
    shadow = Image.new("RGBA", (big, big), (0, 0, 0, 0))
    ImageDraw.Draw(shadow).text((x, y + big * 0.018), letters, font=font, fill=(0, 0, 0, 110))
    image.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(big * 0.012)))
    draw.text((x, y), letters, font=font, fill=(255, 255, 255, 255))
    return image.resize((SIZE, SIZE), Image.LANCZOS)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--logo", required=True, type=Path, help="Square RxS logo image")
    parser.add_argument("--font", required=True, type=Path, help="Nunito variable font, Nunito[wght].ttf")
    args = parser.parse_args()
    out = Path(__file__).resolve().parents[2] / "docs/rpc"
    out.mkdir(parents=True, exist_ok=True)
    Image.open(args.logo).convert("RGB").resize((1024, 1024), Image.LANCZOS).save(out / "rxs.png", optimize=True)
    black = out / "_nunito-black.ttf"
    with TTFont(args.font) as variable:
        instancer.instantiateVariableFont(variable, {"wght": 900}, inplace=True)
        variable.save(black)
    try:
        for rank, letters, main_colour, light_colour in RANKS:
            icon(letters, main_colour, light_colour, black).save(out / f"rank-{rank}.png", optimize=True)
            print(f"rank-{rank}.png")
    finally:
        black.unlink()
    print("rxs.png")


if __name__ == "__main__":
    main()
