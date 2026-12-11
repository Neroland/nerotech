package za.co.neroland.nerotech.machine;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerolandcore.sideconfig.Channel;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorItem;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorState;
import za.co.neroland.nerolandcore.sideconfig.ConfiguratorTool;
import za.co.neroland.nerolandcore.sideconfig.SideConfig;
import za.co.neroland.nerolandcore.sideconfig.SidePreset;

import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.item.LinkAuth;
import za.co.neroland.nerotech.menu.WirelessNodeMenu;
import za.co.neroland.nerotech.registry.ModBlockEntities;

/**
 * Wireless Power Node (Stage D) — a paired point-to-point NE link, for when running a cable is
 * merely tedious rather than interesting. Pair two nodes with Neroland Core's Configurator (crouch-use
 * node A, then crouch-use node B, in configure mode; see {@link #configure}) and the sending node hands its buffer to its partner every
 * {@value #TRANSFER_INTERVAL} ticks, up to {@code wirelessNodeTransferPerTick} NE a pass.
 *
 * <p><b>Deliberately unglamorous:</b> same dimension only, {@code wirelessNodeRange} blocks apart at
 * most, and the transfer is <b>lossless</b> — a node buys convenience, never throughput. It never
 * force-loads its partner's chunk: an unloaded partner simply means the pass is skipped, and the
 * node's own buffer fills and then feeds its neighbours normally.
 *
 * <p><b>Link hygiene:</b> the link is validated on every pass and dropped when the partner block is
 * gone, is no longer a node, or no longer points back here — so breaking either end unlinks the
 * survivor by itself, with no block-removal hook and no risk of a chunk unload being mistaken for a
 * break. Persisted state is a block position and a dimension id — world data, never player data
 * (POPIA/GDPR).
 */
public class WirelessNodeBlockEntity extends NeroTechMachineBlockEntity implements ConfiguratorTool.Target {

    /** Transfer cadence (ticks) — a pass every quarter-second, never a per-tick lookup. */
    private static final int TRANSFER_INTERVAL = 5;

    /** The paired node's position, or null when this node is unlinked. */
    @Nullable
    private BlockPos partnerPos;

    /** The paired node's dimension id — a defensive check; pairing is same-dimension only. */
    private String partnerDimension = "";

    /** Spreads transfer passes across ticks so a wall of nodes never fires on the same tick. */
    private final int transferPhase = Math.floorMod(System.identityHashCode(this), TRANSFER_INTERVAL);

    public WirelessNodeBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlockEntities.WIRELESS_NODE.get(), pos, state, 0);
        // A pass-through endpoint: every face I/O so it takes power in and hands it on unconfigured.
        setupSideConfig(SideConfig.builder()
                .channel(Channel.ENERGY)
                .defaultPreset(SidePreset.STORAGE)
                .autoEject(Channel.ENERGY, true)
                .build());
    }

    @Override
    protected void tickMachine(Level level, BlockPos pos, BlockState state) {
        if ((level.getGameTime() + this.transferPhase) % TRANSFER_INTERVAL == 0) {
            sendToPartner(level, pos);
        }
        // BER surface: the emitter rings light while the node holds a link.
        setActive(this.partnerPos != null);
        MachineEnergy.pushToNeighbours(level, pos, energyBuffer(), NeroTechConfig.machineMaxTransfer(), sideConfig());
    }

    /**
     * One transfer pass: resolve the partner (validating the link on the way), then move up to
     * {@code wirelessNodeTransferPerTick} NE into it. Anything that invalidates the link — a missing
     * block, a partner that points elsewhere, a partner moved out of range — unlinks this node.
     */
    private void sendToPartner(Level level, BlockPos pos) {
        BlockPos target = this.partnerPos;
        if (target == null) {
            return;
        }
        if (!level.dimension().identifier().toString().equals(this.partnerDimension)
                || !withinRange(pos, target)) {
            unlink();
            return;
        }
        if (!level.hasChunkAt(target)) {
            return; // partner asleep — skip the pass, never force-load a chunk
        }
        if (!(level.getBlockEntity(target) instanceof WirelessNodeBlockEntity partner)
                || !pos.equals(partner.partnerPos)) {
            unlink(); // partner broken, replaced, or re-paired elsewhere
            return;
        }
        long budget = NeroTechConfig.wirelessNodeTransferPerTick();
        if (budget <= 0) {
            return;
        }
        long offer = energyBuffer().extract(budget, true);
        if (offer <= 0) {
            return;
        }
        long accepted = partner.energyBuffer().insert(offer, false);
        if (accepted > 0) {
            energyBuffer().extract(accepted, false);
        }
    }

    private static boolean withinRange(BlockPos from, BlockPos to) {
        long range = NeroTechConfig.wirelessNodeRange();
        return from.distSqr(to) <= (double) range * range;
    }

    // --- pairing (driven by Core's Configurator; see #configure) ---------------------------------

    /** This node's partner position, or null when unlinked. */
    @Nullable
    public BlockPos partner() {
        return this.partnerPos;
    }

    /** Whether {@code other} is a legal partner for this node: a different node, in range. */
    public boolean canPairWith(WirelessNodeBlockEntity other) {
        return other != this && !this.worldPosition.equals(other.worldPosition)
                && withinRange(this.worldPosition, other.worldPosition);
    }

    /**
     * Pair this node with {@code other}, replacing either side's existing link. Both nodes record
     * each other, so the validation pass on either end can always see a symmetric link.
     */
    public void pairWith(WirelessNodeBlockEntity other, String dimension) {
        other.unlink();
        this.unlink();
        this.partnerPos = other.worldPosition.immutable();
        this.partnerDimension = dimension;
        other.partnerPos = this.worldPosition.immutable();
        other.partnerDimension = dimension;
        setChanged();
        other.setChanged();
    }

    /** Drop this node's link and, when the partner still points back, the partner's too. */
    public void unlink() {
        BlockPos target = this.partnerPos;
        this.partnerPos = null;
        this.partnerDimension = "";
        setChanged();
        if (target != null && this.level != null && this.level.hasChunkAt(target)
                && this.level.getBlockEntity(target) instanceof WirelessNodeBlockEntity partner
                && this.worldPosition.equals(partner.partnerPos)) {
            partner.partnerPos = null;
            partner.partnerDimension = "";
            partner.setChanged();
        }
    }

    /** A pass-through endpoint has no work rate for a Grid Controller to throttle. */
    @Override
    public boolean shedable() {
        return false;
    }

    // --- Configurator hook: Wireless Power Node pairing ------------------------------------------

    private static final String LINK_KEY = "block.nerotech.wireless_node.link";

    /**
     * Core's Configurator on this node. Sneak-use in configure mode pairs; anything else answers
     * {@code PASS}, so Core cycles or reads a face (plain use) or copies and pastes (copy/paste mode). Three
     * outcomes for a pairing click, in the order a player discovers them:
     *
     * <ul>
     *   <li>this node is already linked: <b>unlink</b> it (and its partner);</li>
     *   <li>no pairing is pending: <b>remember</b> this node as the first end;</li>
     *   <li>a pairing is pending: <b>pair</b> the two, provided the stored source still exists, is in this
     *       dimension and is within {@code wirelessNodeRange}.</li>
     * </ul>
     *
     * <p>The pending end lives on the stack, through Core's link-source helpers: a block position and a
     * dimension id, never a player identity (POPIA/GDPR).
     *
     * <p><b>Authorisation:</b> pairing and unlinking both re-wire someone else's power, so every node the
     * action touches (the clicked node, the pending node, and any node whose current link the action would
     * break) must pass {@link LinkAuth#allowed}: its chunk must be loaded, the player must be allowed to
     * interact at it, and when it has an owner the player must be that owner or hold gamemaster permission.
     * The acting player is always the one holding the item, never a nearest-player lookup.
     */
    @Override
    public InteractionResult configure(UseOnContext context) {
        ItemStack stack = context.getItemInHand();
        if (!context.isSecondaryUseActive() || !(stack.getItem() instanceof ConfiguratorItem)
                || ConfiguratorItem.state(stack).copyPaste()) {
            return InteractionResult.PASS;
        }
        Level level = context.getLevel();
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        BlockPos pos = context.getClickedPos();
        Player player = context.getPlayer();
        String dimension = level.dimension().identifier().toString();

        if (this.partnerPos != null) {
            // Unlink breaks the partner's end too, so the partner is an endpoint (refused if unloaded).
            if (!mayLink(player, level, this)) {
                ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + "_denied"));
                return InteractionResult.SUCCESS;
            }
            unlink();
            ConfiguratorItem.setLinkSource(stack, null);
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".cleared"));
            return InteractionResult.SUCCESS;
        }

        Optional<ConfiguratorState.Link> pending = ConfiguratorItem.linkSource(stack);
        if (pending.isEmpty() || !pending.get().dimension().equals(dimension)) {
            if (!mayLink(player, level, this)) {
                ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + "_denied"));
                return InteractionResult.SUCCESS;
            }
            ConfiguratorItem.setLinkSource(stack, ConfiguratorState.Link.of(pos, dimension));
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".stored"));
            return InteractionResult.SUCCESS;
        }

        BlockPos source = pending.get().toPos();
        if (source.equals(pos)) {
            // Same node twice: keep the pending end so the player can simply click the other one.
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".same_node"));
            return InteractionResult.SUCCESS;
        }
        if (!level.hasChunkAt(source)
                || !(level.getBlockEntity(source) instanceof WirelessNodeBlockEntity first)) {
            // Source gone (or asleep): drop the stale pending end rather than pair blind.
            ConfiguratorItem.setLinkSource(stack, null);
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".cleared"));
            return InteractionResult.SUCCESS;
        }
        if (!first.canPairWith(this)) {
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".too_far",
                    NeroTechConfig.wirelessNodeRange()));
            return InteractionResult.SUCCESS;
        }
        // pairWith unlinks both ends first, so either end's old partner is an endpoint too.
        if (!mayLink(player, level, first, this)) {
            // Keep the pending end: the player may simply have clicked a node that isn't theirs.
            ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + "_denied"));
            return InteractionResult.SUCCESS;
        }

        first.pairWith(this, dimension);
        ConfiguratorItem.setLinkSource(stack, null);
        ConfiguratorItem.tell(player, Component.translatable(LINK_KEY + ".paired"));
        return InteractionResult.SUCCESS;
    }

    /**
     * Whether {@code player} may (re)wire the given nodes: one {@link LinkAuth.Endpoint} per node plus one for
     * each node's <i>current</i> partner (whose link the action breaks), then {@link LinkAuth#allowed}. Server
     * side only; a partner whose chunk is not loaded, or whose position no longer holds a node, cannot be
     * verified and is refused. Ownership is the placing player's UUID a machine keeps for pollution
     * attribution: compared, never logged or shown (POPIA/GDPR).
     */
    private static boolean mayLink(@Nullable Player player, Level level, WirelessNodeBlockEntity... nodes) {
        if (player == null || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        Set<BlockPos> seen = new LinkedHashSet<>();
        List<LinkAuth.Endpoint> endpoints = new ArrayList<>();
        for (WirelessNodeBlockEntity node : nodes) {
            if (seen.add(node.getBlockPos().immutable())) {
                endpoints.add(endpoint(player, serverLevel, node));
            }
        }
        for (WirelessNodeBlockEntity node : nodes) {
            BlockPos partnerPos = node.partner();
            if (partnerPos == null || !seen.add(partnerPos.immutable())) {
                continue;
            }
            if (serverLevel.hasChunkAt(partnerPos)
                    && serverLevel.getBlockEntity(partnerPos) instanceof WirelessNodeBlockEntity partner) {
                endpoints.add(endpoint(player, serverLevel, partner));
            } else {
                endpoints.add(LinkAuth.Endpoint.unloaded());
            }
        }
        return LinkAuth.allowed(player.getUUID(), isGamemaster(player), endpoints);
    }

    /** A loaded node as an authorisation endpoint: interactable-by-player plus its owner. */
    private static LinkAuth.Endpoint endpoint(Player player, ServerLevel level, WirelessNodeBlockEntity node) {
        BlockPos pos = node.getBlockPos();
        boolean loaded = level.hasChunkAt(pos);
        return new LinkAuth.Endpoint(loaded, loaded && player.mayInteract(level, pos), node.owner());
    }

    /** Gamemaster (permission level 2) check, through the same predicate Core's commands gate on. */
    private static boolean isGamemaster(Player player) {
        return player instanceof ServerPlayer serverPlayer
                //? if >=1.21.6 {
                //? if >=26.4 {
                && Commands.hasPermission(new net.minecraft.server.permissions.PermissionCheck.Require(
                        net.minecraft.server.permissions.Permissions.COMMANDS_GAMEMASTER))
                        .test(serverPlayer.createCommandSourceStack());
                //?} else {
                /*&& Commands.hasPermission(Commands.LEVEL_GAMEMASTERS).test(serverPlayer.createCommandSourceStack());
                *///?}
                //?} else {
                /*&& serverPlayer.createCommandSourceStack().hasPermission(Commands.LEVEL_GAMEMASTERS);
                *///?}
    }

    // --- persistence (world data only: a block position and a dimension id) ----------------------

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
        output.putBoolean("Linked", this.partnerPos != null);
        if (this.partnerPos != null) {
            output.putInt("PartnerX", this.partnerPos.getX());
            output.putInt("PartnerY", this.partnerPos.getY());
            output.putInt("PartnerZ", this.partnerPos.getZ());
            output.putString("PartnerDim", this.partnerDimension);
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
        if (input.getBooleanOr("Linked", false)) {
            this.partnerPos = new BlockPos(input.getIntOr("PartnerX", 0), input.getIntOr("PartnerY", 0),
                    input.getIntOr("PartnerZ", 0));
            this.partnerDimension = input.getStringOr("PartnerDim", "");
        } else {
            this.partnerPos = null;
            this.partnerDimension = "";
        }
    }

    @Override
    public Component getDisplayName() {
        return Component.translatable("container.nerotech.wireless_node");
    }

    @Override
    public AbstractContainerMenu createMenu(int containerId, Inventory playerInventory, Player player) {
        return new WirelessNodeMenu(containerId, playerInventory, this, this.data);
    }
}
