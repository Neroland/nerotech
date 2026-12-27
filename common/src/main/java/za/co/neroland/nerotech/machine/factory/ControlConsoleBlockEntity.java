package za.co.neroland.nerotech.machine.factory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintBlocks;
import za.co.neroland.nerotech.factory.BlueprintItem;
import za.co.neroland.nerotech.factory.BlueprintMarks;
import za.co.neroland.nerotech.factory.LineAnalysis;
import za.co.neroland.nerotech.factory.LinePlan;
import za.co.neroland.nerotech.factory.TargetRule;
import za.co.neroland.nerotech.machine.ItemSorterBlockEntity;
import za.co.neroland.nerotech.machine.MachineStatus;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.machine.RoboticArmBlockEntity;
import za.co.neroland.nerotech.machine.SingularityVaultBlockEntity;
import za.co.neroland.nerotech.machine.utility.UtilitySaveKeys;
import za.co.neroland.nerotech.progression.MilestoneGates;

/**
 * Control Console: watches up to six lines within {@value #REACH} blocks. Once a second it notes what every machine of a
 * line is doing and keeps the last minute; {@link LineAnalysis} makes one plain verdict of that. A line can always run,
 * stand still, or keep a number of an item in store: then its machines rest until some has been taken out.
 *
 * <p>It never loads a chunk and stores no player. A line is a box in the world with a name; what its machines did is
 * only kept in memory. It holds only NeroTech's own machines, and only for as long as it stands and is loaded itself.
 */
public class ControlConsoleBlockEntity extends NeroTechMachineBlockEntity {

    public static final int MOST_LINES = 6;
    public static final int REACH = 64;
    /** A line the robots finish this close to a console adds itself. */
    private static final int NEARBY = 32;
    private static final int SECOND = 20;
    private static final int WINDOW = 60;
    private static final int LOOK_AROUND = 5;
    private static final int MOST_MACHINES = 512;
    private static final int SHOW_TICKS = 200;
    private static final int MOST_SHOWN = 64;

    /** One line: its box, its program and what it keeps in store. {@code item} is empty until one is chosen. */
    public record Line(String name, BlockPos min, BlockPos max, TargetRule.Mode mode, String item, int count) {

        static final Codec<Line> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("name").forGetter(Line::name),
                BlockPos.CODEC.fieldOf("min").forGetter(Line::min),
                BlockPos.CODEC.fieldOf("max").forGetter(Line::max),
                Codec.INT.fieldOf("mode").forGetter(line -> line.mode.ordinal()),
                Codec.STRING.fieldOf("item").forGetter(Line::item),
                Codec.INT.fieldOf("count").forGetter(Line::count)
        ).apply(i, (name, min, max, mode, item, count) -> new Line(Blueprint.cleanName(name), min, max,
                TargetRule.Mode.values()[Math.floorMod(mode, TargetRule.Mode.values().length)], item,
                TargetRule.clamp(count))));

        Line with(TargetRule.Mode newMode) {
            return new Line(name, min, max, newMode, item, count);
        }

        Line with(String newItem, int newCount) {
            return new Line(name, min, max, mode, newItem, newCount);
        }

        boolean holds(BlockPos pos) {
            return pos.getX() >= min.getX() && pos.getX() <= max.getX() && pos.getY() >= min.getY()
                    && pos.getY() <= max.getY() && pos.getZ() >= min.getZ() && pos.getZ() <= max.getZ();
        }
    }

    /** What one machine did, second by second. */
    private static final class Seen {
        final String kind;
        final boolean mover;
        final byte[] doing = new byte[WINDOW];
        int filled;
        int next;
        int completions = -1;
        int pulse;

        Seen(String kind, boolean mover) {
            this.kind = kind;
            this.mover = mover;
        }

        void note(LineAnalysis.Doing what) {
            doing[next] = (byte) what.ordinal();
            next = (next + 1) % WINDOW;
            filled = Math.min(WINDOW, filled + 1);
        }

        LineAnalysis.Machine machine() {
            int[] seconds = new int[LineAnalysis.Doing.values().length];
            for (int i = 0; i < filled; i++) {
                seconds[doing[i]]++;
            }
            return new LineAnalysis.Machine(kind, mover, seconds);
        }

        boolean worked() {
            for (int i = 0; i < filled; i++) {
                if (doing[i] == LineAnalysis.Doing.WORKING.ordinal()) {
                    return true;
                }
            }
            return false;
        }
    }

    /** What is known about a line since the console was loaded. */
    private static final class Watch {
        final Map<BlockPos, Seen> machines = new HashMap<>();
        final List<BlockPos> stores = new ArrayList<>();
        boolean running = true;
        int stored;
        int untilLook;
    }

    private final List<Line> lines = new ArrayList<>();
    private final List<Watch> watches = new ArrayList<>();
    /** The box and the machines "Show me" lights up, until {@link #shownUntil}. */
    private List<BlockPos> shown = List.of();
    private long shownUntil;
    private int syncedLook;

    public ControlConsoleBlockEntity(BlockPos pos, BlockState state) {
        super(FactoryContent.CONTROL_CONSOLE_BE.get(), pos, state, 0);
    }

    // --- lines ---------------------------------------------------------------------------------------

    public List<Line> lines() {
        return List.copyOf(lines);
    }

    /** A line was finished by the robots of a station: the nearest console with room takes it. */
    static void lineFinished(ServerLevel level, BlockPos station, LinePlan plan) {
        ControlConsoleBlockEntity best = null;
        for (int cx = station.getX() - NEARBY >> 4; cx <= station.getX() + NEARBY >> 4; cx++) {
            for (int cz = station.getZ() - NEARBY >> 4; cz <= station.getZ() + NEARBY >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    if (entity instanceof ControlConsoleBlockEntity console && !console.isRemoved()
                            && console.getBlockPos().distSqr(station) <= NEARBY * NEARBY
                            && (best == null || console.getBlockPos().distSqr(station)
                                    < best.getBlockPos().distSqr(station))) {
                        best = console;
                    }
                }
            }
        }
        if (best != null) {
            best.add(plan.blueprint().name(), plan.min(), plan.max());
        }
    }

    /** @return lang key of what went wrong, or null */
    public @Nullable String add(String name, BlockPos min, BlockPos max) {
        for (Line line : lines) {
            if (line.min.equals(min) && line.max.equals(max)) {
                return "message.nerotech.control_console.known";
            }
        }
        if (lines.size() >= MOST_LINES) {
            return "message.nerotech.control_console.full";
        }
        int dx = Math.max(0, Math.max(min.getX() - worldPosition.getX(), worldPosition.getX() - max.getX()));
        int dy = Math.max(0, Math.max(min.getY() - worldPosition.getY(), worldPosition.getY() - max.getY()));
        int dz = Math.max(0, Math.max(min.getZ() - worldPosition.getZ(), worldPosition.getZ() - max.getZ()));
        if (dx > REACH || dy > REACH || dz > REACH) {
            return "message.nerotech.control_console.far";
        }
        lines.add(new Line(Blueprint.cleanName(name), min.immutable(), max.immutable(), TargetRule.Mode.RUN, "", 0));
        watches.add(new Watch());
        setChanged();
        return null;
    }

    /** A player clicked the console with a blueprint: watch the line it was drawn from. */
    public void watch(ServerPlayer player, @Nullable Blueprint drawn, @Nullable BlueprintMarks marks) {
        String problem;
        if (drawn == null || marks == null || marks.second().isEmpty()) {
            problem = "message.nerotech.control_console.no_place";
        } else if (!(level instanceof ServerLevel server) || !marks.dimension().equals(BlueprintItem.here(server))) {
            problem = "message.nerotech.control_console.far";
        } else {
            BlockPos a = marks.first();
            BlockPos b = marks.second().get();
            BlockPos min = new BlockPos(Math.min(a.getX(), b.getX()), Math.min(a.getY(), b.getY()),
                    Math.min(a.getZ(), b.getZ()));
            BlockPos max = new BlockPos(Math.max(a.getX(), b.getX()), Math.max(a.getY(), b.getY()),
                    Math.max(a.getZ(), b.getZ()));
            problem = mayRun(player, server, min, max) ? add(drawn.name(), min, max)
                    : "message.nerotech.blueprint.protected";
        }
        BlueprintItem.tell(player, Component.translatable(problem == null
                ? "message.nerotech.control_console.added" : problem, REACH, MOST_LINES));
    }

    /** A console can stop machines, so the ground of a line is checked chunk by chunk (claims go by chunk). */
    private static boolean mayRun(ServerPlayer player, ServerLevel level, BlockPos min, BlockPos max) {
        if (max.getX() - min.getX() >= Blueprint.MAX_WIDTH || max.getZ() - min.getZ() >= Blueprint.MAX_WIDTH
                || max.getY() - min.getY() >= Blueprint.MAX_HEIGHT) {
            return false;
        }
        for (int cx = min.getX() >> 4; cx <= max.getX() >> 4; cx++) {
            for (int cz = min.getZ() >> 4; cz <= max.getZ() >> 4; cz++) {
                BlockPos at = new BlockPos(Math.max(min.getX(), cx << 4), min.getY(), Math.max(min.getZ(), cz << 4));
                if (!BlueprintItem.mayTouch(player, level, at)) {
                    return false;
                }
            }
        }
        return true;
    }

    public void remove(int index) {
        if (index >= 0 && index < lines.size()) {
            lines.remove(index);
            watches.remove(index);
            setChanged();
        }
    }

    public void program(int index, TargetRule.Mode mode) {
        if (index >= 0 && index < lines.size()) {
            lines.set(index, lines.get(index).with(mode));
            setChanged();
        }
    }

    /** What the line keeps in store. A new item starts with one stack. */
    public void target(int index, ItemStack stack) {
        if (index >= 0 && index < lines.size() && !stack.isEmpty()) {
            Line line = lines.get(index);
            lines.set(index, line.with(BuiltInRegistries.ITEM.getKey(stack.getItem()).toString(),
                    line.count > 0 ? line.count : 64).with(TargetRule.Mode.TARGET));
            setChanged();
        }
    }

    public void changeCount(int index, int by) {
        if (index >= 0 && index < lines.size()) {
            Line line = lines.get(index);
            lines.set(index, line.with(line.item, TargetRule.clamp((long) line.count + by)));
            setChanged();
        }
    }

    // --- watching ------------------------------------------------------------------------------------

    @Override
    protected void tickMachine(Level world, BlockPos pos, BlockState state) {
        long now = world.getGameTime();
        if (world instanceof ServerLevel level && (now + Math.floorMod(pos.hashCode(), SECOND)) % SECOND == 0) {
            for (int i = 0; i < lines.size(); i++) {
                second(level, lines.get(i), watches.get(i), now);
            }
        }
        if (!shown.isEmpty() && now >= shownUntil) {
            shown = List.of();
        }
        setActive(!lines.isEmpty());
        reportStatus(lines.isEmpty() ? MachineStatus.IDLE : MachineStatus.RUNNING);
    }

    private void second(ServerLevel level, Line line, Watch watch, long now) {
        if (--watch.untilLook <= 0) {
            watch.untilLook = LOOK_AROUND;
            lookAround(level, line, watch);
        }
        Item item = line.item.isEmpty() ? null : BlueprintBlocks.item(line.item);
        watch.stored = item == null ? 0 : stored(level, watch, item);
        boolean ran = watch.running;
        watch.running = TargetRule.runs(line.mode, ran, watch.stored, line.count);
        boolean worked = false;
        for (Map.Entry<BlockPos, Seen> entry : watch.machines.entrySet()) {
            if (!level.isLoaded(entry.getKey())
                    || !(level.getBlockEntity(entry.getKey()) instanceof NeroTechMachineBlockEntity machine)) {
                continue;
            }
            Seen seen = entry.getValue();
            seen.note(doing(level, machine, seen));
            worked |= seen.worked();
            if (!watch.running && seen.kind.startsWith(NeroTechCommon.MOD_ID + ":")) {
                machine.holdUntil(now + SECOND + SECOND / 2);
            }
        }
        if (ran && worked && item != null && TargetRule.reached(line.mode, watch.stored, line.count)) {
            MilestoneGates.credit(level, lastOperator().orElse(null), MilestoneGates.FIRST_LINE_RUN);
        }
    }

    private static LineAnalysis.Doing doing(Level level, NeroTechMachineBlockEntity machine, Seen seen) {
        boolean moved = seen.completions >= 0
                && (seen.completions != machine.completions() || seen.pulse != machine.renderPulse());
        seen.completions = machine.completions();
        seen.pulse = machine.renderPulse();
        if (machine.heldByConsole(level)) {
            return LineAnalysis.Doing.HELD;
        }
        if (moved || machine.renderActive()) {
            return LineAnalysis.Doing.WORKING;
        }
        return switch (machine.recentReport(2 * SECOND)) {
            case STARVED -> LineAnalysis.Doing.NO_INPUT;
            case BLOCKED -> LineAnalysis.Doing.OUTPUT_FULL;
            case THROTTLED -> LineAnalysis.Doing.HOT;
            case NO_ENERGY -> LineAnalysis.Doing.NO_POWER;
            case RUNNING -> LineAnalysis.Doing.WORKING;
            default -> LineAnalysis.Doing.IDLE;
        };
    }

    /** Finds the line's machines and containers in the chunks that are loaded. */
    private void lookAround(ServerLevel level, Line line, Watch watch) {
        Map<BlockPos, Seen> found = new HashMap<>();
        watch.stores.clear();
        for (int cx = line.min.getX() >> 4; cx <= line.max.getX() >> 4; cx++) {
            for (int cz = line.min.getZ() >> 4; cz <= line.max.getZ() >> 4; cz++) {
                LevelChunk chunk = level.getChunkSource().getChunkNow(cx, cz);
                if (chunk == null) {
                    continue;
                }
                for (BlockEntity entity : chunk.getBlockEntities().values()) {
                    BlockPos at = entity.getBlockPos();
                    if (entity.isRemoved() || !line.holds(at)) {
                        continue;
                    }
                    if (entity instanceof SingularityVaultBlockEntity
                            || entity instanceof Container && !(entity instanceof NeroTechMachineBlockEntity)) {
                        watch.stores.add(at);
                    } else if (entity instanceof NeroTechMachineBlockEntity machine && machine.shedable()
                            && !(entity instanceof AssemblyStationBlockEntity) && found.size() < MOST_MACHINES) {
                        String kind = BuiltInRegistries.BLOCK.getKey(entity.getBlockState().getBlock()).toString();
                        Seen before = watch.machines.get(at);
                        found.put(at, before != null && before.kind.equals(kind) ? before : new Seen(kind,
                                entity instanceof RoboticArmBlockEntity || entity instanceof ItemSorterBlockEntity));
                    }
                }
            }
        }
        watch.machines.clear();
        watch.machines.putAll(found);
    }

    private static int stored(ServerLevel level, Watch watch, Item item) {
        long count = 0;
        for (BlockPos at : watch.stores) {
            BlockEntity entity = level.isLoaded(at) ? level.getBlockEntity(at) : null;
            if (entity instanceof SingularityVaultBlockEntity vault) {
                count += vault.storedType().is(item) ? vault.totalStored() : 0;
            } else if (entity instanceof Container container && !unopened(entity)) {
                for (int slot = 0; slot < container.getContainerSize(); slot++) {
                    ItemStack stack = container.getItem(slot);
                    count += stack.is(item) ? stack.getCount() : 0;
                }
            }
        }
        return TargetRule.clamp(count);
    }

    /** A loot chest nobody has opened: looking into it would roll its loot. */
    private static boolean unopened(BlockEntity entity) {
        //? if >=1.20.5 {
        return entity instanceof net.minecraft.world.RandomizableContainer loot && loot.getLootTable() != null;
        //?} else {
        /*return entity.saveWithoutMetadata().contains("LootTable");
        *///?}
    }

    // --- what screens and the renderer show ----------------------------------------------------------

    public LineAnalysis.Result analysis(int index) {
        List<LineAnalysis.Machine> machines = new ArrayList<>();
        watches.get(index).machines.values().forEach(seen -> {
            if (seen.filled > 0) {
                machines.add(seen.machine());
            }
        });
        return LineAnalysis.of(machines);
    }

    public int stored(int index) {
        return watches.get(index).stored;
    }

    public boolean running(int index) {
        return watches.get(index).running;
    }

    /** Lights up the machines the verdict is about, or the whole line when it is about none. */
    public void show(int index) {
        if (index < 0 || index >= lines.size() || level == null) {
            return;
        }
        LineAnalysis.Result result = analysis(index);
        String kind = result.step() < 0 ? null : result.steps().get(result.step()).kind();
        List<BlockPos> out = new ArrayList<>();
        out.add(lines.get(index).min);
        out.add(lines.get(index).max);
        for (Map.Entry<BlockPos, Seen> entry : watches.get(index).machines.entrySet()) {
            if (entry.getValue().kind.equals(kind) && out.size() < MOST_SHOWN + 2) {
                out.add(entry.getKey());
            }
        }
        shown = List.copyOf(out);
        shownUntil = level.getGameTime() + SHOW_TICKS;
    }

    /** The box's two corners, then the machines to light up; empty when nothing is shown. */
    public List<BlockPos> shown() {
        return shown;
    }

    // --- saving and syncing --------------------------------------------------------------------------

    /** The console never records an owner. */
    @Override
    public void setOwner(@Nullable UUID owner) {
    }

    /** Needs no power: nothing for a Grid Controller to shed. */
    @Override
    public boolean shedable() {
        return false;
    }

    @Override
    protected boolean renderSyncDirty() {
        int look = java.util.Objects.hash(shown, shownUntil, lines.size());
        boolean dirty = look != syncedLook;
        syncedLook = look;
        return dirty;
    }

    @Override
    protected void writeRenderExtras(CompoundTag tag) {
        StringBuilder out = new StringBuilder();
        for (BlockPos at : shown) {
            out.append(at.asLong()).append(' ');
        }
        tag.putString("CcShown", out.toString());
    }

    @Override
    protected void readRenderExtras(ValueInput input) {
        List<BlockPos> out = new ArrayList<>();
        for (String at : input.getStringOr("CcShown", "").split(" ")) {
            if (!at.isEmpty()) {
                out.add(BlockPos.of(Long.parseLong(at)));
            }
        }
        shown = List.copyOf(out);
    }

    //? if >=1.21.6 {
    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        for (String key : UtilitySaveKeys.STRIPPED_OWNER_KEYS) {
            output.discard(key);
        }
    //?} else {
    /*@Override
    protected void saveAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        for (String key : UtilitySaveKeys.STRIPPED_OWNER_KEYS) {
            tag.remove(key);
        }
        ValueOutput output = ValueOutput.of(tag, registries);
    *///?}
        output.store("CcLines", Line.CODEC.listOf(), List.copyOf(lines));
    }

    //? if >=1.21.6 {
    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
    //?} else {
    /*@Override
    protected void loadAdditional(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ValueInput input = ValueInput.of(tag, registries);
    *///?}
        lines.clear();
        watches.clear();
        for (Line line : input.read("CcLines", Line.CODEC.listOf()).orElse(List.of())) {
            if (lines.size() < MOST_LINES) {
                lines.add(line);
                watches.add(new Watch());
            }
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.nerotech.control_console");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new ControlConsoleMenu(containerId, playerInventory, this, this.data);
    }
}
