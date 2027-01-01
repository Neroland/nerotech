package za.co.neroland.nerotech.machine;

import java.util.Optional;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.NonNullList;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.fluid.GatedFluidView;
import za.co.neroland.nerolandcore.machine.AbstractMachineBlockEntity;
import za.co.neroland.nerolandcore.sideconfig.Channel;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorTool;
import za.co.neroland.nerolandcore.sideconfig.SideConfig;
import za.co.neroland.nerolandcore.sideconfig.SideConfigComponent;
import za.co.neroland.nerolandcore.sideconfig.SideMode;

import za.co.neroland.nerotech.api.PowerMachine;
import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.heat.ThermalEnvironment;
import za.co.neroland.nerotech.heat.ThermalMath;
import za.co.neroland.nerotech.pollution.PollutionAttributionPrefs;
import za.co.neroland.nerotech.pollution.PollutionManager;
import za.co.neroland.nerotech.registry.ModBlocks;
import za.co.neroland.nerotech.upgrade.UpgradeModuleItem;

/**
 * Shared base for NeroTech's Tier-1 machine block-entities. Extends Core's
 * {@link AbstractMachineBlockEntity} (which supplies the {@code EnergyBuffer}, the
 * {@code UpgradeContainer} and their persistence) and adds the parts a GUI machine needs: a small
 * fixed bank of machine I/O slots, a combined {@link Container} view (machine slots followed by the
 * Core upgrade slots) for the menu, GUI {@link ContainerData} sync, and save/load of the extra state.
 *
 * <p>Energy and upgrades are NOT re-implemented — they come from Core. Subclasses override
 * {@link #tickMachine} and {@link #createMenu}.
 *
 * <p>Add-on seam (0.4.0): the base implements {@link PowerMachine}, NeroTech's stable public read/steer
 * surface, so an add-on machine (NeroPower) that subclasses this gets the API for free and other mods
 * can consume any NeroTech-family machine through the interface alone.
 *
 * <p><b>Add-on stable:</b> add-ons (NeroPower) subclass or read this type directly, so it keeps its
 * public and protected signatures within a 0.x minor like the {@code api} package, and a breaking
 * change bumps the minor and is called out in {@code CHANGELOG.md}. New members may be added.
 */
public abstract class NeroTechMachineBlockEntity extends AbstractMachineBlockEntity
        implements WorldlyContainer, MenuProvider, PowerMachine, ConfiguratorTool.Tunable {

    public static final int UPGRADE_SLOTS = 4;

    protected final int machineSlots;
    protected final NonNullList<ItemStack> items;
    /** Machine I/O slot indices (excludes Core upgrade slots) — the sided handoff face for pipes/logistics. */
    private final int[] machineFaceSlots;

    /** Work progress (ticks) — burn time for generators, processing time for processors. */
    protected int progress;
    protected int maxProgress;

    /**
     * Heat (the consequence axis: the full thermal model):
     * accumulates while working, relaxes toward the location's ambient level (dimension + biome,
     * see {@link za.co.neroland.nerotech.heat.ThermalEnvironment}), conducts to/from adjacent
     * machines, and sheds extra next to coolant blocks.
     */
    protected int heat;

    /** Client-visible heat granularity: sync fires on BUCKET change over heatCapacity, never per raw heat tick. */
    public static final int HEAT_SYNC_BUCKETS = 6;

    /**
     * Client-visible "the machine is working" flag (burning / processing / generating), driven by
     * subclasses from {@link #tickMachine} via {@link #setActive}. BERs gate their dynamic geometry on
     * it. Synced to watching clients only when it flips (see {@link #syncRenderState}).
     */
    protected boolean active;

    /**
     * Client-visible pulse counter for one-shot machines (Auto Crafter craft, Item Sorter sort): each
     * server-side {@link #pulseClient} bumps it, and the BER plays a short animation when the synced
     * value changes. Wraps harmlessly; synced only on change.
     */
    protected int clientPulse;

    /** Last values pushed to clients — the sync-discipline comparators (active flip / heat bucket / pulse). */
    private boolean syncedActive;
    private int syncedHeatBucket;
    private int syncedPulse;

    // --- machine contract C1 (0.8.0): synced readout, progress easing, alarms, transient operator ---
    // Machine-scoped state only. Ride the update tag, only when they change (never per tick).

    /** Ticks a new status must hold before the readout commits to it (stops brownout flicker syncs). */
    private static final int READOUT_SETTLE_TICKS = 3;

    /** The committed analytics status behind {@link #readout()} (server: debounced; client: synced). */
    private MachineStatus readoutStatus = MachineStatus.IDLE;
    /** The committed readout (server: derived each tick; client: synced). */
    private Readout readout = Readout.REST;
    /**
     * The detail lang key committed with {@link #readoutStatus} (null = the plain status), so a BER can
     * tell e.g. "wrong lens" from other stalls. A lang key only — never player data.
     */
    @Nullable
    private String readoutDetail;
    @Nullable
    private String syncedReadoutDetail;
    /** Finished operations, a wrapping counter (update tag only, never saved): drives one-shot sounds/art. */
    private int completions;
    private int syncedCompletions;
    /** Server: the status seen on the last tick and how long it has held. */
    private MachineStatus pendingStatus = MachineStatus.IDLE;
    private int pendingTicks;
    /** Server: progress added per tick, debounced like the status; and the progress-wrap detector. */
    private int progressStep;
    private int pendingStep;
    private int pendingStepTicks;
    private int lastProgressSample;
    private boolean progressWrapped;
    /** Client: the last synced alarm mask (the server computes it live). */
    private int clientAlarmMask;
    /** Last values pushed to clients for the C1 surface. */
    private Readout syncedReadout = Readout.REST;
    private MachineStatus syncedReadoutStatus = MachineStatus.IDLE;
    private int syncedAlarmMask;
    private int syncedProgressStep;
    private int syncedMaxProgress;
    /** Pollution emitted in the current and previous {@link MachineAlarms#POLLUTION_WINDOW_TICKS} window. */
    private long pollutionWindow = Long.MIN_VALUE;
    private int pollutionThisWindow;
    private int pollutionLastWindow;
    /** Client-side progress extrapolation for BERs (never saved). */
    private final ProgressEasing progressEasing = new ProgressEasing();

    /**
     * The player whose interaction or placement last touched this machine, for gate/trophy credit "in
     * the moment" (machine contract, Credit). Never saved, never synced, cleared on unload. Personal
     * data: never log it.
     */
    @Nullable
    private UUID lastOperator;
    /**
     * Set by {@code /nerotech gallery} on every machine it places: an exhibit never records an owner or an
     * operator, so it credits no gate, trophy or statistic. Saved (a plain flag, no player data) so it
     * survives a reload.
     */
    private boolean galleryExhibit;
    /**
     * The machine's active {@code MachineFailureEvents} stage (0 = none), fed by
     * {@link #noteFailureStage(int, boolean)} wherever the machine fires a failure event. Transient: a
     * plain int, never saved or synced (the alarm mask is), no player data.
     */
    private int activeFailureStage;

    // --- client-side BER display state (never saved, never synced; POPIA: pure visuals, no player data).
    // The quarry-renderer easing recipe: the BER eases displayPos toward its target ONCE per game tick
    // (storing the previous tick's value) and lerps by partialTick, so motion is FPS-independent.

    /** Whether the display easing has been seeded (client render thread only). */
    public boolean displayInit;
    /** Current eased display scalar (e.g. the Fabricator arm's traverse position). */
    public double displayPos;
    /** Previous tick's eased display scalar (lerp partner). */
    public double prevDisplayPos;
    /** Game tick the easing last advanced on. */
    public long displayLastTick;
    /** Pulse-change detection: the last synced {@link #renderPulse()} the client renderer consumed... */
    public int clientSeenPulse = Integer.MIN_VALUE;
    /** ...and the game time it arrived (start of the client-side pulse animation). */
    public long clientPulseTime = Long.MIN_VALUE;

    /**
     * Cached positions of adjacent machine BEs for heat conduction. Rebuilt lazily after
     * {@link #invalidateThermalLinks()} (neighbour change / load) — never scanned per tick.
     */
    @Nullable
    private java.util.List<BlockPos> thermalLinks;

    /**
     * Adjacent coolant strength, cached with the links: 1 per natural coolant face (water/ice/snow)
     * and {@value #RADIATOR_COOLANT_WEIGHT} per adjacent Radiator (Stage C coolant loop).
     */
    private int coolantStrength;

    /**
     * A Radiator sheds as much heat as this many natural coolant blocks — the "enhanced coolant"
     * half of the Stage C coolant loop (the active half is the Coolant Pump).
     */
    public static final int RADIATOR_COOLANT_WEIGHT = 4;

    /** Cached ambient heat for this position; refreshed on an interval (dimension never changes in-place). */
    private int ambientCache;
    private long ambientCacheUntil = Long.MIN_VALUE;

    /** Spreads conduction exchanges across ticks so linked pairs don't all fire on the same tick. */
    private final int thermalPhase = Math.floorMod(System.identityHashCode(this) * 31, 1024);

    /** Placing player's UUID — captured only when per-player pollution attribution is enabled. */
    @Nullable
    protected UUID ownerId;

    /**
     * The {@link PollutionAttributionPrefs#erasureEpoch()} this machine last checked its owner
     * against (POPIA/GDPR; see {@link #checkOwnerErasure}). {@code -1} = never since (re)load, so a
     * re-loaded chunk re-checks against erasures that happened while it was unloaded; a bump of the
     * epoch re-checks every loaded machine on its next tick.
     */
    private int ownerErasureEpoch = -1;

    /** Spreads pollution contributions across ticks so machines don't all flush on the same tick. */
    private final int pollutionPhase = Math.floorMod(System.identityHashCode(this), 40);

    /**
     * Stage G analytics window: 60 one-second samples of heat/energy/ops plus the current
     * {@link MachineStatus}. Transient — never persisted, and it leaves the server only inside
     * the menu-open stats payload. Machine-scoped numbers only, no player data (POPIA/GDPR).
     */
    private final MachineStats stats = new MachineStats();

    /** Whether a subclass called {@link #reportStatus} this tick (else the RUNNING/IDLE default applies). */
    private boolean statusReported;

    /**
     * Stage H overclock preset — a free GUI selector trading speed against energy/heat/pollution
     * (see {@link MachinePreset} for the curve). Persisted as its ordinal ({@code "Preset"}), which
     * also rides the BE update tag automatically via {@link #saveAdditional}, so the BER-side heat
     * consequences stay in sync. Synced to menus as {@code ContainerData} index 6.
     */
    protected MachinePreset preset = MachinePreset.BALANCED;

    /** Spreads the once-per-second stats sample across ticks (the pollutionPhase recipe, mod 20). */
    private final int statsPhase = Math.floorMod(System.identityHashCode(this) * 61, 20);

    /**
     * Synced to the menu: [0]=energy permille, [1]=1000, [2]=work permille, [3]=1000 when working,
     * [4]=heat permille, [5]=1000, [6]=preset ordinal ({@link MachinePreset}).
     */
    protected final ContainerData data = new ContainerData() {
        @Override
        public int get(int index) {
            return switch (index) {
                case 0 -> permille(getEnergy().getAmount(), getEnergy().getCapacity());
                case 1 -> 1000;
                case 2 -> permille(progress, maxProgress);
                case 3 -> maxProgress > 0 ? 1000 : 0;
                case 4 -> permille(heat, NeroTechConfig.heatCapacity());
                case 5 -> 1000;
                case 6 -> preset.ordinal();
                // 7+ : machine-specific gauges (Stage C fluid/gas tank levels), permille.
                default -> index >= 7 ? extraData(index - 7) : 0;
            };
        }

        @Override
        public void set(int index, int value) {
            // Client-authoritative sync target is the menu's own SimpleContainerData; nothing to store here.
        }

        @Override
        public int getCount() {
            return 7 + extraDataCount();
        }
    };

    /**
     * How many machine-specific gauges this machine syncs after the seven shared indices (Stage C:
     * fluid/gas tank levels). A menu's client-side {@code SimpleContainerData} must be sized
     * {@code 7 + extraDataCount()} to match.
     */
    protected int extraDataCount() {
        return 0;
    }

    /** Value of machine-specific gauge {@code index} (0-based, permille). */
    protected int extraData(int index) {
        return 0;
    }

    protected NeroTechMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
            int machineSlots) {
        this(type, pos, state, machineSlots,
                NeroTechConfig.machineEnergyCapacity(), NeroTechConfig.machineMaxTransfer());
    }

    /**
     * Explicit-buffer variant for machines whose whole point is a buffer other than the shared
     * Tier-1 one (Stage D's Battery Bank). Everything else — upgrades, side config, heat, analytics
     * — is identical to the standard constructor.
     */
    protected NeroTechMachineBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state,
            int machineSlots, int energyCapacity, int maxTransfer) {
        super(type, pos, state, energyCapacity, maxTransfer, UPGRADE_SLOTS, UpgradeModuleItem.CLASSIFIER);
        this.machineSlots = machineSlots;
        this.items = NonNullList.withSize(machineSlots, ItemStack.EMPTY);
        this.machineFaceSlots = java.util.stream.IntStream.range(0, machineSlots).toArray();
    }

    /**
     * Whether a Stage D {@link GridControllerBlockEntity} may drop this machine to
     * {@link MachinePreset#ECO} during a brownout. Consumers say yes (the default); generators,
     * buffers and passive consoles override to {@code false} — shedding a power <i>source</i> during
     * a shortage would be exactly backwards.
     */
    @Override
    public boolean shedable() {
        return true;
    }

    protected static int permille(long amount, long max) {
        return max <= 0 ? 0 : (int) Math.max(0, Math.min(1000, amount * 1000L / max));
    }

    public ContainerData containerData() {
        return this.data;
    }

    /** Whether a machine I/O slot (0..machineSlots-1) accepts {@code stack}. Override per machine. */
    public boolean canPlaceMachineItem(int slot, ItemStack stack) {
        return true;
    }

    /** Whether a machine I/O slot may be extracted from through a face (e.g. output slots). Override. */
    public boolean canTakeMachineItem(int slot) {
        return false;
    }

    /**
     * Install Core's universal side-config component for this machine and wire it to this BE's own
     * {@link Container} view (machine slots followed by the upgrade slots). Energy is pre-wired by
     * Core. Call once from a subclass constructor after {@code super(...)} with the machine's declared
     * {@link SideConfig}. Persistence + auto-transfer are then handled automatically by Core's tick.
     */
    protected void setupSideConfig(SideConfig config) {
        installSideConfig(config).withItems(() -> this);
    }

    /** True when this machine has an installed side config that declares the item channel. */
    private boolean hasItemSideConfig() {
        SideConfigComponent comp = sideConfig();
        return comp != null && comp.config().has(Channel.ITEM);
    }

    // --- WorldlyContainer: the sided item handoff surface for pipes / NeroLogistics --------------
    // When a side config with an ITEM channel is installed it drives per-face routing; otherwise the
    // legacy all-face exposure applies. Core upgrade slots are never exposed to automation either way.

    @Override
    public int[] getSlotsForFace(net.minecraft.core.Direction side) {
        if (hasItemSideConfig()) {
            return sideConfig().itemSlotsForFace(side);
        }
        return this.machineFaceSlots;
    }

    @Override
    public boolean canPlaceItemThroughFace(int slot, ItemStack stack, @Nullable net.minecraft.core.Direction side) {
        if (hasItemSideConfig()) {
            return side != null && sideConfig().canInsertItem(slot, side) && canPlaceMachineItem(slot, stack);
        }
        return slot < this.machineSlots && canPlaceMachineItem(slot, stack);
    }

    @Override
    public boolean canTakeItemThroughFace(int slot, ItemStack stack, net.minecraft.core.Direction side) {
        if (hasItemSideConfig()) {
            return side != null && sideConfig().canExtractItem(slot, side);
        }
        return slot < this.machineSlots && canTakeMachineItem(slot);
    }

    // --- heat + pollution (consequence systems) ---------------------

    @Override
    protected final void serverTick(Level level, BlockPos pos, BlockState state) {
        // /nerotech budget: read the clock only while a sampling window is open (zero cost otherwise).
        long budgetStart = za.co.neroland.nerotech.command.TickBudget.sampling() ? System.nanoTime() : 0L;
        serverTickBody(level, pos, state);
        if (budgetStart != 0L) {
            za.co.neroland.nerotech.command.TickBudget.record(getType(), System.nanoTime() - budgetStart);
        }
    }

    private void serverTickBody(Level level, BlockPos pos, BlockState state) {
        checkOwnerErasure(level);
        this.statusReported = false;
        if (heldByConsole(level)) {
            setActive(false);
            reportStatus(MachineStatus.IDLE, "nerotech.analytics.status.held");
        } else {
            tickMachine(level, pos, state);
        }
        exchangeMedia(level, pos);
        // Analytics default: RUNNING while visibly working, IDLE otherwise — subclasses that know
        // the sharper cause (STARVED/BLOCKED/THROTTLED/...) reported it from tickMachine.
        if (!this.statusReported) {
            this.stats.status(this.active ? MachineStatus.RUNNING : MachineStatus.IDLE);
        }
        thermalTick(level, pos);
        statsTick(level);
        readoutTick(level);
        syncRenderState(level, pos, state);
    }

    /** Game time until which a Control Console keeps this machine waiting. Transient: a console repeats it. */
    private long heldUntil;

    /**
     * Keep this machine waiting until {@code gameTime} (a Control Console stopping its line). It stays loaded
     * and cools down, but does no work. Never saved, so a machine whose console is gone starts again by itself.
     */
    public void holdUntil(long gameTime) {
        this.heldUntil = gameTime;
    }

    /** Whether a Control Console keeps this machine waiting now. */
    public boolean heldByConsole(Level level) {
        return this.heldUntil > level.getGameTime();
    }

    /** A boost lent by another block (a Field Booster). Transient, see {@link FieldBoost}. */
    private final FieldBoost fieldBoost = new FieldBoost();

    @Override
    public boolean lendBoost(long untilGameTime, int speedPermille, int energyPermille) {
        return this.level != null && !this.level.isClientSide() && shedable()
                && this.fieldBoost.lend(this.level.getGameTime(), untilGameTime, speedPermille, energyPermille);
    }

    @Override
    public boolean boosted() {
        return this.level != null && this.fieldBoost.active(this.level.getGameTime());
    }

    private static final int[] NO_SLOTS = {};

    /**
     * Slots that only show an item and never hold one (a preview, a crafting pattern): they are emptied before
     * the machine drops what it holds, or breaking it would hand the pictures out as items.
     */
    protected int[] ghostSlots() {
        return NO_SLOTS;
    }

    /** Filter slots a Factory Blueprint copies; they hold real items, which the robots take from stock. */
    public int[] blueprintFilterSlots() {
        return NO_SLOTS;
    }

    /** Pattern slots a Factory Blueprint copies; each one is among {@link #ghostSlots()}, so it costs nothing. */
    public int[] blueprintPatternSlots() {
        return NO_SLOTS;
    }

    /** Empties {@link #ghostSlots()}; called when the machine is removed, before its contents drop. */
    void clearGhostSlots() {
        for (int slot : ghostSlots()) {
            this.items.set(slot, ItemStack.EMPTY);
        }
    }

    //? if >=1.21.5 {
    @Override
    public void preRemoveSideEffects(BlockPos pos, BlockState state) {
        clearGhostSlots();
        super.preRemoveSideEffects(pos, state);
    }
    //?}

    /** Per-machine server logic. The thermal exchange runs automatically after this each tick. */
    protected abstract void tickMachine(Level level, BlockPos pos, BlockState state);

    /**
     * Hook run every server tick right after {@link #tickMachine}: machines with fluid or gas tanks hand
     * them to, and draw them from, adjacent blocks here, budgeted with {@link MediumTransfer#due} so the
     * work runs every few ticks rather than every tick. Default: nothing. Added in 0.8.0 (additive).
     */
    protected void exchangeMedia(Level level, BlockPos pos) {
    }

    /** This machine's phase for budgeted work ({@link MediumTransfer#due}), spread across machines. */
    protected final int exchangePhase() {
        return Math.floorMod(System.identityHashCode(this) * 31, MediumTransfer.INTERVAL_TICKS);
    }

    // --- BER client sync (active flag + heat bucket + pulse ride the BE update packet) -----------

    /** Subclasses flag work-in-progress from {@link #tickMachine}; drives the BER "running" animations. */
    protected void setActive(boolean value) {
        this.active = value;
    }

    /** Bump the client pulse counter (one-shot machines); the BER plays a short animation per bump. */
    protected void pulseClient() {
        this.clientPulse = (this.clientPulse + 1) & 0xFFFF;
        // One-shot machines count each pulse as a work op toward the analytics rate.
        this.stats.countOps(1);
    }

    // --- Stage G analytics (menu-open-only sync; see network.MachineStatsPayload) ----------------

    /**
     * Name what currently limits this machine (called from {@link #tickMachine}); the base default
     * (RUNNING while active, IDLE otherwise) applies on any tick without a report, so subclasses
     * only report where they know better.
     */
    @Override
    public void reportStatus(MachineStatus status) {
        this.stats.status(status);
        this.statusReported = true;
        noteReport(status);
    }

    /** The last status this machine named itself, and when: a machine that tries now and then names it only then. */
    private MachineStatus lastReport = MachineStatus.IDLE;
    private long lastReportTime = Long.MIN_VALUE;

    private void noteReport(MachineStatus status) {
        if (this.level != null) {
            this.lastReport = status;
            this.lastReportTime = this.level.getGameTime();
        }
    }

    /** The status this machine named itself within the last {@code ticks}; IDLE when it named none. */
    public MachineStatus recentReport(int ticks) {
        return this.level != null && this.lastReportTime != Long.MIN_VALUE
                && this.level.getGameTime() - this.lastReportTime <= ticks ? this.lastReport : MachineStatus.IDLE;
    }

    /**
     * {@link #reportStatus(MachineStatus)} with a more precise lang key for the analytics line (for
     * example NeroEconomy's refusal reason on {@link MachineStatus#UNPAID}). Lang keys only.
     */
    protected void reportStatus(MachineStatus status, @Nullable String detailKey) {
        this.stats.status(status, detailKey);
        this.statusReported = true;
        noteReport(status);
    }

    /**
     * Count working ticks and take the once-per-second analytics sample on this machine's phase
     * of the 20-tick interval (the pollutionPhase recipe) — never a per-tick array write. The
     * sample includes the machine's regional pollution level (one map lookup per second — a
     * region key is a place, never a person; POPIA/GDPR).
     */
    private void statsTick(Level level) {
        if (this.active) {
            this.stats.countOps(1);
        }
        if ((level.getGameTime() + this.statsPhase) % 20 == 0) {
            int regionPollution = level instanceof ServerLevel serverLevel
                    ? PollutionManager.regionPollution(serverLevel, this.worldPosition) : 0;
            this.stats.sample(heatPermille(), energyPermille(), regionPollution);
        }
    }

    /** The analytics window (server-side read surface for the menu's stats payload). */
    public MachineStats stats() {
        return this.stats;
    }

    /**
     * Signed nominal pollution rate for the analytics panel, per minute (1200 ticks): positive =
     * emits into its region, negative = removes (the Scrubber/Remediator overrides). Computed
     * server-side from config × preset × the contribution interval so the client never duplicates
     * the config math. Default 0 — machines that neither emit nor scrub (Solar Array, Auto
     * Crafter, Item Sorter, Analytics Terminal) inherit it; emitters return
     * {@link #emissionPerMinute()}.
     */
    public int pollutionPerMinute() {
        return 0;
    }

    /**
     * {@link #emitPollution}'s nominal per-minute rate: {@code pollutionPerOperation} × the Stage H
     * preset pollution factor (floor 1, matching emitPollution's scaling), once per
     * {@code pollutionContributionIntervalTicks}. Emitting subclasses return this from
     * {@link #pollutionPerMinute()}.
     */
    protected final int emissionPerMinute() {
        int amount = scaledEmission();
        if (amount <= 0) {
            return 0;
        }
        int interval = Math.max(1, NeroTechConfig.pollutionContributionIntervalTicks());
        return amount * 1200 / interval;
    }

    /**
     * A per-machine cleanliness factor applied on top of the Stage H preset scaling (permille;
     * 1000 = the config rate). Stage D's Bio Generator returns 500 — burning farmed feedstock is
     * half as dirty as burning coal. Machines that neither emit nor scrub never consult it.
     */
    protected int pollutionScalePermille() {
        return 1000;
    }

    /** {@code pollutionPerOperation} × preset × {@link #pollutionScalePermille()}, floored at 1 when non-zero. */
    private int scaledEmission() {
        int amount = NeroTechConfig.pollutionPerOperation();
        if (amount <= 0) {
            return 0;
        }
        // Floor 1 at each step: a polluting machine on Eco (or a clean-burning one) still pollutes;
        // only a config of 0 above disables emission entirely.
        amount = Math.max(1, amount * this.preset.pollutionPermille() / 1000);
        amount = Math.max(1, amount * pollutionScalePermille() / 1000);
        // Scrubber Modules (NeroTech-classified), bounded by scrubberModuleFloorPermille; additive.
        int scrubbed = za.co.neroland.nerotech.upgrade.ModuleMath.pollutionPermille(
                extraModules(za.co.neroland.nerotech.upgrade.NeroTechModule.SCRUBBER),
                NeroTechConfig.scrubberModulePollutionPermille(), NeroTechConfig.scrubberModuleFloorPermille());
        return Math.max(1, amount * scrubbed / 1000);
    }

    /** Heat as permille of capacity (analytics payload scale). */
    public int heatPermille() {
        return permille(this.heat, NeroTechConfig.heatCapacity());
    }

    /** Stored energy as permille of capacity (analytics payload scale). */
    public int energyPermille() {
        return permille(getEnergy().getAmount(), getEnergy().getCapacity());
    }

    /**
     * Hook for subclass-specific synced render state (compare-and-record inside the override; return
     * true when a client-visible visual changed — e.g. the Auto Crafter's hologram item, the Item
     * Sorter's port modes). Called once per server tick; default is never dirty.
     */
    protected boolean renderSyncDirty() {
        return false;
    }

    /**
     * Push a BE update packet when — and only when — the client-visible render surface changed: the
     * active flag flipped, the heat BUCKET moved ({@value #HEAT_SYNC_BUCKETS} buckets over
     * {@code heatCapacity}), the pulse counter bumped, or {@link #renderSyncDirty} reports a change.
     * Never per-tick (the MODELS.md sync discipline).
     */
    private void syncRenderState(Level level, BlockPos pos, BlockState state) {
        int bucket = heatBucket();
        boolean dirty = this.active != this.syncedActive
                || bucket != this.syncedHeatBucket
                || this.clientPulse != this.syncedPulse;
        // Evaluate the hook even when already dirty so its compare-and-record state stays current.
        dirty |= renderSyncDirty();
        dirty |= readoutSyncDirty();
        if (dirty) {
            this.syncedActive = this.active;
            this.syncedHeatBucket = bucket;
            this.syncedPulse = this.clientPulse;
            level.sendBlockUpdated(pos, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Heat as a bucket {@code 0 .. HEAT_SYNC_BUCKETS - 1} ({@code heat * 6 / heatCapacity}): the value
     * that drives heat syncs, the HOT readout and the art's heat tints (machine contract C1).
     */
    public int heatBucket() {
        int capacity = NeroTechConfig.heatCapacity();
        return capacity <= 0 ? 0 : Math.min(HEAT_SYNC_BUCKETS - 1, this.heat * HEAT_SYNC_BUCKETS / capacity);
    }

    /** Whether the machine is visibly working (BER read surface; fed by the update tag client-side). */
    public boolean renderActive() {
        return this.active;
    }

    /** The synced pulse counter (BER read surface; fed by the update tag client-side). */
    public int renderPulse() {
        return this.clientPulse;
    }

    /** Heat as a 0..1 fraction of capacity — the BER heat-glow lerp input. */
    public float heatFraction() {
        int capacity = NeroTechConfig.heatCapacity();
        return capacity <= 0 ? 0.0F : Math.min(1.0F, (float) this.heat / capacity);
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    //? if >=26.4 {
    public CompoundTag getUpdateTag(net.minecraft.core.HolderGetter.Provider registries) {
    //?} else {
    /*public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
    *///?}
        // The full custom save: active + heat for every BER, the machine items (the Auto Crafter
        // hologram reads its grid), and Core's packed side config (super.saveAdditional writes it —
        // the Item Sorter's port-cap tints read it back on the client).
        CompoundTag tag = saveCustomOnly(registries);
        // POPIA/GDPR: the owner's UUID is server-side data — it never rides the update packet to clients.
        tag.remove("OwnerMost");
        tag.remove("OwnerLeast");
        // Machine contract C1: the readout surface rides the update tag only (never written to disk).
        tag.putInt("RdOut", this.readout.ordinal());
        tag.putInt("RdStatus", this.readoutStatus.ordinal());
        tag.putInt("RdAlarms", alarmMask());
        tag.putInt("RdStep", this.progressStep);
        tag.putInt("RdDone", this.completions);
        if (this.readoutDetail != null) {
            tag.putString("RdDetail", this.readoutDetail);
        }
        writeRenderExtras(tag);
        return tag;
    }

    // --- Stage H overclock preset (scaled ONCE, here at the base) --------------------------------

    /** The active overclock preset (server-authoritative; clients read ContainerData index 6). */
    @Override
    public MachinePreset preset() {
        return this.preset;
    }

    /**
     * Apply a preset (server side, from the validated {@code MachinePresetPayload} intent). On a
     * real change it marks the BE dirty and pushes a BE update packet — the same render-sync path
     * {@link #syncRenderState} uses — so watching clients pick the new preset up immediately.
     * Player-driven and rare, so the eager packet is fine.
     */
    @Override
    public void setPreset(MachinePreset newPreset) {
        if (newPreset == null || newPreset == this.preset) {
            return;
        }
        this.preset = newPreset;
        setChanged();
        if (this.level != null && !this.level.isClientSide()) {
            BlockState state = getBlockState();
            this.level.sendBlockUpdated(this.worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    /**
     * Core's Configurator copies the overclock preset alongside the side config: the value is the preset's
     * ordinal ({@link MachinePreset}). Server side only.
     */
    @Override
    public int configuratorTuning() {
        return this.preset.ordinal();
    }

    /** Applies a preset copied with Core's Configurator; an ordinal this machine does not know is ignored. */
    @Override
    public void applyConfiguratorTuning(int tuning) {
        if (tuning >= 0 && tuning < MachinePreset.values().length) {
            setPreset(MachinePreset.byOrdinal(tuning));
        }
    }

    /** Preset work-rate multiplier (a lent boost included) — apply at the machine's work site next to Speed modules. */
    public double presetSpeedFactor() {
        return this.level == null ? this.preset.speedFactor()
                : this.preset.speedFactor() * this.fieldBoost.speedFactor(this.level.getGameTime());
    }

    /** Preset energy-cost multiplier (a lent boost included) — apply at the work site next to Efficiency modules. */
    public double presetEnergyFactor() {
        return this.level == null ? this.preset.energyFactor()
                : this.preset.energyFactor() * this.fieldBoost.energyFactor(this.level.getGameTime());
    }

    /**
     * Add heat, clamped to capacity. The Stage H preset scales the amount here at the base (Eco
     * halves it, Overdrive doubles it — the Overdrive BER glow), with a floor of 1 so a working
     * machine on Eco never becomes heat-free. Public since 0.4.0 as part of {@link PowerMachine}.
     */
    @Override
    public void addHeat(int amount) {
        if (amount > 0) {
            int scaled = Math.max(1, amount * this.preset.heatPermille() / 1000);
            this.heat = Math.min(NeroTechConfig.heatCapacity(), this.heat + scaled);
            setChanged();
        }
    }

    /**
     * Full thermal model, one tick: relax toward ambient (dimension + biome), shed extra next to
     * coolant blocks, and — on this machine's phase of the exchange interval — conduct heat
     * with cached adjacent machines. Costs a few integer ops per tick; the neighbour scan happens
     * only when the link cache was invalidated by a neighbour change.
     */
    protected void thermalTick(Level level, BlockPos pos) {
        int before = this.heat;
        int ambient = ambient(level, pos);

        // Environmental exchange: cool toward ambient when hot, warm toward it when cold.
        this.heat += ThermalMath.ambientStep(this.heat, ambient, NeroTechConfig.thermalEnvLossPermille());

        // Coolant adjacency only ever cools, and never below ambient. The coolant strength is
        // cached alongside the conduction links (rebuilt on neighbour change, not per tick).
        if (this.heat > ambient && this.coolantStrength > 0) {
            this.heat = Math.max(ambient,
                    this.heat - this.coolantStrength * NeroTechConfig.heatDissipationPerTick());
        }

        // Machine-to-machine conduction, on this machine's phase of the interval.
        int interval = NeroTechConfig.thermalExchangeIntervalTicks();
        if ((level.getGameTime() + this.thermalPhase) % interval == 0) {
            if (this.thermalLinks == null) {
                rebuildThermalLinks(level);
            }
            conductWithNeighbours(level);
        }

        this.heat = ThermalMath.clampHeat(this.heat, NeroTechConfig.heatCapacity());
        if (this.heat != before) {
            setChanged();
        }
    }

    /** Ambient heat here, cached and refreshed every 200 ticks (biome/dimension are near-static). */
    protected int ambient(Level level, BlockPos pos) {
        long now = level.getGameTime();
        if (now >= this.ambientCacheUntil) {
            this.ambientCache = ThermalEnvironment.ambientAt(level, pos);
            this.ambientCacheUntil = now + 200;
        }
        return this.ambientCache;
    }

    /**
     * {@link PowerMachine} view of {@link #ambient(Level, BlockPos)} for this machine's own position;
     * the configured default until the machine is in a level.
     */
    @Override
    public int ambient() {
        return this.level == null ? NeroTechConfig.thermalAmbientDefault() : ambient(this.level, this.worldPosition);
    }

    /**
     * Exchange heat with cached adjacent machines ({@link ThermalMath#conductionStep} — moves a
     * share of the temperature difference, symmetric, hot to cold). Both sides of a pair run
     * this on their own phase, so a pair exchanges ~twice per interval; the default
     * conductivity accounts for that.
     */
    private void conductWithNeighbours(Level level) {
        int conductivity = NeroTechConfig.thermalConductivityPermille();
        if (conductivity <= 0 || this.thermalLinks == null) {
            return;
        }
        for (BlockPos neighbourPos : this.thermalLinks) {
            if (level.getBlockEntity(neighbourPos) instanceof NeroTechMachineBlockEntity other) {
                int step = ThermalMath.conductionStep(this.heat, other.heat, conductivity);
                if (step != 0) {
                    int capacity = NeroTechConfig.heatCapacity();
                    this.heat = ThermalMath.clampHeat(this.heat - step, capacity);
                    other.heat = ThermalMath.clampHeat(other.heat + step, capacity);
                    other.setChanged();
                }
            } else {
                // Stale link (machine broken without a neighbour-change reaching us): rebuild next pass.
                this.thermalLinks = null;
                return;
            }
        }
    }

    /** One 6-face scan for machine links + coolant strength — only after invalidation, never per tick. */
    private void rebuildThermalLinks(Level level) {
        java.util.List<BlockPos> links = new java.util.ArrayList<>(6);
        int coolants = 0;
        for (Direction side : Direction.values()) {
            BlockPos neighbourPos = this.worldPosition.relative(side);
            if (level.getBlockEntity(neighbourPos) instanceof NeroTechMachineBlockEntity) {
                links.add(neighbourPos.immutable());
                continue;
            }
            BlockState ns = level.getBlockState(neighbourPos);
            if (ns.is(ModBlocks.RADIATOR.get())) {
                // Purpose-built coolant: a Radiator is worth several natural coolant blocks.
                coolants += RADIATOR_COOLANT_WEIGHT;
            } else if (ns.is(Blocks.WATER) || ns.is(Blocks.ICE) || ns.is(Blocks.PACKED_ICE)
                    || ns.is(Blocks.BLUE_ICE) || ns.is(Blocks.SNOW_BLOCK) || ns.is(Blocks.POWDER_SNOW)) {
                coolants++;
            }
        }
        this.thermalLinks = links;
        this.coolantStrength = coolants;
    }

    /**
     * Coolant-loop extraction (Stage C): remove up to {@code amount} heat, never below {@code floor}.
     * Called by an adjacent {@link CoolantPumpBlockEntity} on the thermal exchange interval — the heat
     * is <b>deleted</b>, which is what the loop's radiators represent. Public since 0.4.0 as part of
     * {@link PowerMachine}, so an add-on coolant loop can drain NeroTech machines too.
     *
     * @return heat actually removed
     */
    @Override
    public int extractHeat(int amount, int floor) {
        if (amount <= 0 || this.heat <= floor) {
            return 0;
        }
        int removed = Math.min(amount, this.heat - floor);
        this.heat -= removed;
        setChanged();
        return removed;
    }

    // --- Stage C fluid/gas surfaces (exposed on Core's FluidLookup / GasLookup seams) ------------

    /**
     * The {@link za.co.neroland.nerolandcore.gas.NeroGasStorage} this machine exposes on
     * {@code side}, or null when it handles no gas. Registered on every loader through Core's gas
     * capability from the {@code api.MachineTypeRegistry} GAS surface.
     */
    @Nullable
    public za.co.neroland.nerolandcore.gas.NeroGasStorage gasStorage(@Nullable Direction side) {
        return null;
    }

    /**
     * The {@link za.co.neroland.nerolandcore.fluid.NeroFluidStorage} this machine exposes on
     * {@code side}, or null when it handles no fluid. Registered on every loader through Core's
     * fluid capability from the {@code api.MachineTypeRegistry} FLUID surface.
     */
    @Nullable
    public za.co.neroland.nerolandcore.fluid.NeroFluidStorage fluidStorage(@Nullable Direction side) {
        return null;
    }

    /**
     * Everything this machine offers on the loaders' <b>standard</b> fluid capability for one face:
     * the fluid tank, plus every gas tank wearing its transport fluid ({@code nerotech:hydrogen} /
     * {@code nerotech:oxygen}, standing for the shared {@code nerospace:oxygen}). Gases are Core {@code Identifier}s, a surface no other mod speaks, so
     * this is what lets a third-party pipe carry them — see
     * {@link za.co.neroland.nerotech.fluid.NeroTechFluids}.
     *
     * <p>Each entry pairs the <b>raw</b> tank with the permissions its face currently allows, rather
     * than a pre-gated tank: a loader's fluid handler is transactional and these tanks are not, so an
     * aborted transfer is undone by moving the fluid back — which a one-way face would refuse, leaving
     * the mutation standing. Tank order is fixed per machine so an index a pipe remembers keeps
     * pointing at the same resource; a closed face refuses both directions instead of disappearing.
     *
     * <p>The default is no fluid surface at all. Override per machine; the list is rebuilt per query.
     */
    public java.util.List<GatedFluidView> standardFluidViews(@Nullable Direction side) {
        return java.util.List.of();
    }

    /**
     * Pair a raw tank with the permissions {@code channel} allows on {@code side}. An unsided query
     * (no face to consult) is permitted wherever <i>any</i> face permits it, so a player's layout
     * still governs what other mods can do rather than being bypassed entirely.
     */
    protected GatedFluidView gatedView(za.co.neroland.nerolandcore.fluid.NeroFluidStorage raw,
            Channel channel, @Nullable Direction side) {
        SideConfigComponent config = sideConfig();
        if (config == null || !config.config().has(channel)) {
            return GatedFluidView.open(raw);
        }
        if (side == null) {
            return new GatedFluidView(raw,
                    () -> anyFaceAllows(config, channel, true),
                    () -> anyFaceAllows(config, channel, false));
        }
        return new GatedFluidView(raw,
                () -> config.config().modeAbsolute(channel, config.facing(), side).canInsert(),
                () -> config.config().modeAbsolute(channel, config.facing(), side).canExtract());
    }

    private static boolean anyFaceAllows(SideConfigComponent config, Channel channel, boolean insert) {
        for (net.minecraft.core.Direction face : net.minecraft.core.Direction.values()) {
            SideMode mode = config.config().modeAbsolute(channel, config.facing(), face);
            if (insert ? mode.canInsert() : mode.canExtract()) {
                return true;
            }
        }
        return false;
    }

    /** Drop the cached conduction links; called by the block on neighbour changes and on load. */
    public void invalidateThermalLinks() {
        this.thermalLinks = null;
    }

    /** True once heat reaches the throttle threshold — processing machines stall until cooled. */
    @Override
    public boolean overheated() {
        return this.heat >= heatThrottleThreshold();
    }

    /**
     * This machine's throttle threshold: {@code heatThrottleThreshold} widened by fitted Heat Sink
     * Modules ({@link za.co.neroland.nerotech.upgrade.ModuleMath#throttleThreshold}, bounded to half the
     * headroom below {@code heatCapacity}). Additive: with no module it is the config value.
     */
    public int heatThrottleThreshold() {
        return za.co.neroland.nerotech.upgrade.ModuleMath.throttleThreshold(NeroTechConfig.heatThrottleThreshold(),
                NeroTechConfig.heatCapacity(), extraModules(za.co.neroland.nerotech.upgrade.NeroTechModule.HEAT_SINK),
                NeroTechConfig.heatSinkModuleHeadroomPermille());
    }

    /** Fitted NeroTech-classified modules of {@code kind} (Core's classifier does not count these). */
    public int extraModules(za.co.neroland.nerotech.upgrade.NeroTechModule kind) {
        int total = 0;
        for (int i = 0; i < upgrades().slots(); i++) {
            ItemStack stack = upgrades().getStack(i);
            if (!stack.isEmpty() && UpgradeModuleItem.extraTypeOf(stack) == kind) {
                total += stack.getCount();
            }
        }
        return total;
    }

    @Override
    public int heat() {
        return this.heat;
    }

    /** The shared heat ceiling ({@code heatCapacity} config) — the denominator of every heat gauge. */
    @Override
    public int heatCapacity() {
        return NeroTechConfig.heatCapacity();
    }

    /** Capture the placing player (only stored when per-player attribution is enabled). */
    public void setOwner(@Nullable UUID owner) {
        this.ownerId = this.galleryExhibit ? null : owner;
    }

    /** Mark this machine as a gallery exhibit (see {@link #isGalleryExhibit()}); drops any owner and operator. */
    public void markGalleryExhibit() {
        this.galleryExhibit = true;
        this.ownerId = null;
        this.lastOperator = null;
        setChanged();
    }

    /** Whether {@code /nerotech gallery} placed this machine: it then credits nothing to anyone. */
    public boolean isGalleryExhibit() {
        return this.galleryExhibit;
    }

    /**
     * Forget the placing player (POPIA/GDPR erasure): the machine becomes unowned, exactly as if
     * attribution had been off at placement. Marks the BE dirty so the save drops the UUID too.
     */
    public void clearOwner() {
        if (this.ownerId != null) {
            this.ownerId = null;
            setChanged();
        }
    }

    /**
     * Owner erasure (POPIA/GDPR): on the first server tick after (re)load, and again whenever an
     * erase request lands while this machine is loaded, check the owner against the pending-erasure
     * set in {@link PollutionAttributionPrefs} and drop it if listed. There is no public list of
     * loaded block entities to sweep from the eraser, so the eraser bumps an epoch and every loaded
     * machine reacts on its next tick; unloaded ones catch up when their chunk comes back. Per tick
     * this is one static int compare — the store lookup happens only when the epoch moved.
     */
    private void checkOwnerErasure(Level level) {
        int epoch = PollutionAttributionPrefs.erasureEpoch();
        if (this.ownerErasureEpoch == epoch) {
            return;
        }
        this.ownerErasureEpoch = epoch;
        if (this.ownerId != null && level instanceof ServerLevel serverLevel
                && PollutionAttributionPrefs.get(serverLevel.getServer()).isPendingErasure(this.ownerId)) {
            clearOwner();
        }
        // The transient operator (credit in the moment) is dropped the same way if they were erased.
        if (this.lastOperator != null && level instanceof ServerLevel serverLevel
                && PollutionAttributionPrefs.get(serverLevel.getServer()).isPendingErasure(this.lastOperator)) {
            this.lastOperator = null;
        }
    }

    /**
     * The placing player's UUID as an {@link Optional} — the {@link PowerMachine} view of
     * {@link #ownerId()}. Personal data: never log it or send it to a client.
     */
    @Override
    public Optional<UUID> owner() {
        return Optional.ofNullable(this.ownerId);
    }

    /**
     * The placing player's UUID, or {@code null} when unknown (attribution was off at placement, or a
     * pre-attribution machine). The NeroLink {@code set_machine_preset} action treats a null owner as
     * "ownership cannot be established" and refuses — never a remote preset change on an unowned
     * machine (POPIA/GDPR + safety).
     */
    @Nullable
    public UUID ownerId() {
        return this.ownerId;
    }

    /**
     * Emit this machine's pollution into its region, batched on a per-machine phase so contributions
     * spread across ticks (never a global per-tick scan). Call from {@link #tickMachine} while working.
     */
    protected void emitPollution(Level level, BlockPos pos) {
        // Stage H preset scaling + the Stage D per-machine cleanliness factor, once at the base.
        int amount = scaledEmission();
        if (amount <= 0 || !(level instanceof ServerLevel serverLevel)) {
            return;
        }
        int interval = NeroTechConfig.pollutionContributionIntervalTicks();
        if ((serverLevel.getGameTime() + this.pollutionPhase) % interval == 0) {
            PollutionManager.record(serverLevel, pos, amount, this.ownerId);
            rollPollutionWindow(serverLevel.getGameTime());
            this.pollutionThisWindow += amount;
        }
    }

    // --- machine contract C1 (0.8.0) -----------------------------------------------------------

    /** Advance the pollution look-back window to {@code gameTime}. */
    private void rollPollutionWindow(long gameTime) {
        long window = gameTime / MachineAlarms.POLLUTION_WINDOW_TICKS;
        if (window != this.pollutionWindow) {
            this.pollutionLastWindow = window == this.pollutionWindow + 1 ? this.pollutionThisWindow : 0;
            this.pollutionThisWindow = 0;
            this.pollutionWindow = window;
        }
    }

    /** Pollution this machine emitted in roughly the last five seconds (server side). */
    public int recentPollution() {
        if (this.level == null) {
            return 0;
        }
        rollPollutionWindow(this.level.getGameTime());
        return Math.max(this.pollutionThisWindow, this.pollutionLastWindow);
    }

    /**
     * Commit the debounced status, the readout and (for {@link #syncsProgress()} machines) the progress
     * step, once per server tick after the thermal step. Integer compares only.
     */
    private void readoutTick(Level level) {
        MachineStatus status = this.stats.status();
        if (status != this.pendingStatus) {
            this.pendingStatus = status;
            this.pendingTicks = 0;
        } else if (this.pendingTicks < READOUT_SETTLE_TICKS) {
            this.pendingTicks++;
        }
        int bucket = heatBucket();
        if (this.pendingTicks >= READOUT_SETTLE_TICKS || Readout.of(status, bucket) == Readout.HOT) {
            this.readoutStatus = status;
            this.readoutDetail = this.stats.statusDetailKey();
        }
        this.readout = Readout.of(this.readoutStatus, bucket);
        if (syncsProgress()) {
            int step = this.progress - this.lastProgressSample;
            this.lastProgressSample = this.progress;
            if (step < 0) {
                this.progressWrapped = true;
            } else {
                if (step != this.pendingStep) {
                    this.pendingStep = step;
                    this.pendingStepTicks = 0;
                } else if (this.pendingStepTicks < READOUT_SETTLE_TICKS) {
                    this.pendingStepTicks++;
                }
                if (this.pendingStepTicks >= READOUT_SETTLE_TICKS && this.readout == Readout.WORK) {
                    this.progressStep = step;
                }
            }
        }
    }

    /** Compare-and-record for the C1 surface; true when watching clients need an update packet. */
    private boolean readoutSyncDirty() {
        int alarms = alarmMask();
        boolean dirty = this.readout != this.syncedReadout
                || this.readoutStatus != this.syncedReadoutStatus
                || alarms != this.syncedAlarmMask
                || !java.util.Objects.equals(this.readoutDetail, this.syncedReadoutDetail)
                || this.completions != this.syncedCompletions;
        if (syncsProgress()) {
            dirty |= this.progressWrapped
                    || (this.readout == Readout.WORK && (this.progressStep != this.syncedProgressStep
                    || this.maxProgress != this.syncedMaxProgress));
        }
        this.progressWrapped = false;
        if (dirty) {
            this.syncedReadout = this.readout;
            this.syncedReadoutStatus = this.readoutStatus;
            if (alarms != this.syncedAlarmMask && this.level instanceof net.minecraft.server.level.ServerLevel sl) {
                za.co.neroland.nerotech.link.MachineAlarmLink.onAlarmMaskChanged(sl, this, this.syncedAlarmMask, alarms);
            }
            this.syncedAlarmMask = alarms;
            this.syncedReadoutDetail = this.readoutDetail;
            this.syncedCompletions = this.completions;
            this.syncedProgressStep = this.progressStep;
            this.syncedMaxProgress = this.maxProgress;
        }
        return dirty;
    }

    /**
     * Whether this machine's progress drives a BER through {@link #progressFraction(float)}: when true
     * the base also syncs on every new operation and on a change of rate (once per operation, never per
     * tick). Progress must count up from 0 to {@code maxProgress}. Default false (generators count fuel
     * down); {@link ProcessingMachineBlockEntity} turns it on.
     */
    protected boolean syncsProgress() {
        return false;
    }

    /** The four-state readout (art direction §2) — synced on change. */
    public Readout readout() {
        return this.readout;
    }

    /** The committed analytics status behind {@link #readout()} (synced on change; lamp-dark test, GUI line). */
    public MachineStatus readoutStatus() {
        return this.readoutStatus;
    }

    /**
     * The detail lang key committed with {@link #readoutStatus()} (synced on change), or null for the
     * plain status — lets a BER show a cause-specific pose (e.g. a missing lens, a depleted deposit).
     */
    @Nullable
    public String readoutDetail() {
        return this.readoutDetail;
    }

    /**
     * Count one finished operation (server side, where the machine actually produced something — an
     * aborted batch never counts). Watching clients get the new count on the next sync and play the
     * completion one-shot (stamp, chime, pour) once per change. Transient; never saved.
     */
    protected void markCompleted() {
        this.completions = (this.completions + 1) & 0xFFFF;
    }

    /** The finished-operation counter (server: live; client: last synced). Compare, never read as a total. */
    public int completions() {
        return this.completions;
    }

    /**
     * Subclass hook: write update-tag-only render fields (machine contract C1 per-machine extras that
     * are not part of the disk save). Called from {@link #getUpdateTag}; never written to disk. Pair it
     * with {@link #renderSyncDirty} so the packet goes out only when one of them changes.
     */
    protected void writeRenderExtras(CompoundTag tag) {
    }

    /**
     * Subclass hook: read the fields {@link #writeRenderExtras} wrote. Called client-side only for an
     * update tag (never for a disk load, which has no C1 surface).
     */
    protected void readRenderExtras(ValueInput input) {
    }

    /** Whether the status lamp is fully dark: no energy for the next step (art direction §2). */
    public boolean lampDark() {
        return Readout.dark(this.readoutStatus);
    }

    /**
     * Work progress 0..1 for a BER, eased between game ticks by {@code partialTick}. Client side it is
     * extrapolated from the last sync (see {@link ProgressEasing}); 0 when idle; frozen mid-stroke
     * while stalled. Machines that do not {@link #syncsProgress()} report the last synced value.
     */
    public float progressFraction(float partialTick) {
        if (this.level != null && this.level.isClientSide() && syncsProgress()) {
            return this.progressEasing.fraction(this.level.getGameTime(), partialTick);
        }
        return this.maxProgress <= 0 ? 0f : Math.min(1f, (float) this.progress / this.maxProgress);
    }

    /**
     * The five Annunciator alarm bits ({@link MachineAlarms}): computed live on the server, the last
     * synced value on the client.
     */
    public int alarmMask() {
        if (this.level == null || this.level.isClientSide()) {
            return this.clientAlarmMask;
        }
        return MachineAlarms.mask(this.readout, this.readoutStatus, recentPollution(),
                NeroTechConfig.annunciatorPollutionThreshold(), failureStageCode());
    }

    /**
     * The machine's active {@code MachineFailureEvents} stage (0 = none), as last reported through
     * {@link #noteFailureStage(int, boolean)}; drives the {@code failing} alarm.
     */
    protected int failureStageCode() {
        return this.activeFailureStage;
    }

    /**
     * Track a {@code MachineFailureEvents} crossing this machine just fired, so the Annunciator's
     * {@code failing} alarm follows the real staged-failure state ({@link MachineAlarms#nextFailureStage}).
     */
    protected final void noteFailureStage(int stage, boolean rising) {
        this.activeFailureStage = MachineAlarms.nextFailureStage(this.activeFailureStage, stage, rising);
    }

    /** The failure episode is over (e.g. a breached shell re-formed): the {@code failing} alarm clears. */
    protected final void clearFailureStage() {
        this.activeFailureStage = 0;
    }

    /** Record the operator in the moment (interaction, menu open or placement). Transient. */
    public void setLastOperator(@Nullable UUID operator) {
        this.lastOperator = operator;
    }

    /**
     * The player whose interaction or placement last touched this machine, for gate/trophy credit; empty
     * after unload. Never saved or synced. Personal data: never log it.
     */
    public Optional<UUID> lastOperator() {
        return Optional.ofNullable(
                za.co.neroland.nerotech.progression.OperatorCredit.creditable(this.galleryExhibit, this.lastOperator));
    }

    @Override
    public void setRemoved() {
        this.lastOperator = null;
        super.setRemoved();
    }

    // --- persistence (Core's super handles energy + upgrades) ----------------

    //? if >=1.21.6 {
    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
    //?} else {
    /*@Override
    protected void saveAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ValueOutput output = ValueOutput.of(tag, registries);
    *///?}
        output.putInt("Progress", this.progress);
        output.putInt("MaxProgress", this.maxProgress);
        output.putInt("Heat", this.heat);
        output.putInt("Preset", this.preset.ordinal());
        output.putBoolean("Active", this.active);
        output.putInt("Pulse", this.clientPulse);
        output.putLong("OwnerMost", this.ownerId == null ? 0L : this.ownerId.getMostSignificantBits());
        output.putLong("OwnerLeast", this.ownerId == null ? 0L : this.ownerId.getLeastSignificantBits());
        if (this.galleryExhibit) {
            output.putBoolean("GalleryExhibit", true);
        }
        for (int i = 0; i < this.items.size(); i++) {
            output.store("Item" + i, ItemStack.OPTIONAL_CODEC, this.items.get(i));
        }
    }

    //? if >=1.21.6 {
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
    //?} else {
    /*@Override
    protected void loadAdditional(net.minecraft.nbt.CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ValueInput input = ValueInput.of(tag, registries);
    *///?}
        this.progress = input.getIntOr("Progress", 0);
        this.maxProgress = input.getIntOr("MaxProgress", 0);
        this.heat = input.getIntOr("Heat", 0);
        this.preset = MachinePreset.byOrdinal(input.getIntOr("Preset", MachinePreset.BALANCED.ordinal()));
        this.active = input.getBooleanOr("Active", false);
        this.clientPulse = input.getIntOr("Pulse", 0);
        long ownerMost = input.getLongOr("OwnerMost", 0L);
        long ownerLeast = input.getLongOr("OwnerLeast", 0L);
        this.ownerId = (ownerMost == 0L && ownerLeast == 0L) ? null : new UUID(ownerMost, ownerLeast);
        this.galleryExhibit = input.getBooleanOr("GalleryExhibit", false);
        if (this.galleryExhibit) {
            this.ownerId = null;
        }
        // A (re)loaded owner is re-checked against the pending-erasure set on the next server tick.
        this.ownerErasureEpoch = -1;
        for (int i = 0; i < this.items.size(); i++) {
            this.items.set(i, input.read("Item" + i, ItemStack.OPTIONAL_CODEC).orElse(ItemStack.EMPTY));
        }
        // Machine contract C1 (update tag only; absent in a disk save, which keeps the defaults).
        int readoutOrdinal = input.getIntOr("RdOut", -1);
        if (readoutOrdinal >= 0) {
            this.readout = Readout.byOrdinal(readoutOrdinal);
            this.readoutStatus = MachineStatus.byOrdinal(input.getIntOr("RdStatus", MachineStatus.IDLE.ordinal()));
            this.clientAlarmMask = input.getIntOr("RdAlarms", 0);
            this.progressStep = input.getIntOr("RdStep", 0);
            this.progressEasing.sync(this.progress, this.maxProgress, this.progressStep,
                    this.readout == Readout.WORK);
            this.completions = input.getIntOr("RdDone", 0);
            String detail = input.getStringOr("RdDetail", "");
            this.readoutDetail = detail.isEmpty() ? null : detail;
            readRenderExtras(input);
        }
    }

    // --- Container (machine slots then Core upgrade slots) -------------------

    @Override
    public int getContainerSize() {
        return this.machineSlots + upgrades().slots();
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < getContainerSize(); i++) {
            if (!getItem(i).isEmpty()) {
                return false;
            }
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        if (slot < this.machineSlots) {
            return this.items.get(slot);
        }
        return upgrades().getStack(slot - this.machineSlots);
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack current = getItem(slot);
        if (current.isEmpty() || amount <= 0) {
            return ItemStack.EMPTY;
        }
        ItemStack taken = current.split(amount);
        if (!taken.isEmpty()) {
            setChanged();
        }
        return taken;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack current = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return current;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        if (slot < this.machineSlots) {
            this.items.set(slot, stack);
            setChanged();
        } else {
            upgrades().setStack(slot - this.machineSlots, stack);
        }
    }

    @Override
    public boolean canPlaceItem(int slot, ItemStack stack) {
        if (slot < this.machineSlots) {
            return canPlaceMachineItem(slot, stack);
        }
        // Core's classifier accepts the Core-typed cards; NeroTech-classified ones (Heat Sink, Scrubber) too.
        return upgrades().isModule(stack) || UpgradeModuleItem.isModule(stack);
    }

    @Override
    public boolean stillValid(Player player) {
        return this.level != null && this.level.getBlockEntity(this.worldPosition) == this
                && player.distanceToSqr(this.worldPosition.getX() + 0.5D, this.worldPosition.getY() + 0.5D,
                this.worldPosition.getZ() + 0.5D) <= 64.0D;
    }

    @Override
    public void clearContent() {
        this.items.clear();
        for (int i = 0; i < upgrades().slots(); i++) {
            upgrades().setStack(i, ItemStack.EMPTY);
        }
    }
}
