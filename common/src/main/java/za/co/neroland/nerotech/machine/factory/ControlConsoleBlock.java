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

/** Control Console: a desk that watches up to six lines and says what slows each of them down. */
public class ControlConsoleBlock extends NeroTechMachineBlock {

    public static final MapCodec<ControlConsoleBlock> CODEC = BlockCodecs.simple(ControlConsoleBlock::new);

    public ControlConsoleBlock(Properties properties) {
        super(properties);
    }

    protected MapCodec<ControlConsoleBlock> codec() {
        return CODEC;
    }

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ControlConsoleBlockEntity(pos, state);
    }

    @Override
    protected BlockEntityType<? extends AbstractMachineBlockEntity> machineType() {
        return FactoryContent.CONTROL_CONSOLE_BE.get();
    }
}
