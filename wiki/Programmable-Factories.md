# Programmable Factories

Build a production line once, draw it, and let robots build it again wherever you need it. A console then tells you
which step holds the line back, and runs it for you.

![Assembly robots laying the blocks of a new production line](https://raw.githubusercontent.com/Neroland/nerotech/main/art/demo/nerotech_demo_factory_robots.png)

## In short

1. Build a production line that works.
2. Use a **Factory Blueprint** on two opposite corners of it.
3. Put the blueprint in an **Assembly Station**, give the station blocks and energy, and move the hologram to where the
   new line should stand.
4. Press **Build**. Robots lay the line block by block.
5. Use the blueprint on a **Control Console** to see what slows the line down, stop it, or give it a target.

## Factory Blueprint

**Craft:** 6 Paper, 2 Blue Dye and a Circuit Board.

| Do this | To |
| --- | --- |
| Use it on a block, then on the opposite corner | Draw everything in between |
| Use it in the air | Rename the drawing, copy it as a code or paste a code |
| Use it on an Assembly Station | Put it in the station |
| Use it on a Control Console | Watch the line you drew |
| Crouch-use it in the air | Wipe it |

A drawing holds the blocks, which way they face, and how each machine is set: its sides, its overclock preset, its
filters and its crafting pattern. Sorter filters and Auto Crafter patterns come along, so a copy works like the first.

It never holds:

- items, energy, fluids or gases;
- upgrade modules (fit those in the copy yourself);
- wireless links or owners.

Doors, beds and other blocks made of two halves are left out, and so are glow lichen, similar growths and creative-only
blocks. A drawing is at most 32 x 16 x 32 blocks and 1,024 blocks in all. You can't draw on land that is protected from
you.

![The Factory Blueprint screen with its name and code buttons](https://raw.githubusercontent.com/Neroland/nerotech/main/art/gallery/nerotech_gallery_13_factory_blueprint_screen.png)

### Share codes

**Copy code** puts the drawing on your clipboard as text that starts with `NT1-`. Anybody with NeroTech can paste it into
a blueprint of their own. The code holds the drawing and its name, nothing about you or where the line stands.

## Assembly Station

**Craft:** 2 Robotic Arms, 2 Nero Coils, a Machine Frame, a Circuit Board and 3 Iron Ingots.

![The Assembly Station screen with the blocks a line needs](https://raw.githubusercontent.com/Neroland/nerotech/main/art/demo/nerotech_demo_assembly_station_screen.png)

With a blueprint inside, the station shows a **hologram** of the line. Move it with **Left**, **Right**, **Up**, **Down**,
**Away** and **Near** (hold Shift for 8 blocks), **Turn** it a quarter, or **Reset** it to its place in front of the station.

- **Blocks.** You supply every block. The robots take them from the station's own 18 slots and from any container that
  touches the station. **Needs** lists what the line still wants: green when you have enough. A Robotic
  Arm or Item Sorter with a filter needs the filter item too.
- **Energy.** Each block costs 200 NE. Two blocks a second are laid by default. Speed and Efficiency Modules and the
  overclock preset change both.
- **Nothing is broken.** The robots only fill free space. If something stands in the way, they skip it, build the rest
  and tell you where it is.
- **Protected land** is respected: you can only build where you may place blocks yourself.
- **Repairs.** Press Build again on a finished line and only what is missing is put back.

Three robots fly for each station. They are only for show: the blocks go straight from the station into the world, so
nothing is lost if you leave.

## Control Console

**Craft:** 3 Glass Panes, 2 Circuit Boards, a Machine Frame, 2 Iron Ingots and Redstone.

![The Control Console screen with one line and its steps](https://raw.githubusercontent.com/Neroland/nerotech/main/art/demo/nerotech_demo_control_console_screen.png)

A console watches up to six lines within 64 blocks. It needs no power. Add a line by using the blueprint you drew it with
on the console. A line that robots finish within 32 blocks adds itself.

### What slows it down

For each kind of machine the console shows how busy it was over the last minute. Hover a bar for the details. Above the
bars it gives one answer:

| The console says | What to do |
| --- | --- |
| *is the slowest step* | Add another machine of that kind, or fit a Speed Module |
| *cannot keep up with the machines* | Add another Robotic Arm or Item Sorter |
| *is waiting for input* | Bring more material to that step |
| *cannot put its output down* | Empty the chest behind it, or move the items on |
| *is out of energy* | Give the line more power |
| *is too hot and slows down* | Cool it, see [Thermal System](Thermal-System.md) |
| *The line runs well* | Nothing |

**Show** outlines the line in the world for ten seconds and marks the machines the answer is about.

### Programs

- **Run** keeps the line going.
- **Stop** holds every NeroTech machine in it.
- **Target** keeps a number of an item in stock. Click the slot with the item and set the number with **-** and **+** (hold
  Shift for 16, Ctrl for 64). The line stops when that many are in the chests and vaults inside the line, and starts again
  when less than three quarters are left.

With the [NeroLink app](Companion-App.md) you can look at the lines near you on your phone.

Machines go back to normal a moment after a console is removed or its chunk unloads, so a line can never stay stuck.

## See it running

The [demo world](Demo-World.md) has a finished line with a station beside it: press Build and watch. `/nerotech gallery`
builds the same exhibit.

![A finished production line and its copy](https://raw.githubusercontent.com/Neroland/nerotech/main/art/gallery/nerotech_gallery_11_programmable_factory.png)

## For server owners and pack makers

- Settings: `factoryBuildingEnabled`, `factoryBlocksPerSecond`, `factoryEnergyPerBlock` and `factoryMaxBlocks`, see
  [Config](Config.md).
- Blocks in the tag `nerotech:blueprint_never` are never drawn or built.
- Milestone records: `nerotech:first_line_built` and `nerotech:first_line_run`, see
  [NeroQuests Integration](NeroQuests-Integration.md).
- Nothing about players is stored: see [Privacy](Privacy.md).

## See also

- [Automation & Handoff](Automation.md)
- [Analytics](Analytics.md)
- [Overclock Presets](Overclock-Presets.md)
- [Side Config & the Configurator](Side-Config-and-Configurator.md)
- [Home](Home.md)
