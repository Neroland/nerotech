# Create Compatibility

NeroTech ships optional recipes and a contraption tag for the
[Create](https://github.com/Creators-of-Create/Create) mod. They are plain datapack files: NeroTech has no code
dependency on Create, and every recipe carries a load condition, so it is only loaded when Create is installed.
Without Create they are skipped silently.

Create is available for Forge 1.20.1, Fabric 1.20.1 and NeoForge 1.21.1, so these files are active on those
Minecraft versions and loaders. On every other version they stay dormant.

## Pressing

- Cindersteel Ingot → Cindersteel Plate (1:1), the same yield as the Plate Press with a plate die.

## Milling

The Millstone (and Crushing Wheels) grind raw materials into NeroTech's dusts at one dust per raw item. The
Ore Processor, Chemical Processor and Centrifuge stay the better route: they give more dust per raw item, or a
by-product on top.

| Input | Output |
|-------|--------|
| Raw Iron | Iron Dust |
| Raw Copper | Copper Dust |
| Raw Gold | Gold Dust |
| Raw Europium | Europium Dust |
| Raw Vent Sulfide | Sulfur Dust |

## Contraptions

These blocks are marked non-movable, so Create contraptions leave them in place:

- the Fusion Reactor and its shell: Fusion Casing, Fusion Containment Glass, Fuel Injector, Europium Flux Lattice;
- the Blast Foundry and its Foundry Bricks and Foundry Heat Ports;
- the Deep Core Drill and its Drill Derricks;
- the Wireless Power Node, which remembers where its partner node stands.

A multiblock is checked block by block where it stands, and a moved Wireless Node would still point at its old
partner, so moving any of these would break the structure or the link. Everything else, Process Tanks
included, carries its contents with it and can ride a contraption.

## Changing the recipes

The files live under `data/nerotech/recipe/compat/create/`, and the tag at
`data/create/tags/block/non_movable.json`. A datapack can override or remove any of them by shipping a file with
the same path.
