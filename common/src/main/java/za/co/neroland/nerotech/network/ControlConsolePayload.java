package za.co.neroland.nerotech.network;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.factory.Blueprint;
import za.co.neroland.nerotech.factory.BlueprintBlocks;
import za.co.neroland.nerotech.factory.LineAnalysis;
import za.co.neroland.nerotech.machine.factory.ControlConsoleBlockEntity;


/**
 * Server to client, once a second while a Control Console is open: its lines and, for the chosen one, what every step
 * did in the last minute. Blocks, items and names of lines only, no player and no place.
 */
public record ControlConsolePayload(int containerId, int selected, List<Row> lines, @Nullable Detail detail) implements CustomPacketPayload {

    //? if >=1.20.5 {
    public static final Type<ControlConsolePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "control_console"));
    //?} else {
    /*public static final Type<ControlConsolePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "control_console"), ControlConsolePayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, ControlConsolePayload> STREAM_CODEC =
            StreamCodec.of(ControlConsolePayload::write, ControlConsolePayload::read);

    /** One line of the list: its name, its program, its verdict and whether its machines may work. */
    public record Row(String name, int mode, int verdict, boolean running) {
    }

    /** The chosen line. {@code step} is the step the verdict is about or -1, {@code item} a raw item id or -1. */
    public record Detail(int step, List<Step> steps, int item, int count, int stored) {
    }

    /** One step: the block it is made of, how many, and what they did in the last minute, in permille. */
    public record Step(String kind, int machines, int[] permille) {
    }

    private static final int MOST_STEPS = 6;
    private static final int LONGEST_ID = 128;
    private static final int STATES = LineAnalysis.Doing.values().length;

    public static ControlConsolePayload of(int containerId, ControlConsoleBlockEntity console, int selected) {
        List<Row> rows = new ArrayList<>();
        Detail detail = null;
        List<ControlConsoleBlockEntity.Line> lines = console.lines();
        for (int i = 0; i < lines.size(); i++) {
            ControlConsoleBlockEntity.Line line = lines.get(i);
            LineAnalysis.Result result = console.analysis(i);
            rows.add(new Row(line.name(), line.mode().ordinal(), result.verdict().ordinal(), console.running(i)));
            if (i == selected) {
                List<Step> steps = new ArrayList<>();
                int shownStep = -1;
                for (int s = 0; s < result.steps().size(); s++) {
                    // The step the verdict is about is always among those shown.
                    boolean about = s == result.step();
                    if (steps.size() < MOST_STEPS - (shownStep < 0 && result.step() >= MOST_STEPS ? 1 : 0) || about) {
                        LineAnalysis.Step step = result.steps().get(s);
                        if (about) {
                            shownStep = steps.size();
                        }
                        steps.add(new Step(step.kind(), step.machines(), step.permille()));
                    }
                }
                Item item = line.item().isEmpty() ? null : BlueprintBlocks.item(line.item());
                detail = new Detail(shownStep, steps, item == null ? -1 : BuiltInRegistries.ITEM.getId(item),
                        line.count(), console.stored(i));
            }
        }
        return new ControlConsolePayload(containerId, selected, rows, detail);
    }

    private static void write(RegistryFriendlyByteBuf buf, ControlConsolePayload payload) {
        buf.writeVarInt(payload.containerId);
        buf.writeByte(payload.selected);
        buf.writeByte(payload.lines.size());
        for (Row row : payload.lines) {
            buf.writeUtf(row.name, Blueprint.MAX_NAME);
            buf.writeByte(row.mode);
            buf.writeByte(row.verdict);
            buf.writeBoolean(row.running);
        }
        buf.writeBoolean(payload.detail != null);
        if (payload.detail != null) {
            buf.writeByte(payload.detail.step);
            buf.writeByte(payload.detail.steps.size());
            for (Step step : payload.detail.steps) {
                buf.writeUtf(step.kind, LONGEST_ID);
                buf.writeVarInt(step.machines);
                for (int i = 0; i < STATES; i++) {
                    buf.writeVarInt(step.permille[i]);
                }
            }
            buf.writeVarInt(payload.detail.item + 1);
            buf.writeVarInt(payload.detail.count);
            buf.writeVarInt(payload.detail.stored);
        }
    }

    private static ControlConsolePayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        int selected = buf.readByte();
        int size = Math.min(ControlConsoleBlockEntity.MOST_LINES, buf.readByte());
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            rows.add(new Row(buf.readUtf(Blueprint.MAX_NAME), buf.readByte(), buf.readByte(), buf.readBoolean()));
        }
        Detail detail = null;
        if (buf.readBoolean()) {
            int step = buf.readByte();
            int count = Math.min(MOST_STEPS, buf.readByte());
            List<Step> steps = new ArrayList<>();
            for (int s = 0; s < count; s++) {
                String kind = buf.readUtf(LONGEST_ID);
                int machines = buf.readVarInt();
                int[] permille = new int[STATES];
                for (int i = 0; i < STATES; i++) {
                    permille[i] = buf.readVarInt();
                }
                steps.add(new Step(kind, machines, permille));
            }
            detail = new Detail(step, steps, buf.readVarInt() - 1, buf.readVarInt(), buf.readVarInt());
        }
        return new ControlConsolePayload(containerId, selected, rows, detail);
    }

    @Override
    public Type<ControlConsolePayload> type() {
        return TYPE;
    }
}
