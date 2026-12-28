package za.co.neroland.nerotech.factory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import za.co.neroland.nerotech.factory.LineAnalysis.Doing;
import za.co.neroland.nerotech.factory.LineAnalysis.Machine;
import za.co.neroland.nerotech.factory.LineAnalysis.Result;
import za.co.neroland.nerotech.factory.LineAnalysis.Verdict;
import za.co.neroland.nerotech.factory.TargetRule.Mode;

class LineAnalysisTest {

    private static Machine machine(String kind, boolean mover, Object... doing) {
        int[] seconds = new int[Doing.values().length];
        for (int i = 0; i < doing.length; i += 2) {
            seconds[((Doing) doing[i]).ordinal()] = (Integer) doing[i + 1];
        }
        return new Machine(kind, mover, seconds);
    }

    private static void check(Verdict verdict, String step, Machine... machines) {
        Result result = LineAnalysis.of(List.of(machines));
        assertEquals(verdict, result.verdict());
        assertEquals(step, result.step() < 0 ? null : result.steps().get(result.step()).kind());
    }

    @Test
    void theStepThatNeverRestsWhileOthersWaitIsNamed() {
        check(Verdict.SLOW_STEP, "press", machine("crusher", false, Doing.WORKING, 20, Doing.OUTPUT_FULL, 40),
                machine("press", false, Doing.WORKING, 60), machine("maker", false, Doing.WORKING, 30, Doing.NO_INPUT, 30));
        check(Verdict.SLOW_MOVING, "arm", machine("crusher", false, Doing.WORKING, 20, Doing.OUTPUT_FULL, 40),
                machine("arm", true, Doing.WORKING, 60));
    }

    @Test
    void troubleIsNamedBeforeSpeed() {
        check(Verdict.NO_POWER, "press", machine("press", false, Doing.NO_POWER, 30, Doing.WORKING, 30),
                machine("arm", true, Doing.WORKING, 60));
        check(Verdict.OVERHEATING, "press", machine("press", false, Doing.HOT, 30, Doing.WORKING, 30));
        check(Verdict.OUTPUT_FULL, "press", machine("press", false, Doing.OUTPUT_FULL, 50, Doing.WORKING, 10));
        check(Verdict.NO_INPUT, "press", machine("press", false, Doing.NO_INPUT, 50, Doing.WORKING, 10));
    }

    @Test
    void quietLines() {
        check(Verdict.EMPTY, null);
        check(Verdict.NOT_RUNNING, null, machine("press", false, Doing.IDLE, 60));
        check(Verdict.NOT_RUNNING, null, machine("press", false));
        check(Verdict.HELD, null, machine("press", false, Doing.HELD, 60));
        check(Verdict.HEALTHY, null, machine("press", false, Doing.WORKING, 60));
    }

    @Test
    void machinesOfOneKindAreOneStep() {
        Result result = LineAnalysis.of(List.of(machine("press", false, Doing.WORKING, 60),
                machine("press", false, Doing.IDLE, 60)));
        assertEquals(1, result.steps().size());
        assertEquals(2, result.steps().get(0).machines());
        assertEquals(500, result.steps().get(0).share(Doing.WORKING));
    }

    @Test
    void aTargetRestsAndRestartsBelowThreeQuarters() {
        assertTrue(TargetRule.runs(Mode.TARGET, true, 99, 100));
        assertFalse(TargetRule.runs(Mode.TARGET, true, 100, 100));
        assertFalse(TargetRule.runs(Mode.TARGET, false, 75, 100));
        assertTrue(TargetRule.runs(Mode.TARGET, false, 74, 100));
        assertFalse(TargetRule.runs(Mode.TARGET, true, 0, 0));
        assertTrue(TargetRule.runs(Mode.TARGET, false, 0, 1));
        assertTrue(TargetRule.runs(Mode.RUN, false, 0, 0));
        assertFalse(TargetRule.runs(Mode.STOP, true, 0, 0));
        assertTrue(TargetRule.reached(Mode.TARGET, 100, 100));
        assertFalse(TargetRule.reached(Mode.RUN, 100, 100));
    }
}
