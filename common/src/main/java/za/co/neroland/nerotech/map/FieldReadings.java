package za.co.neroland.nerotech.map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import za.co.neroland.nerolandcore.map.MapEvents;

/**
 * Tells a map mod that a player took a reading of one of NeroTech's measured-only fields (Core 1.27.0
 * {@link MapEvents#fireMeasured}). Called by the instrument, on the server thread, for the player holding it
 * (the use context's player, never a nearest-player lookup), and only after a reading actually happened.
 *
 * <p>NeroTech stores nothing about the reading and Core stores nothing either: a map mod may remember which
 * chunks this player measured. Nothing is logged. With no map mod listening, a call costs one empty-list check.
 */
public final class FieldReadings {

    private FieldReadings() {
    }

    /**
     * A Multimeter reading at {@code pos}: the Multimeter reports the pollution band of the block's whole 64x64
     * region, so every one of that region's 16 chunks counts as measured (each as a radius-0 reading, so no
     * chunk outside the region is revealed).
     */
    public static void multimeterRead(ServerPlayer player, ServerLevel level, BlockPos pos) {
        int rx = FieldRules.regionOfChunk(FieldRules.chunkOfBlock(pos.getX()));
        int rz = FieldRules.regionOfChunk(FieldRules.chunkOfBlock(pos.getZ()));
        int x0 = FieldRules.firstChunkOfRegion(rx);
        int z0 = FieldRules.firstChunkOfRegion(rz);
        for (int dx = 0; dx < FieldRules.CHUNKS_PER_REGION; dx++) {
            for (int dz = 0; dz < FieldRules.CHUNKS_PER_REGION; dz++) {
                MapEvents.fireMeasured(player.getUUID(), PollutionMapLayer.POLLUTION, level.dimension(), x0 + dx,
                        z0 + dz, 0);
            }
        }
    }

    /**
     * A Deposit Scanner reading of the deposit in chunk {@code (chunkX, chunkZ)}: the scanner reads only that chunk,
     * so the reading has radius {@link FieldRules#SURVEY_SCANNER_RADIUS} (0).
     */
    public static void surveyed(ServerPlayer player, ServerLevel level, int chunkX, int chunkZ) {
        MapEvents.fireMeasured(player.getUUID(), PollutionMapLayer.DEPOSIT_RICHNESS, level.dimension(), chunkX, chunkZ,
                FieldRules.SURVEY_SCANNER_RADIUS);
    }
}
