package za.co.neroland.nerotech.menu;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.upgrade.HintedSlot;
import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.machine.ProcessingMachineBlockEntity;
import za.co.neroland.nerotech.network.MachineStatsPayload;
import za.co.neroland.nerotech.network.NeroTechNetwork;

/**
 * Shared base for NeroTech machine menus. Lays out the upgrade-module slots and the player inventory,
 * exposes the synced {@link ContainerData} (energy + work progress as permille for short-safe sync),
 * and implements a standard shift-click transfer between the machine block and the player inventory.
 * Subclasses add their machine-specific I/O slots in index order before calling {@link #addUpgradeAndPlayerSlots}.
 *
 * <p>Stage G analytics ride the menu: on the server ctor path (live block-entity container + a
 * {@link ServerPlayer} inventory) {@link #broadcastChanges()} pushes the machine's analytics
 * payload to that one viewer every {@value #STATS_SYNC_TICKS} ticks while the menu is open —
 * analytics never broadcast to non-viewers, and nothing here carries player data (POPIA/GDPR).
 *
 * <h2>Add-on GUI contract (stable within 0.x)</h2>
 * The synced {@link ContainerData} layout, produced server-side by
 * {@code NeroTechMachineBlockEntity}'s {@code data} and read back here, is the extension point
 * add-ons (NeroPower) build machine GUIs on. Within a 0.x minor NeroTech keeps these indices, and
 * the {@code extraDataCount()} / {@code extraData(int)} hooks, unchanged:
 * <table>
 *   <caption>Shared ContainerData indices</caption>
 *   <tr><th>Index</th><th>Value</th><th>Read via</th></tr>
 *   <tr><td>0</td><td>energy stored, permille of capacity</td><td>{@link #energyPermille()}</td></tr>
 *   <tr><td>1</td><td>constant 1000 (energy denominator)</td><td>{@link #energyFraction()}</td></tr>
 *   <tr><td>2</td><td>work progress, permille of {@code maxProgress}</td><td>{@link #workFraction()}</td></tr>
 *   <tr><td>3</td><td>1000 while a job is running ({@code maxProgress > 0}), else 0</td>
 *       <td>{@link #working()}</td></tr>
 *   <tr><td>4</td><td>heat, permille of the configured {@code heatCapacity}</td>
 *       <td>{@link #heatFraction()}</td></tr>
 *   <tr><td>5</td><td>constant 1000 (heat denominator)</td><td>{@link #heatFraction()}</td></tr>
 *   <tr><td>6</td><td>overclock preset ordinal ({@code MachinePreset})</td><td>{@link #presetOrdinal()}</td></tr>
 * </table>
 * Indices {@code 7} and up are machine-specific: index {@code 7 + i} is the block entity's
 * {@code extraData(i)} (by convention permille, e.g. tank levels; a machine may document another
 * scale), for {@code i} in {@code 0 .. extraDataCount() - 1}. Read them with
 * {@link #extraFraction(int)} / {@link #extraValue(int)}, which take the 0-based extra index.
 *
 * <p>A menu subclass must size its client-side {@code SimpleContainerData} as
 * {@code 7 + extraDataCount()} of its block entity (plain machines use {@code 7}), so the server
 * and client containers agree; values ride {@code ContainerData}'s short-range sync, so keep each
 * value within a short. {@code MachineScreen} renders indices 0..6 for every machine; add-on screens
 * draw their extra gauges from 7+.
 *
 * <h2>Gauge tail (0.8.0, additive)</h2>
 * After the block entity's own values this menu appends {@value #TAIL_COUNT} more, read by the gauge
 * tooltips (art direction §9: amount / capacity with units): stored energy and capacity in NE, raw heat,
 * heat capacity and the safe limit, and the configured capacity of the legacy (permille-only) fluid and
 * gas tanks. Each value is split into two 15-bit halves ({@link ProcessingMachineBlockEntity#hi} /
 * {@link ProcessingMachineBlockEntity#lo}) because ContainerData travels as shorts. Both sides append the
 * tail in this constructor, so add-on menus get it without any change and their own indices stay put.
 * Machine-scoped numbers only, never player data.
 */
public abstract class MachineMenu extends AbstractContainerMenu {

    protected final Container container;
    protected final ContainerData data;
    /** The gauge tail appended after {@link #data} (see the class doc); computed live server side. */
    private final ContainerData gaugeTail;
    protected final int machineSlots;
    protected final int totalNonPlayer;

    /**
     * The machine's world position. Set server-side when the backing container is the live block-entity;
     * the client receives it via {@code network.MachineMenuPosPayload} right after the menu opens (the
     * screen keeps a looked-at-block fallback), so the Side Config tab can target this machine. World/block
     * data only — never a player identity (POPIA/GDPR).
     */
    @Nullable
    private BlockPos machinePos;

    /** Interval (ticks) between analytics pushes while the menu is open (matches the 1 Hz sampling). */
    protected static final int STATS_SYNC_TICKS = 20;

    /** The one viewer to stream analytics to — set on the server ctor path only, never synced. */
    @Nullable
    private ServerPlayer statsViewer;
    /** The live machine behind this menu (server ctor path only). */
    @Nullable
    private NeroTechMachineBlockEntity statsSource;
    /** Ticks until the next analytics push; starts at 0 so the first broadcast populates the GUI. */
    private int statsCountdown;

    protected MachineMenu(MenuType<?> type, int id, Container container, ContainerData data, int machineSlots) {
        super(type, id);
        this.container = container;
        this.data = data;
        this.machineSlots = machineSlots;
        this.totalNonPlayer = container.getContainerSize();
        if (container instanceof BlockEntity be) {
            this.machinePos = be.getBlockPos();
        }
        // Vanilla data-slot sync: without this the client's SimpleContainerData stays zeroed and
        // every gauge reads empty (the known 26.x "missing addDataSlots = dead gauges" gotcha).
        this.addDataSlots(data);
        this.gaugeTail = container instanceof NeroTechMachineBlockEntity machine
                ? new GaugeTail(machine) : new SimpleContainerData(TAIL_COUNT);
        this.addDataSlots(this.gaugeTail);
    }

    /** The machine's position, or {@code null} if not yet known (client before resolution). */
    @Nullable
    public BlockPos machinePos() {
        return this.machinePos;
    }

    /** Client-side: record the resolved machine position so the Side Config tab can target it. */
    public void setMachinePos(BlockPos pos) {
        this.machinePos = pos;
    }

    /**
     * Capture the analytics push target: on the server ctor path the backing container is the live
     * machine block-entity and the inventory belongs to a {@link ServerPlayer}. Called by every
     * subclass ctor (both paths) — the client path simply matches neither test.
     */
    protected void captureStatsTarget(Inventory playerInventory) {
        if (playerInventory.player instanceof ServerPlayer serverPlayer
                && this.container instanceof NeroTechMachineBlockEntity machine) {
            this.statsViewer = serverPlayer;
            this.statsSource = machine;
        }
    }

    /** Sends the next snapshot with the next tick, after a button changed what the viewer looks at. */
    protected void refreshStats() {
        this.statsCountdown = 0;
    }

    /**
     * Vanilla calls this once per server tick while the menu is open — the seam for the Stage G
     * analytics stream: every {@value #STATS_SYNC_TICKS} ticks, push this machine's snapshot to
     * the one viewing player.
     */
    @Override
    public void broadcastChanges() {
        super.broadcastChanges();
        if (this.statsViewer == null || this.statsSource == null) {
            return; // client instance, or a menu without a live machine behind it
        }
        if (--this.statsCountdown > 0) {
            return;
        }
        this.statsCountdown = STATS_SYNC_TICKS;
        NeroTechNetwork.sendToPlayer(this.statsViewer, analyticsPayload(this.statsSource));
    }

    /**
     * The analytics payload this menu streams while open. Default: the per-machine stats snapshot;
     * the Analytics Terminal menu overrides this with its dashboard payload.
     */
    protected CustomPacketPayload analyticsPayload(NeroTechMachineBlockEntity machine) {
        return MachineStatsPayload.of(this.containerId, machine);
    }

    /** Add the upgrade-module slots (right column) then the player inventory + hotbar. */
    protected void addUpgradeAndPlayerSlots(Inventory playerInventory) {
        // Upgrade modules: a tidy 2×2 block in the top-right of the machine area (clear of the gauges).
        addUpgradeAndPlayerSlots(playerInventory, 138, 18, 2, 84);
    }

    /**
     * {@link #addUpgradeAndPlayerSlots(Inventory)} with the layout spelled out (0.8.0 processing screens,
     * tall 176×186 panels): upgrade slots in a grid of {@code upgradeColumns} from
     * ({@code upgradeX}, {@code upgradeY}), player inventory from {@code playerY} with the hotbar 58 below.
     */
    protected void addUpgradeAndPlayerSlots(Inventory playerInventory, int upgradeX, int upgradeY,
            int upgradeColumns, int playerY) {
        captureStatsTarget(playerInventory);
        int upgrades = this.totalNonPlayer - this.machineSlots;
        int columns = Math.max(1, upgradeColumns);
        for (int i = 0; i < upgrades; i++) {
            int col = i % columns;
            int row = i / columns;
            this.addSlot(createUpgradeSlot(this.machineSlots + i, upgradeX + col * 18, upgradeY + row * 18));
        }
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                //? if >=26.4 {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, playerY + row * 18,
                        Slot.Section.INVENTORY));
                //?} else {
                /*this.addSlot(new Slot(playerInventory, col + row * 9 + 9, 8 + col * 18, playerY + row * 18));
                *///?}
            }
        }
        for (int col = 0; col < 9; col++) {
            //? if >=26.4 {
            this.addSlot(new Slot(playerInventory, col, 8 + col * 18, playerY + 58, Slot.Section.HOTBAR));
            //?} else {
            /*this.addSlot(new Slot(playerInventory, col, 8 + col * 18, playerY + 58));
            *///?}
        }
    }

    // --- upgrade slot hint (0.17.0, additive) -------------------------------------------------------

    /** The hint lines, built once on first hover (never at construction: subclass fields may not be set yet). */
    @Nullable
    private List<Component> upgradeHintCache;

    /**
     * An upgrade-module slot at container index {@code containerSlot}: placement is the container's
     * ({@code canPlaceItem}), and while it is empty and hovered the screen shows {@link #upgradeSlotHint()}.
     * Menus that lay out their own upgrade slots call this instead of {@code new PredicateSlot(...)}.
     */
    protected Slot createUpgradeSlot(int containerSlot, int x, int y) {
        return new UpgradeSlot(this.container, containerSlot, x, y, this);
    }

    /**
     * What this machine's upgrade slots accept, as the hover lines of an empty upgrade slot (Core's
     * {@code UpgradeHints} format). The default is what the shared processing base reads: Speed and Efficiency
     * Modules, the Heat Sink Module and the Scrubber Module ({@link UpgradeSlotHints#processing()}). Override in a
     * menu whose machine reads a different set, returning {@link UpgradeSlotHints} or your own
     * {@code UpgradeHints.builder()...build()}. Called on both sides; build Components only (no client classes,
     * no player data). Add-on API: stable within a 0.x minor.
     */
    protected List<Component> upgradeSlotHint() {
        return UpgradeSlotHints.processing();
    }

    /** {@link #upgradeSlotHint()}, built once per menu. */
    public final List<Component> upgradeSlotHintLines() {
        List<Component> lines = this.upgradeHintCache;
        if (lines == null) {
            List<Component> built = upgradeSlotHint();
            lines = built == null ? List.<Component>of() : built;
            this.upgradeHintCache = lines;
        }
        return lines;
    }

    // --- synced data (permille; see NeroTechMachineBlockEntity) --------------

    public int energyPermille() {
        return this.data.get(0);
    }

    public float energyFraction() {
        return this.data.get(1) <= 0 ? 0f : (float) this.data.get(0) / this.data.get(1);
    }

    public float workFraction() {
        return this.data.get(3) <= 0 ? 0f : this.data.get(2) / 1000f;
    }

    public boolean working() {
        return this.data.get(3) > 0;
    }

    public float heatFraction() {
        return this.data.get(5) <= 0 ? 0f : this.data.get(4) / (float) this.data.get(5);
    }

    /** The synced Stage H overclock preset ordinal (index 6; see {@code MachinePreset.byOrdinal}). */
    public int presetOrdinal() {
        return this.data.get(6);
    }

    /**
     * A machine-specific synced gauge (Stage C fluid/gas tanks) as a 0..1 fraction — index 0 is the
     * first value after the seven shared ones. Returns 0 for machines that sync none.
     */
    public float extraFraction(int index) {
        int i = 7 + index;
        return i < this.data.getCount() ? Math.max(0f, Math.min(1f, this.data.get(i) / 1000f)) : 0f;
    }

    /**
     * The raw value of a machine-specific synced int (Stage D's Grid Controller status readouts),
     * for gauges whose value is a count or a flag rather than a 0..1000 fraction. Returns 0 for
     * machines that sync none.
     */
    public int extraValue(int index) {
        int i = 7 + index;
        return i < this.data.getCount() ? this.data.get(i) : 0;
    }

    // --- gauge tail (0.8.0): absolute amounts for the gauge tooltips -----------------------------

    /** Tail index: stored energy, upper half. */
    public static final int TAIL_ENERGY = 0;
    /** Tail index: energy capacity, upper half. */
    public static final int TAIL_ENERGY_CAPACITY = 2;
    /** Tail index: raw heat, upper half. */
    public static final int TAIL_HEAT = 4;
    /** Tail index: heat capacity (the gauge scale), upper half. */
    public static final int TAIL_HEAT_CAPACITY = 6;
    /** Tail index: the heat throttle threshold (top of the safe band), upper half. */
    public static final int TAIL_HEAT_SAFE = 8;
    /** Tail index: the configured legacy fluid tank capacity in mB, upper half. */
    public static final int TAIL_FLUID_CAPACITY = 10;
    /** Tail index: the configured legacy gas tank capacity in mB, upper half. */
    public static final int TAIL_GAS_CAPACITY = 12;
    /** Values in the gauge tail (pairs of 15-bit halves). */
    public static final int TAIL_COUNT = 14;

    private long tail(int index) {
        return ProcessingMachineBlockEntity.join(this.gaugeTail.get(index), this.gaugeTail.get(index + 1));
    }

    /** Stored energy in NE (clamped to about a billion by the 30-bit sync). */
    public long energyStored() {
        return tail(TAIL_ENERGY);
    }

    /** Energy capacity in NE (0 for a machine without a buffer). */
    public long energyCapacity() {
        return tail(TAIL_ENERGY_CAPACITY);
    }

    /** Raw heat. */
    public long heatRaw() {
        return tail(TAIL_HEAT);
    }

    /** Heat capacity in raw units (the heat gauge's full scale). */
    public long heatCapacityRaw() {
        return tail(TAIL_HEAT_CAPACITY);
    }

    /** The heat at which the machine starts to throttle — the top of its safe band. */
    public long heatSafeLimit() {
        return tail(TAIL_HEAT_SAFE);
    }

    /** Capacity in mB of a legacy fluid tank (Electrolyzer water), whose gauge syncs permille only. */
    public long legacyFluidCapacity() {
        return tail(TAIL_FLUID_CAPACITY);
    }

    /** Capacity in mB of a legacy gas tank (Electrolyzer, Gas Turbine, Chemical Processor). */
    public long legacyGasCapacity() {
        return tail(TAIL_GAS_CAPACITY);
    }

    /** Server-side tail: read live from the machine every broadcast (cheap getters, no allocation). */
    private static final class GaugeTail implements ContainerData {

        private final NeroTechMachineBlockEntity machine;

        GaugeTail(NeroTechMachineBlockEntity machine) {
            this.machine = machine;
        }

        private long value(int pair) {
            return switch (pair) {
                case TAIL_ENERGY -> this.machine.getEnergy().getAmount();
                case TAIL_ENERGY_CAPACITY -> this.machine.getEnergy().getCapacity();
                case TAIL_HEAT -> this.machine.heat();
                case TAIL_HEAT_CAPACITY -> this.machine.heatCapacity();
                case TAIL_HEAT_SAFE -> this.machine.heatThrottleThreshold();
                case TAIL_FLUID_CAPACITY -> NeroTechConfig.machineFluidCapacity();
                case TAIL_GAS_CAPACITY -> NeroTechConfig.machineGasCapacity();
                default -> 0L;
            };
        }

        @Override
        public int get(int index) {
            if (index < 0 || index >= TAIL_COUNT) {
                return 0;
            }
            long v = value(index & ~1);
            return (index & 1) == 0 ? ProcessingMachineBlockEntity.hi(v) : ProcessingMachineBlockEntity.lo(v);
        }

        @Override
        public void set(int index, int value) {
            // Server side reads live; the client's SimpleContainerData is the sync target.
        }

        @Override
        public int getCount() {
            return TAIL_COUNT;
        }
    }

    /**
     * The live machine behind this menu — non-null only on the server ctor path (the same target
     * the analytics stream uses). The preset intent handler resolves its machine through this, so
     * a client can only ever re-preset the machine of the menu it actually has open.
     */
    @Nullable
    public NeroTechMachineBlockEntity serverMachine() {
        return this.statsSource;
    }

    @Override
    public boolean stillValid(Player player) {
        return this.container.stillValid(player);
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack result = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot != null && slot.hasItem()) {
            ItemStack stack = slot.getItem();
            result = stack.copy();
            int playerStart = this.totalNonPlayer;
            int playerEnd = playerStart + 36;
            if (index < playerStart) {
                if (!this.moveItemStackTo(stack, playerStart, playerEnd, true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(stack, 0, playerStart, false)) {
                return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }
        }
        return result;
    }

    /** A slot that defers placement validity to the backing container ({@code canPlaceItem}). */
    protected static class PredicateSlot extends Slot {
        public PredicateSlot(Container container, int index, int x, int y) {
            //? if >=26.4 {
            super(container, index, x, y, Slot.Section.INPUT);
            //?} else {
            /*super(container, index, x, y);
            *///?}
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return this.container.canPlaceItem(this.getContainerSlot(), stack);
        }
    }

    /**
     * An upgrade-module slot: a {@link PredicateSlot} that is also Core's {@link HintedSlot}, so an empty one shows
     * its menu's {@link MachineMenu#upgradeSlotHint()} on hover.
     */
    protected static class UpgradeSlot extends PredicateSlot implements HintedSlot {
        private final MachineMenu menu;

        public UpgradeSlot(Container container, int index, int x, int y, MachineMenu menu) {
            super(container, index, x, y);
            this.menu = menu;
        }

        @Override
        public List<Component> slotHint() {
            return this.menu.upgradeSlotHintLines();
        }
    }

    /** An output slot: never accepts manual placement. */
    protected static class OutputSlot extends Slot {
        public OutputSlot(Container container, int index, int x, int y) {
            //? if >=26.4 {
            super(container, index, x, y, Slot.Section.RESULT);
            //?} else {
            /*super(container, index, x, y);
            *///?}
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }
    }

    /**
     * A display/sync-only slot: never picked up or placed into. Used to sync server-written stacks
     * (recipe previews, lock templates) to the client through vanilla's slot sync — position it
     * off-panel (negative x) when it should not be visible.
     */
    protected static class GhostSlot extends Slot {
        public GhostSlot(Container container, int index, int x, int y) {
            //? if >=26.4 {
            super(container, index, x, y, Slot.Section.CONTAINER);
            //?} else {
            /*super(container, index, x, y);
            *///?}
        }

        @Override
        public boolean mayPlace(ItemStack stack) {
            return false;
        }

        @Override
        public boolean mayPickup(Player player) {
            return false;
        }

        @Override
        public int getMaxStackSize() {
            return 1;
        }
    }
}
