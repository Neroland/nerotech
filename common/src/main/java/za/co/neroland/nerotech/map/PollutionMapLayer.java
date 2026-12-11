package za.co.neroland.nerotech.map;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import za.co.neroland.nerolandcore.map.MapArea;
import za.co.neroland.nerolandcore.map.MapAreaStyle;
import za.co.neroland.nerolandcore.map.MapBounds;
import za.co.neroland.nerolandcore.map.MapFieldInfo;
import za.co.neroland.nerolandcore.map.MapFieldSink;
import za.co.neroland.nerolandcore.map.MapLabel;
import za.co.neroland.nerolandcore.map.MapLayerInfo;
import za.co.neroland.nerolandcore.map.MapLayerProvider;
import za.co.neroland.nerolandcore.map.MapLayerRegistry;
import za.co.neroland.nerolandcore.map.MapLayerSink;
import za.co.neroland.nerolandcore.map.MapScope;
import za.co.neroland.nerolandcore.map.MapViewer;

import za.co.neroland.nerotech.NeroTechCommon;
import za.co.neroland.nerotech.config.NeroTechConfig;
import za.co.neroland.nerotech.deposit.DepositSeed;
import za.co.neroland.nerotech.deposit.DepositService;
import za.co.neroland.nerotech.deposit.DepositTable;
import za.co.neroland.nerotech.pollution.PollutionManager;
import za.co.neroland.nerotech.pollution.PollutionState;

/**
 * NeroTech's provider for Neroland Core's map API: one layer and, since 0.14.0 (Core 1.27.0), two fields.
 *
 * <p><b>Layer</b> {@code nerotech:pollution}, {@link MapScope#PROXIMITY} (a hazard with no owner), world map only
 * by default. It draws the 64x64 pollution regions around the online viewer, in the viewer's own dimension
 * only, as rectangles in three bands (light, heavy, severe, against {@code pollutionEventThreshold}). A clean
 * region draws nothing. Kept for map mods that predate fields.
 *
 * <p><b>Field</b> {@code nerotech:pollution} (ramp TOXIC, pollution units, 0 to twice the threshold, measured
 * only): the region's aggregate reading on each of its 16 chunks. A Multimeter reading measures the clicked
 * block's whole region ({@link FieldReadings#multimeterRead}). Only polluted regions are answered; the opt-in
 * per-player attribution rows are never read here.
 *
 * <p><b>Field</b> {@code nerotech:deposit_richness} (ramp RESOURCE, percent, 0 to 300, always measured only):
 * the richness of each chunk's virtual deposit, re-derived from the world seed and the deposit table exactly as
 * the Deposit Scanner and the Deep Core Drill derive it. It never reads or writes the depletion store, so it
 * shows the deposit's seeded richness, not how much a drill has taken. A Deposit Scanner reading measures the
 * chunk it read ({@link FieldReadings#surveyed}). Every chunk has at most one deposit, so one field covers every
 * ore kind (the kind stays on the scanner).
 *
 * <p>POPIA/GDPR: the region store is keyed by dimension and region, never by a player, and the layer never
 * shows a raw reading or anything about who polluted. A viewer offline, in another dimension or out of
 * reach sees nothing, and a reading recorded in one dimension never appears in another (the store is
 * dimension-keyed). NeroTech draws nothing itself; NeroMaps and the companion app do.
 */
public final class PollutionMapLayer implements MapLayerProvider {

    public static final Identifier POLLUTION = Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "pollution");

    /** How far around the viewer regions are drawn (Core's hazard proximity). */
    static final int REACH = MapLayerInfo.HAZARD_PROXIMITY;
    /** Region edge in blocks ({@link PollutionManager#regionKey}: x >> 6, z >> 6). */
    static final int REGION = 64;

    private static final int[] FILL = {0, 0x30E8C547, 0x40E07B24, 0x50C8322A};
    private static final int[] BORDER = {0, 0x90E8C547, 0xB0E07B24, 0xD0C8322A};
    private static final String[] BAND_KEY = {"", "low", "high", "severe"};

    /** The deposit richness field id. */
    public static final Identifier DEPOSIT_RICHNESS =
            Identifier.fromNamespaceAndPath(NeroTechCommon.MOD_ID, "deposit_richness");

    private static final List<MapLayerInfo> LAYERS = List.of(
            MapLayerInfo.proximityHazard(POLLUTION, "map.layer.nerotech.pollution", POLLUTION)
                    .withDefaults(true, false));

    /** Where readings come from: the live store on a server, a seeded map in tests. */
    public interface Source {
        /** The region's reading in {@code dimensionId}, 0 when clean or unknown. */
        int reading(@Nullable MinecraftServer server, String dimensionId, long regionKey);

        /** The band threshold ({@code pollutionEventThreshold}). */
        int threshold();
    }

    /** Reads one dimension's seeded deposits: richness permille of a chunk's deposit, or -1 for none. */
    @FunctionalInterface
    public interface DepositReader {
        int richness(int chunkX, int chunkZ);
    }

    /** Where deposits come from: the seed and deposit table on a server, a fixed function in tests. */
    @FunctionalInterface
    public interface Deposits {
        /** No deposits anywhere. */
        Deposits NONE = (server, dimensionId) -> null;

        /** A reader for {@code dimensionId}, or {@code null} when the dimension has no deposits. */
        @Nullable
        DepositReader open(@Nullable MinecraftServer server, String dimensionId);
    }

    /**
     * The live deposits: {@link DepositSeed} over this server's deposit table and the world seed, the same
     * derivation the Deposit Scanner reads through {@link DepositService#survey}. Read-only: the depletion store
     * ({@code DepositState}) and the gallery store are never touched, and no chunk is looked at.
     */
    static final class ServerDeposits implements Deposits {
        @Override
        public @Nullable DepositReader open(@Nullable MinecraftServer server, String dimensionId) {
            if (server == null || DepositService.disabled(dimensionId, NeroTechConfig.depositDisabledDimensions())) {
                return null;
            }
            List<DepositTable.Entry> entries = DepositTable.forServer(server).entries(dimensionId);
            if (entries.isEmpty()) {
                return null;
            }
            long seed = server.overworld().getSeed();
            return (chunkX, chunkZ) -> {
                DepositSeed.Deposit d = DepositSeed.of(seed, dimensionId, chunkX, chunkZ, entries);
                return d == null ? -1 : d.richness();
            };
        }
    }

    /** The live source: Nerotech's dimension-keyed pollution store. */
    static final class ServerSource implements Source {
        @Override
        public int reading(@Nullable MinecraftServer server, String dimensionId, long regionKey) {
            return server == null ? 0 : PollutionState.get(server).region(dimensionId, regionKey);
        }

        @Override
        public int threshold() {
            return NeroTechConfig.pollutionEventThreshold();
        }
    }

    private final Source source;
    private final Deposits deposits;
    private final List<MapFieldInfo> fields;

    public PollutionMapLayer() {
        this(new ServerSource(), new ServerDeposits());
    }

    /** For tests: the same rules over a seeded source, with no deposits. */
    public PollutionMapLayer(Source source) {
        this(source, Deposits.NONE);
    }

    /** For tests: the same rules over seeded pollution and deposits. */
    public PollutionMapLayer(Source source, Deposits deposits) {
        this.source = source;
        this.deposits = deposits;
        this.fields = List.of(
                new MapFieldInfo(POLLUTION, "map.field.nerotech.pollution", "map.field.nerotech.unit.pollution",
                        0.0F, FieldRules.pollutionMax(source.threshold()), MapFieldInfo.Ramp.TOXIC, true, 1),
                new MapFieldInfo(DEPOSIT_RICHNESS, "map.field.nerotech.deposit_richness",
                        "map.field.nerotech.unit.percent", 0.0F, FieldRules.RICHNESS_MAX_PERCENT,
                        MapFieldInfo.Ramp.RESOURCE, true, 1));
    }

    /** Registers the provider with Core. A failure is logged and never takes the mod down. */
    public static void register() {
        try {
            MapLayerRegistry.register(new PollutionMapLayer());
        } catch (RuntimeException e) {
            NeroTechCommon.LOGGER.warn("[NeroTech] map layer not registered: {}", e.getClass().getSimpleName());
        }
    }

    @Override
    public String modId() {
        return NeroTechCommon.MOD_ID;
    }

    @Override
    public List<MapLayerInfo> layers() {
        return LAYERS;
    }

    @Override
    public List<MapFieldInfo> fields() {
        return this.fields;
    }

    /**
     * A field describes the world: the answer depends only on the dimension and the bounds, never on the viewer
     * (only the viewer's server handle is used, to reach the store). In-memory reads only; no chunk is loaded.
     */
    @Override
    public void queryField(MapViewer viewer, Identifier field, ResourceKey<Level> dimension, MapBounds bounds,
            MapFieldSink sink) {
        String dimId = dimension.identifier().toString();
        if (POLLUTION.equals(field)) {
            pollutionField(viewer.server(), dimId, bounds, sink);
        } else if (DEPOSIT_RICHNESS.equals(field)) {
            depositField(viewer.server(), dimId, bounds, sink);
        }
    }

    private void pollutionField(@Nullable MinecraftServer server, String dimId, MapBounds bounds, MapFieldSink sink) {
        int minCx = FieldRules.chunkOfBlock(bounds.minX());
        int minCz = FieldRules.chunkOfBlock(bounds.minZ());
        int maxCx = FieldRules.chunkOfBlock(bounds.maxX());
        int maxCz = FieldRules.chunkOfBlock(bounds.maxZ());
        FieldRules.walkFromCentre(FieldRules.regionOfChunk(minCx), FieldRules.regionOfChunk(minCz),
                FieldRules.regionOfChunk(maxCx), FieldRules.regionOfChunk(maxCz), (rx, rz) -> {
                    int x0 = FieldRules.firstChunkOfRegion(rx);
                    int z0 = FieldRules.firstChunkOfRegion(rz);
                    long key = PollutionManager.regionKey(new BlockPos(x0 << 4, 0, z0 << 4));
                    int reading = this.source.reading(server, dimId, key);
                    if (reading <= 0) {
                        return true; // clean or unknown: no value, so an unknown dimension answers nothing
                    }
                    float value = FieldRules.pollutionValue(reading);
                    for (int cx = Math.max(x0, minCx); cx <= Math.min(x0 + FieldRules.CHUNKS_PER_REGION - 1, maxCx); cx++) {
                        for (int cz = Math.max(z0, minCz); cz <= Math.min(z0 + FieldRules.CHUNKS_PER_REGION - 1, maxCz); cz++) {
                            if (sink.isFull()) {
                                return false;
                            }
                            sink.chunk(cx, cz, value);
                        }
                    }
                    return !sink.isFull();
                });
    }

    private void depositField(@Nullable MinecraftServer server, String dimId, MapBounds bounds, MapFieldSink sink) {
        DepositReader reader = this.deposits.open(server, dimId);
        if (reader == null) {
            return; // no deposits in this dimension
        }
        FieldRules.walkFromCentre(FieldRules.chunkOfBlock(bounds.minX()), FieldRules.chunkOfBlock(bounds.minZ()),
                FieldRules.chunkOfBlock(bounds.maxX()), FieldRules.chunkOfBlock(bounds.maxZ()), (cx, cz) -> {
                    int richness = reader.richness(cx, cz);
                    if (richness >= 0) {
                        sink.chunk(cx, cz, FieldRules.richnessPercent(richness));
                    }
                    return !sink.isFull();
                });
    }

    @Override
    public void query(MapViewer viewer, ResourceKey<Level> dimension, MapBounds bounds, MapLayerSink sink) {
        BlockPos at = viewer.position().orElse(null);
        if (at == null || !viewer.dimension().map(dimension::equals).orElse(false)) {
            return; // proximity: the viewer must be online, in this dimension
        }
        MinecraftServer server = viewer.server();
        String dimId = dimension.identifier().toString();
        int threshold = this.source.threshold();
        int minRx = (at.getX() - REACH) >> 6;
        int maxRx = (at.getX() + REACH) >> 6;
        int minRz = (at.getZ() - REACH) >> 6;
        int maxRz = (at.getZ() + REACH) >> 6;
        for (int rx = minRx; rx <= maxRx; rx++) {
            for (int rz = minRz; rz <= maxRz; rz++) {
                if (sink.isFull(POLLUTION)) {
                    return;
                }
                int x0 = rx * REGION;
                int z0 = rz * REGION;
                long key = PollutionManager.regionKey(new BlockPos(x0, 0, z0));
                int band = band(this.source.reading(server, dimId, key), threshold);
                if (band == 0) {
                    continue;
                }
                MapArea area = new MapArea.Rect("pollution." + rx + "." + rz, POLLUTION, dimension,
                        MapAreaStyle.of(FILL[band], BORDER[band])
                                .withLabel(MapLabel.translatable("map.area.nerotech.pollution." + BAND_KEY[band])),
                        x0, z0, x0 + REGION - 1, z0 + REGION - 1);
                if (viewer.within(dimension, area.bounds(), REACH)) {
                    sink.area(area);
                }
            }
        }
    }

    /**
     * The band of a reading: 0 clean, 1 light (under the threshold), 2 heavy (under twice it), 3 severe.
     * Same cut as {@code PollutionManager.band}; the reading itself is never drawn.
     */
    public static int band(int value, int threshold) {
        if (value <= 0) {
            return 0;
        }
        if (threshold <= 0 || value < threshold) {
            return 1;
        }
        return value < 2L * threshold ? 2 : 3;
    }
}
