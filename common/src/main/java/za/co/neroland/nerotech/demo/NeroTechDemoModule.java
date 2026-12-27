package za.co.neroland.nerotech.demo;

//? if >=26.3 {
import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerolandcore.demo.DemoBuildContext;
import za.co.neroland.nerolandcore.demo.DemoFootprint;
import za.co.neroland.nerolandcore.demo.DemoModule;
import za.co.neroland.nerolandcore.demo.DemoRegistry;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.command.NeroTechCommands;
import za.co.neroland.nerotech.command.gallery.GalleryLayout;
import za.co.neroland.nerotech.command.gallery.GalleryLayout.Bay;
import za.co.neroland.nerotech.command.gallery.GalleryLayout.Kind;
import za.co.neroland.nerotech.command.gallery.GalleryLayout.Part;
import za.co.neroland.nerotech.command.gallery.GalleryPlant;
import za.co.neroland.nerotech.machine.FusionReactorBlockEntity;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;
import za.co.neroland.nerotech.registry.ModBlocks;
import za.co.neroland.nerotech.registry.ModItems;

// NeroTech's exhibit in a Neroland Core Nero Mods Demo world: six stops facing the path through the middle of the
// plot. North: a gas-fed Fusion Reactor and a running Particle Accelerator. South: the Cindersteel line, a Blast
// Foundry heated by a generator, the chip line, and robots that build a copy of a finished line. The bays are the ones /nerotech gallery builds, moved here.
// Fixed offsets only, and nothing about the player is read or stored.
public final class NeroTechDemoModule implements DemoModule {

    private static final DemoFootprint FOOTPRINT = DemoFootprint.of(66, 33);

    // The north stops face south across the path, the south stops face north.
    private static final int NORTH_FRONT = 12;
    private static final int SOUTH_FRONT = 20;

    public static void register() {
        try {
            DemoRegistry.register(new NeroTechDemoModule());
        } catch (RuntimeException | LinkageError e) {
            NeroTechCommon.LOGGER.warn("[NeroTech] demo module not registered: {}", e.getClass().getSimpleName());
        }
    }

    @Override
    public String modId() {
        return NeroTechCommon.MOD_ID;
    }

    @Override
    public Component displayName() {
        return Component.translatable("demo.nerotech.name");
    }

    @Override
    public Identifier icon() {
        return Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "textures/item/quantum_chip.png");
    }

    @Override
    public DemoFootprint footprint() {
        return FOOTPRINT;
    }

    @Override
    public List<Component> guide() {
        return List.of(Component.translatable("demo.nerotech.guide.1"),
                Component.translatable("demo.nerotech.guide.2"),
                Component.translatable("demo.nerotech.guide.3"));
    }

    @Override
    public void build(DemoBuildContext ctx) {
        floor(ctx, 3, 3, 11, 12);
        northBay(ctx, "gas_fusion", 2);
        fuelReactor(ctx);
        sign(ctx, "fusion", 7, 3, NORTH_FRONT);
        floor(ctx, 18, 1, 33, 13);
        NeroTechCommands.placeAcceleratorRing(ctx.level(), ctx.at(20, 1, 7));
        sign(ctx, "accelerator", 26, 4, NORTH_FRONT + 1);
        floor(ctx, 3, 21, 10, 25);
        southBay(ctx, "structural", 3);
        sign(ctx, "steel", 7, 4, SOUTH_FRONT);
        floor(ctx, 13, 21, 25, 25);
        southBay(ctx, "heat_loop", 8);
        sign(ctx, "heat", 20, 5, SOUTH_FRONT);
        floor(ctx, 30, 21, 37, 25);
        southBay(ctx, "semiconductor", 30);
        sign(ctx, "chips", 34, 4, SOUTH_FRONT);
        floor(ctx, 42, 21, 63, 27);
        southBay(ctx, "factory", 41);
        // The visitor presses Build, or the robots would be done long before anybody walks by.
        if (ctx.level().getBlockEntity(ctx.at(46, 1, 23)) instanceof AssemblyStationBlockEntity station) {
            station.stop();
        }
        sign(ctx, "factory", 52, 6, SOUTH_FRONT);
    }

    // A stack of Stellar Cells behind the gas in the injectors, so the plasma is still burning hours later.
    private static void fuelReactor(DemoBuildContext ctx) {
        if (ctx.level().getBlockEntity(ctx.at(7, 4, NORTH_FRONT - 2))
                instanceof FusionReactorBlockEntity reactor) {
            reactor.setItem(FusionReactorBlockEntity.FUEL_SLOT, new ItemStack(ModItems.STELLAR_CELL.get(), 16));
        }
    }

    // Fusion Casing under a stop, so each one reads as its own bay.
    private static void floor(DemoBuildContext ctx, int x0, int z0, int x1, int z1) {
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                ctx.set(ctx.at(x, 0, z), ModBlocks.FUSION_CASING.get().defaultBlockState());
            }
        }
    }

    private static void sign(DemoBuildContext ctx, String stop, int x, int y, int z) {
        ctx.guide(ctx.at(x, y, z), List.of(Component.translatable("demo.nerotech." + stop + ".title"),
                Component.translatable("demo.nerotech." + stop + ".try")));
    }

    // A gallery bay as built, its viewing side toward the path from the south.
    private static void southBay(DemoBuildContext ctx, String id, int x) {
        place(ctx, id, x, SOUTH_FRONT, 1);
    }

    // A gallery bay mirrored north to south, so its fronts face the path from the north.
    private static void northBay(DemoBuildContext ctx, String id, int x) {
        place(ctx, id, x, NORTH_FRONT, -1);
    }

    private static void place(DemoBuildContext ctx, String id, int x, int z, int side) {
        Bay bay = GalleryLayout.bays().stream().filter(b -> b.id().equals(id)).findFirst().orElseThrow();
        List<Part> parts = new ArrayList<>();
        for (Part part : bay.parts()) {
            // The loose, cold pipe stub belongs to the gallery's heat comparison, not to a running line. Without the
            // endless battery the reactor powers its own Coolant Pump, so its buffer never fills and it keeps burning.
            if (part.kind() != Kind.FLOOR && !part.role().equals("pipe.cold")
                    && !(id.equals("gas_fusion") && part.kind() == Kind.CREATIVE_BATTERY)) {
                parts.add(new Part(part.kind(), part.x() - bay.x0() + x, part.y(),
                        z + side * (part.z() - bay.z0()), side < 0 ? opposite(part.facing()) : part.facing(),
                        part.role()));
            }
        }
        BlockPos origin = ctx.origin();
        GalleryPlant.placeExhibit(ctx.level(), origin, parts);
    }

    private static char opposite(char facing) {
        return switch (facing) {
            case 'N' -> 'S';
            case 'S' -> 'N';
            default -> facing;
        };
    }
}
//?}
