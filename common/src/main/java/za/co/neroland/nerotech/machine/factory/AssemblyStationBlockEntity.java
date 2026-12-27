package za.co.neroland.nerotech.machine.factory;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.shapes.CollisionContext;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.sideconfig.Channel;
import za.co.neroland.nerolandcore.sideconfig.SideConfig;
import za.co.neroland.nerolandcore.sideconfig.SidePreset;
import za.co.neroland.nerolandcore.sideconfig.SlotGroup;

import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintBlocks;
import za.co.neroland.nerotech.factory.BlueprintCode;
import za.co.neroland.nerotech.factory.BlueprintItem;
import za.co.neroland.nerotech.factory.LinePlan;
import za.co.neroland.nerotech.factory.Placement;
import za.co.neroland.nerotech.machine.MachineStatus;
import za.co.neroland.nerotech.machine.NeroTechMachineBlock;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;
import za.co.neroland.nerotech.machine.utility.UtilitySaveKeys;
import za.co.neroland.nerotech.progression.MilestoneGates;
import za.co.neroland.nerotech.registry.ModSounds;

/**
 * Assembly Station: holds a Factory Blueprint, shows its line as a hologram behind itself, and builds it one block at a
 * time from its own slots and the containers that touch it.
 *
 * <ul>
 * <li>It places blocks and never breaks one: a block in the way stops the work until somebody clears it. Building again
 * later puts back only what is missing.</li>
 * <li>Land claims are asked for every block still to be placed when a player presses Build. What was allowed is one
 * drawing at one place ({@link #approved}); a station that was moved, turned or given another drawing asks again.</li>
 * <li>It never loads a chunk; a line that reaches into one that is not loaded waits.</li>
 * <li>No player is stored: who pressed Build is only known until the server stops.</li>
 * </ul>
 */
public class AssemblyStationBlockEntity extends NeroTechMachineBlockEntity {

    public static final int BLUEPRINT_SLOT = 0;
    public static final int FIRST_STOCK = 1;
    public static final int SLOTS = 19;

    /** Cells looked at in a tick; a pass over the largest line takes under a second. */
    private static final int LOOK = 64;
    /** Ticks between two tries when nothing can be placed. */
    private static final int REST = 20;
    private static final int PRESS_COOLDOWN = 20;

    private int turns;
    private int right;
    private int up;
    private int away;
    private boolean hologram = true;
    private boolean building;
    /** What a player was allowed to build: the drawing's hash and where it stands. */
    private String approved = "";

    private Halt halt = Halt.NONE;
    private @Nullable BlockPos haltAt;
    private double credit;
    private int cursor;
    private int rest;
    private int placedThisPass;
    private int placedThisBuild;
    private boolean passFailed;
    private Halt passHalt = Halt.NONE;
    private @Nullable BlockPos passHaltAt;
    private long lastPress = Long.MIN_VALUE / 2;

    private @Nullable LinePlan plan;
    private String planKey = "";
    private @Nullable String planCode;
    private String planPrint = "";
    private int syncedLook;

    public AssemblyStationBlockEntity(BlockPos pos, BlockState state) {
        super(FactoryContent.ASSEMBLY_STATION_BE.get(), pos, state, SLOTS);
        setupSideConfig(SideConfig.builder()
                .channel(Channel.ITEM,
                        SlotGroup.of("input", 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18), null)
                .channel(Channel.ENERGY)
                .defaultPreset(SidePreset.PROCESSOR)
                .build());
    }

    // --- the plan ------------------------------------------------------------------------------------

    /** The line as it would stand now; null without a blueprint that can be read. */
    public @Nullable LinePlan plan() {
        String code = BlueprintItem.code(getItem(BLUEPRINT_SLOT));
        int facing = getBlockState().getValue(NeroTechMachineBlock.FACING).get2DDataValue();
        if (!code.equals(planCode)) {
            planCode = code;
            planPrint = BlueprintCode.fingerprint(code);
        }
        String key = planPrint + "/" + facing + "/" + turns + "/" + right + "/" + up + "/"
                + away + "/" + worldPosition.asLong();
        if (!key.equals(planKey)) {
            Blueprint drawn = BlueprintItem.drawing(code);
            plan = drawn == null ? null : new LinePlan(drawn, Placement.behind(drawn, worldPosition.getX(),
                    worldPosition.getY(), worldPosition.getZ(), facing, turns, right, up, away));
            planKey = key;
        }
        return plan;
    }

    /** Changes with every change of the plan: the drawing, its place or its turn. */
    public String planKey() {
        plan();
        return planKey;
    }

    public boolean showsHologram() {
        return hologram;
    }

    public boolean isBuilding() {
        return building;
    }

    public Halt halt() {
        return halt;
    }

    public @Nullable BlockPos haltAt() {
        return haltAt;
    }

    // --- what players do -----------------------------------------------------------------------------

    /** Takes the blueprint out of the player's hand. */
    public void dock(ServerPlayer player, ItemStack stack) {
        if (!getItem(BLUEPRINT_SLOT).isEmpty()) {
            BlueprintItem.tell(player, Component.translatable("message.nerotech.assembly_station.taken"));
            return;
        }
        setItem(BLUEPRINT_SLOT, stack.split(1));
        BlueprintItem.tell(player, Component.translatable(plan() == null
                ? "message.nerotech.blueprint.unreadable" : "message.nerotech.assembly_station.docked"));
    }

    public void turn() {
        if (!building) {
            turns = turns + 1 & 3;
            setChanged();
        }
    }

    public void move(int dRight, int dUp, int dAway) {
        if (!building) {
            right = clamp(right + dRight);
            up = clamp(up + dUp);
            away = clamp(away + dAway);
            setChanged();
        }
    }

    private static int clamp(int moved) {
        return Math.max(-Placement.MAX_MOVE, Math.min(Placement.MAX_MOVE, moved));
    }

    public void recentre() {
        if (!building) {
            turns = 0;
            right = 0;
            up = 0;
            away = 0;
            setChanged();
        }
    }

    public void toggleHologram() {
        hologram = !hologram;
        setChanged();
    }

    /** Build or stop, pressed by a player who has the station open. */
    public void press(ServerPlayer player, ServerLevel level) {
        if (building) {
            stop();
            return;
        }
        long now = level.getGameTime();
        LinePlan line = plan();
        if (now - lastPress < PRESS_COOLDOWN || line == null) {
            return;
        }
        lastPress = now;
        if (!NeroTechConfig.factoryBuildingEnabled()) {
            BlueprintItem.tell(player, Component.translatable("message.nerotech.assembly_station.off"));
            return;
        }
        if (line.size() > NeroTechConfig.factoryMaxBlocks()) {
            BlueprintItem.tell(player, Component.translatable("message.nerotech.blueprint.too_many", 0, 0, line.size(),
                    NeroTechConfig.factoryMaxBlocks()));
            return;
        }
        for (int i = 0; i < line.size(); i++) {
            BlockPos at = line.pos(i);
            BlockState wanted = line.state(i);
            if (wanted != null && !(level.isLoaded(at) && BlueprintBlocks.same(level.getBlockState(at), wanted))
                    && !BlueprintItem.mayTouch(player, level, at)) {
                BlueprintItem.tell(player, Component.translatable("message.nerotech.assembly_station.protected",
                        at.getX(), at.getY(), at.getZ()));
                return;
            }
        }
        setLastOperator(player.getUUID());
        start();
    }

    /** Starts without asking anybody: for the gallery and the demo world, which own the ground. */
    public void start() {
        building = true;
        approved = planKey();
        placedThisBuild = 0;
        halt = Halt.NONE;
        haltAt = null;
        rest = 0;
        newPass();
        setChanged();
    }

    public void stop() {
        building = false;
        approved = "";
        halt = Halt.NONE;
        haltAt = null;
        setChanged();
    }

    // --- building ------------------------------------------------------------------------------------

    private void newPass() {
        cursor = 0;
        placedThisPass = 0;
        passFailed = false;
        passHalt = Halt.NONE;
        passHaltAt = null;
    }

    @Override
    protected void tickMachine(Level world, BlockPos pos, BlockState state) {
        if (building && (plan() == null || !approved.equals(planKey))) {
            stop();
        }
        if (building && world instanceof ServerLevel level) {
            build(level, plan());
        }
        setActive(building && halt == Halt.NONE);
        reportStatus(!building ? MachineStatus.IDLE : switch (halt) {
            case NONE -> MachineStatus.RUNNING;
            case MISSING -> MachineStatus.STARVED;
            case NO_ENERGY -> MachineStatus.NO_ENERGY;
            default -> MachineStatus.BLOCKED;
        });
    }

    private void build(ServerLevel level, LinePlan line) {
        if (!NeroTechConfig.factoryBuildingEnabled()) {
            pause(Halt.OFF, null);
            return;
        }
        if (rest > 0) {
            rest--;
            return;
        }
        double speed = modifiers().speedMultiplier() * presetSpeedFactor();
        credit = Math.min(4.0D, credit + NeroTechConfig.factoryBlocksPerSecond() / 20.0D * speed);
        StationStock stock = null;
        Map<Item, Integer> have = null;
        for (int looked = 0; looked < LOOK; looked++) {
            if (cursor >= line.size()) {
                endPass(level, line);
                return;
            }
            BlockState wanted = line.state(cursor);
            BlockPos at = line.pos(cursor);
            if (wanted == null || level.isLoaded(at) && BlueprintBlocks.same(level.getBlockState(at), wanted)) {
                cursor++;
                continue;
            }
            if (credit < 1.0D) {
                return;
            }
            if (stock == null) {
                stock = new StationStock(level, this, line);
                have = stock.count();
            }
            Halt problem = place(level, line, cursor, at, wanted, stock, have);
            if (problem == Halt.NO_ENERGY) {
                pause(problem, null);
                return;
            }
            if (problem == Halt.NONE) {
                credit -= 1.0D;
                placedThisPass++;
                placedThisBuild++;
                halt = Halt.NONE;
                haltAt = null;
            } else if (!passFailed) {
                passFailed = true;
                passHalt = problem;
                passHaltAt = at;
            }
            cursor++;
        }
    }

    /** What the robots wait for; they try again in a second. */
    private void pause(Halt reason, @Nullable BlockPos at) {
        halt = reason;
        haltAt = at;
        rest = REST;
        credit = 0.0D;
    }

    private void endPass(ServerLevel level, LinePlan line) {
        if (passFailed) {
            // A block may have needed one that came later in the pass, so progress is worth another round.
            if (placedThisPass == 0) {
                pause(passHalt, passHaltAt);
            }
            newPass();
            return;
        }
        if (placedThisBuild > 0) {
            MilestoneGates.credit(level, lastOperator().orElse(null), MilestoneGates.FIRST_LINE_BUILT);
            level.playSound(null, worldPosition, SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.6F, 1.4F);
            markCompleted();
        }
        ControlConsoleBlockEntity.lineFinished(level, worldPosition, line);
        stop();
    }

    private Halt place(ServerLevel level, LinePlan line, int index, BlockPos at, BlockState wanted, StationStock stock,
            Map<Item, Integer> have) {
        if (!level.isInWorldBounds(at) || !level.isLoaded(at) || !level.getWorldBorder().isWithinBounds(at)) {
            return Halt.FAR;
        }
        BlockState there = level.getBlockState(at);
        if (!there.canBeReplaced()) {
            return Halt.BLOCKED;
        }
        Map<Item, Integer> needs = needs(line, index, wanted);
        for (Map.Entry<Item, Integer> need : needs.entrySet()) {
            if (have.getOrDefault(need.getKey(), 0) < need.getValue()) {
                return Halt.MISSING;
            }
        }
        BlockState state = Block.updateFromNeighbourShapes(wanted, level, at);
        if (state.isAir() || !state.canSurvive(level, at)) {
            return Halt.NO_GROUND;
        }
        if (state.hasProperty(BlockStateProperties.WATERLOGGED)) {
            state = state.setValue(BlockStateProperties.WATERLOGGED,
                    level.getFluidState(at).isSource() && level.getFluidState(at).getType() == Fluids.WATER);
        }
        if (!level.isUnobstructed(state, at, CollisionContext.empty())) {
            return Halt.BLOCKED;
        }
        if (!pay()) {
            return Halt.NO_ENERGY;
        }
        needs.forEach((item, count) -> {
            stock.take(item, count);
            have.merge(item, -count, Integer::sum);
        });
        if (!level.setBlock(at, state, Block.UPDATE_ALL)) {
            needs.forEach((item, count) -> Block.popResource(level, worldPosition.above(), new ItemStack(item, count)));
            return Halt.BLOCKED;
        }
        finish(level, line, index, at, state);
        return Halt.NONE;
    }

    /** The block and the filters that go into it. */
    private static Map<Item, Integer> needs(LinePlan line, int index, BlockState wanted) {
        Map<Item, Integer> needs = new LinkedHashMap<>();
        needs.put(wanted.getBlock().asItem(), BlueprintBlocks.count(wanted));
        Blueprint.Settings settings = line.settings(index);
        if (settings != null) {
            for (Blueprint.SlotItem filter : settings.filters()) {
                Item item = BlueprintBlocks.item(filter.item());
                if (item != null) {
                    needs.merge(item, 1, Integer::sum);
                }
            }
        }
        return needs;
    }

    private boolean pay() {
        if (isGalleryExhibit()) {
            return true;
        }
        int cost = (int) Math.round(NeroTechConfig.factoryEnergyPerBlock() * modifiers().energyMultiplier()
                * presetEnergyFactor());
        if (cost <= 0) {
            return true;
        }
        if (!energyBuffer().has(cost)) {
            return false;
        }
        energyBuffer().consume(cost);
        return true;
    }

    private void finish(ServerLevel level, LinePlan line, int index, BlockPos at, BlockState state) {
        UUID operator = lastOperator().orElse(null);
        ServerPlayer builder = operator == null ? null : level.getServer().getPlayerList().getPlayer(operator);
        state.getBlock().setPlacedBy(level, at, state, builder, new ItemStack(state.getBlock()));
        Blueprint.Settings settings = line.settings(index);
        if (settings != null) {
            List<ItemStack> refused = BlueprintBlocks.apply(level.getBlockEntity(at), settings);
            refused.forEach(stack -> Block.popResource(level, worldPosition.above(), stack));
        }
        if (isGalleryExhibit() && level.getBlockEntity(at) instanceof NeroTechMachineBlockEntity machine) {
            machine.markGalleryExhibit();
        }
        level.playSound(null, at, ModSounds.ASSEMBLY_STATION_PLACE.get(), SoundSource.BLOCKS, 0.5F,
                0.9F + level.getRandom().nextFloat() * 0.2F);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.getX() + 0.5D, at.getY() + 0.5D, at.getZ() + 0.5D, 6,
                0.4D, 0.4D, 0.4D, 0.05D);
    }

    // --- for the open screen -------------------------------------------------------------------------

    /** How far the line is and what it still takes. */
    public record Progress(int total, int placed, int unknown, int inTheWay, Map<Item, Integer> needed,
            Map<Item, Integer> have) {
    }

    public @Nullable Progress progress(ServerLevel level) {
        LinePlan line = plan();
        if (line == null) {
            return null;
        }
        int placed = 0;
        int unknown = 0;
        int inTheWay = 0;
        Map<Item, Integer> needed = new LinkedHashMap<>();
        for (int i = 0; i < line.size(); i++) {
            BlockState wanted = line.state(i);
            BlockPos at = line.pos(i);
            if (wanted == null) {
                unknown++;
                continue;
            }
            BlockState there = level.isLoaded(at) ? level.getBlockState(at) : null;
            if (there != null && BlueprintBlocks.same(there, wanted)) {
                placed++;
                continue;
            }
            if (there != null && !there.canBeReplaced()) {
                inTheWay++;
            }
            needs(line, i, wanted).forEach((item, count) -> needed.merge(item, count, Integer::sum));
        }
        Map<Item, Integer> have = needed.isEmpty() ? new HashMap<>() : new StationStock(level, this, line).count();
        return new Progress(line.size(), placed, unknown, inTheWay, needed, have);
    }

    // --- items ---------------------------------------------------------------------------------------

    @Override
    public boolean canPlaceMachineItem(int slot, ItemStack stack) {
        return (slot == BLUEPRINT_SLOT) == (stack.getItem() instanceof BlueprintItem);
    }

    // --- saving and syncing --------------------------------------------------------------------------

    /** The station never records an owner. */
    @Override
    public void setOwner(@Nullable UUID owner) {
    }

    @Override
    protected boolean renderSyncDirty() {
        int look = java.util.Objects.hash(planKey(), hologram, building, halt, haltAt);
        boolean dirty = look != syncedLook;
        syncedLook = look;
        return dirty;
    }

    @Override
    protected void writeRenderExtras(CompoundTag tag) {
        tag.putInt("AsHalt", halt.ordinal());
    }

    @Override
    protected void readRenderExtras(ValueInput input) {
        halt = Halt.of(input.getIntOr("AsHalt", 0));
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
        output.putInt("AsTurns", turns);
        output.putInt("AsRight", right);
        output.putInt("AsUp", up);
        output.putInt("AsAway", away);
        output.putBoolean("AsHologram", hologram);
        output.putBoolean("AsBuilding", building);
        output.putString("AsApproved", approved);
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
        turns = input.getIntOr("AsTurns", 0) & 3;
        right = clamp(input.getIntOr("AsRight", 0));
        up = clamp(input.getIntOr("AsUp", 0));
        away = clamp(input.getIntOr("AsAway", 0));
        hologram = input.getBooleanOr("AsHologram", true);
        building = input.getBooleanOr("AsBuilding", false);
        approved = input.getStringOr("AsApproved", "");
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.nerotech.assembly_station");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new AssemblyStationMenu(containerId, playerInventory, this, this.data);
    }
}
