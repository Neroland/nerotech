package za.co.neroland.nerotech.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintCode;
import za.co.neroland.nerotech.factory.BlueprintItem;

/**
 * A change made on the screen of a Factory Blueprint: a new name, or a pasted share code. The server only touches a
 * blueprint in the sender's own hand, cleans the name, and reads the code itself: what it cannot read is refused.
 */
public record BlueprintEditPayload(boolean offhand, boolean paste, String text) implements CustomPacketPayload {

    //? if >=1.20.5 {
    public static final Type<BlueprintEditPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "blueprint_edit"));
    //?} else {
    /*public static final Type<BlueprintEditPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "blueprint_edit"), BlueprintEditPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, BlueprintEditPayload> STREAM_CODEC =
            StreamCodec.of(BlueprintEditPayload::write, BlueprintEditPayload::read);

    private static void write(RegistryFriendlyByteBuf buf, BlueprintEditPayload payload) {
        buf.writeBoolean(payload.offhand);
        buf.writeBoolean(payload.paste);
        buf.writeUtf(payload.text, BlueprintCode.LONGEST);
    }

    private static BlueprintEditPayload read(RegistryFriendlyByteBuf buf) {
        return new BlueprintEditPayload(buf.readBoolean(), buf.readBoolean(), buf.readUtf(BlueprintCode.LONGEST));
    }

    public static void handle(BlueprintEditPayload payload, ServerPlayer player) {
        ItemStack stack = player.getItemInHand(payload.offhand ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        if (!(stack.getItem() instanceof BlueprintItem) || player.isSpectator()
                || player.getCooldowns().isOnCooldown(cooldownKey(stack))) {
            return;
        }
        // Reading a long code is work: one a quarter of a second is plenty for a person.
        player.getCooldowns().addCooldown(cooldownKey(stack), 5);
        if (payload.paste) {
            Blueprint drawn = BlueprintItem.drawing(payload.text.strip());
            if (drawn == null) {
                BlueprintItem.tell(player, Component.translatable("message.nerotech.blueprint.bad_code"));
            } else if (drawn.cells().size() > NeroTechConfig.factoryMaxBlocks()) {
                BlueprintItem.tell(player, Component.translatable("message.nerotech.blueprint.too_many", 0, 0,
                        drawn.cells().size(), NeroTechConfig.factoryMaxBlocks()));
            } else {
                BlueprintItem.draw(stack, payload.text.strip(), null);
            }
            return;
        }
        Blueprint drawn = BlueprintItem.drawing(stack);
        if (drawn != null) {
            String code = BlueprintCode.encode(drawn.withName(payload.text));
            if (code != null) {
                BlueprintItem.draw(stack, code, BlueprintItem.marks(stack));
            }
        }
    }

    //? if >=1.21.2 {
    private static ItemStack cooldownKey(ItemStack stack) {
        return stack;
    }
    //?} else {
    /*private static net.minecraft.world.item.Item cooldownKey(ItemStack stack) {
        return stack.getItem();
    }
    *///?}

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
