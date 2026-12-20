package za.co.neroland.nerotech.forge;

import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
//? if <26.4 {
/*import net.minecraftforge.client.event.EntityRenderersEvent;
*///?}
//? if >=1.21.6 {
import net.minecraftforge.eventbus.api.bus.BusGroup;
//?} else {
/*import net.minecraftforge.eventbus.api.IEventBus;
*///?}
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import za.co.neroland.nerotech.client.AnalyticsTerminalScreen;
import za.co.neroland.nerotech.client.AutoCrafterScreen;
import za.co.neroland.nerotech.client.BatteryBankScreen;
import za.co.neroland.nerotech.client.BioGeneratorScreen;
import za.co.neroland.nerotech.client.ChemicalProcessorScreen;
import za.co.neroland.nerotech.client.ClientBlockEntityRenderers;
import za.co.neroland.nerotech.client.ColliderScreen;
import za.co.neroland.nerotech.client.ElectrolyzerScreen;
import za.co.neroland.nerotech.client.FabricatorScreen;
import za.co.neroland.nerotech.client.GasTurbineScreen;
import za.co.neroland.nerotech.client.GeothermalGeneratorScreen;
import za.co.neroland.nerotech.client.GridControllerScreen;
import za.co.neroland.nerotech.client.ItemSorterScreen;
import za.co.neroland.nerotech.client.NeroGeneratorScreen;
import za.co.neroland.nerotech.client.OreProcessorScreen;
import za.co.neroland.nerotech.client.RemediatorScreen;
import za.co.neroland.nerotech.client.RoboticArmScreen;
import za.co.neroland.nerotech.client.ScrubberScreen;
import za.co.neroland.nerotech.client.SolarArrayScreen;
import za.co.neroland.nerotech.client.TechGuideScreen;
import za.co.neroland.nerotech.client.WindTurbineScreen;
import za.co.neroland.nerotech.client.WirelessNodeScreen;
import za.co.neroland.nerotech.registry.ModMenuTypes;

/** Forge client-only wiring (machine screens + block-entity renderers). */
public final class ForgeClientSetup {

    private ForgeClientSetup() {
    }

    //? if >=26.4 {
    public static void init(BusGroup modBusGroup) {
        FMLClientSetupEvent.getBus(modBusGroup).addListener(ForgeClientSetup::onClientSetup);
        // Particle providers are read once, when vanilla builds its particle resources, so they go in as soon as
        // NeroTech's particle types exist (after its own DeferredRegister, hence LOWEST) instead of at client setup.
        net.minecraftforge.registries.RegisterEvent.getBus(modBusGroup).addListener(
                net.minecraftforge.eventbus.api.listener.Priority.LOWEST, event -> {
                    if (event.getRegistryKey().equals(net.minecraft.core.registries.Registries.PARTICLE_TYPE)) {
                        registerParticles();
                    }
                });
        net.minecraftforge.client.event.ModelEvent.BakeFluidModels.BUS.addListener(ForgeClientSetup::onBakeFluidModels);
    }
    //?} else if >=1.21.9 {
    /*public static void init(BusGroup modBusGroup) {
        FMLClientSetupEvent.getBus(modBusGroup).addListener(ForgeClientSetup::onClientSetup);
        EntityRenderersEvent.RegisterRenderers.BUS.addListener(ForgeClientSetup::onRegisterEntityRenderers);
        net.minecraftforge.client.event.RegisterParticleProvidersEvent.BUS.addListener(ForgeClientSetup::onRegisterParticles);
        //? if >=26.1 {
        net.minecraftforge.client.event.ModelEvent.BakeFluidModels.BUS.addListener(ForgeClientSetup::onBakeFluidModels);
        //?}
    }
    *///?}
    //? if >=1.21.6 && <1.21.9 {
    /*public static void init(BusGroup modBusGroup) {
        FMLClientSetupEvent.getBus(modBusGroup).addListener(ForgeClientSetup::onClientSetup);
        EntityRenderersEvent.RegisterRenderers.getBus(modBusGroup).addListener(ForgeClientSetup::onRegisterEntityRenderers);
        net.minecraftforge.client.event.RegisterParticleProvidersEvent.getBus(modBusGroup).addListener(ForgeClientSetup::onRegisterParticles);
    }
    *///?}
    //? if <1.21.6 {
    /*public static void init(IEventBus modEventBus) {
        modEventBus.addListener(ForgeClientSetup::onClientSetup);
        modEventBus.addListener(ForgeClientSetup::onRegisterEntityRenderers);
        modEventBus.addListener(ForgeClientSetup::onRegisterParticles);
    }
    *///?}

    //? if >=26.4 {
    // 26.4 keeps screens, renderers and particle providers in client registries. Forge 26.4 freezes them before
    // mods load and fires no register event for them, so each registry is opened just long enough to add this
    // mod's entries.
    @SuppressWarnings("unchecked")
    private static <T> void registerClient(net.minecraft.core.Registry<T> registry,
            net.minecraft.resources.Identifier id, T value) {
        net.minecraft.core.MappedRegistry<T> mapped = (net.minecraft.core.MappedRegistry<T>) registry;
        synchronized (mapped) {
            mapped.unfreeze();
            try {
                net.minecraft.core.Registry.register(mapped, id, value);
            } finally {
                mapped.freeze();
            }
        }
    }

    private static <M extends net.minecraft.world.inventory.AbstractContainerMenu,
            U extends net.minecraft.client.gui.screens.Screen & net.minecraft.client.gui.screens.inventory.MenuAccess<M>>
            void screen(net.minecraft.world.inventory.MenuType<? extends M> type, MenuScreens.ScreenConstructor<M, U> ctor) {
        registerClient(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
                net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(type), ctor);
    }

    // Machine BERs through the shared cross-loader seam, straight into the client registry.
    private static void registerRenderers() {
        ClientBlockEntityRenderers.registerAll(new ClientBlockEntityRenderers.Sink() {
            @Override
            public <T extends BlockEntity, S extends BlockEntityRenderState> void register(
                    BlockEntityType<? extends T> type, BlockEntityRendererProvider<T, S> provider) {
                registerClient(net.minecraft.client.core.registries.BuiltInClientRegistries.BLOCK_ENTITY_RENDERER,
                        net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(type), provider);
            }
        });
    }

    // Machine particle providers (sprite sets from particles/<id>.json). A sprite-set provider also needs vanilla's
    // sprite-set entry, which only ParticleResources' private register(registry, type, registration) creates.
    @SuppressWarnings("unchecked")
    private static void registerParticles() {
        net.minecraft.core.MappedRegistry<net.minecraft.client.particle.ParticleProvider<?>> mapped =
                (net.minecraft.core.MappedRegistry<net.minecraft.client.particle.ParticleProvider<?>>)
                        net.minecraft.client.core.registries.BuiltInClientRegistries.PARTICLE_PROVIDER;
        try {
            java.lang.reflect.Method register = net.minecraft.client.particle.ParticleResources.class.getDeclaredMethod(
                    "register", net.minecraft.core.WritableRegistry.class, net.minecraft.core.particles.ParticleType.class,
                    net.minecraft.client.particle.ParticleResources.SpriteParticleRegistration.class);
            register.setAccessible(true);
            synchronized (mapped) {
                mapped.unfreeze();
                try {
                    za.co.neroland.nerotech.client.particle.NeroTechParticles.registerAll((type, factory) -> {
                        net.minecraft.client.particle.ParticleResources.SpriteParticleRegistration<
                                net.minecraft.core.particles.SimpleParticleType> registration = factory::apply;
                        try {
                            register.invoke(null, mapped, type, registration);
                        } catch (ReflectiveOperationException e) {
                            throw new IllegalStateException("Could not register a NeroTech particle provider", e);
                        }
                    });
                } finally {
                    mapped.freeze();
                }
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not register NeroTech's particle providers", e);
        }
    }
    //?} else {
    /*/^* Machine particle providers (sprite sets from {@code particles/<id>.json}). ^/
    private static void onRegisterParticles(net.minecraftforge.client.event.RegisterParticleProvidersEvent event) {
        za.co.neroland.nerotech.client.particle.NeroTechParticles.registerAll(
                (type, factory) -> event.registerSpriteSet(type, factory::apply));
    }

    /^* Machine BERs through the shared cross-loader seam (Nerospace pattern). ^/
    private static void onRegisterEntityRenderers(EntityRenderersEvent.RegisterRenderers event) {
        ClientBlockEntityRenderers.registerAll(new ClientBlockEntityRenderers.Sink() {
            //? if >=1.21.9 {
            @Override
            public <T extends BlockEntity, S extends BlockEntityRenderState> void register(
                    BlockEntityType<? extends T> type, BlockEntityRendererProvider<T, S> provider) {
                event.registerBlockEntityRenderer(type, provider);
            }
            //?} else {
            /^@Override
            public <T extends BlockEntity> void register(
                    BlockEntityType<? extends T> type, BlockEntityRendererProvider<T> provider) {
                event.registerBlockEntityRenderer(type, provider);
            }
            ^///?}
        });
    }
    *///?}

    /**
     * From 26.1 Forge takes a fluid's sprites from a baked fluid model, not its type's client extension:
     * NeroTech's gases (transport identities, seen in tank and pipe GUIs) and its three placeable
     * liquids (source and flowing share one model).
     */
    //? if >=26.1 {
    private static void onBakeFluidModels(net.minecraftforge.client.event.ModelEvent.BakeFluidModels event) {
        // BakeFluidModels sits on Forge's global bus, not NeroTech's mod bus group, so it also fires on the
        // resource reload behind Forge's mod-loading error screen, after loading stopped before NeroTech's
        // DeferredRegisters were flushed. A RegistryObject.get() then throws "Registry Object not present" and
        // the reload crashes over the real error. Bake only fluids that are in the registry.
        for (net.minecraft.resources.Identifier gas : za.co.neroland.nerotech.gas.NeroTechGases.ALL) {
            if (!fluidRegistered(gas.getPath())) {
                continue;
            }
            net.minecraft.world.level.material.Fluid fluid = za.co.neroland.nerotech.fluid.NeroTechFluids.fluidFor(gas);
            event.register(fluid, bakeFluidModel(event, "block/" + gas.getPath() + "_still",
                    "block/" + gas.getPath() + "_flow", gas.getPath()));
        }
        for (za.co.neroland.nerotech.fluid.NeroTechLiquid liquid : za.co.neroland.nerotech.fluid.NeroTechLiquid.values()) {
            //? if >=26.4 {
            if (!fluidRegistered(liquid.id())) {
                continue;
            }
            //?} else {
            /*if (!fluidRegistered(liquid.id()) || !fluidRegistered(liquid.flowingId())) {
                continue;
            }
            *///?}
            net.minecraft.client.renderer.block.FluidModel model =
                    bakeFluidModel(event, liquid.stillTexture(), liquid.flowTexture(), liquid.id());
            event.register(liquid.source(), model);
            event.register(liquid.flowing(), model);
        }
    }

    /** Whether {@code nerotech:<path>} is in the fluid registry (false when mod loading stopped before registration). */
    private static boolean fluidRegistered(String path) {
        return net.minecraft.core.registries.BuiltInRegistries.FLUID.containsKey(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(za.co.neroland.nerotech.NeroTechCommon.MOD_ID, path));
    }

    private static net.minecraft.client.renderer.block.FluidModel bakeFluidModel(
            net.minecraftforge.client.event.ModelEvent.BakeFluidModels event, String still, String flow, String name) {
        net.minecraft.client.resources.model.sprite.Material stillMaterial = new net.minecraft.client.resources.model.sprite.Material(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(za.co.neroland.nerotech.NeroTechCommon.MOD_ID, still));
        net.minecraft.client.resources.model.sprite.Material flowMaterial = new net.minecraft.client.resources.model.sprite.Material(
                net.minecraft.resources.Identifier.fromNamespaceAndPath(za.co.neroland.nerotech.NeroTechCommon.MOD_ID, flow));
        return new net.minecraft.client.renderer.block.FluidModel.Unbaked(stillMaterial, flowMaterial, stillMaterial,
                net.minecraft.client.color.block.BlockTintSources.constant(0xFFFFFFFF))
                .bake(event.materials(), () -> za.co.neroland.nerotech.NeroTechCommon.MOD_ID + ":" + name);
    }
    //?}

    private static void onClientSetup(FMLClientSetupEvent event) {
        event.enqueueWork(ForgeClientSetup::registerScreens);
        //? if >=26.4 {
        event.enqueueWork(ForgeClientSetup::registerRenderers);
        //?}
    }

    private static void registerScreens() {
        //? if >=26.4 {
        screen(ModMenuTypes.NERO_GENERATOR.get(), NeroGeneratorScreen::new);
        screen(ModMenuTypes.SOLAR_ARRAY.get(), SolarArrayScreen::new);
        screen(ModMenuTypes.ORE_PROCESSOR.get(), OreProcessorScreen::new);
        screen(ModMenuTypes.FABRICATOR.get(), FabricatorScreen::new);
        screen(ModMenuTypes.COLLIDER.get(), ColliderScreen::new);
        screen(ModMenuTypes.ELECTROLYZER.get(), ElectrolyzerScreen::new);
        screen(ModMenuTypes.GAS_TURBINE.get(), GasTurbineScreen::new);
        screen(ModMenuTypes.CHEMICAL_PROCESSOR.get(), ChemicalProcessorScreen::new);
        screen(ModMenuTypes.WIND_TURBINE.get(), WindTurbineScreen::new);
        screen(ModMenuTypes.GEOTHERMAL_GENERATOR.get(), GeothermalGeneratorScreen::new);
        screen(ModMenuTypes.BIO_GENERATOR.get(), BioGeneratorScreen::new);
        screen(ModMenuTypes.BATTERY_BANK.get(), BatteryBankScreen::new);
        screen(ModMenuTypes.GRID_CONTROLLER.get(), GridControllerScreen::new);
        screen(ModMenuTypes.WIRELESS_NODE.get(), WirelessNodeScreen::new);
        screen(ModMenuTypes.AUTO_CRAFTER.get(), AutoCrafterScreen::new);
        screen(ModMenuTypes.ITEM_SORTER.get(), ItemSorterScreen::new);
        screen(ModMenuTypes.ROBOTIC_ARM.get(), RoboticArmScreen::new);
        screen(ModMenuTypes.SCRUBBER.get(), ScrubberScreen::new);
        screen(ModMenuTypes.REMEDIATOR.get(), RemediatorScreen::new);
        screen(ModMenuTypes.ANALYTICS_TERMINAL.get(), AnalyticsTerminalScreen::new);
        screen(ModMenuTypes.TECH_GUIDE.get(), TechGuideScreen::new);
        //?} else {
        /*MenuScreens.register(ModMenuTypes.NERO_GENERATOR.get(), NeroGeneratorScreen::new);
        MenuScreens.register(ModMenuTypes.SOLAR_ARRAY.get(), SolarArrayScreen::new);
        MenuScreens.register(ModMenuTypes.ORE_PROCESSOR.get(), OreProcessorScreen::new);
        MenuScreens.register(ModMenuTypes.FABRICATOR.get(), FabricatorScreen::new);
        MenuScreens.register(ModMenuTypes.COLLIDER.get(), ColliderScreen::new);
        MenuScreens.register(ModMenuTypes.ELECTROLYZER.get(), ElectrolyzerScreen::new);
        MenuScreens.register(ModMenuTypes.GAS_TURBINE.get(), GasTurbineScreen::new);
        MenuScreens.register(ModMenuTypes.CHEMICAL_PROCESSOR.get(), ChemicalProcessorScreen::new);
        MenuScreens.register(ModMenuTypes.WIND_TURBINE.get(), WindTurbineScreen::new);
        MenuScreens.register(ModMenuTypes.GEOTHERMAL_GENERATOR.get(), GeothermalGeneratorScreen::new);
        MenuScreens.register(ModMenuTypes.BIO_GENERATOR.get(), BioGeneratorScreen::new);
        MenuScreens.register(ModMenuTypes.BATTERY_BANK.get(), BatteryBankScreen::new);
        MenuScreens.register(ModMenuTypes.GRID_CONTROLLER.get(), GridControllerScreen::new);
        MenuScreens.register(ModMenuTypes.WIRELESS_NODE.get(), WirelessNodeScreen::new);
        MenuScreens.register(ModMenuTypes.AUTO_CRAFTER.get(), AutoCrafterScreen::new);
        MenuScreens.register(ModMenuTypes.ITEM_SORTER.get(), ItemSorterScreen::new);
        MenuScreens.register(ModMenuTypes.ROBOTIC_ARM.get(), RoboticArmScreen::new);
        MenuScreens.register(ModMenuTypes.SCRUBBER.get(), ScrubberScreen::new);
        MenuScreens.register(ModMenuTypes.REMEDIATOR.get(), RemediatorScreen::new);
        MenuScreens.register(ModMenuTypes.ANALYTICS_TERMINAL.get(), AnalyticsTerminalScreen::new);
        MenuScreens.register(ModMenuTypes.TECH_GUIDE.get(), TechGuideScreen::new);
        *///?}
        // 0.8.0 machine families: each family's Content.screens(...) registers its own screens.
        za.co.neroland.nerotech.registry.FamilyRegistry.screens(new za.co.neroland.nerotech.client.ScreenSink() {
            @Override
            public <M extends net.minecraft.world.inventory.AbstractContainerMenu,
                    U extends net.minecraft.client.gui.screens.Screen
                            & net.minecraft.client.gui.screens.inventory.MenuAccess<M>> void register(
                    net.minecraft.world.inventory.MenuType<? extends M> type,
                    net.minecraft.client.gui.screens.MenuScreens.ScreenConstructor<M, U> constructor) {
                //? if >=26.4 {
                screen(type, constructor);
                //?} else {
                /*MenuScreens.register(type, constructor);
                *///?}
            }
        });
    }
}
