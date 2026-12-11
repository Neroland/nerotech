package za.co.neroland.nerotech.machine;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.registry.BlockCodecs;
import za.co.neroland.nerolandcore.machine.AbstractMachineBlockEntity;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorTool;

import za.co.neroland.nerotech.registry.ModBlockEntities;

/**
 * Singularity Vault block — the hand interface to {@link SingularityVaultBlockEntity}:
 * right-click with a stack deposits it, crouch-right-click takes a stack back, and an empty-handed
 * right-click reports the fill on the actionbar. It has no menu, so it never calls the machine
 * base's GUI-opening {@code useWithoutItem}.
 *
 * <p>Also the mod's only comparator source: the analog signal is the fill as a fraction of
 * {@code singularityVaultCapacity}, with a floor of 1 while anything at all is stored.
 */
public class SingularityVaultBlock extends NeroTechMachineBlock {

    public static final MapCodec<SingularityVaultBlock> CODEC = BlockCodecs.simple(SingularityVaultBlock::new);

    public SingularityVaultBlock(Properties properties) {
        super(properties);
    }

    protected MapCodec<SingularityVaultBlock> codec() {
        return CODEC;
    }

    //? if <1.20.5 {
    /*@Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state,
            @Nullable net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        if (!level.isClientSide() && level.getBlockEntity(pos) instanceof SingularityVaultBlockEntity blockEntity) {
            blockEntity.readCarriedContents(stack);
            blockEntity.setChanged();
        }
    }
    *///?}

    @Nullable
    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new SingularityVaultBlockEntity(pos, state);
    }

    @Override
    protected BlockEntityType<? extends AbstractMachineBlockEntity> machineType() {
        return ModBlockEntities.SINGULARITY_VAULT.get();
    }

    //? if >=1.21.2 {
    @Override
    protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
    //?} else if >=1.20.5 {
    /*@Override
    protected net.minecraft.world.ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level,
            BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
    *///?} else {
    /*@Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos,
            Player player, InteractionHand hand, BlockHitResult hit) {
        ItemStack stack = player.getItemInHand(hand);
    *///?}
        // The Configurator still reaches its own useOn (the machine base's rule).
        if (stack.getItem() instanceof ConfiguratorTool) {
            //? if >=1.21.2 {
            return InteractionResult.PASS;
            //?} else if >=1.20.5 {
            /*return net.minecraft.world.ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
            *///?} else {
            /*return InteractionResult.PASS;
            *///?}
        }
        if (stack.isEmpty()) {
            //? if >=1.21.2 {
            return InteractionResult.TRY_WITH_EMPTY_HAND;
            //?} else if >=1.20.5 {
            /*return net.minecraft.world.ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
            *///?} else {
            /*return hand == InteractionHand.MAIN_HAND ? useWithoutItem(state, level, pos, player, hit) : InteractionResult.PASS;
            *///?}
        }
        if (level.isClientSide()) {
            //? if >=1.21.2 {
            return InteractionResult.SUCCESS;
            //?} else if >=1.20.5 {
            /*return net.minecraft.world.ItemInteractionResult.SUCCESS;
            *///?} else {
            /*return InteractionResult.SUCCESS;
            *///?}
        }
        if (level.getBlockEntity(pos) instanceof SingularityVaultBlockEntity vault) {
            noteOperator(level, pos, player); // operator in the moment, for vault_operated credit (transient)
            if (player.isSecondaryUseActive()) {
                give(player, vault.extractStack());
            } else if (vault.deposit(stack) <= 0) {
                tell(player, Component.translatable("block.nerotech.singularity_vault.mismatch"));
            }
            report(player, vault);
        }
        //? if >=1.21.2 {
        return InteractionResult.SUCCESS;
        //?} else if >=1.20.5 {
        /*return net.minecraft.world.ItemInteractionResult.SUCCESS;
        *///?} else {
        /*return InteractionResult.SUCCESS;
        *///?}
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player,
            BlockHitResult hit) {
        if (!level.isClientSide()
                && level.getBlockEntity(pos) instanceof SingularityVaultBlockEntity vault) {
            if (player.isSecondaryUseActive()) {
                give(player, vault.extractStack());
            }
            report(player, vault);
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * A store too large to spill as loose stacks (see
     * {@link SingularityVaultBlockEntity#storeTooLargeToSpill}) leaves on a vault item that the block
     * entity's {@code preRemoveSideEffects} drops itself, so the loot table's plain vault is withheld
     * here and exactly one vault drops. That covers both orders vanilla uses: a player break removes
     * the block before rolling loot ({@code carrierDropped}), an explosion rolls loot before removing
     * the block (store still present). Deliberately side-effect free, so a mod that previews a block's
     * drops can never move or clear the store.
     */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = super.getDrops(state, params);
        if (params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof SingularityVaultBlockEntity vault
                && (vault.carrierDropped() || vault.storeTooLargeToSpill())) {
            drops = new ArrayList<>(drops);
            drops.removeIf(drop -> drop.is(asItem()));
        }
        return drops;
    }

    //? if <1.21.5 {
    /*// Before 1.21.5 removal side effects run from the block (block entities get preRemoveSideEffects later).
    @Override
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean movedByPiston) {
        if (!state.is(newState.getBlock()) && level.getBlockEntity(pos) instanceof SingularityVaultBlockEntity be) {
            be.preRemoveSideEffects(pos, state);
        }
        super.onRemove(state, level, pos, newState, movedByPiston);
    }

    *///?}
    @Override
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return true;
    }

    @Override
    //? if >=1.21.9 {
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos, Direction direction) {
    //?} else {
    /*protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
    *///?}
        return level.getBlockEntity(pos) instanceof SingularityVaultBlockEntity vault
                ? vault.comparatorSignal() : 0;
    }

    /** Hand a stack to the player, dropping whatever will not fit. */
    private static void give(Player player, ItemStack stack) {
        if (stack.isEmpty()) {
            return;
        }
        if (!player.getInventory().add(stack)) {
            //? if >=26.3 {
            /*player.drop(stack, false, net.minecraft.util.Prediction.SERVER_ONLY);
            *///?} else {
            player.drop(stack, false);
            //?}
        }
    }

    /** Actionbar readout: what is stored and how much of the capacity it fills. */
    private static void report(Player player, SingularityVaultBlockEntity vault) {
        ItemStack type = vault.storedType();
        tell(player, type.isEmpty()
                ? Component.translatable("block.nerotech.singularity_vault.empty")
                : Component.translatable("block.nerotech.singularity_vault.count",
                        type.getHoverName(), vault.totalStored(), SingularityVaultBlockEntity.capacity()));
    }

    /** Actionbar feedback — transient, so bulk deposits never flood the chat. */
    private static void tell(Player player, Component message) {
        if (player instanceof ServerPlayer serverPlayer) {
            serverPlayer.sendSystemMessage(message, true);
        }
    }
}
