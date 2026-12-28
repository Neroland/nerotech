package za.co.neroland.nerotech.factory;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

/**
 * A blueprint in its place in the world: which block goes where, and how it looks once it is turned. The server
 * builds from it and the client draws from it, so both agree without a packet. It never changes once it is made.
 */
public final class LinePlan {

    private final Blueprint blueprint;
    private final Placement placement;
    /** The turned state of each of the blueprint's blocks; null for one this game does not have. */
    private final List<BlockState> states = new ArrayList<>();

    public LinePlan(Blueprint blueprint, Placement placement) {
        this.blueprint = blueprint;
        this.placement = placement;
        for (String text : blueprint.blocks()) {
            BlockState state = BlueprintBlocks.state(text);
            states.add(state == null ? null : BlueprintBlocks.turned(state, placement.turns()));
        }
    }

    public Blueprint blueprint() {
        return blueprint;
    }

    public Placement placement() {
        return placement;
    }

    public int size() {
        return blueprint.cells().size();
    }

    public BlockPos pos(int index) {
        Blueprint.Cell cell = blueprint.cells().get(index);
        return new BlockPos(placement.worldX(cell.x(), cell.z()), placement.worldY(cell.y()),
                placement.worldZ(cell.x(), cell.z()));
    }

    /** What stands there once the line is built; null for a block this game does not have. */
    public @Nullable BlockState state(int index) {
        return states.get(blueprint.cells().get(index).block());
    }

    public Blueprint.@Nullable Settings settings(int index) {
        int settings = blueprint.cells().get(index).settings();
        return settings < 0 ? null : blueprint.settings().get(settings);
    }

    /** Whether the line itself puts a block at {@code pos}; the robots never take stock out of their own work. */
    public boolean covers(BlockPos pos) {
        if (placement.contains(pos.getX(), pos.getY(), pos.getZ())) {
            for (int i = 0; i < size(); i++) {
                if (pos(i).equals(pos)) {
                    return true;
                }
            }
        }
        return false;
    }

    public BlockPos min() {
        return new BlockPos(placement.originX(), placement.originY(), placement.originZ());
    }

    public BlockPos max() {
        return min().offset(placement.width() - 1, placement.height() - 1, placement.depth() - 1);
    }
}
