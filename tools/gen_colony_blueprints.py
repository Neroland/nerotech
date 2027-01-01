#!/usr/bin/env python3
"""Generate NeroTech's colony building for NeroColonies: the Machine Shop (a mod building with tended machines).

Run from the repository root:

    python3 tools/gen_colony_blueprints.py           # write the JSON, then check it
    python3 tools/gen_colony_blueprints.py --check   # check the shipped JSON only (fails on drift)

NeroColonies (1.0.0+) builds blueprints another mod ships under ``data/<modid>/nerocolonies/blueprints/``, and
keeps the machines inside them fed from a tending file under ``data/<modid>/nerocolonies/tending/``.
NeroTech ships one chain there, the Machine Shop, levels I to III, and its tending file. A making file under
``data/<modid>/nerocolonies/making/`` says what players can order from it (NeroColonies 1.13.0+). They are data only:
NeroTech never depends on NeroColonies, and nothing here gates a NeroTech machine, recipe or item.

Every level holds all three tended machine kinds (Ore Processor, Fabricator, Nero Generator), more of each at
higher levels; level III adds a Battery Bank that relays power to a machine no generator touches, and Radiators
beside the rows. Power moves by adjacency only, so every processing machine stands next to a generator or the
bank. A Storage Crate stands inside from level I.

The rules checked (``check``): the mod-building purity rule NeroColonies applies (only ``nerotech:``,
``nerolandcore:`` and ``nerocolonies:`` blocks plus air, only those namespaces as materials, at least one
material, never ``"stage": "founding"``, ``upgrade_to`` only inside ``nerotech``); every block a registered
NeroTech block with an item; NeroColonies' default size limits; a full floor; a south entrance; a walkable way to
every colony block and every machine; block light of at least 1 on every roofed walkable cell; no floating
block; upgrades never shrink; the block-entity cells of a level (machines, the bank, crates) standing on the
same plot cell, in the same state, in every higher level (an upgrade never replaces a block entity, so a moved
machine would be stranded); every tended machine block placed by every named building; stage settled or
growing; display names in ``en_us``; everything that can be ordered has a real recipe, and a recipe the shop's
machines make says the same as the machine's own recipe file. ``--check`` also fails on drift.

Coordinates: x runs west -> east, z runs north -> south, y up. The FRONT is the +Z (south) side, where the
entrance is. Layer 0 is the floor. The plot of a chain is its top level's footprint; a lower level stands
centred on X and flush with the plot's south edge, as NeroColonies places an upgrade. Standard library only.
"""
import json
import math
import os
import sys
from collections import deque

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RES = os.path.join(ROOT, "common", "src", "main", "resources")
OUT_DIR = os.path.join(RES, "data", "nerotech", "nerocolonies", "blueprints")
TENDING_DIR = os.path.join(RES, "data", "nerotech", "nerocolonies", "tending")
MAKING_DIR = os.path.join(RES, "data", "nerotech", "nerocolonies", "making")
RECIPES = os.path.join(RES, "data", "nerotech", "recipe")
LANG = os.path.join(RES, "assets", "nerotech", "lang", "en_us.json")
BLOCKSTATES = os.path.join(RES, "assets", "nerotech", "blockstates")
ITEMS = os.path.join(RES, "assets", "nerotech", "items")

OWN = "nerotech"
AIR = "minecraft:air"
MAX_W, MAX_H = 32, 40          # NeroColonies' default maxBlueprintFootprint / maxBlueprintHeight
CLEAR_UP_TO = 3                # unset cells up to this layer are air (clears the level below on upgrade)


def nt(s):
    return "nerotech:" + s


def core(s):
    return "nerolandcore:" + s


def nc(s):
    return "nerocolonies:" + s


def rng(a, b):
    return range(min(a, b), max(a, b) + 1)


def block_id(state):
    return state.split("[")[0]


# --------------------------------------------------------------------------- blocks

# Building blocks: plain full cubes with no block entity, nothing that moves, spreads or ticks.
FLOOR = core("nero_alloy_block")
WALL = nt("fusion_casing")
TRIM = core("starsteel_block")
WINDOW = nt("fusion_containment_glass")
ROOF = nt("fusion_casing")
LIGHT = core("void_crystal_block")      # a steady block light of 6 in every state
RADIATOR = nt("radiator")               # passive coolant for the machines beside it

# The machines (block entities). Facing south, into the room; an upgrade keeps the same state, so it never
# re-lays them.
ORE = nt("ore_processor[facing=south]")
FAB = nt("fabricator[facing=south]")
GEN = nt("nero_generator[facing=south]")
BANK = nt("battery_bank[facing=south]")
CRATE = nc("storage_crate")

MACHINES = (nt("ore_processor"), nt("fabricator"), nt("nero_generator"))
BLOCK_ENTITIES = set(MACHINES) | {nt("battery_bank"), nc("storage_crate")}

# --------------------------------------------------------------------------- the chain

H = 5                          # floor, three layers of room, roof
PLOT = (13, 13)
# Each level's footprint in plot cells: (x0, z0, x1, z1). Centred on X, flush with the south edge (z = 12).
FOOTPRINTS = {1: (2, 4, 10, 12), 2: (1, 2, 11, 12), 3: (0, 0, 12, 12)}
DOOR = (5, 7)                  # plot x range of the south doorway, every level

# The fitted cells in plot coordinates (x, z) at layer 1, and the level each first appears in. Rows run west to
# east: row A (z = 5) at level I, row B (z = 3) at level II, row C (z = 1) at level III. Each processing machine
# touches a generator, or the bank that a generator feeds: row C's Ore Processor (4, 1) is powered only through
# the Battery Bank (5, 1) between it and the generator. Radiators stand at the ends of the rows from level III.
FITTINGS = [
    (1, 5, 5, ORE), (1, 6, 5, GEN), (1, 7, 5, FAB),
    (1, 3, 11, CRATE),
    (2, 5, 3, ORE), (2, 6, 3, GEN), (2, 7, 3, FAB),
    (2, 9, 11, CRATE),
    (3, 4, 1, ORE), (3, 5, 1, BANK), (3, 6, 1, GEN), (3, 7, 1, FAB),
    (3, 3, 1, RADIATOR), (3, 8, 1, RADIATOR),
    (3, 4, 3, RADIATOR), (3, 8, 3, RADIATOR),
    (3, 4, 5, RADIATOR), (3, 8, 5, RADIATOR),
]

NAMES = {1: "Machine Shop I", 2: "Machine Shop II", 3: "Machine Shop III"}
STAGE = {1: "settled", 2: "growing", 3: "growing"}


class B:
    """A voxel grid of a fixed footprint. Unset cells at or below CLEAR_UP_TO are air, above are holes."""

    def __init__(self, w, d):
        self.w = w
        self.d = d
        self.c = {}

    def inside(self, x, z):
        return 0 <= x < self.w and 0 <= z < self.d

    def set(self, x, y, z, s):
        if not self.inside(x, z) or y < 0 or y >= H:
            raise SystemExit("cell (%d,%d,%d) outside %dx%dx%d" % (x, y, z, self.w, H, self.d))
        self.c[(x, y, z)] = s

    def get(self, x, y, z):
        return self.c.get((x, y, z))

    def fill(self, x0, y0, z0, x1, y1, z1, s):
        for x in rng(x0, x1):
            for y in rng(y0, y1):
                for z in rng(z0, z1):
                    self.set(x, y, z, s)


def shop(level):
    """One level of the Machine Shop, in its own coordinates."""
    x0, z0, x1, z1 = FOOTPRINTS[level]
    w, d = x1 - x0 + 1, z1 - z0 + 1
    b = B(w, d)
    b.fill(0, 0, 0, w - 1, 0, d - 1, FLOOR)
    b.fill(0, 1, 0, w - 1, 3, d - 1, AIR)
    # the shell: casing walls, starsteel corners, a band of containment glass, a casing roof
    for x in range(w):
        for z in range(d):
            if x in (0, w - 1) or z in (0, d - 1):
                corner = x in (0, w - 1) and z in (0, d - 1)
                for y in (1, 2, 3):
                    b.set(x, y, z, TRIM if corner else WALL)
                if not corner and y_window(x, z, w, d):
                    b.set(x, 2, z, WINDOW)
            b.set(x, 4, z, ROOF)
    for x in range(w):
        b.set(x, 4, 0, TRIM)
        b.set(x, 4, d - 1, TRIM)
    for z in range(d):
        b.set(0, 4, z, TRIM)
        b.set(w - 1, 4, z, TRIM)
    # the south doorway, two high, three wide
    for px in rng(*DOOR):
        for y in (1, 2):
            b.set(px - x0, y, d - 1, AIR)
    # the fittings of this level and every level below, at their plot cells
    for tier, px, pz, state in FITTINGS:
        if tier <= level:
            if not (x0 < px < x1 and z0 < pz < z1):
                raise SystemExit("level %d: fitting %s at plot %d,%d is not inside the room" % (level, state, px, pz))
            b.set(px - x0, 1, pz - z0, state)
    return b


def y_window(x, z, w, d):
    """A window every other wall cell, never beside a corner and never in the south wall (the doorway's)."""
    if z == d - 1:
        return False
    if z == 0:
        return 2 <= x <= w - 3 and x % 2 == 0
    return 2 <= z <= d - 3 and z % 2 == 0


# --------------------------------------------------------------------------- materials

def materials_for(level, states, lower_states):
    """The bill. Block entities (machines, the bank, crates) are priced for what this level adds over the level
    below, one for one: the standing ones are kept, never re-laid. Lights and radiators one for one; bulk
    building blocks at 45 % (rounded up), as NeroColonies prices its own. Largest first."""
    counts = {}
    for s in states:
        bid = block_id(s)
        if bid != AIR:
            counts[bid] = counts.get(bid, 0) + 1
    before = {}
    for s in lower_states:
        bid = block_id(s)
        if bid in BLOCK_ENTITIES:
            before[bid] = before.get(bid, 0) + 1
    out = []
    for bid, n in counts.items():
        if bid in BLOCK_ENTITIES:
            cnt = n - before.get(bid, 0)
        elif bid in (LIGHT, RADIATOR):
            cnt = n
        else:
            cnt = max(1, int(math.ceil(n * 0.45)))
        if cnt > 0:
            out.append((bid, cnt))
    out.sort(key=lambda t: (-t[1], t[0]))
    return [{"item": bid, "count": cnt} for (bid, cnt) in out]


# --------------------------------------------------------------------------- emit

POOL = "#ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789$%&+=-~<>/|!?:;@,'`()[]{}"


def cells(b):
    grid = dict(b.c)
    for x in range(b.w):
        for z in range(b.d):
            for y in range(1, CLEAR_UP_TO + 1):
                grid.setdefault((x, y, z), AIR)
    return grid


def to_doc(level, b, lower_states):
    W, D = b.w, b.d
    grid = cells(b)
    states = sorted(set(grid.values()), key=lambda s: (s != AIR, s))
    palette = {}
    pool = [ch for ch in POOL if ch != "."]
    for s in states:
        palette[s] = "_" if s == AIR else pool.pop(0)
    layers = []
    for y in range(H):
        rows = []
        for z in range(D):
            rows.append("".join(palette[grid[(x, y, z)]] if (x, y, z) in grid else "." for x in range(W)))
        layers.append(rows)
    doc = {"name": "blueprint.nerotech.machine_shop_%d" % level, "category": "industry", "stage": STAGE[level],
           "priority": 50 + level, "max": 1, "level": level}
    if level < 3:
        doc["upgrade_to"] = "nerotech:machine_shop_%d" % (level + 1)
    doc["capacity"] = {"housing": 0, "storage": 0, "jobs": 0}
    doc["palette"] = {ch: s for s, ch in sorted(palette.items(), key=lambda kv: kv[1])}
    doc["layers"] = layers
    doc["materials"] = materials_for(level, grid.values(), lower_states)
    doc["rotate"] = True
    return doc


def dumps(doc):
    lines = ["{"]
    keys = list(doc.keys())
    for i, k in enumerate(keys):
        v = doc[k]
        comma = "," if i < len(keys) - 1 else ""
        if k == "palette":
            lines.append('  "palette": {')
            items = list(v.items())
            for j, (ch, s) in enumerate(items):
                lines.append("    %s: %s%s" % (json.dumps(ch), json.dumps(s), "," if j < len(items) - 1 else ""))
            lines.append("  }" + comma)
        elif k == "layers":
            lines.append('  "layers": [')
            for j, layer in enumerate(v):
                lines.append("    [")
                for r, row in enumerate(layer):
                    lines.append("      %s%s" % (json.dumps(row), "," if r < len(layer) - 1 else ""))
                lines.append("    ]" + ("," if j < len(v) - 1 else ""))
            lines.append("  ]" + comma)
        elif k in ("materials", "machines", "buildings"):
            lines.append('  %s: [' % json.dumps(k))
            for j, m in enumerate(v):
                lines.append("    %s%s" % (json.dumps(m), "," if j < len(v) - 1 else ""))
            lines.append("  ]" + comma)
        else:
            lines.append("  %s: %s%s" % (json.dumps(k), json.dumps(v), comma))
    lines.append("}")
    return "\n".join(lines) + "\n"


# --------------------------------------------------------------------------- the tending file

def stock(item=None, tag=None, keep=8, reserve=0, face=None):
    line = {"item": item} if item else {"tag": tag}
    line["keep"] = keep
    line["reserve"] = reserve
    if face:
        line["face"] = face
    return line


def tending():
    """What a colony puts into each machine and takes out. Inputs go in through the top and outputs come out of
    the bottom (the PROCESSOR side preset); fuel goes in through a side (the GENERATOR preset takes it on every
    face). Reserves keep raw ore, iron and coal back for the colony's own use."""
    return {
        "buildings": ["nerotech:machine_shop_%d" % level for level in (1, 2, 3)],
        "machines": [
            {"block": nt("ore_processor"),
             "inputs": [stock("minecraft:raw_iron", keep=8, reserve=16),
                        stock("minecraft:raw_copper", keep=8, reserve=16),
                        stock("minecraft:raw_gold", keep=8, reserve=8)],
             "outputs": [{"item": nt("iron_dust")}, {"item": nt("copper_dust")}, {"item": nt("gold_dust")}],
             "budget": 16},
            {"block": nt("fabricator"),
             "inputs": [stock(nt("copper_dust"), keep=8),
                        stock(nt("gold_dust"), keep=8),
                        stock("minecraft:iron_ingot", keep=4, reserve=32)],
             "outputs": [{"item": nt("nero_coil")}, {"item": nt("circuit_board")}, {"item": nt("machine_frame")}],
             "budget": 16},
            {"block": nt("nero_generator"),
             "fuel": [stock(tag="minecraft:coals", keep=8, reserve=16, face="side")],
             "budget": 16},
        ],
    }


def dumps_tending(doc):
    out = ["{", '  "buildings": %s,' % json.dumps(doc["buildings"]), '  "machines": [']
    for j, m in enumerate(doc["machines"]):
        out.append("    {")
        keys = list(m.keys())
        for i, k in enumerate(keys):
            comma = "," if i < len(keys) - 1 else ""
            v = m[k]
            if isinstance(v, list):
                out.append("      %s: [" % json.dumps(k))
                for r, line in enumerate(v):
                    out.append("        %s%s" % (json.dumps(line), "," if r < len(v) - 1 else ""))
                out.append("      ]" + comma)
            else:
                out.append("      %s: %s%s" % (json.dumps(k), json.dumps(v), comma))
        out.append("    }" + ("," if j < len(doc["machines"]) - 1 else ""))
    out.append("  ]")
    out.append("}")
    return "\n".join(out) + "\n"


# --------------------------------------------------------------------------- checks

ALLOWED_NS = (OWN, "nerolandcore", "nerocolonies")
MOD_AIR = {"minecraft:air", "minecraft:cave_air", "minecraft:void_air"}
CORE_BLOCKS = {"nero_alloy_block", "starsteel_block", "plasma_glass_block", "void_crystal_block"}
COLONY_BLOCKS = {"storage_crate"}
LIGHTS = {core("void_crystal_block"): 6, core("plasma_glass_block"): 4}
STAGES = ("settled", "growing")


# What a colony makes at the crafting table, all from vanilla goods and what the shop's own machines make.
# In order: parts, machines of the first hours, power and heat, item handling, then the later machines.
CRAFTS = (
    "circuit_board", "machine_frame", "nero_coil", "iron_drill_head", "filter_cartridge", "foundry_brick",
    "plate_die", "rod_die", "wafer_die", "tech_guide", "tech_guide_datapad", "factory_blueprint",
    "ore_processor", "fabricator", "nero_generator", "bio_generator", "solar_array", "wind_turbine",
    "geothermal_generator", "gas_turbine", "battery_bank", "induction_charger", "wireless_node", "grid_controller",
    "heat_pipe", "radiator", "coolant_pump", "process_tank", "conveyor_belt", "item_sorter", "robotic_arm",
    "auto_crafter", "assembly_station", "control_console", "analytics_terminal", "annunciator_panel", "scrubber",
    "plate_press", "filament_spooler", "component_forge", "chemical_processor", "centrifuge", "electrolyzer",
    "reaction_vat", "crystal_grower", "laser_etcher", "foundry_heat_port", "cryo_distiller",
    "atmospheric_condenser",
)
# One run of an Ore Processor or a Fabricator: 120 ticks at 30 NE a tick, the default settings.
RUN_ENERGY = 120 * 30
# What those two machines make: input, output, how many, and the recipe file that says so.
RUNS = (
    ("minecraft:raw_iron", "iron_dust", 2, "ore_processing_iron"),
    ("minecraft:raw_copper", "copper_dust", 2, "ore_processing_copper"),
    ("minecraft:raw_gold", "gold_dust", 2, "ore_processing_gold"),
    ("nerotech:copper_dust", "nero_coil", 2, "fabricating_nero_coil"),
    ("nerotech:gold_dust", "circuit_board", 2, "fabricating_circuit_board"),
    ("minecraft:iron_ingot", "machine_frame", 1, "fabricating_machine_frame"),
)


def making():
    """What players can order from a colony with a Machine Shop, and who makes it. ``crafts`` names results only:
    the server's own recipes say what they cost. ``makes`` are the runs of the shop's two machines, with the energy
    a run takes from the colony's shared power."""
    return {
        "buildings": ["nerotech:machine_shop_%d" % level for level in (1, 2, 3)],
        "trade": "nerocolonies:engineer",
        "crafts": [nt(c) for c in CRAFTS],
        "makes": [{"inputs": [{"item": item, "count": 1}], "output": {"item": nt(out), "count": count},
                   "energy": RUN_ENERGY} for item, out, count, _ in RUNS],
    }


def dumps_making(doc):
    out = ["{", '  "buildings": %s,' % json.dumps(doc["buildings"]), '  "trade": %s,' % json.dumps(doc["trade"])]
    for key in ("crafts", "makes"):
        out.append("  %s: [" % json.dumps(key))
        for i, line in enumerate(doc[key]):
            out.append("    %s%s" % (json.dumps(line), "," if i < len(doc[key]) - 1 else ""))
        out.append("  ]" + ("," if key == "crafts" else ""))
    return "\n".join(out) + "\n}\n"


def load_recipes():
    out = {}
    for f in sorted(os.listdir(RECIPES)):
        if f.endswith(".json"):
            with open(os.path.join(RECIPES, f), encoding="utf-8") as fh:
                out[f[:-5]] = json.load(fh)
    return out


def check_making(doc, docs):
    problems = []
    if sorted(doc["buildings"]) != sorted("nerotech:" + b for b in docs):
        problems.append("making names %s, not every Machine Shop level" % doc["buildings"])
    recipes = load_recipes()
    crafted = {d["result"]["id"] for d in recipes.values() if d["type"].startswith("minecraft:crafting_")}
    for item in doc["crafts"]:
        if item not in crafted:
            problems.append("making: no crafting recipe makes %s" % item)
        if not os.path.exists(os.path.join(ITEMS, item.split(":", 1)[1] + ".json")):
            problems.append("making: %s is not a registered item" % item)
    if len(set(doc["crafts"])) != len(doc["crafts"]):
        problems.append("making names an item twice")
    for item, out, count, name in RUNS:
        recipe = recipes.get(name, {})
        taken = recipe.get("ingredient", [])
        taken = taken if isinstance(taken, list) else [taken]
        result = recipe.get("result", {})
        if item not in taken or result.get("id") != nt(out) or result.get("count", 1) != count:
            problems.append("making: %s does not turn %s into %d %s" % (name, item, count, out))
    return problems


def grid_of(doc):
    pal = doc["palette"]
    g = {}
    for y, layer in enumerate(doc["layers"]):
        for z, row in enumerate(layer):
            for x, ch in enumerate(row):
                if ch in pal:
                    g[(x, y, z)] = pal[ch]
    return g


def dims(doc):
    L = doc["layers"]
    return len(L[0][0]), len(L[0]), len(L)


def passable(s):
    return s is None or block_id(s) in MOD_AIR


def walk(doc):
    """Cells a walker reaches from the south edge: standing cells with ground below and two clear cells, stepping
    up or down one block."""
    g = grid_of(doc)
    W, D, Hh = dims(doc)

    def stand(x, y, z):
        if not (0 <= x < W and 0 <= z < D) or y < 1:
            return False
        if not passable(g.get((x, y, z))) or not passable(g.get((x, y + 1, z))):
            return False
        below = g.get((x, y - 1, z))
        return below is not None and block_id(below) not in MOD_AIR

    seen = set()
    q = deque()
    for x in range(W):
        if stand(x, 1, D - 1):
            seen.add((x, 1, D - 1))
            q.append((x, 1, D - 1))
    while q:
        x, y, z = q.popleft()
        for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1)):
            for dy in (0, 1, -1):
                n = (x + dx, y + dy, z + dz)
                if n in seen:
                    continue
                if dy == 1 and not passable(g.get((x, y + 2, z))):
                    continue
                if stand(*n):
                    seen.add(n)
                    q.append(n)
    return seen, g


def light_at(lights, x, y, z):
    """Block light at a cell: the brightest light less its Manhattan distance (occlusion ignored; the rooms
    here are open)."""
    best = 0
    for (lx, ly, lz), lv in lights:
        best = max(best, lv - abs(lx - x) - abs(ly - y) - abs(lz - z))
    return best


def dark_cells(doc, seen, g):
    """Walkable cells under a roof whose feet get no block light (hostile mobs spawn only at block light 0)."""
    lights = [(p, LIGHTS[block_id(s)]) for p, s in g.items() if block_id(s) in LIGHTS]
    Hh = len(doc["layers"])
    out = []
    for (x, y, z) in sorted(seen):
        roofed = any(g.get((x, yy, z)) is not None and block_id(g[(x, yy, z)]) not in MOD_AIR
                     for yy in range(y + 2, Hh))
        if roofed and light_at(lights, x, y, z) < 1:
            out.append((x, y, z))
    return out


def light_up(level, b, lower_states):
    """Sets lights into the floor until no roofed walkable cell is dark, each time under the open cell nearest the
    darkest one."""
    for _ in range(200):
        doc = to_doc(level, b, lower_states)
        seen, g = walk(doc)
        dark = dark_cells(doc, seen, g)
        if not dark:
            return doc
        lights = [(p, LIGHTS[block_id(s)]) for p, s in g.items() if block_id(s) in LIGHTS]
        x, y, z = min(dark, key=lambda c: (light_at(lights, *c), c))
        # Into the floor under the nearest open cell (a walker may stand on a machine; never replace one).
        spots = [(abs(fx - x) + abs(fz - z), fx, fz) for fx in range(1, b.w - 1) for fz in range(1, b.d - 1)
                 if b.get(fx, 1, fz) == AIR and b.get(fx, 0, fz) != LIGHT]
        if not spots:
            break
        _, fx, fz = min(spots)
        b.set(fx, 0, fz, LIGHT)
    raise SystemExit("machine_shop_%d: could not light every roofed cell" % level)


def check(bid, doc, lang, all_docs):
    problems = []
    pal = doc["palette"]
    W, D, Hh = dims(doc)
    if doc.get("stage") not in STAGES:
        problems.append("stage %r (settled or growing; never founding)" % doc.get("stage"))
    if not doc.get("materials"):
        problems.append("no materials")
    if W > MAX_W or D > MAX_W or Hh > MAX_H:
        problems.append("size %dx%dx%d over %dx%dx%d" % (W, D, Hh, MAX_W, MAX_W, MAX_H))
    for k, s in pal.items():
        if len(k) != 1:
            problems.append("palette key %r" % k)
        b = block_id(s)
        if b in MOD_AIR:
            continue
        nsp, name = b.split(":", 1)
        if nsp not in ALLOWED_NS:
            problems.append("impure block %s" % b)
        elif nsp == OWN and not (os.path.exists(os.path.join(BLOCKSTATES, name + ".json"))
                                 and os.path.exists(os.path.join(ITEMS, name + ".json"))):
            problems.append("unknown NeroTech block or block without an item: %s" % b)
        elif nsp == "nerolandcore" and name not in CORE_BLOCKS:
            problems.append("unchecked Neroland Core block %s" % b)
        elif nsp == "nerocolonies" and name not in COLONY_BLOCKS:
            problems.append("unexpected NeroColonies block %s" % b)
    for m in doc.get("materials", []):
        if m["item"].split(":", 1)[0] not in ALLOWED_NS:
            problems.append("impure material %s" % m["item"])
        if m.get("count", 0) <= 0:
            problems.append("material %s with no count" % m["item"])
    up = doc.get("upgrade_to")
    if up:
        if not up.startswith(OWN + ":"):
            problems.append("upgrade_to %s leaves the namespace" % up)
        target = all_docs.get(up.split(":", 1)[1])
        if target is None:
            problems.append("upgrade_to %s missing" % up)
        else:
            tw, td, _ = dims(target)
            if tw < W or td < D:
                problems.append("upgrade_to %s shrinks" % up)
    g = grid_of(doc)
    for x in range(W):
        for z in range(D):
            s = g.get((x, 0, z))
            if s is None or block_id(s) in MOD_AIR:
                problems.append("floor hole at %d,%d" % (x, z))
    for (x, y, z), s in g.items():
        if y == 0 or block_id(s) in MOD_AIR:
            continue
        if not any((g.get(p) is not None and block_id(g[p]) not in MOD_AIR) for p in (
                (x + a, y + b2, z + c2) for a in (-1, 0, 1) for b2 in (-1, 0, 1) for c2 in (-1, 0, 1)
                if (a, b2, c2) != (0, 0, 0))):
            problems.append("%s at %d,%d,%d floats" % (block_id(s), x, y, z))
    if not any(block_id(s) in LIGHTS for s in pal.values()):
        problems.append("no light")
    seen, g = walk(doc)
    dark = dark_cells(doc, seen, g)
    if dark:
        problems.append("%d roofed walkable cells at block light 0, e.g. %d,%d,%d" % ((len(dark),) + dark[0]))
    if not seen:
        problems.append("no south (+Z) entrance")
    for (x, y, z), s in g.items():
        if not (block_id(s).startswith("nerocolonies:") or block_id(s) in MACHINES):
            continue
        near = any((x + dx, y + dy, z + dz) in seen for dx, dz in ((1, 0), (-1, 0), (0, 1), (0, -1))
                   for dy in (-1, 0, 1))
        if not near:
            problems.append("%s at %d,%d,%d cannot be reached on foot" % (block_id(s), x, y, z))
    if doc["name"] not in lang:
        problems.append("display name %s missing from en_us" % doc["name"])
    return problems


def entity_cells(doc, plot_w, plot_d):
    """Every block-entity cell as (state, plot x, y, plot z): the level centred on X, flush with the south edge."""
    W, D, _ = dims(doc)
    x0, z0 = (plot_w - W) // 2, plot_d - D
    return {(s, x + x0, y, z + z0) for (x, y, z), s in grid_of(doc).items() if block_id(s) in BLOCK_ENTITIES}


def check_chain(docs):
    """A lower level's block-entity cells stand, in the same state, in every higher level (an upgrade never
    replaces a block entity)."""
    problems = []
    top = docs["machine_shop_3"]
    pw, pd, _ = dims(top)
    for lower in (1, 2):
        for upper in range(lower + 1, 4):
            a = entity_cells(docs["machine_shop_%d" % lower], pw, pd)
            b = entity_cells(docs["machine_shop_%d" % upper], pw, pd)
            if not a <= b:
                problems.append("machine_shop_%d: block entities move in machine_shop_%d: %s"
                                % (lower, upper, sorted(a - b)))
    for level in (1, 2, 3):
        doc = docs["machine_shop_%d" % level]
        counts = {m: 0 for m in MACHINES}
        for s in grid_of(doc).values():
            if block_id(s) in counts:
                counts[block_id(s)] += 1
        if level > 1:
            below = docs["machine_shop_%d" % (level - 1)]
            for m in MACHINES:
                if counts[m] <= sum(1 for s in grid_of(below).values() if block_id(s) == m):
                    problems.append("machine_shop_%d: no more %s than the level below" % (level, m))
    return problems


def check_tending(doc, docs):
    problems = []
    named = doc.get("buildings", [])
    if sorted(named) != sorted("nerotech:" + b for b in docs):
        problems.append("tending names %s, not every Machine Shop level" % named)
    for rule in doc.get("machines", []):
        for b in named:
            bdoc = docs.get(b.split(":", 1)[1])
            if bdoc is None or not any(block_id(s) == rule["block"] for s in bdoc["palette"].values()):
                problems.append("tending machine %s is not placed by %s" % (rule["block"], b))
        if not (rule.get("inputs") or rule.get("fuel") or rule.get("outputs")):
            problems.append("tending machine %s has no line" % rule["block"])
    if sorted(r["block"] for r in doc.get("machines", [])) != sorted(MACHINES):
        problems.append("tending does not cover exactly %s" % (MACHINES,))
    return problems


def load_lang():
    with open(LANG, encoding="utf-8") as f:
        return json.load(f)


def summary(docs):
    print("%-16s %-8s %-8s %-7s %5s %s" % ("id", "category", "stage", "WxDxH", "bill", "machines"))
    for bid in sorted(docs):
        d = docs[bid]
        W, D, Hh = dims(d)
        g = grid_of(d).values()
        m = ", ".join("%d %s" % (sum(1 for s in g if block_id(s) == k), k.split(":")[1]) for k in MACHINES)
        print("%-16s %-8s %-8s %-7s %5d %s" % (bid, d["category"], d["stage"], "%dx%dx%d" % (W, D, Hh),
                                               sum(x["count"] for x in d["materials"]), m))


def build():
    docs = {}
    lower_states = []
    for level in (1, 2, 3):
        doc = light_up(level, shop(level), lower_states)
        docs["machine_shop_%d" % level] = doc
        lower_states = list(grid_of(doc).values())
    return docs


def main(argv):
    check_only = "--check" in argv
    docs = build()
    tend = tending()
    make = making()
    texts = {os.path.join(OUT_DIR, bid + ".json"): dumps(doc) for bid, doc in docs.items()}
    texts[os.path.join(TENDING_DIR, "machine_shop.json")] = dumps_tending(tend)
    texts[os.path.join(MAKING_DIR, "machine_shop.json")] = dumps_making(make)
    drift = 0
    if check_only:
        for path, text in sorted(texts.items()):
            if not os.path.exists(path) or open(path, encoding="utf-8").read() != text:
                print("DRIFT %s" % os.path.relpath(path, ROOT))
                drift += 1
        for folder in (OUT_DIR, TENDING_DIR, MAKING_DIR):
            if os.path.isdir(folder):
                for f in sorted(os.listdir(folder)):
                    if f.endswith(".json") and os.path.join(folder, f) not in texts:
                        print("DRIFT %s (no longer generated)" % os.path.relpath(os.path.join(folder, f), ROOT))
                        drift += 1
    else:
        for folder in (OUT_DIR, TENDING_DIR, MAKING_DIR):
            os.makedirs(folder, exist_ok=True)
            for f in os.listdir(folder):
                if f.endswith(".json") and os.path.join(folder, f) not in texts:
                    os.remove(os.path.join(folder, f))
        for path, text in texts.items():
            with open(path, "w", encoding="utf-8", newline="\n") as f:
                f.write(text)
        print("wrote %d blueprints, 1 tending file and 1 making file" % len(docs))
    for path in texts:
        with open(path, encoding="utf-8") as f:
            json.load(f)
    lang = load_lang()
    names = {"blueprint.nerotech.machine_shop_%d" % level: NAMES[level] for level in (1, 2, 3)}
    missing = 0
    for k, v in sorted(names.items()):
        if lang.get(k) != v:
            print("LANG en_us needs %s: %s" % (json.dumps(k), json.dumps(v)))
            missing += 1
    summary(docs)
    failed = drift + missing
    for bid in sorted(docs):
        for p in check(bid, docs[bid], lang, docs):
            print("ERROR %s: %s" % (bid, p))
            failed += 1
    for p in check_chain(docs) + check_tending(tend, docs) + check_making(make, docs):
        print("ERROR %s" % p)
        failed += 1
    print("%d blueprints, 1 tending file, 1 making file, %d problems" % (len(docs), failed))
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
