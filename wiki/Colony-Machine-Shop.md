# Colony Machine Shop

With **NeroColonies** installed (0.21.0 or later), a colony can raise a NeroTech **Machine Shop**: a
building that holds NeroTech's first machines and keeps them running from the colony's own storage.
Without NeroColonies nothing changes: NeroTech does not depend on it, and the files below are simply
not read.

Nothing about the Machine Shop gates NeroTech. Every machine, recipe and item works exactly as it does
anywhere else, and you never need a colony to use them.

## The building

The Machine Shop is an industry building in three levels. A colony builds level I, then upgrades it in
place.

| Level | Stage | Size | Machines |
| --- | --- | --- | --- |
| Machine Shop I | Settled | 9 × 9 | 1 Ore Processor, 1 Fabricator, 1 Nero Generator |
| Machine Shop II | Growing | 11 × 11 | 2 of each |
| Machine Shop III | Growing | 13 × 13 | 3 of each, a Battery Bank and six Radiators |

It is built of Fusion Casing, Fusion Containment Glass windows and Neroland Core metal, lit by Void
Crystal Blocks set into the floor, with a Storage Crate inside (two from level II). The entrance is on
the south side.

Every processing machine stands beside a Nero Generator, which pushes power into its neighbours. In
level III one Ore Processor stands beside the Battery Bank instead, which relays the generator's power
to it. The Radiators cool the ends of each row ([Thermal System](Thermal-System.md)).

An upgrade keeps the machines of the level below on the same spots, so they keep running, and keep
what is in them, while the building grows around them.

### What it costs

Like every building another mod adds to a colony, the Machine Shop is built only once its whole bill
is in colony storage. The bill counts the machines, the Battery Bank and the Storage Crates the level
adds, one for one (machines already standing are not charged again), the lights and Radiators one for
one, and the casing, glass and metal at a little under half a block each.

## The machines, tended

A NeroColonies tending file tells the colony what each machine takes and makes. The colony's
**Engineer** carries the items, and the colony does it directly when no Engineer is at work.

| Machine | Fed from storage | Taken out to storage |
| --- | --- | --- |
| Ore Processor | Raw Iron, Raw Copper, Raw Gold (8 at a time) | Iron, Copper and Gold Dust |
| Fabricator | Copper Dust, Gold Dust (8 at a time), Iron Ingots (4 at a time) | Nero Coils, Circuit Boards, Machine Frames |
| Nero Generator | Coal or Charcoal (8 at a time) | — |

Items go in and come out only through the faces each machine's [side config](Side-Config-and-Configurator.md)
allows: inputs through the top, outputs out of the bottom, fuel through a side. If you change a
machine's side config, the colony follows it.

The colony always keeps some back for itself: 16 Raw Iron, 16 Raw Copper, 8 Raw Gold, 32 Iron Ingots
and 16 Coal stay in storage. When storage runs below those, the colony asks for more on its needs list.

Each machine has one input slot, so it works on one input at a time; the others wait until the slot
is empty. At most 16 items move in and out of one machine per colony cycle.

## Not in the gallery

`/nerotech gallery` shows NeroTech's own machines and is unchanged. The Machine Shop is a NeroColonies
building, so it is shown in NeroColonies' gallery, with the other buildings mods add.

## For pack makers

The files live in NeroTech's jar:

```text
data/nerotech/nerocolonies/blueprints/machine_shop_1.json  (to _3)
data/nerotech/nerocolonies/tending/machine_shop.json
```

A datapack can replace either by shipping a file at the same path. The formats are NeroColonies'
blueprint and tending formats, documented in the NeroColonies wiki.

## See also

- [Machines](Machines.md) — the Ore Processor, Fabricator and Nero Generator
- [Power Generation](Power-Generation.md) — the Battery Bank
- [Making Dust](Dusts.md) — what the Ore Processor makes
- [Materials & Components](Materials-and-Components.md) — Nero Coils, Circuit Boards and Machine Frames
