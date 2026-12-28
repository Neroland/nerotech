package za.co.neroland.nerotech.machine.factory;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.machine.AbstractMachineBlockEntity;
import za.co.neroland.nerolandcore.registry.BlockCodecs;

import za.co.neroland.nerotech.machine.NeroTechMachineBlock;

/** Assembly Station: its front looks at the player, its line is built behind it. */
public class AssemblyStationBlock extends NeroTechMachineBlock {

    public static final MapCodec<AssemblyStationBlock> CODEC = BlockCodecs.simple(AssemblyStationBlock::new);

    public AssemblyStationBlock(Properties properties) {
        super(properties);
    }

    protected MapCodec<AssemblyStationBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new AssemblyStationBlockEntity(pos, state);
    }

    @Override
    protected BlockEntityType<? extends AbstractMachineBlockEntity> machineType() {
        return FactoryContent.ASSEMBLY_STATION_BE.get();
    }
}
