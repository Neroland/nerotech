package za.co.neroland.nerotech.factory;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetActionBarTextPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
//? if >=1.21.5 {
import net.minecraft.world.item.component.TooltipDisplay;
//?}
//? if <1.21.2 {
/*import net.minecraft.world.InteractionResultHolder;
*///?}

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.protection.ClaimChecks;

import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;
import za.co.neroland.nerotech.machine.factory.ControlConsoleBlockEntity;
import za.co.neroland.nerotech.machine.factory.FactoryContent;

/**
 * Factory Blueprint: click two opposite corners and it holds the blocks between them, which way they look and how the
 * machines are set. It never holds goods, energy, owners, upgrade modules or wireless links, and copies nothing on
 * ground the player may not touch. Used in the air it opens its screen (name, material list, share code); sneaking, it
 * is wiped. An Assembly Station builds from it, a Control Console watches the line it was drawn from.
 */
public class BlueprintItem extends Item {

    /** The drawing last read: the same few codes are asked for again and again. */
    private record Last(String code, @Nullable Blueprint blueprint) {
    }

    private static volatile Last last = new Last("", null);

    public BlueprintItem(Properties properties) {
        super(properties);
    }

    // --- what a blueprint holds ----------------------------------------------------------------------

    /** The share code on {@code stack}, or an empty text. */
    public static String code(ItemStack stack) {
        String code = stack.getItem() instanceof BlueprintItem ? stack.get(FactoryContent.BLUEPRINT.get()) : null;
        return code == null ? "" : code;
    }

    /** The drawing on {@code stack}; null for an empty blueprint or one that cannot be read. */
    public static @Nullable Blueprint drawing(ItemStack stack) {
        return drawing(code(stack));
    }

    public static @Nullable Blueprint drawing(String code) {
        if (code.isEmpty()) {
            return null;
        }
        Last seen = last;
        if (!seen.code.equals(code)) {
            seen = new Last(code, BlueprintCode.decode(code));
            last = seen;
        }
        return seen.blueprint;
    }

    public static @Nullable BlueprintMarks marks(ItemStack stack) {
        return stack.get(FactoryContent.MARKS.get());
    }

    /** Puts a drawing on {@code stack}. A share code does not say where it was drawn, so {@code marks} may be null. */
    public static void draw(ItemStack stack, String code, @Nullable BlueprintMarks marks) {
        stack.set(FactoryContent.BLUEPRINT.get(), code);
        if (marks == null) {
            stack.remove(FactoryContent.MARKS.get());
        } else {
            stack.set(FactoryContent.MARKS.get(), marks);
        }
    }

    public static void wipe(ItemStack stack) {
        stack.remove(FactoryContent.BLUEPRINT.get());
        stack.remove(FactoryContent.MARKS.get());
    }

    // --- marking -------------------------------------------------------------------------------------

    /** Whether the player may touch the block at {@code pos}: spawn, claims, adventure mode. */
    public static boolean mayTouch(ServerPlayer player, ServerLevel level, BlockPos pos) {
        return level.mayInteract(player, pos)
                && !player.blockActionRestricted(level, pos, player.gameMode.getGameModeForPlayer())
                && ClaimChecks.mayInteract(player, level, pos);
    }

    public static void tell(ServerPlayer player, Component message) {
        player.connection.send(new ClientboundSetActionBarTextPacket(message));
    }

    /** The world {@code level} is, as text. */
    public static String here(Level level) {
        return level.dimension().identifier().toString();
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getPlayer() instanceof ServerPlayer player) || !(context.getLevel() instanceof ServerLevel level)) {
            return context.getLevel().isClientSide() ? InteractionResult.SUCCESS : InteractionResult.PASS;
        }
        ItemStack stack = context.getItemInHand();
        BlockPos pos = context.getClickedPos().immutable();
        if (!player.mayUseItemAt(pos, context.getClickedFace(), stack) || !mayTouch(player, level, pos)) {
            tell(player, Component.translatable("message.nerotech.blueprint.protected"));
            return InteractionResult.FAIL;
        }
        BlockEntity clicked = level.getBlockEntity(pos);
        if (clicked instanceof AssemblyStationBlockEntity station) {
            station.dock(player, stack);
            return InteractionResult.SUCCESS;
        }
        if (clicked instanceof ControlConsoleBlockEntity console) {
            console.watch(player, drawing(stack), marks(stack));
            return InteractionResult.SUCCESS;
        }
        if (!code(stack).isEmpty()) {
            tell(player, Component.translatable("message.nerotech.blueprint.filled"));
            return InteractionResult.FAIL;
        }
        BlueprintMarks marks = marks(stack);
        String here = here(level);
        if (marks == null || !marks.dimension().equals(here)) {
            stack.set(FactoryContent.MARKS.get(), new BlueprintMarks(here, pos, Optional.empty()));
            tell(player, Component.translatable("message.nerotech.blueprint.first"));
            return InteractionResult.SUCCESS;
        }
        capture(player, level, stack, marks, pos, context.getHorizontalDirection().get2DDataValue());
        return InteractionResult.SUCCESS;
    }

    private static void capture(ServerPlayer player, ServerLevel level, ItemStack stack, BlueprintMarks marks,
            BlockPos second, int towards) {
        if (!mayTouch(player, level, marks.first())) {
            tell(player, Component.translatable("message.nerotech.blueprint.protected"));
            return;
        }
        int most = Math.min(NeroTechConfig.factoryMaxBlocks(), Blueprint.MAX_BLOCKS);
        BlueprintBlocks.Capture seen = BlueprintBlocks.capture(level, marks.first(), second, towards, most);
        if (seen.problem() != null || seen.code() == null) {
            // The first corner stays, so only the second has to be clicked again.
            tell(player, Component.translatable(String.valueOf(seen.problem()), Blueprint.MAX_WIDTH,
                    Blueprint.MAX_HEIGHT, seen.blocks(), most));
            return;
        }
        draw(stack, seen.code(), new BlueprintMarks(marks.dimension(), marks.first(), Optional.of(second)));
        tell(player, seen.leftOut() == 0
                ? Component.translatable("message.nerotech.blueprint.drawn", seen.blocks())
                : Component.translatable("message.nerotech.blueprint.drawn_without", seen.blocks(), seen.leftOut()));
    }

    // --- in the air ----------------------------------------------------------------------------------

    //? if >=1.21.2 {
    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
    //?} else {
    /*@Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        useResult(level, player, hand);
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    private InteractionResult useResult(Level level, Player player, InteractionHand hand) {
    *///?}
        ItemStack stack = player.getItemInHand(hand);
        if (player.isShiftKeyDown()) {
            if (player instanceof ServerPlayer server && (!code(stack).isEmpty() || marks(stack) != null)) {
                wipe(stack);
                tell(server, Component.translatable("message.nerotech.blueprint.wiped"));
            }
        } else if (level.isClientSide()) {
            BlueprintClientHook.open(hand);
        }
        return InteractionResult.SUCCESS;
    }

    // --- looks ---------------------------------------------------------------------------------------

    @Override
    public Component getName(ItemStack stack) {
        Blueprint drawn = drawing(stack);
        return drawn == null || drawn.name().isEmpty() ? super.getName(stack)
                : Component.translatable("item.nerotech.factory_blueprint.named", drawn.name());
    }

    //? if >=1.21.5 {
    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, TooltipDisplay display,
            Consumer<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, context, display, tooltip, flag);
    //?} else {
    /*@Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> lines, TooltipFlag flag) {
        super.appendHoverText(stack, context, lines, flag);
        Consumer<Component> tooltip = lines::add;
    *///?}
        lines(stack).forEach(line -> tooltip.accept(line.copy().withStyle(ChatFormatting.GRAY)));
    }

    private static List<Component> lines(ItemStack stack) {
        Blueprint drawn = drawing(stack);
        if (drawn != null) {
            return List.of(
                    Component.translatable("item.nerotech.factory_blueprint.size", drawn.sizeX(), drawn.sizeY(),
                            drawn.sizeZ(), drawn.cells().size()),
                    Component.translatable("item.nerotech.factory_blueprint.tooltip.filled"));
        }
        if (!code(stack).isEmpty()) {
            return List.of(Component.translatable("message.nerotech.blueprint.unreadable"));
        }
        return List.of(Component.translatable(marks(stack) == null ? "item.nerotech.factory_blueprint.tooltip"
                : "item.nerotech.factory_blueprint.tooltip.first"));
    }
}
