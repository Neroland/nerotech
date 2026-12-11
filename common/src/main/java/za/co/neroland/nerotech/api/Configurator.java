package za.co.neroland.nerotech.api;

import java.util.Optional;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerolandcore.sideconfig.ConfiguratorItem;

/**
 * Read access to a Configurator stack, so add-ons that pair or configure blocks with the wrench do not
 * import its item or state record. Since 0.16.0 the Configurator is Neroland Core's
 * ({@code nerolandcore:configurator}, {@link ConfiguratorItem}); these reads answer for it. Reads only. A
 * Configurator stores world data only (a mode, a side-config clipboard and a pending link position): no
 * player identity.
 */
public final class Configurator {

    /** A pending link end: the block position and the dimension id it was taken in. */
    public record LinkTarget(BlockPos pos, String dimension) {
    }

    private Configurator() {
    }

    /** Whether {@code stack} is the Configurator (Neroland Core's). */
    public static boolean isConfigurator(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.getItem() instanceof ConfiguratorItem;
    }

    /** Whether the Configurator is in copy/paste mode (false for a fresh tool or any other stack). */
    public static boolean isCopyPasteMode(ItemStack stack) {
        return isConfigurator(stack) && ConfiguratorItem.state(stack).copyPaste();
    }

    /** The stored first end of a pending link, if the Configurator holds one. */
    public static Optional<LinkTarget> linkTarget(ItemStack stack) {
        if (!isConfigurator(stack)) {
            return Optional.empty();
        }
        return ConfiguratorItem.linkSource(stack).map(link -> new LinkTarget(link.toPos(), link.dimension()));
    }
}
