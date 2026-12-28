package za.co.neroland.nerotech.factory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.GameMasterBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.sideconfig.Channel;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorTool;
import za.co.neroland.nerolandcore.sideconfig.SideConfigComponent;
import za.co.neroland.nerolandcore.sideconfig.SideConfigured;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.machine.NeroTechMachineBlockEntity;

/**
 * Reads blocks into a {@link Blueprint} and back: which blocks can be copied, what of a block state counts, what a
 * line is made of and how a machine is set. A blueprint may come from a stranger's share code, so nothing in it is
 * trusted: an unknown block, property or slot is left out.
 */
public final class BlueprintBlocks {

    /** Blocks a blueprint never copies. */
    public static final TagKey<Block> NEVER = TagKey.create(Registries.BLOCK,
            Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "blueprint_never"));

    /** What of a block state is written down. Water, light, growth and power settle by themselves. */
    private static final Set<String> KEPT = Set.of("facing", "axis", "half", "shape", "type", "face", "orientation",
            "north", "east", "south", "west", "up", "down", "delay", "mode", "rotation");
    /** What has to be the same for a block that already stands there to count as built. */
    private static final Set<String> STRICT = Set.of("facing", "axis", "half", "type", "face", "orientation");

    private static final Rotation[] TURNS = {Rotation.NONE, Rotation.CLOCKWISE_90, Rotation.CLOCKWISE_180,
        Rotation.COUNTERCLOCKWISE_90};

    /**
     * What a look at a piece of the world gave.
     *
     * @param code    the share code of the drawing, or null when there is none
     * @param blocks  how many blocks are on it
     * @param leftOut how many were left out, because a blueprint cannot copy them
     * @param problem lang key of what went wrong, or null
     */
    public record Capture(@Nullable String code, int blocks, int leftOut, @Nullable String problem) {
    }

    private BlueprintBlocks() {
    }

    // --- one block -----------------------------------------------------------------------------------

    /**
     * Whether a blueprint can hold this block: one item places it, all by itself, and any player may. Lichen and resin
     * clumps take an item for each face they cover, so a copy would give items away.
     */
    public static boolean copies(BlockState state) {
        Block block = state.getBlock();
        if (state.isAir() || block instanceof GameMasterBlock || block instanceof MultifaceBlock
                || state.is(NEVER)
                || !(block.asItem() instanceof BlockItem item)
                || item.getBlock() != block && !(item instanceof StandingAndWallBlockItem)) {
            return false;
        }
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            if (value instanceof DoubleBlockHalf || value instanceof BedPart) {
                return false;
            }
        }
        return true;
    }

    private static boolean kept(Property<?> property, Object value) {
        return KEPT.contains(property.getName())
                && (!"type".equals(property.getName()) || value instanceof SlabType || value instanceof ChestType);
    }

    /** {@code id} or {@code id[property=value,...]}, with only the properties that count. */
    public static String text(BlockState state) {
        Map<String, String> values = new TreeMap<>();
        BlockState plain = state.getBlock().defaultBlockState();
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            if (kept(property, value) && !value.equals(plain.getValue(property))) {
                values.put(property.getName(), valueName(state, property));
            }
        }
        StringBuilder out = new StringBuilder(BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
        if (!values.isEmpty()) {
            out.append('[');
            values.forEach((name, value) -> out.append(out.charAt(out.length() - 1) == '[' ? "" : ",")
                    .append(name).append('=').append(value));
            out.append(']');
        }
        return out.toString();
    }

    private static <T extends Comparable<T>> String valueName(BlockState state, Property<T> property) {
        return property.getName(state.getValue(property));
    }

    /** The block state {@code text} names; null when this game has no such block or a blueprint may not hold it. */
    public static @Nullable BlockState state(String text) {
        int open = text.indexOf('[');
        Identifier id = Identifier.tryParse(open < 0 ? text : text.substring(0, open));
        Optional<Block> block = id == null ? Optional.empty() : BuiltInRegistries.BLOCK.getOptional(id);
        if (block.isEmpty()) {
            return null;
        }
        BlockState state = block.get().defaultBlockState();
        if (open >= 0 && text.endsWith("]")) {
            for (String pair : text.substring(open + 1, text.length() - 1).split(",")) {
                int equals = pair.indexOf('=');
                Property<?> property = equals < 0 ? null
                        : block.get().getStateDefinition().getProperty(pair.substring(0, equals));
                if (property != null && kept(property, state.getValue(property))) {
                    state = with(state, property, pair.substring(equals + 1));
                }
            }
        }
        return copies(state) ? state : null;
    }

    private static <T extends Comparable<T>> BlockState with(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    /** {@code state} after {@code turns} quarter turns clockwise, also for a block that does not know how to turn. */
    public static BlockState turned(BlockState state, int turns) {
        BlockState out = state.rotate(TURNS[turns & 3]);
        if (turns == 0 || out != state) {
            return out;
        }
        for (Property<?> property : state.getProperties()) {
            Object value = state.getValue(property);
            if ("facing".equals(property.getName()) && value instanceof Direction side
                    && side.getAxis() != Direction.Axis.Y) {
                return with(state, property, TURNS[turns & 3].rotate(side).getName());
            }
            if ("axis".equals(property.getName()) && (turns & 1) == 1 && value instanceof Direction.Axis axis
                    && axis != Direction.Axis.Y) {
                return with(state, property, axis == Direction.Axis.X ? "z" : "x");
            }
        }
        return out;
    }

    /** Whether the block in the world is the one the blueprint wants, looking the right way. */
    public static boolean same(BlockState world, BlockState wanted) {
        if (world == wanted) {
            return true;
        }
        if (world.getBlock() != wanted.getBlock()) {
            return false;
        }
        for (Property<?> property : wanted.getProperties()) {
            Object value = wanted.getValue(property);
            if (STRICT.contains(property.getName()) && !(value instanceof ChestType)
                    && !world.getValue(property).equals(value)) {
                return false;
            }
        }
        return true;
    }

    /** How many of its item a block takes: two for a double slab. */
    public static int count(BlockState state) {
        for (Property<?> property : state.getProperties()) {
            if (state.getValue(property) == SlabType.DOUBLE) {
                return 2;
            }
        }
        return 1;
    }

    // --- a whole line --------------------------------------------------------------------------------

    /** Draws the blocks between two corners, seen by somebody who looks {@code towards} (2D direction number). */
    public static Capture capture(ServerLevel level, BlockPos a, BlockPos b, int towards, int most) {
        int x0 = Math.min(a.getX(), b.getX());
        int y0 = Math.min(a.getY(), b.getY());
        int z0 = Math.min(a.getZ(), b.getZ());
        int sizeX = Math.abs(a.getX() - b.getX()) + 1;
        int sizeY = Math.abs(a.getY() - b.getY()) + 1;
        int sizeZ = Math.abs(a.getZ() - b.getZ()) + 1;
        if (sizeX > Blueprint.MAX_WIDTH || sizeZ > Blueprint.MAX_WIDTH || sizeY > Blueprint.MAX_HEIGHT) {
            return new Capture(null, 0, 0, "message.nerotech.blueprint.too_big");
        }
        Blueprint.Builder builder = new Blueprint.Builder();
        int leftOut = 0;
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int y = 0; y < sizeY; y++) {
            for (int z = 0; z < sizeZ; z++) {
                for (int x = 0; x < sizeX; x++) {
                    at.set(x0 + x, y0 + y, z0 + z);
                    if (!level.isLoaded(at)) {
                        return new Capture(null, 0, 0, "message.nerotech.blueprint.unloaded");
                    }
                    BlockState state = level.getBlockState(at);
                    if (copies(state)) {
                        builder.add(x, y, z, text(state), read(level.getBlockEntity(at)));
                    } else if (!state.isAir() && state.getFluidState().createLegacyBlock() != state) {
                        leftOut++;
                    }
                }
            }
        }
        if (builder.size() == 0) {
            return new Capture(null, 0, leftOut, "message.nerotech.blueprint.empty");
        }
        if (builder.size() > most) {
            return new Capture(null, builder.size(), leftOut, "message.nerotech.blueprint.too_many");
        }
        Blueprint made = builder.build(Math.floorMod(towards + 2, 4));
        String code = made == null ? null : BlueprintCode.encode(made);
        return new Capture(code, builder.size(), leftOut, code == null ? "message.nerotech.blueprint.too_big" : null);
    }

    /** What a line is built from, in the order it is needed: its blocks and the filters in its machines. */
    public static Map<Item, Integer> materials(Blueprint blueprint) {
        Map<Item, Integer> out = new LinkedHashMap<>();
        List<BlockState> states = new ArrayList<>();
        for (String text : blueprint.blocks()) {
            states.add(state(text));
        }
        for (Blueprint.Cell cell : blueprint.cells()) {
            BlockState state = states.get(cell.block());
            if (state != null) {
                out.merge(state.getBlock().asItem(), count(state), Integer::sum);
                if (cell.settings() >= 0) {
                    for (Blueprint.SlotItem filter : blueprint.settings().get(cell.settings()).filters()) {
                        Item item = item(filter.item());
                        if (item != null) {
                            out.merge(item, 1, Integer::sum);
                        }
                    }
                }
            }
        }
        return out;
    }

    public static @Nullable Item item(String id) {
        Identifier key = Identifier.tryParse(id);
        Item item = key == null ? null : BuiltInRegistries.ITEM.getOptional(key).orElse(null);
        return item == Items.AIR ? null : item;
    }

    // --- how a machine is set ------------------------------------------------------------------------

    /** How a machine is set; null for a block without settings. Never an owner, an upgrade, a link or goods. */
    public static Blueprint.@Nullable Settings read(@Nullable BlockEntity entity) {
        Map<String, Integer> sides = new TreeMap<>();
        if (entity instanceof SideConfigured machine) {
            SideConfigComponent component = machine.sideConfig();
            if (component != null) {
                component.config().packAll().forEach((channel, packed) -> sides.put(channel.name(), packed));
            }
        }
        int tuning = entity instanceof ConfiguratorTool.Tunable tunable ? tunable.configuratorTuning() : -1;
        List<Blueprint.SlotItem> filters = List.of();
        List<Blueprint.SlotItem> pattern = List.of();
        if (entity instanceof NeroTechMachineBlockEntity machine) {
            filters = slots(machine, machine.blueprintFilterSlots());
            pattern = slots(machine, machine.blueprintPatternSlots());
        }
        return sides.isEmpty() && tuning < 0 && filters.isEmpty() && pattern.isEmpty() ? null
                : new Blueprint.Settings(tuning, sides, filters, pattern);
    }

    private static List<Blueprint.SlotItem> slots(NeroTechMachineBlockEntity machine, int[] slots) {
        List<Blueprint.SlotItem> out = new ArrayList<>();
        for (int slot : slots) {
            ItemStack stack = machine.getItem(slot);
            if (!stack.isEmpty()) {
                out.add(new Blueprint.SlotItem(slot, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString()));
            }
        }
        return out;
    }

    /**
     * Sets a machine that was just placed. Its filters are real items the caller has already paid for.
     *
     * @return the filters that do not fit this machine; they go back to where they came from
     */
    public static List<ItemStack> apply(@Nullable BlockEntity entity, Blueprint.Settings settings) {
        if (entity instanceof SideConfigured machine) {
            SideConfigComponent component = machine.sideConfig();
            if (component != null && !settings.sides().isEmpty()) {
                Map<Channel, Integer> packed = new java.util.EnumMap<>(Channel.class);
                for (Channel channel : component.config().channels().keySet()) {
                    Integer value = settings.sides().get(channel.name());
                    if (value != null) {
                        packed.put(channel, value);
                    }
                }
                component.paste(packed);
            }
        }
        if (settings.tuning() >= 0 && entity instanceof ConfiguratorTool.Tunable tunable) {
            tunable.applyConfiguratorTuning(settings.tuning());
        }
        List<ItemStack> refused = new ArrayList<>();
        NeroTechMachineBlockEntity machine = entity instanceof NeroTechMachineBlockEntity own ? own : null;
        for (Blueprint.SlotItem filter : settings.filters()) {
            Item item = item(filter.item());
            if (item != null) {
                ItemStack stack = new ItemStack(item);
                if (machine != null && has(machine.blueprintFilterSlots(), filter.slot())
                        && machine.getItem(filter.slot()).isEmpty() && machine.canPlaceItem(filter.slot(), stack)) {
                    machine.setItem(filter.slot(), stack);
                } else {
                    refused.add(stack);
                }
            }
        }
        if (machine != null) {
            for (Blueprint.SlotItem shown : settings.pattern()) {
                Item item = item(shown.item());
                if (item != null && has(machine.blueprintPatternSlots(), shown.slot())) {
                    machine.setItem(shown.slot(), new ItemStack(item));
                }
            }
            machine.setChanged();
        }
        return refused;
    }

    private static boolean has(int[] slots, int slot) {
        for (int one : slots) {
            if (one == slot) {
                return true;
            }
        }
        return false;
    }
}
