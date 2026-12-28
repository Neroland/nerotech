package za.co.neroland.nerotech.network;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;

import org.jetbrains.annotations.Nullable;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.machine.factory.AssemblyStationBlockEntity;


/**
 * Server to client, once a second while an Assembly Station is open: how much of the line stands, what it still takes
 * and what the robots wait for. Blocks and items only, no player.
 */
public record AssemblyStationPayload(int containerId, boolean building, int total, int placed, int unknown, int inTheWay, int halt,
        @Nullable BlockPos haltAt, List<Row> rows) implements CustomPacketPayload {

    //? if >=1.20.5 {
    public static final Type<AssemblyStationPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "assembly_station"));
    //?} else {
    /*public static final Type<AssemblyStationPayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "assembly_station"), AssemblyStationPayload.class);
    *///?}

    public static final StreamCodec<RegistryFriendlyByteBuf, AssemblyStationPayload> STREAM_CODEC =
            StreamCodec.of(AssemblyStationPayload::write, AssemblyStationPayload::read);

    /** An item the line still takes: its raw registry id, how many it needs and how many there are. */
    public record Row(int item, int need, int have) {

        public boolean enough() {
            return have >= need;
        }
    }

    private static final int MOST_ROWS = 64;

    public static AssemblyStationPayload of(int containerId, AssemblyStationBlockEntity station) {
        AssemblyStationBlockEntity.Progress progress = station.getLevel() instanceof ServerLevel level
                ? station.progress(level) : null;
        if (progress == null) {
            return new AssemblyStationPayload(containerId, station.isBuilding(), 0, 0, 0, 0, 0, null, List.of());
        }
        List<Row> rows = new ArrayList<>();
        progress.needed().forEach((item, count) -> rows.add(new Row(BuiltInRegistries.ITEM.getId(item), count,
                progress.have().getOrDefault(item, 0))));
        // What is missing comes first; the sort keeps the order of the line otherwise.
        rows.sort(Comparator.comparing(Row::enough));
        return new AssemblyStationPayload(containerId, station.isBuilding(), progress.total(), progress.placed(), progress.unknown(),
                progress.inTheWay(), station.halt().ordinal(), station.haltAt(),
                List.copyOf(rows.subList(0, Math.min(MOST_ROWS, rows.size()))));
    }

    private static void write(RegistryFriendlyByteBuf buf, AssemblyStationPayload payload) {
        buf.writeVarInt(payload.containerId);
        buf.writeBoolean(payload.building);
        buf.writeVarInt(payload.total);
        buf.writeVarInt(payload.placed);
        buf.writeVarInt(payload.unknown);
        buf.writeVarInt(payload.inTheWay);
        buf.writeByte(payload.halt);
        buf.writeBoolean(payload.haltAt != null);
        if (payload.haltAt != null) {
            buf.writeBlockPos(payload.haltAt);
        }
        buf.writeVarInt(payload.rows.size());
        for (Row row : payload.rows) {
            buf.writeVarInt(row.item);
            buf.writeVarInt(row.need);
            buf.writeVarInt(row.have);
        }
    }

    private static AssemblyStationPayload read(RegistryFriendlyByteBuf buf) {
        int containerId = buf.readVarInt();
        boolean building = buf.readBoolean();
        int total = buf.readVarInt();
        int placed = buf.readVarInt();
        int unknown = buf.readVarInt();
        int inTheWay = buf.readVarInt();
        int halt = buf.readByte();
        BlockPos haltAt = buf.readBoolean() ? buf.readBlockPos() : null;
        int size = Math.min(MOST_ROWS, buf.readVarInt());
        List<Row> rows = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            rows.add(new Row(buf.readVarInt(), buf.readVarInt(), buf.readVarInt()));
        }
        return new AssemblyStationPayload(containerId, building, total, placed, unknown, inTheWay, halt, haltAt, rows);
    }

    @Override
    public Type<AssemblyStationPayload> type() {
        return TYPE;
    }
}
