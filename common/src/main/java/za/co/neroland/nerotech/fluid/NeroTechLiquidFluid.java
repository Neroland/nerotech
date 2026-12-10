package za.co.neroland.nerotech.fluid;

//? if >=26.4 {
/*import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

import za.co.neroland.nerotech.NeroTechCommon;

// A NeroTech liquid on Minecraft 26.4, where a liquid is one fluid whose source and flowing forms are
// states (SOURCE + LEVEL) instead of two registered fluids. Both loaders build it from here; NeoForge adds
// its extended properties (display name) to the Fluid.Properties first. Never converts to a source.
public class NeroTechLiquidFluid extends FlowingFluid {

    private final NeroTechLiquid liquid;

    public NeroTechLiquidFluid(NeroTechLiquid liquid, Fluid.Properties properties) {
        super(properties);
        this.liquid = liquid;
    }

    // The shared properties: the liquid's bucket and water's explosion resistance.
    public static Fluid.Properties properties(NeroTechLiquid liquid) {
        return Fluid.Properties.of()
                .bucketItem(ResourceKey.create(Registries.ITEM,
                        Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, liquid.bucketId())))
                .explosionResistance(100.0F);
    }

    public NeroTechLiquid liquid() {
        return this.liquid;
    }

    @Override
    protected boolean canConvertToSource(ServerLevel level) {
        return false;
    }

    @Override
    protected void beforeDestroyingBlock(LevelAccessor level, BlockPos pos, BlockState state) {
        Block.dropResources(state, level, pos, state.hasBlockEntity() ? level.getBlockEntity(pos) : null);
    }

    @Override
    protected int getSlopeFindDistance(LevelReader level) {
        return this.liquid.slopeFindDistance();
    }

    @Override
    protected int getDropOff(LevelReader level) {
        return this.liquid.levelDecreasePerBlock();
    }

    @Override
    public int getTickDelay(LevelReader level) {
        return this.liquid.tickDelay();
    }

    @Override
    protected boolean canBeReplacedWith(FluidState state, BlockGetter level, BlockPos pos, FluidState other,
            Direction direction) {
        return direction == Direction.DOWN && other.getType() != this;
    }

    @Override
    protected BlockState createLegacyBlock(FluidState state) {
        return this.liquid.block().defaultBlockState().setValue(LiquidBlock.LEVEL, getLegacyLevel(state));
    }
}
*///?}
