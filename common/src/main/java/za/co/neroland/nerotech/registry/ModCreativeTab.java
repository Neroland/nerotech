package za.co.neroland.nerotech.registry;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.registry.RegistrationProvider.RegistryEntry;

/**
 * NeroTech's own dedicated creative tab, registered cross-loader via {@link RegistrationProvider} over
 * the vanilla {@code CREATIVE_MODE_TAB} registry (mirroring Nerospace's tab). NeroTech no longer pours
 * its items into Core's shared "Neroland" tab — each mod gets its own tab.
 */
public final class ModCreativeTab {

    public static final RegistrationProvider<CreativeModeTab> TABS =
            RegistrationProvider.get(Registries.CREATIVE_MODE_TAB, NeroTechCommon.MOD_ID);

    // NOTE: vanilla CreativeModeTab.builder takes (Row, column); the no-arg overload and
    // withTabsBefore/After are NeoForge-only extensions, so they are avoided here (common = raw vanilla).
    public static final RegistryEntry<CreativeModeTab> NEROTECH = TABS.register("nerotech",
            key -> CreativeModeTab.builder(CreativeModeTab.Row.TOP, 0)
                    .title(Component.translatable("itemGroup.nerotech"))
                    .icon(() -> {
                        ItemLike icon = resolve(ModItems.NERO_GENERATOR_ITEM);
                        return icon != null ? new ItemStack(icon) : ItemStack.EMPTY;
                    })
                    .displayItems((params, output) -> ModItems.creativeContents()
                            .forEach(entry -> accept(output::accept, entry)))
                    .build());

    private ModCreativeTab() {
    }

    /** Logs the "unbound entry skipped" warning once per session, not once per item. */
    private static final AtomicBoolean UNBOUND_LOGGED = new AtomicBoolean();

    /**
     * Resolves a tab entry, or returns {@code null} when its registry object is not bound. On Forge a client that
     * joins a server without NeroTech has every NeroTech id removed by registry sync, so
     * {@code RegistryObject.get()} throws when the tab is built. Skip the entry instead of crashing the creative
     * inventory.
     */
    private static @Nullable ItemLike resolve(Supplier<? extends ItemLike> supplier) {
        try {
            return supplier.get();
        } catch (RuntimeException e) {
            if (UNBOUND_LOGGED.compareAndSet(false, true)) {
                NeroTechCommon.LOGGER.warn("[NeroTech] Skipping creative-tab entries that are not registered in"
                        + " this session (is the server running without NeroTech?)");
            }
            return null;
        }
    }

    /** Adds one entry, or skips it when it is not bound. */
    private static void accept(Consumer<ItemLike> output, Supplier<? extends ItemLike> entry) {
        ItemLike item = resolve(entry);
        if (item != null) {
            output.accept(item);
        }
    }

    /** Force class-load so the static tab registration runs. */
    public static void init() {
    }
}
