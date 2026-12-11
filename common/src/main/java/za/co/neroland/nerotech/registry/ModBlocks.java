package za.co.neroland.nerotech.registry;

import java.util.function.Function;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.Block;
//? if >=26.4 {
import net.minecraft.world.level.block.sounds.BlockSoundSets;
//?} else {
/*import net.minecraft.world.level.block.SoundType;
*///?}
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.fluid.NeroTechLiquid;
import za.co.neroland.nerotech.fluid.NeroTechLiquidBlock;
import za.co.neroland.nerotech.machine.tank.ProcessTankBlock;
import za.co.neroland.nerotech.guide.TechGuideBlock;
import za.co.neroland.nerotech.machine.AcceleratorGuideBlock;
import za.co.neroland.nerotech.machine.AdvancedFabricatorBlock;
import za.co.neroland.nerotech.machine.AnalyticsTerminalBlock;
import za.co.neroland.nerotech.machine.AdvancedOreProcessorBlock;
import za.co.neroland.nerotech.machine.AutoCrafterBlock;
import za.co.neroland.nerotech.machine.BatteryBankBlock;
import za.co.neroland.nerotech.machine.BioGeneratorBlock;
import za.co.neroland.nerotech.machine.ChemicalProcessorBlock;
import za.co.neroland.nerotech.machine.ColliderCoreBlock;
import za.co.neroland.nerotech.machine.ConveyorBeltBlock;
import za.co.neroland.nerotech.machine.CoolantPumpBlock;
import za.co.neroland.nerotech.machine.ElectrolyzerBlock;
import za.co.neroland.nerotech.machine.FabricatorBlock;
import za.co.neroland.nerotech.machine.GasTurbineBlock;
import za.co.neroland.nerotech.machine.GeothermalGeneratorBlock;
import za.co.neroland.nerotech.machine.GridControllerBlock;
import za.co.neroland.nerotech.machine.FusionReactorBlock;
import za.co.neroland.nerotech.machine.ItemSorterBlock;
import za.co.neroland.nerotech.machine.NeroGeneratorBlock;
import za.co.neroland.nerotech.machine.OreProcessorBlock;
import za.co.neroland.nerotech.machine.RemediatorBlock;
import za.co.neroland.nerotech.machine.RoboticArmBlock;
import za.co.neroland.nerotech.machine.ScrubberBlock;
import za.co.neroland.nerotech.machine.SingularityVaultBlock;
import za.co.neroland.nerotech.machine.SolarArrayBlock;
import za.co.neroland.nerotech.machine.WindTurbineBlock;
import za.co.neroland.nerotech.machine.WirelessNodeBlock;
import za.co.neroland.nerotech.registry.RegistrationProvider.RegistryEntry;

/**
 * NeroTech's Tier-1 machine blocks, registered cross-loader through the {@link RegistrationProvider}
 * seam over the vanilla block registry.
 */
public final class ModBlocks {

    public static final RegistrationProvider<Block> BLOCKS =
            RegistrationProvider.get(Registries.BLOCK, NeroTechCommon.MOD_ID);

    public static final RegistryEntry<NeroGeneratorBlock> NERO_GENERATOR =
            register("nero_generator", NeroGeneratorBlock::new);
    public static final RegistryEntry<SolarArrayBlock> SOLAR_ARRAY =
            register("solar_array", SolarArrayBlock::new);
    public static final RegistryEntry<OreProcessorBlock> ORE_PROCESSOR =
            register("ore_processor", OreProcessorBlock::new);
    public static final RegistryEntry<FabricatorBlock> FABRICATOR =
            register("fabricator", FabricatorBlock::new);

    // --- Tier 2/3 (no gate: paced by Starsteel-tier recipes alone) ----------
    public static final RegistryEntry<FusionReactorBlock> FUSION_REACTOR =
            register("fusion_reactor", FusionReactorBlock::new);
    public static final RegistryEntry<AdvancedOreProcessorBlock> ADVANCED_ORE_PROCESSOR =
            register("advanced_ore_processor", AdvancedOreProcessorBlock::new);
    public static final RegistryEntry<AdvancedFabricatorBlock> ADVANCED_FABRICATOR =
            register("advanced_fabricator", AdvancedFabricatorBlock::new);

    // --- Fusion Reactor multiblock structure (Stage E) -----------------------
    /**
     * Structural shell plate for the Fusion Reactor multiblock — a plain full cube, so unlike the
     * machines it KEEPS full-cube occlusion (no {@code noOcclusion}): shell walls should cull
     * their neighbours' hidden faces normally.
     */
    public static final RegistryEntry<Block> FUSION_CASING =
            BLOCKS.register("fusion_casing", key -> new Block(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(3.5F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}
    /**
     * Translucent containment shell — the vanilla-glass property recipe (non-opaque, never view
     * blocking) so the reactor's plasma reads through the multiblock wall.
     */
    public static final RegistryEntry<TransparentBlock> FUSION_CONTAINMENT_GLASS =
            BLOCKS.register("fusion_containment_glass",
                    key -> containmentGlass(BlockBehaviour.Properties.of()
                            .setId(key)
                            .mapColor(MapColor.COLOR_CYAN)
                            .strength(3.5F)
                            .requiresCorrectToolForDrops()
                            //? if >=26.4 {
                            .sound(BlockSoundSets.GLASS)
                            //?} else {
                            /*.sound(SoundType.GLASS)
                            *///?}
                            .noOcclusion()
                            .isValidSpawn((state, level, pos, type) -> false)
                            .isRedstoneConductor((state, level, pos) -> false)
                            .isSuffocating((state, level, pos) -> false)
                            //? if >=26.3 {
                            .isViewBlocking((state, level, pos, box) -> false)));
                            //?} else {
                            /*.isViewBlocking((state, level, pos) -> false)));
                            *///?}

    private static TransparentBlock containmentGlass(BlockBehaviour.Properties properties) {
        //? if >=1.21 {
        return new TransparentBlock(properties);
        //?} else {
        /*return new TransparentBlock(properties) { };
        *///?}
    }

    // --- Particle Accelerator (Stage B; free-form rework) --------------------
    /**
     * Accelerator Guide Coil — the beam-steering block of the free-form accelerator. A plain full
     * cube like {@link #FUSION_CASING}, so it KEEPS full-cube occlusion (no {@code noOcclusion}),
     * with a {@code bend} blockstate cycled by right-click (see
     * {@link za.co.neroland.nerotech.machine.AcceleratorGuideBlock}).
     */
    public static final RegistryEntry<AcceleratorGuideBlock> ACCELERATOR_COIL =
            BLOCKS.register("accelerator_coil", key -> new AcceleratorGuideBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(3.5F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}
    public static final RegistryEntry<ColliderCoreBlock> COLLIDER_CORE =
            register("collider_core", ColliderCoreBlock::new);

    // --- Fluid & gas chain (Stage C) -----------------------------------------
    public static final RegistryEntry<ElectrolyzerBlock> ELECTROLYZER =
            register("electrolyzer", ElectrolyzerBlock::new);
    public static final RegistryEntry<GasTurbineBlock> GAS_TURBINE =
            register("gas_turbine", GasTurbineBlock::new);
    public static final RegistryEntry<ChemicalProcessorBlock> CHEMICAL_PROCESSOR =
            register("chemical_processor", ChemicalProcessorBlock::new);

    // --- Coolant loop (Stage C) ----------------------------------------------
    /**
     * Enhanced passive coolant: a plain full cube (so it KEEPS full-cube occlusion, like the Fusion
     * Casing) that the thermal model recognises as coolant worth
     * {@link za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity#RADIATOR_COOLANT_WEIGHT}
     * natural coolant blocks, and that the Coolant Pump counts to scale its pull rate.
     */
    public static final RegistryEntry<Block> RADIATOR =
            BLOCKS.register("radiator", key -> new Block(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_LIGHT_BLUE)
                    .strength(3.0F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)));
                    //?} else {
                    /*.sound(SoundType.METAL)));
                    *///?}
    public static final RegistryEntry<CoolantPumpBlock> COOLANT_PUMP =
            register("coolant_pump", CoolantPumpBlock::new);

    // --- Power tech (Stage D: the absorbed NeroPower feature set) -------------
    public static final RegistryEntry<WindTurbineBlock> WIND_TURBINE =
            register("wind_turbine", WindTurbineBlock::new);
    public static final RegistryEntry<GeothermalGeneratorBlock> GEOTHERMAL_GENERATOR =
            register("geothermal_generator", GeothermalGeneratorBlock::new);
    public static final RegistryEntry<BioGeneratorBlock> BIO_GENERATOR =
            register("bio_generator", BioGeneratorBlock::new);
    public static final RegistryEntry<BatteryBankBlock> BATTERY_BANK =
            register("battery_bank", BatteryBankBlock::new);
    public static final RegistryEntry<GridControllerBlock> GRID_CONTROLLER =
            register("grid_controller", GridControllerBlock::new);
    public static final RegistryEntry<WirelessNodeBlock> WIRELESS_NODE =
            register("wireless_node", WirelessNodeBlock::new);

    // --- Automation handoff (Stage 5) ---------------------------------------
    public static final RegistryEntry<AutoCrafterBlock> AUTO_CRAFTER =
            register("auto_crafter", AutoCrafterBlock::new);
    public static final RegistryEntry<ItemSorterBlock> ITEM_SORTER =
            register("item_sorter", ItemSorterBlock::new);

    // --- Automation & QoL (Stage E) ------------------------------------------
    /**
     * The Conveyor Belt is the one NeroTech block with no block entity: a flat 4px plate that
     * nudges item entities along its facing. Its own properties (not {@link #machineProperties()}):
     * softer than a machine and never a full cube.
     */
    public static final RegistryEntry<ConveyorBeltBlock> CONVEYOR_BELT =
            BLOCKS.register("conveyor_belt", key -> new ConveyorBeltBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.METAL)
                    .strength(2.0F)
                    .requiresCorrectToolForDrops()
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));
    public static final RegistryEntry<RoboticArmBlock> ROBOTIC_ARM =
            register("robotic_arm", RoboticArmBlock::new);

    // --- Exotic endgame (Stage F) --------------------------------------------
    public static final RegistryEntry<SingularityVaultBlock> SINGULARITY_VAULT =
            register("singularity_vault", SingularityVaultBlock::new);

    // --- Pollution mitigation (Stage F) --------------------------------------
    public static final RegistryEntry<ScrubberBlock> SCRUBBER =
            register("scrubber", ScrubberBlock::new);
    public static final RegistryEntry<RemediatorBlock> REMEDIATOR =
            register("remediator", RemediatorBlock::new);

    // --- Production analytics (Stage G) ---------------------------------------
    public static final RegistryEntry<AnalyticsTerminalBlock> ANALYTICS_TERMINAL =
            register("analytics_terminal", AnalyticsTerminalBlock::new);

    // --- Tech Guide pedestal (Nerospace Star Guide recipe) --------------------
    /**
     * The Tech Guide pedestal — NeroTech's Star Guide. No {@code requiresCorrectToolForDrops}: the
     * self-drop loot must stay reachable by hand (it is pickaxe-mineable for speed, but never
     * tool-locked). Faint glow so the loaded pedestal reads as powered.
     */
    public static final RegistryEntry<TechGuideBlock> TECH_GUIDE =
            BLOCKS.register("tech_guide", key -> new TechGuideBlock(BlockBehaviour.Properties.of()
                    .setId(key)
                    .mapColor(MapColor.COLOR_CYAN)
                    .strength(3.0F, 6.0F)
                    .lightLevel(s -> 7)
                    //? if >=26.4 {
                    .sound(BlockSoundSets.METAL)
                    //?} else {
                    /*.sound(SoundType.METAL)
                    *///?}
                    .noOcclusion()));

    // --- 0.8.0 chemistry: Process Tank + placeable liquids ---------------------
    /** Stackable single-medium tank (fluid or gas); a column of up to 16 shares one level. */
    public static final RegistryEntry<ProcessTankBlock> PROCESS_TANK =
            register("process_tank", ProcessTankBlock::new);

    // Liquid world blocks (placed by the buckets). NeroTechFluids registers first (ModRegistries),
    // so the source fluid is already in the registry on the eager (Fabric) loader.
    public static final RegistryEntry<NeroTechLiquidBlock> CRYO_COOLANT =
            liquid(NeroTechLiquid.CRYO_COOLANT, MapColor.COLOR_LIGHT_BLUE);
    public static final RegistryEntry<NeroTechLiquidBlock> SULFURIC_ACID =
            liquid(NeroTechLiquid.SULFURIC_ACID, MapColor.COLOR_YELLOW);
    public static final RegistryEntry<NeroTechLiquidBlock> POLYMER_RESIN =
            liquid(NeroTechLiquid.POLYMER_RESIN, MapColor.TERRACOTTA_ORANGE);

    private static RegistryEntry<NeroTechLiquidBlock> liquid(NeroTechLiquid liquid, MapColor color) {
        return BLOCKS.register(liquid.id(), key -> new NeroTechLiquidBlock(liquid,
                (net.minecraft.world.level.material.FlowingFluid) liquid.source(),
                liquidProperties(BlockBehaviour.Properties.of().setId(key))
                        .mapColor(color).replaceable()
                        .strength(100.0F).noLootTable()
                        .liquid()));
    }

    private static BlockBehaviour.Properties liquidProperties(BlockBehaviour.Properties properties) {
        //? if >=1.21.9 {
        return properties.noCollision();
        //?} else {
        /*// Vanilla spelled it noCollission() before 1.21.9.
        return properties.noCollission();
        *///?}
    }

    /**
     * Register a machine block with the standard machine properties (metal, 3.5 strength, pickaxe,
     * no occlusion). The seam the 0.8.0 machine families ({@code machine/<family>/<Family>Content})
     * use; registers into this class's {@link #BLOCKS} so loader flushing is unchanged.
     */
    public static <B extends Block> RegistryEntry<B> machine(String name,
            Function<BlockBehaviour.Properties, B> factory) {
        return register(name, factory);
    }

    /**
     * Register a block with caller-adjusted machine properties (shells, glass, pipes): {@code tweak}
     * receives the standard machine properties with the id already set.
     */
    public static <B extends Block> RegistryEntry<B> machine(String name,
            java.util.function.UnaryOperator<BlockBehaviour.Properties> tweak,
            Function<BlockBehaviour.Properties, B> factory) {
        return BLOCKS.register(name, key -> factory.apply(tweak.apply(machineProperties().setId(key))));
    }

    private static <B extends Block> RegistryEntry<B> register(String name,
            Function<BlockBehaviour.Properties, B> factory) {
        return BLOCKS.register(name, key -> factory.apply(machineProperties().setId(key)));
    }

    private static BlockBehaviour.Properties machineProperties() {
        return BlockBehaviour.Properties.of()
                .mapColor(MapColor.METAL)
                .strength(3.5F)
                .requiresCorrectToolForDrops()
                //? if >=26.4 {
                .sound(BlockSoundSets.METAL)
                //?} else {
                /*.sound(SoundType.METAL)
                *///?}
                // Machine models are multi-element, NOT full cubes (Stage D): without this the
                // block still occludes like a full cube, so neighbours cull their touching faces
                // and the world reads see-through around every machine (the gallery x-ray bug).
                .noOcclusion();
    }

    private ModBlocks() {
    }

    /** Force class-load so the static registrations run (eager on Fabric). */
    public static void init() {
    }
}
