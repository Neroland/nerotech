package za.co.neroland.nerotech.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerotech.factory.Blueprint.Cell;
import za.co.neroland.nerotech.factory.Blueprint.Settings;
import za.co.neroland.nerotech.factory.Blueprint.SlotItem;

class BlueprintTest {

    private static Blueprint sample() {
        Settings arm = new Settings(1, Map.of("ITEM", 0x123, "ENERGY", 7),
                List.of(new SlotItem(0, "minecraft:iron_ingot")), List.of());
        Settings crafter = new Settings(0, Map.of(), List.of(), List.of(new SlotItem(11, "minecraft:stick")));
        return new Blueprint.Builder()
                .add(5, 60, 7, "nerotech:conveyor_belt[facing=east]", null)
                .add(6, 60, 7, "nerotech:robotic_arm[facing=north]", arm)
                .add(8, 60, 7, "nerotech:conveyor_belt[facing=east]", null)
                .add(5, 61, 9, "nerotech:auto_crafter[facing=north]", crafter)
                .build(2).withName("Gears");
    }

    @Test
    void aDrawingIsCutToItsBlocksAndSharesEqualOnes() {
        Blueprint blueprint = sample();
        assertEquals(4, blueprint.sizeX());
        assertEquals(2, blueprint.sizeY());
        assertEquals(3, blueprint.sizeZ());
        assertEquals(3, blueprint.blocks().size());
        assertEquals(new Cell(3, 0, 0, 0, -1), blueprint.cells().get(2));
    }

    @Test
    void aCodeGivesTheSameBlueprintBack() {
        Blueprint blueprint = sample();
        String code = BlueprintCode.encode(blueprint);
        assertNotNull(code);
        assertTrue(code.startsWith(BlueprintCode.PREFIX));
        assertEquals(blueprint, BlueprintCode.decode("  " + code + "\n"));
    }

    @Test
    void aFingerprintTellsCodesApartThatShareAHash() {
        // "Aa" and "BB" have the same String.hashCode, so a hash alone would mistake one code for the other.
        assertEquals("NT1-Aa".hashCode(), "NT1-BB".hashCode());
        assertFalse(BlueprintCode.fingerprint("NT1-Aa").equals(BlueprintCode.fingerprint("NT1-BB")));
        assertEquals(BlueprintCode.fingerprint("NT1-Aa"), BlueprintCode.fingerprint("NT1-Aa"));
    }

    @Test
    void theBiggestOrdinaryLineFitsACode() {
        Blueprint.Builder builder = new Blueprint.Builder();
        for (int i = 0; i < Blueprint.MAX_BLOCKS; i++) {
            builder.add(i % 32, i / 256, i / 32 % 8, "nerotech:machine_" + i * 7 % 40 + "[facing=north]",
                    i % 3 == 0 ? new Settings(i % 4, Map.of("ITEM", i % 90), List.of(), List.of()) : null);
        }
        Blueprint big = builder.build(0);
        assertNotNull(big);
        String code = BlueprintCode.encode(big);
        assertNotNull(code);
        assertEquals(big, BlueprintCode.decode(code));
    }

    @Test
    void badCodesAreNoBlueprint() {
        assertNull(BlueprintCode.decode(null));
        assertNull(BlueprintCode.decode(""));
        assertNull(BlueprintCode.decode("NC1-abc"));
        assertNull(BlueprintCode.decode("NT1-"));
        assertNull(BlueprintCode.decode("NT1-!!!"));
        String good = BlueprintCode.encode(sample());
        for (int cut = BlueprintCode.PREFIX.length(); cut < good.length(); cut++) {
            BlueprintCode.decode(good.substring(0, cut)); // must not throw
        }
        Random random = new Random(7);
        byte[] bytes = BlueprintCode.toBytes(sample());
        for (int i = 0; i < 5000; i++) {
            byte[] broken = bytes.clone();
            broken[random.nextInt(broken.length)] = (byte) random.nextInt();
            Blueprint read = BlueprintCode.fromBytes(broken);
            assertTrue(read == null || read.isValid());
        }
    }

    @Test
    void twoBlocksInOnePlaceAreRefused() {
        assertFalse(new Blueprint("", 1, 1, 1, 0, List.of("a:b"),
                List.of(new Cell(0, 0, 0, 0, -1), new Cell(0, 0, 0, 0, -1)), List.of()).isValid());
        assertFalse(new Blueprint("", 1, 1, 1, 0, List.of("a:b"), List.of(new Cell(0, 0, 0, 1, -1)), List.of())
                .isValid());
    }

    @Test
    void namesAreCleaned() {
        assertEquals("Plates", Blueprint.cleanName("  \u00a7Pla\ntes "));
        assertEquals(Blueprint.MAX_NAME, Blueprint.cleanName("x".repeat(80)).length());
        assertEquals("", Blueprint.cleanName(null));
    }

    @Test
    void everyTurnKeepsEveryBlockInsideAndApart() {
        Blueprint blueprint = sample();
        for (int facing = 0; facing < 4; facing++) {
            for (int extra = 0; extra < 4; extra++) {
                Placement place = Placement.behind(blueprint, 100, 64, -40, facing, extra, 3, 0, 2);
                Set<List<Integer>> seen = new HashSet<>();
                for (int x = 0; x < blueprint.sizeX(); x++) {
                    for (int z = 0; z < blueprint.sizeZ(); z++) {
                        int wx = place.worldX(x, z);
                        int wz = place.worldZ(x, z);
                        assertTrue(place.contains(wx, 64, wz));
                        assertTrue(seen.add(List.of(wx, wz)));
                    }
                }
                assertFalse(place.contains(100, 64, -40));
            }
        }
    }

    @Test
    void theLineStandsBehindTheStationTheWayItWasDrawn() {
        // Drawn from the north side; the station's front looks north too, so nothing turns.
        Placement place = Placement.behind(sample(), 0, 64, 0, 2, 0, 0, 0, 0);
        assertEquals(0, place.turns());
        assertEquals(1, place.originZ());
        assertEquals(-1, place.originX());
        // Looking south, right is west.
        assertEquals(-6, Placement.behind(sample(), 0, 64, 0, 2, 0, 5, 0, 0).originX());
        // A clockwise quarter turn takes the north side to the east side.
        Placement turned = Placement.behind(sample(), 0, 64, 0, 3, 0, 0, 0, 0);
        assertEquals(1, turned.turns());
        assertEquals(turned.originX() + turned.width() - 1, turned.worldX(0, 0));
        assertEquals(-1, turned.originX() + turned.width() - 1);
    }
}
