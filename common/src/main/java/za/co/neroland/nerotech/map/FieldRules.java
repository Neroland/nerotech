package za.co.neroland.nerotech.map;

/**
 * The pure rules behind NeroTech's two map fields (Core 1.27.0), without Minecraft types so they are
 * unit-tested on a plain JVM: the fields' ranges, how a stored value becomes a field value, which pollution
 * region a chunk lies in, and the order chunks and regions are offered in.
 *
 * <p>Both fields describe the world. Nothing here takes a player, and nothing a field returns depends on who
 * asked: the walk order is centred on the requested bounds, never on the viewer.
 */
public final class FieldRules {

    /** Chunks per pollution region edge: a region is 64 blocks, a chunk 16 ({@code PollutionManager.regionKey}). */
    public static final int CHUNKS_PER_REGION = 4;

    /** {@code pollutionEventThreshold}'s default, used for the field's top when the threshold is turned off. */
    public static final int DEFAULT_THRESHOLD = 1_000;

    /**
     * Top of the deposit richness field, in percent: 300 % (3000 permille, the richest shipped table entry,
     * Nether gold). A data pack's richer entry is drawn at the top.
     */
    public static final float RICHNESS_MAX_PERCENT = 300.0F;

    /** Chunks one Multimeter reading covers: the clicked block's whole pollution region. */
    public static final int MULTIMETER_REGION_CHUNKS = CHUNKS_PER_REGION * CHUNKS_PER_REGION;

    /** The Deposit Scanner's reading radius in chunks: it reads only the chunk the player stands in. */
    public static final int SURVEY_SCANNER_RADIUS = 0;

    private FieldRules() {
    }

    /**
     * The pollution field's top, in pollution units: twice the event threshold, where the severe band starts
     * (the same cut the pollution layer and the Multimeter use). A threshold of 0 (events off) uses the default.
     * Read once when the field is registered.
     */
    public static float pollutionMax(int threshold) {
        int t = threshold > 0 ? threshold : DEFAULT_THRESHOLD;
        return (float) Math.min(2L * t, Integer.MAX_VALUE);
    }

    /** A region's stored reading as a field value: the raw units, never negative. */
    public static float pollutionValue(int reading) {
        return Math.max(0, reading);
    }

    /** Deposit richness (permille, as seeded) as the field's percent value; negative richness reads 0. */
    public static float richnessPercent(int richnessPermille) {
        return Math.max(0, richnessPermille) / 10.0F;
    }

    /** The pollution region coordinate of a chunk coordinate (block {@code >> 6} = chunk {@code >> 2}). */
    public static int regionOfChunk(int chunk) {
        return chunk >> 2;
    }

    /** The first chunk coordinate of a region coordinate. */
    public static int firstChunkOfRegion(int region) {
        return region * CHUNKS_PER_REGION;
    }

    /** The chunk coordinate holding a block coordinate. */
    public static int chunkOfBlock(int block) {
        return block >> 4;
    }

    /** Visits one cell. Return {@code false} to stop the walk. */
    @FunctionalInterface
    public interface CellVisitor {
        boolean visit(int x, int z);
    }

    /**
     * Visit every cell of the inclusive grid box {@code [minX, maxX] x [minZ, maxZ]} once, in rings outward from
     * the box's centre cell, so a capped answer keeps the cells nearest the middle of what was asked. Stops as
     * soon as {@code visitor} returns {@code false}. Returns how many cells were visited.
     */
    public static long walkFromCentre(int minX, int minZ, int maxX, int maxZ, CellVisitor visitor) {
        if (maxX < minX || maxZ < minZ) {
            return 0L;
        }
        int cx = (int) (((long) minX + maxX) >> 1);
        int cz = (int) (((long) minZ + maxZ) >> 1);
        long maxRing = Math.max(Math.max((long) cx - minX, (long) maxX - cx), Math.max((long) cz - minZ, (long) maxZ - cz));
        long visited = 0L;
        for (long r = 0; r <= maxRing; r++) {
            for (long dx = -r; dx <= r; dx++) {
                // Whole rows on the ring's top and bottom, only the ends of the rows between.
                boolean edgeColumn = dx == -r || dx == r;
                long step = edgeColumn || r == 0 ? 1 : 2 * r;
                for (long dz = -r; dz <= r; dz += step) {
                    long x = cx + dx;
                    long z = cz + dz;
                    if (x < minX || x > maxX || z < minZ || z > maxZ) {
                        continue;
                    }
                    visited++;
                    if (!visitor.visit((int) x, (int) z)) {
                        return visited;
                    }
                }
            }
        }
        return visited;
    }
}
