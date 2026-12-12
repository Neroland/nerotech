package za.co.neroland.nerotech.menu;

import java.util.List;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import za.co.neroland.nerolandcore.upgrade.UpgradeHints;
import za.co.neroland.nerolandcore.upgrade.UpgradeType;

/**
 * The hover hints for NeroTech's upgrade slots ({@link MachineMenu#upgradeSlotHint()}), in Core's
 * {@link UpgradeHints} format. Each list names only the modules the machine actually reads: Core's Speed and
 * Efficiency Modules where its work rate or energy use scales with them, the Heat Sink Module where it builds up
 * heat, and the Scrubber Module where it pollutes. No NeroTech machine reads Core's Range or Capacity Module.
 *
 * <p>Fixed text from translation keys only, safe on a dedicated server. Add-ons (NeroPower) may reuse
 * {@link #heatSink()} and {@link #scrubber()} in their own {@code UpgradeHints.builder()}.
 */
public final class UpgradeSlotHints {

    private UpgradeSlotHints() {
    }

    /** The Heat Sink Module's item name, for {@code UpgradeHints.Builder#accepts(Component)}. */
    public static Component heatSink() {
        return Component.translatable("item.nerotech.heat_sink_module");
    }

    /** The Scrubber Module's item name, for {@code UpgradeHints.Builder#accepts(Component)}. */
    public static Component scrubber() {
        return Component.translatable("item.nerotech.scrubber_module");
    }

    /** Processing machines: Speed, Efficiency, Heat Sink and Scrubber. The {@link MachineMenu} default. */
    public static List<Component> processing() {
        return UpgradeHints.builder().accepts(UpgradeType.SPEED, UpgradeType.EFFICIENCY)
                .accepts(heatSink()).accepts(scrubber()).build();
    }

    /** Machines that work faster, draw less and heat up but do not pollute: Speed, Efficiency and Heat Sink. */
    public static List<Component> cleanWorker() {
        return UpgradeHints.builder().accepts(UpgradeType.SPEED, UpgradeType.EFFICIENCY).accepts(heatSink()).build();
    }

    /** Fuel-burning generators: Speed, Heat Sink and Scrubber. */
    public static List<Component> burningGenerator() {
        return UpgradeHints.builder().accepts(UpgradeType.SPEED).accepts(heatSink()).accepts(scrubber()).build();
    }

    /** Generators that heat up but do not pollute: Speed and Heat Sink. */
    public static List<Component> cleanGenerator() {
        return UpgradeHints.builder().accepts(UpgradeType.SPEED).accepts(heatSink()).build();
    }

    /** Machines that only scale their rate: Speed. */
    public static List<Component> speedOnly() {
        return UpgradeHints.forTypes(UpgradeType.SPEED);
    }

    /**
     * Machines no module changes (buffers, consoles, sorters, pass-through nodes). The slots still hold modules, so
     * the hint says they have no effect rather than "accepts nothing".
     */
    public static List<Component> noEffect() {
        return List.of(
                Component.translatable("upgrade.nerolandcore.slot.title").withStyle(ChatFormatting.GOLD),
                Component.translatable("nerotech.upgrade_hint.no_effect").withStyle(ChatFormatting.GRAY));
    }
}
