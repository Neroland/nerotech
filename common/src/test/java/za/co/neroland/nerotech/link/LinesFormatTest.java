package za.co.neroland.nerotech.link;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.google.gson.JsonObject;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerolandcore.link.NeroLinkRegistry;
import za.co.neroland.nerotech.factory.LineAnalysis;
import za.co.neroland.nerotech.factory.LineAnalysis.Machine;
import za.co.neroland.nerotech.factory.TargetRule.Mode;

/** The {@code lines} section says what a console's screen says, and nothing about where or whose it is. */
class LinesFormatTest {

    /** Seconds by {@link LineAnalysis.Doing}: working, idle, no input, output full, hot, no power, held. */
    private static Machine machine(String kind, boolean mover, int working, int noInput) {
        return new Machine(kind, mover, new int[] {working, 0, noInput, 0, 0, 0, 0});
    }

    private static final LineAnalysis.Result SLOW = LineAnalysis.of(List.of(
            machine("nerotech:crusher", false, 60, 0), machine("nerotech:arc_furnace", false, 20, 40)));

    @Test
    void namesTheStepThatSlowsTheLineDown() {
        JsonObject row = LinesFormat.row("Circuits", Mode.RUN, "", 0, 0, true, SLOW);
        assertEquals("Circuits", row.get("name").getAsString());
        assertEquals("run", row.get("mode").getAsString());
        assertEquals("slow_step", row.get("verdict").getAsString());
        assertEquals(0, row.get("step").getAsInt());
        JsonObject second = row.getAsJsonArray("steps").get(1).getAsJsonObject();
        assertEquals("nerotech:arc_furnace", second.get("kind").getAsString());
        assertEquals(33, second.getAsJsonObject("doing").get("working").getAsInt());
        assertEquals(67, second.getAsJsonObject("doing").get("no_input").getAsInt());
        assertFalse(second.getAsJsonObject("doing").has("held"), "what never happened is left out");
        assertFalse(row.has("item"), "no item was chosen");
    }

    @Test
    void aTargetCarriesItsItemAndStock() {
        JsonObject row = LinesFormat.row("Coils", Mode.TARGET, "nerotech:nero_coil", 64, 12, true, SLOW);
        assertEquals("target", row.get("mode").getAsString());
        assertEquals("nerotech:nero_coil", row.get("item").getAsString());
        assertEquals(64, row.get("target").getAsInt());
        assertEquals(12, row.get("stored").getAsInt());
        assertEquals("slow_step", row.get("verdict").getAsString());
        LineAnalysis.Result held = LineAnalysis.of(List.of(
                new Machine("nerotech:crusher", false, new int[] {0, 0, 0, 0, 0, 0, 60})));
        assertEquals("target_reached", LinesFormat.row("Coils", Mode.TARGET, "nerotech:nero_coil", 64, 64, false, held)
                .get("verdict").getAsString());
        assertEquals("held", LinesFormat.row("Coils", Mode.STOP, "", 0, 0, false, held).get("verdict").getAsString());
    }

    @Test
    void anEmptyLineIsSaidPlainly() {
        JsonObject row = LinesFormat.row("", Mode.STOP, "", 0, 0, false, LineAnalysis.of(List.of()));
        assertEquals("empty", row.get("verdict").getAsString());
        assertEquals(-1, row.get("step").getAsInt());
        assertTrue(row.getAsJsonArray("steps").isEmpty());
    }

    @Test
    void nobodyOnlineMeansNoLines() {
        NeroTechLinkModule.register();
        JsonObject out = NeroLinkRegistry.snapshotProvider("nerotech").orElseThrow()
                .snapshot(UUID.randomUUID(), "lines", Map.of());
        assertTrue(out.getAsJsonArray("lines").isEmpty());
        assertFalse(out.get("truncated").getAsBoolean());
    }
}
