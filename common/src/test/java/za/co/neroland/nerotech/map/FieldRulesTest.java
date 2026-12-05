package za.co.neroland.nerotech.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import net.minecraft.core.BlockPos;

import za.co.neroland.nerolandcore.map.MapEvents;

import za.co.neroland.nerotech.pollution.PollutionManager;

/** The pure rules behind the map fields: ranges, value scaling, region maths and the walk order. */
class FieldRulesTest {

    @Test
    void pollutionTopIsTwiceTheThreshold() {
        assertEquals(200.0F, FieldRules.pollutionMax(100));
        assertEquals(2_000.0F, FieldRules.pollutionMax(1_000));
        assertEquals(2_000.0F, FieldRules.pollutionMax(0), "events off: the default threshold's severe cut");
        assertEquals(2_000.0F, FieldRules.pollutionMax(-7));
        assertTrue(FieldRules.pollutionMax(Integer.MAX_VALUE) > 0, "no overflow on a huge threshold");
    }

    @Test
    void valuesAreScaledAndNeverNegative() {
        assertEquals(0.0F, FieldRules.pollutionValue(-3));
        assertEquals(150.0F, FieldRules.pollutionValue(150));
        assertEquals(120.0F, FieldRules.richnessPercent(1_200));
        assertEquals(300.0F, FieldRules.richnessPercent(3_000), "the richest shipped entry is the field's top");
        assertEquals(0.0F, FieldRules.richnessPercent(-5));
        assertEquals(300.0F, FieldRules.RICHNESS_MAX_PERCENT);
    }

    @Test
    void aChunksRegionIsThePollutionStoresRegion() {
        for (int chunk = -20; chunk <= 20; chunk++) {
            int first = FieldRules.firstChunkOfRegion(FieldRules.regionOfChunk(chunk));
            assertTrue(first <= chunk && chunk < first + FieldRules.CHUNKS_PER_REGION, "chunk " + chunk);
            assertEquals(PollutionManager.regionKey(new BlockPos(chunk << 4, 0, -chunk << 4)),
                    PollutionManager.regionKey(new BlockPos(first << 4, 0,
                            FieldRules.firstChunkOfRegion(FieldRules.regionOfChunk(-chunk)) << 4)),
                    "chunk " + chunk + " reads the region the store keeps it in");
        }
        assertEquals(-1, FieldRules.chunkOfBlock(-1));
        assertEquals(1, FieldRules.chunkOfBlock(16));
    }

    @Test
    void readingRadiiAreSmall() {
        assertEquals(0, FieldRules.SURVEY_SCANNER_RADIUS, "the scanner reads one chunk");
        assertEquals(16, FieldRules.MULTIMETER_REGION_CHUNKS, "the Multimeter reads one 4x4-chunk region");
        assertTrue(FieldRules.SURVEY_SCANNER_RADIUS <= MapEvents.MAX_MEASURE_RADIUS);
    }

    @Test
    void theWalkVisitsEveryCellOnceFromTheCentre() {
        List<long[]> order = new ArrayList<>();
        long n = FieldRules.walkFromCentre(-3, -2, 4, 2, (x, z) -> {
            order.add(new long[] {x, z});
            return true;
        });
        assertEquals(8L * 5L, n);
        Set<Long> seen = new HashSet<>();
        for (long[] c : order) {
            assertTrue(c[0] >= -3 && c[0] <= 4 && c[1] >= -2 && c[1] <= 2, "inside the box");
            assertTrue(seen.add(c[0] << 32 ^ (c[1] & 0xFFFFFFFFL)), "visited once");
        }
        assertEquals(40, seen.size());
        assertEquals(0L, order.get(0)[0]);
        assertEquals(0L, order.get(0)[1]);
        long last = 0;
        for (long[] c : order) { // rings never move inwards
            long ring = Math.max(Math.abs(c[0]), Math.abs(c[1]));
            assertTrue(ring >= last);
            last = ring;
        }
    }

    @Test
    void theWalkStopsWhenAskedAndSkipsAnEmptyBox() {
        int[] calls = {0};
        assertEquals(5L, FieldRules.walkFromCentre(0, 0, 9, 9, (x, z) -> ++calls[0] < 5));
        assertEquals(5, calls[0]);
        assertEquals(0L, FieldRules.walkFromCentre(3, 3, 2, 2, (x, z) -> true));
        assertEquals(1L, FieldRules.walkFromCentre(Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MAX_VALUE,
                Integer.MIN_VALUE, (x, z) -> true), "no overflow at the edge of the int range");
    }
}
