package za.co.neroland.nerotech.machine.factory;

import java.util.List;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;

//? if >=1.20.5 {
import net.minecraft.core.component.DataComponentType;
//?} else {
/*import za.co.neroland.nerotech.registry.LegacyItemComponent;
*///?}
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ItemLike;
import net.minecraft.world.level.block.entity.BlockEntityType;

import za.co.neroland.nerolandcore.registry.BlockEntityTypeCompat;

import za.co.neroland.nerotech.api.MachineTypeRegistry;
import za.co.neroland.nerotech.client.AssemblyStationScreen;
import za.co.neroland.nerotech.client.ControlConsoleScreen;
import za.co.neroland.nerotech.client.RendererSink;
import za.co.neroland.nerotech.client.ScreenSink;
import za.co.neroland.nerotech.client.render.AssemblyStationRenderer;
import za.co.neroland.nerotech.client.render.ControlConsoleRenderer;
import za.co.neroland.nerotech.factory.BlueprintItem;
import za.co.neroland.nerotech.factory.BlueprintMarks;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.registry.ModBlockEntities;
import za.co.neroland.nerotech.registry.ModBlocks;
import za.co.neroland.nerotech.registry.ModDataComponents;
import za.co.neroland.nerotech.registry.ModItems;
import za.co.neroland.nerotech.registry.ModMenuTypes;
import za.co.neroland.nerotech.registry.RegistrationProvider.RegistryEntry;

/**
 * The factory family (assembly_station, control_console and the factory_blueprint item). Everything of the family is
 * declared here; {@code registry.FamilyRegistry} wires this class into every central place.
 */
public final class FactoryContent {

    // --- item components -----------------------------------------------------------------------------

    //? if >=1.20.5 {
    /** The drawing on a Factory Blueprint, as its share code. */
    public static final RegistryEntry<DataComponentType<String>> BLUEPRINT = ModDataComponents.COMPONENTS.register(
            "blueprint", key -> DataComponentType.<String>builder().persistent(Codec.STRING).build());
    /** The corners marked with a Factory Blueprint. */
    public static final RegistryEntry<DataComponentType<BlueprintMarks>> MARKS = ModDataComponents.COMPONENTS.register(
            "blueprint_marks", key -> DataComponentType.<BlueprintMarks>builder().persistent(BlueprintMarks.CODEC)
                    .build());
    //?} else {
    /*public static final LegacyItemComponent<String> BLUEPRINT =
            new LegacyItemComponent<>("nerotech:blueprint", Codec.STRING);
    public static final LegacyItemComponent<BlueprintMarks> MARKS =
            new LegacyItemComponent<>("nerotech:blueprint_marks", BlueprintMarks.CODEC);
    *///?}

    // --- blocks --------------------------------------------------------------------------------------

    public static final RegistryEntry<AssemblyStationBlock> ASSEMBLY_STATION =
            ModBlocks.machine("assembly_station", p -> p.noOcclusion(), AssemblyStationBlock::new);
    public static final RegistryEntry<ControlConsoleBlock> CONTROL_CONSOLE =
            ModBlocks.machine("control_console", p -> p.noOcclusion(), ControlConsoleBlock::new);

    // --- items ---------------------------------------------------------------------------------------

    public static final RegistryEntry<BlueprintItem> FACTORY_BLUEPRINT = ModItems.ITEMS.register("factory_blueprint",
            key -> new BlueprintItem(new Item.Properties().setId(key).stacksTo(1)));
    public static final RegistryEntry<BlockItem> ASSEMBLY_STATION_ITEM = ModItems.tooltipBlockItem(
            "assembly_station", ASSEMBLY_STATION, "block.nerotech.assembly_station.tooltip");
    public static final RegistryEntry<BlockItem> CONTROL_CONSOLE_ITEM = ModItems.tooltipBlockItem(
            "control_console", CONTROL_CONSOLE, "block.nerotech.control_console.tooltip");

    // --- block-entity types --------------------------------------------------------------------------

    public static final RegistryEntry<BlockEntityType<AssemblyStationBlockEntity>> ASSEMBLY_STATION_BE =
            ModBlockEntities.BLOCK_ENTITIES.register("assembly_station", key -> BlockEntityTypeCompat.create(
                    AssemblyStationBlockEntity::new, FactoryContent.ASSEMBLY_STATION.get()));
    public static final RegistryEntry<BlockEntityType<ControlConsoleBlockEntity>> CONTROL_CONSOLE_BE =
            ModBlockEntities.BLOCK_ENTITIES.register("control_console", key -> BlockEntityTypeCompat.create(
                    ControlConsoleBlockEntity::new, FactoryContent.CONTROL_CONSOLE.get()));

    // --- menus ---------------------------------------------------------------------------------------

    public static final RegistryEntry<MenuType<AssemblyStationMenu>> ASSEMBLY_STATION_MENU =
            ModMenuTypes.MENUS.register("assembly_station",
                    key -> new MenuType<>((id, inv) -> new AssemblyStationMenu(id, inv), FeatureFlags.VANILLA_SET));
    public static final RegistryEntry<MenuType<ControlConsoleMenu>> CONTROL_CONSOLE_MENU =
            ModMenuTypes.MENUS.register("control_console",
                    key -> new MenuType<>((id, inv) -> new ControlConsoleMenu(id, inv), FeatureFlags.VANILLA_SET));

    private FactoryContent() {
    }

    /** Loads this class, so its entries register. */
    public static void init() {
    }

    /** The station takes energy and items from outside; the console takes neither. */
    public static List<Supplier<BlockEntityType<? extends NeroTechMachineBlockEntity>>> machineTypes(
            MachineTypeRegistry.Surface surface) {
        return switch (surface) {
            case ENERGY, ITEM -> List.of(ASSEMBLY_STATION_BE::get);
            case GAS, FLUID -> List.of();
        };
    }

    /** Client only. */
    public static void screens(ScreenSink sink) {
        sink.register(ASSEMBLY_STATION_MENU.get(), AssemblyStationScreen::new);
        sink.register(CONTROL_CONSOLE_MENU.get(), ControlConsoleScreen::new);
    }

    /** Client only. */
    public static void renderers(RendererSink sink) {
        sink.add(ASSEMBLY_STATION_BE.get(), AssemblyStationRenderer::new);
        sink.add(CONTROL_CONSOLE_BE.get(), ControlConsoleRenderer::new);
    }

    public static List<Supplier<? extends ItemLike>> creativeContents() {
        return List.of(FACTORY_BLUEPRINT, ASSEMBLY_STATION_ITEM, CONTROL_CONSOLE_ITEM);
    }
}
