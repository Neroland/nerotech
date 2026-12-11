package za.co.neroland.nerotech.upgrade;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.upgrade.UpgradeContainer;
import za.co.neroland.nerolandcore.upgrade.UpgradeModules;
import za.co.neroland.nerolandcore.upgrade.UpgradeType;

/**
 * NeroTech's own upgrade-module cards (Heat Sink, Scrubber). Core's {@link UpgradeType} is closed, so these
 * are classified by NeroTech ({@link NeroTechModule}): Core's classifier reports {@code null} for them, so
 * Core's modifiers never count them, and the NeroTech machine base reads them through
 * {@link #extraTypeOf(ItemStack)}.
 *
 * <p>Since 0.16.0 the Speed, Efficiency, Range and Capacity Modules are Neroland Core's
 * ({@code nerolandcore:*}, {@link UpgradeModules}); every NeroTech machine classifies them with
 * {@link #CLASSIFIER}, which is Core's, so modules are interchangeable with every other Nero mod's machines.
 */
public class UpgradeModuleItem extends Item {

    /** The classifier every NeroTech machine hands to its Core {@link UpgradeContainer}: Core's shared one. */
    public static final UpgradeContainer.Classifier CLASSIFIER = UpgradeModules.CLASSIFIER;

    private final NeroTechModule extra;

    public UpgradeModuleItem(Properties properties, NeroTechModule extra) {
        super(properties);
        this.extra = extra;
    }

    /** The NeroTech module kind of this card. */
    public NeroTechModule extraType() {
        return this.extra;
    }

    /** @return the NeroTech module kind of {@code stack}, or {@code null}. */
    @Nullable
    public static NeroTechModule extraTypeOf(ItemStack stack) {
        return stack.getItem() instanceof UpgradeModuleItem module ? module.extraType() : null;
    }

    /** @return the Core upgrade type of {@code stack} (Core's cards and {@code neroland:upgrades/*}), or {@code null}. */
    @Nullable
    public static UpgradeType typeOf(ItemStack stack) {
        return UpgradeModules.typeOf(stack);
    }

    /** Any module a machine's upgrade slots accept: one of Core's, or one of NeroTech's own. */
    public static boolean isModule(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof UpgradeModuleItem || UpgradeModules.isModule(stack));
    }
}
