package za.co.neroland.nerotech.map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

//? if <1.20.5 {
/*import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
*///?}
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

import za.co.neroland.nerolandcore.map.MapArea;
import za.co.neroland.nerolandcore.map.MapBounds;
import za.co.neroland.nerolandcore.map.MapFieldInfo;
import za.co.neroland.nerolandcore.map.MapFieldResult;
import za.co.neroland.nerolandcore.map.MapFieldSink;
import za.co.neroland.nerolandcore.map.MapLayerConformance;
import za.co.neroland.nerolandcore.map.MapLayerRegistry;
import za.co.neroland.nerolandcore.map.MapViewer;

import za.co.neroland.nerotech.deposit.DepositSeed;
import za.co.neroland.nerotech.deposit.DepositTable;

/**
 * NeroTech's two map fields (Core 1.27.0): Core's conformance fixture over the provider with both fields seeded,
 * the declarations, the values per chunk, "a field describes the world" (same answer for every viewer, nothing
 * about a player), and that the provider reads only the region store and the deposit seed (no chunk access).
 */
class MapFieldsTest {

    //? if <1.20.5 {
    /*static {
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }
    *///?}

    static final ResourceKey<Level> OVERWORLD = PollutionMapLayerTest.OVERWORLD;
    static final ResourceKey<Level> NETHER = PollutionMapLayerTest.NETHER;
    static final ResourceKey<Level> END = PollutionMapLayerTest.END;
    static final UUID ALICE = PollutionMapLayerTest.ALICE;
    static final UUID BOB = PollutionMapLayerTest.BOB;
    /** A third player who "owns" the pollution in the attribution store: never named by a field. */
    static final UUID CAROL = UUID.fromString("00000000-0000-4000-8000-0000000000c3");

    static final long SEED = 42L;
    static final List<DepositTable.Entry> TABLE = List.of(
            new DepositTable.Entry("c:ores/iron", null, 10, 2000, 6000, 600, 1200),
            new DepositTable.Entry("c:ores/gold", null, 3, 1000, 2000, 4000, 5000)); // richer than the field's top

    /** Deposits in the overworld only, seeded exactly like the live derivation. */
    static PollutionMapLayer.Deposits deposits() {
        return (server, dimensionId) -> "minecraft:overworld".equals(dimensionId) ? (x, z) -> {
            DepositSeed.Deposit d = DepositSeed.of(SEED, dimensionId, x, z, TABLE);
            return d == null ? -1 : d.richness();
        } : null;
    }

    static PollutionMapLayer provider() {
        return new PollutionMapLayer(PollutionMapLayerTest.seeded(), deposits());
    }

    static MapViewer at(UUID who, ResourceKey<Level> dim, int x, int z) {
        return PollutionMapLayerTest.at(who, dim, x, z);
    }

    @BeforeEach
    void register() {
        MapLayerRegistry.register(provider());
    }

    static MapFieldResult field(MapViewer viewer, ResourceKey<Level> dim, MapBounds bounds, MapFieldInfo info) {
        return MapLayerRegistry.queryField("nerotech", viewer, info.id(), dim, bounds);
    }

    static Map<Long, Float> values(MapFieldResult r) {
        Map<Long, Float> out = new HashMap<>();
        for (int i = 0; i < r.size(); i++) {
            out.put(r.packed(i), r.value(i));
        }
        return out;
    }

    static MapFieldInfo info(String path) {
        for (MapFieldInfo f : provider().fields()) {
            if (f.id().getPath().equals(path)) {
                return f;
            }
        }
        throw new AssertionError("no field " + path);
    }

    @Test
    void conforms() {
        MapLayerConformance.create(provider())
                .viewers(at(ALICE, OVERWORLD, 10, 10), at(BOB, OVERWORLD, 14, 10))
                .dimensions(OVERWORLD, END)
                .bounds(MapBounds.around(0, 0, 512))
                .farBounds(MapBounds.around(20_000, 20_000, 256))
                .forbiddenIds(CAROL)
                .forbiddenText("Carol")
                .expectEntitledSees(PollutionMapLayer.POLLUTION, 3)
                .verify();
    }

    @Test
    void twoMeasuredOnlyFieldsAreDeclared() {
        List<MapFieldInfo> fields = provider().fields();
        assertEquals(2, fields.size());
        assertTrue(fields.size() <= MapLayerRegistry.MAX_FIELDS_PER_PROVIDER);
        MapFieldInfo pollution = info("pollution");
        assertEquals(MapFieldInfo.Ramp.TOXIC, pollution.ramp());
        assertTrue(pollution.measuredOnly(), "the Multimeter reads pollution");
        assertEquals(0.0F, pollution.min());
        assertEquals(200.0F, pollution.max(), "twice the seeded threshold of 100");
        assertEquals("map.field.nerotech.pollution", pollution.titleKey());
        assertEquals("map.field.nerotech.unit.pollution", pollution.unitKey());
        MapFieldInfo richness = info("deposit_richness");
        assertEquals(MapFieldInfo.Ramp.RESOURCE, richness.ramp());
        assertTrue(richness.measuredOnly(), "deposits are a discovery");
        assertEquals(300.0F, richness.max());
        assertEquals("map.field.nerotech.unit.percent", richness.unitKey());
        assertTrue(MapLayerRegistry.field(PollutionMapLayer.DEPOSIT_RICHNESS).isPresent());
    }

    @Test
    void pollutionIsTheRegionReadingOnEachOfItsChunks() {
        Map<Long, Float> v = values(field(at(ALICE, OVERWORLD, 10, 10), OVERWORLD, MapBounds.around(0, 0, 512),
                info("pollution")));
        assertEquals(48, v.size(), "three polluted regions of 16 chunks; the clean and the far region add nothing");
        for (int cx = 0; cx < 4; cx++) {
            for (int cz = 0; cz < 4; cz++) {
                assertEquals(5.0F, v.get(MapArea.Chunks.pack(cx, cz)), "light region (0, 0)");
                assertEquals(150.0F, v.get(MapArea.Chunks.pack(4 + cx, cz)), "heavy region (1, 0)");
                assertEquals(200.0F, v.get(MapArea.Chunks.pack(-4 + cx, -4 + cz)), "severe, clamped to the top");
                assertFalse(v.containsKey(MapArea.Chunks.pack(cx, 4 + cz)), "a clean region has no value");
            }
        }
    }

    @Test
    void boundsOnlyNarrow() {
        Map<Long, Float> v = values(field(at(ALICE, OVERWORLD, 10, 10), OVERWORLD, new MapBounds(0, 0, 15, 15),
                info("pollution")));
        assertEquals(Map.of(MapArea.Chunks.pack(0, 0), 5.0F), v);
    }

    @Test
    void aFieldIsTheSameForEveryViewer() {
        MapBounds near = MapBounds.around(0, 0, 512);
        for (MapFieldInfo f : provider().fields()) {
            MapFieldResult alice = field(at(ALICE, OVERWORLD, 10, 10), OVERWORLD, near, f);
            assertFalse(alice.isEmpty(), f.id() + " answers in the overworld");
            assertEquals(values(alice), values(field(at(BOB, NETHER, 9_000, 9_000), OVERWORLD, near, f)),
                    f.id() + ": a viewer elsewhere gets the same values");
            assertEquals(values(alice), values(field(MapViewer.forTest(CAROL, null, null, null), OVERWORLD, near, f)),
                    f.id() + ": an offline viewer gets the same values");
        }
    }

    @Test
    void anUnknownDimensionAnswersNothing() {
        for (MapFieldInfo f : provider().fields()) {
            assertTrue(field(at(ALICE, END, 0, 0), END, MapBounds.around(0, 0, 512), f).isEmpty(), f.id().toString());
        }
        assertTrue(field(at(ALICE, NETHER, 0, 0), NETHER, MapBounds.around(0, 0, 512), info("deposit_richness"))
                .isEmpty(), "no deposit table there");
    }

    @Test
    void richnessIsTheSeededDepositInPercentClampedToTheTop() {
        MapFieldResult r = field(at(ALICE, OVERWORLD, 10, 10), OVERWORLD, MapBounds.around(0, 0, 255),
                info("deposit_richness"));
        assertEquals(32 * 32, r.size(), "every chunk in the bounds has a deposit");
        boolean clamped = false;
        for (int i = 0; i < r.size(); i++) {
            DepositSeed.Deposit d = DepositSeed.of(SEED, "minecraft:overworld", r.chunkX(i), r.chunkZ(i), TABLE);
            assertNotNull(d);
            float expected = Math.min(300.0F, d.richness() / 10.0F);
            assertEquals(expected, r.value(i), 0.0001F);
            clamped |= d.richness() > 3_000;
        }
        assertTrue(clamped, "the seeded gold entry exceeds the top and is drawn at it");
    }

    @Test
    void aWideAskIsCappedNearestTheMiddleOfTheBounds() {
        MapFieldResult r = field(at(ALICE, OVERWORLD, 10, 10), OVERWORLD, MapBounds.around(0, 0, 4_096),
                info("deposit_richness"));
        assertEquals(MapFieldSink.MAX_CHUNKS_PER_QUERY, r.size());
        assertTrue(values(r).containsKey(MapArea.Chunks.pack(0, 0)), "the middle chunk comes first");
        assertFalse(values(r).containsKey(MapArea.Chunks.pack(200, 200)), "the corners are cut");
    }

    /** "No chunk load": the provider reads only region keys and chunk positions inside what was asked. */
    @Test
    void readsOnlyTheStoreAndTheSeedInsideTheBounds() {
        List<Long> regionReads = new ArrayList<>();
        List<long[]> depositReads = new ArrayList<>();
        PollutionMapLayer.Source counting = new PollutionMapLayer.Source() {
            @Override
            public int reading(@Nullable MinecraftServer server, String dimensionId, long regionKey) {
                regionReads.add(regionKey);
                return 7;
            }

            @Override
            public int threshold() {
                return 100;
            }
        };
        PollutionMapLayer.Deposits deposits = (server, dim) -> (x, z) -> {
            depositReads.add(new long[] {x, z});
            return 1_000;
        };
        MapLayerRegistry.register(new PollutionMapLayer(counting, deposits));
        MapBounds bounds = new MapBounds(-64, -64, 63, 63); // chunks -4..3, regions -1..0
        MapViewer viewer = at(ALICE, OVERWORLD, 0, 0);
        MapFieldResult p = MapLayerRegistry.queryField("nerotech", viewer, PollutionMapLayer.POLLUTION, OVERWORLD,
                bounds);
        assertEquals(4, regionReads.size(), "one read per region in the bounds");
        assertEquals(64, p.size());
        MapFieldResult d = MapLayerRegistry.queryField("nerotech", viewer, PollutionMapLayer.DEPOSIT_RICHNESS,
                OVERWORLD, bounds);
        assertEquals(64, depositReads.size(), "one seed derivation per chunk in the bounds");
        for (long[] c : depositReads) {
            assertTrue(c[0] >= -4 && c[0] <= 3 && c[1] >= -4 && c[1] <= 3);
        }
        assertEquals(64, d.size());
    }

    /**
     * No player attribution and no world access in a field: the provider's code (comments stripped) never touches
     * the attribution store, the depletion or gallery stores, a chunk, a block or a nearest-player lookup.
     */
    @Test
    void theProviderNeverReadsAttributionChunksOrPlayers() {
        for (String file : List.of("PollutionMapLayer.java", "FieldRules.java")) {
            String code = stripComments(read(file));
            for (String banned : List.of("attributed(", "attribute(", "PollutionAttributionPrefs", "UUID",
                    "DepositState", "GalleryState", "getChunk", "hasChunk", "getBlockState", "getBlockEntity",
                    "ChunkSource", "getNearestPlayer", "getPlayerList", "ServerPlayer", "LOGGER.info")) {
                assertFalse(code.contains(banned), file + " uses " + banned);
            }
        }
        String readings = stripComments(read("FieldReadings.java"));
        assertFalse(readings.contains("getNearestPlayer") || readings.contains("LOGGER"),
                "a reading names only the instrument's own user and logs nothing");
    }

    private static String read(String file) {
        Path dir = Path.of(System.getProperty("user.dir")).toAbsolutePath();
        for (Path p = dir; p != null; p = p.getParent()) {
            Path candidate = p.resolve("common/src/main/java/za/co/neroland/nerotech/map").resolve(file);
            if (Files.isRegularFile(candidate)) {
                try {
                    return Files.readString(candidate).replace("\r\n", "\n");
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }
        }
        throw new IllegalStateException("source not found: " + file);
    }

    private static String stripComments(String src) {
        String noBlock = src.replaceAll("(?s)/\\*.*?\\*/", "");
        StringBuilder sb = new StringBuilder();
        for (String line : noBlock.split("\n")) {
            int i = line.indexOf("//");
            sb.append(i >= 0 ? line.substring(0, i) : line).append('\n');
        }
        return sb.toString();
    }
}
