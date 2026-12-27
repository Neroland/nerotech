"""Factory art package: Assembly Station, Control Console, Factory Blueprint and the station's robots.

``paint()`` paints every texture the package owns. ``PULSE`` lists the two lit fronts. ``models()`` holds the
block models as data; run this file directly to (re)write them:

    python tools/art/factory.py        write the package's model JSON (replaces placeholders)

Silhouettes (16-unit model space, north = front):

* Assembly Station -- wide plinth, a body set back between four corner posts and a flat roof with three landing
                      pads in a row (the robots stand there; ``client/render/StationView`` carries the same
                      places). The front has a drawing slot over a parts hatch.
* Control Console  -- a desk with a key deck and a broad screen that leans back.
"""
import json
import os
import sys

_TOOLS = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
if _TOOLS not in sys.path:
    sys.path.insert(0, _TOOLS)

from art import common as K  # noqa: E402

VOID = (6, 9, 12, 255)
SCREEN = (9, 20, 26, 255)
SHEET = [(24, 74, 118, 255), (28, 82, 128, 255), (22, 68, 110, 255)]
SHEET_LINE = (150, 214, 240, 255)
SHEET_FAINT = (52, 112, 158, 255)
AMBER = (232, 164, 60, 255)

PULSE = [
    K.pulse("assembly_station_front"),
    K.pulse("control_console_screen", amp=0.22),
]


def rect(px, x0, y0, x1, y1, col):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = col


def ring(px, x0, y0, x1, y1, col):
    for x in range(x0, x1 + 1):
        px[x, y0] = col
        px[x, y1] = col
    for y in range(y0, y1 + 1):
        px[x0, y] = col
        px[x1, y] = col


def paint_station():
    img = K.machine_base("assembly_station")                         # sides: a vent and a teal seam
    px = img.load()
    for y in range(12, 21, 2):
        rect(px, 9, y, 22, y, VOID)
        rect(px, 9, y + 1, 22, y + 1, K.A_LIGHT)
    rect(px, 4, 7, 27, 7, K.T_DEEP)
    K.save_block(img, "assembly_station")

    img = K.machine_base("assembly_station_front")
    px = img.load()
    K.recess(px, 6, 7, 25, 12)                                       # the drawing slot, a sheet looking out
    rect(px, 8, 9, 23, 11, SHEET[0])
    rect(px, 9, 10, 14, 10, SHEET_LINE)
    rect(px, 17, 10, 22, 10, SHEET_FAINT)
    K.recess(px, 6, 15, 21, 25)                                      # the parts hatch
    for y in (18, 21, 24):
        rect(px, 7, y, 20, y, K.A_DARK)
    rect(px, 11, 16, 16, 16, K.A_LIGHT)
    for y, col in ((16, K.T_PLASMA), (20, K.T_CYAN), (24, K.T_TEAL)):
        K.led(px, 24, y, col)
    K.save_block(img, "assembly_station_front")

    img = K.machine_base("assembly_station_top")
    px = img.load()
    for cx in (6, 16, 25):                                           # three landing pads, 0.3 of a block apart
        for y in range(11, 21):
            for x in range(cx - 4, cx + 5):
                away = (x - cx) ** 2 + (y - 15.5) ** 2
                if away <= 9:
                    px[x, y] = (26, 32, 36, 255)
                elif away <= 18:
                    px[x, y] = K.T_TEAL if (x + y) % 3 else K.T_DEEP
        px[cx, 15] = K.T_CYAN
        px[cx, 16] = K.T_CYAN
    for x in range(4, 28):
        stripe = K.HAZ_Y if (x // 3) % 2 == 0 else K.HAZ_K
        px[x, 5] = stripe
        px[x, 26] = stripe
    K.save_block(img, "assembly_station_top")

    img = K.new_img()                                                # one robot's shell, seen on every side
    px = img.load()
    for y in range(K.S):
        for x in range(K.S):
            px[x, y] = (206, 214, 220, 255) if y < 18 else (150, 162, 172, 255)
    rect(px, 0, 0, 31, 1, (236, 242, 246, 255))
    rect(px, 0, 17, 31, 18, K.A_DARK)
    rect(px, 0, 22, 31, 24, AMBER)
    rect(px, 0, 30, 31, 31, (92, 104, 114, 255))
    ring(px, 0, 0, 31, 31, (112, 124, 134, 255))
    K.save_block(img, "assembly_robot")


def paint_console():
    img = K.machine_base("control_console")
    px = img.load()
    rect(px, 4, 16, 27, 16, K.T_DEEP)
    rect(px, 4, 17, 27, 17, K.A_DARK)
    K.save_block(img, "control_console")

    img = K.machine_base("control_console_deck")                     # the key deck, seen from above
    px = img.load()
    K.recess(px, 3, 3, 28, 12)
    for y in (5, 8):
        for x in range(5, 27, 3):
            rect(px, x, y, x + 1, y + 1, K.A_LIGHT if (x + y) % 4 else (120, 134, 144, 255))
    rect(px, 5, 11, 12, 11, K.T_TEAL)
    rect(px, 22, 11, 26, 11, AMBER)
    K.save_block(img, "control_console_deck")

    img = K.machine_base("control_console_screen")                   # a line: machines as bars, one lagging
    px = img.load()
    rect(px, 2, 2, 29, 29, VOID)
    rect(px, 3, 3, 28, 28, SCREEN)
    for y in range(4, 28, 4):
        rect(px, 3, y, 28, y, (13, 30, 38, 255))
    for i, (tall, col) in enumerate(((12, K.T_CYAN), (13, K.T_CYAN), (5, AMBER), (9, K.T_TEAL), (8, K.T_TEAL))):
        x = 5 + i * 5
        rect(px, x, 23 - tall, x + 2, 23, col)
        rect(px, x, 25, x + 2, 25, K.T_DEEP)
        if i < 4:
            px[x + 3, 25] = K.T_TEAL
            px[x + 4, 25] = K.T_TEAL
    rect(px, 5, 5, 16, 5, K.T_PLASMA)
    rect(px, 5, 7, 11, 7, K.T_TEAL)
    K.save_block(img, "control_console_screen")


def paint_blueprint():
    img = K.new_img()
    px = img.load()
    rng = K.rng_for("factory_blueprint")
    for y in range(6, 27):                                           # the sheet
        for x in range(4, 28):
            px[x, y] = rng.choice(SHEET)
    for y in range(8, 26, 4):
        rect(px, 5, y, 26, y, SHEET_FAINT)
    for x in range(7, 27, 5):
        rect(px, x, 7, x, 25, SHEET_FAINT)
    ring(px, 7, 11, 13, 18, SHEET_LINE)                              # two machines and the belt between them
    ring(px, 19, 11, 25, 18, SHEET_LINE)
    rect(px, 14, 15, 18, 15, SHEET_LINE)
    px[17, 14] = SHEET_LINE
    px[17, 16] = SHEET_LINE
    rect(px, 9, 22, 21, 22, SHEET_LINE)
    rect(px, 10, 14, 10, 15, AMBER)
    rect(px, 22, 14, 22, 15, AMBER)
    for y0 in (3, 25):                                               # rolled ends in metal caps
        rect(px, 3, y0, 28, y0, K.A_LIGHT)
        rect(px, 3, y0 + 1, 28, y0 + 2, K.ALLOY[0])
        rect(px, 3, y0 + 3, 28, y0 + 3, K.A_DARK)
        for x in (3, 4, 27, 28):
            px[x, y0 + 1] = K.T_CYAN
            px[x, y0 + 2] = K.T_TEAL
    K.save(img, "item", "factory_blueprint")


def paint():
    paint_station()
    paint_console()
    paint_blueprint()


# ---- models -------------------------------------------------------------------------------------
_DIRS = ("north", "south", "west", "east", "up", "down")


def _el(name, frm, to, default="#side", rotation=None, **faces):
    """One element. ``faces`` maps a direction to a texture key, ``(key, uv)`` or None (omit)."""
    out = {}
    for d in _DIRS:
        spec = faces[d] if d in faces else default
        if spec is None:
            continue
        if isinstance(spec, tuple):
            out[d] = {"uv": list(spec[1]), "texture": spec[0]}
        else:
            out[d] = {"texture": spec}
    element = {"name": name, "from": list(frm), "to": list(to)}
    if rotation is not None:
        element["rotation"] = rotation
    element["faces"] = out
    return element


def _model(block, textures, elements):
    return {
        "parent": "minecraft:block/block",
        "textures": {key: "nerotech:block/" + name for key, name in textures.items()}
        | {"particle": "nerotech:block/" + block},
        "elements": elements,
    }


def _station():
    whole = (0, 0, 16, 16)
    els = [
        _el("plinth", (0, 0, 0), (16, 3, 16), up="#side"),
        _el("body", (1, 3, 1), (15, 13, 15), north=("#front", (1, 3, 15, 13)), up=None, down=None),
        _el("roof", (0, 13, 0), (16, 16, 16), up=("#top", whole)),
        _el("hatch_sill", (5, 3, 0.25), (13, 4, 1), south=None),
        _el("slot_lip", (3, 9, 0.5), (13, 9.5, 1), south=None),
    ]
    for name, x, z in (("nw", 0, 0), ("ne", 14, 0), ("sw", 0, 14), ("se", 14, 14)):
        els.append(_el("post_" + name, (x, 3, z), (x + 2, 13, z + 2), up=None, down=None))
    return _model("assembly_station", {"side": "assembly_station", "front": "assembly_station_front",
                                       "top": "assembly_station_top"}, els)


def _console():
    lean = {"origin": [8, 8, 11], "axis": "x", "angle": 22.5}
    els = [
        _el("foot", (1, 0, 2), (15, 1, 15)),
        _el("desk", (2, 1, 4), (14, 7, 14), up=None, down=None),
        _el("deck", (0, 7, 1), (16, 9, 15), up=("#deck", (0, 0, 16, 14))),
        _el("screen", (0.5, 8.5, 9), (15.5, 16.5, 11), rotation=lean, north=("#screen", (1, 1, 15, 15))),
        _el("arm_west", (2, 8, 11), (4, 13, 13)),
        _el("arm_east", (12, 8, 11), (14, 13, 13)),
    ]
    return _model("control_console", {"side": "control_console", "deck": "control_console_deck",
                                      "screen": "control_console_screen"}, els)


def models():
    return {
        "models/block/assembly_station.json": _station(),
        "models/block/control_console.json": _console(),
    }


def write_models():
    """Write the package's models (always replaces: the files are this package's own)."""
    for rel, obj in models().items():
        path = K.asset_path(rel)
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8", newline="\n") as fh:
            json.dump(obj, fh, indent=2)
            fh.write("\n")
        print("wrote", os.path.relpath(path, K.G.ROOT))


if __name__ == "__main__":
    write_models()
