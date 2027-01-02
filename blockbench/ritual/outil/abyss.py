"""Background of the rifts of the Creature: the abyss, its own biome. Three layers stored in rift_abyss.bbmodel (sky, far, near), exported by tools/make_ritual.py.

    python -I blockbench/ritual/outil/abyss.py <folder>

The folder holds two real views of the game, "a" and "c" (format: see blockbench/invasion/outil/views.py). Running it again erases the touch-ups.
"""
import base64
import io
import json
import sys
import uuid
from pathlib import Path

import numpy as np
from PIL import Image

ROOT = Path(__file__).resolve().parents[3]
sys.path.insert(0, str(ROOT / "blockbench/invasion/outil"))
import views  # noqa: E402

SIZE = views.SIZE
# the sky of The Rift, in the reds of the abyss: brightness, colour
RAMP = [(0, (9, 2, 9)), (60, (26, 4, 18)), (110, (70, 8, 28)), (165, (150, 16, 46)), (215, (240, 52, 76)), (255, (255, 176, 160))]
HAZE, DARK = np.array([122, 14, 44]), np.array([10, 4, 14])
# hanging islets of view "a": box in its far layer, then place, size and side
ISLETS = [((284, 30, 314, 102), (70, 96), 1.5, 1), ((352, 62, 374, 162), (395, 30), 1.2, 1), ((238, 104, 276, 156), (190, 20), 1.3, 1), ((284, 30, 314, 102), (330, 118), 1, -1),
          ((430, 156, 472, 186), (262, 150), 1, 1), ((352, 62, 374, 162), (20, -20), 1.1, -1), ((238, 104, 276, 156), (455, 150), 0.9, -1)]


def sky():
    image = np.asarray(Image.open(ROOT / "src/main/resources/assets/therift/textures/misc/rift/rift_sky.png").convert("RGB")).astype(float)
    light = image @ (0.3, 0.59, 0.11)
    light = light * 255 / light.max()
    at = [r[0] for r in RAMP]
    return np.dstack([np.interp(light, at, [r[1][c] for r in RAMP]) for c in range(3)] + [np.full(light.shape, 255)]).round().astype(np.uint8)


def moved(layer, down):
    """Lowered; what leaves at the bottom is lost, the top is empty."""
    out = np.zeros_like(layer)
    out[down:] = layer[:SIZE - down]
    return out


def shade(layer, haze, start):
    """Reddened by the distance, then lost in the dark at the bottom and at the sides, where the last point is stretched."""
    color = layer[..., :3] * (1 - haze) + HAZE * haze
    rows = np.clip((np.arange(SIZE) - start) / (SIZE - 24 - start), 0, 1)[:, None]
    side = np.clip(1 - np.minimum(np.arange(SIZE), SIZE - 1 - np.arange(SIZE)) / 36, 0, 1)[None, :]
    dark = np.maximum(rows, side ** 2)[..., None]
    out = np.dstack([color * (1 - dark) + DARK * dark, layer[..., 3]])
    out[0] = 0
    return out.round().astype(np.uint8)


def specks(layer):
    """Dust of the air cut out with the scenery: pieces that touch nothing."""
    solid = layer[..., 3] > 0
    near = sum(np.roll(solid, (y, x), (0, 1)).astype(int) for y in range(-4, 5) for x in range(-4, 5))
    layer[solid & (near < 30)] = 0
    layer[:200] = 0
    return layer


def main(folder):
    hill, pit = views.cut(folder, "c"), views.cut(folder, "a")
    far = Image.fromarray(moved(hill["far"], 20))
    for box, place, size, side in ISLETS:
        piece = Image.fromarray(pit["far"]).crop(box)
        piece = piece.resize((round(piece.width * size), round(piece.height * size)), Image.NEAREST)
        far.alpha_composite(piece if side > 0 else piece.transpose(Image.Transpose.FLIP_LEFT_RIGHT), (place[0], max(0, place[1])), (0, max(0, -place[1])))
    layers = {"sky": sky(), "far": shade(np.asarray(far), 0.3, 300), "near": shade(moved(specks(hill["near"]), 110), 0.06, 380)}
    sheets, cubes = [], []
    for i, (name, image) in enumerate(layers.items()):
        data = io.BytesIO()
        views.tones(image).save(data, "PNG", optimize=True)
        one = str(uuid.uuid5(uuid.NAMESPACE_URL, f"rift_abyss/{name}"))
        sheets.append({"name": f"abyss_{name}.png", "folder": "misc/rift", "namespace": "therift", "id": str(i), "width": SIZE, "height": SIZE, "uv_width": SIZE, "uv_height": SIZE,
                       "visible": True, "internal": True, "saved": False, "uuid": str(uuid.uuid5(uuid.NAMESPACE_URL, one)),
                       "source": "data:image/png;base64," + base64.b64encode(data.getvalue()).decode()})
        z = (2 - i) * 16
        faces = {s: {"uv": [0, 0, 0, 0], "texture": None} for s in ("south", "east", "west", "up", "down")}
        cubes.append({"name": name, "box_uv": False, "from": [0, 0, z], "to": [105, 105, z], "origin": [0, 0, z], "rotation": [0, 0, 0], "autouv": 0, "color": 0,
                      "faces": {**faces, "north": {"uv": [0, 0, SIZE, SIZE], "texture": i}}, "type": "cube", "uuid": one})
    doc = {"meta": {"format_version": "5.0", "model_format": "free", "box_uv": False}, "name": "rift_abyss", "model_identifier": "", "visible_box": [8, 8, 0],
           "resolution": {"width": SIZE, "height": SIZE}, "elements": cubes, "groups": [], "outliner": [c["uuid"] for c in cubes], "textures": sheets, "animations": []}
    (ROOT / "blockbench/ritual/rift_abyss.bbmodel").write_text(json.dumps(doc), encoding="utf-8")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
