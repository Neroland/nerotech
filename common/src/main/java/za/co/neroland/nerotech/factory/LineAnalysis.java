package za.co.neroland.nerotech.factory;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Says in one plain verdict what slows a production line down, from what every machine reported each second
 * of the last minute. Machines of one kind count as one step. Plain Java.
 */
public final class LineAnalysis {

    /** What one machine was doing in one second. */
    public enum Doing { WORKING, IDLE, NO_INPUT, OUTPUT_FULL, HOT, NO_POWER, HELD }

    /** What the console says; the names are lang keys, and their order is sent. */
    public enum Verdict {
        EMPTY, HELD, NOT_RUNNING, NO_POWER, OVERHEATING, NO_INPUT, OUTPUT_FULL, SLOW_STEP, SLOW_MOVING, HEALTHY
    }

    /**
     * One machine.
     *
     * @param kind  its block id
     * @param mover whether it only carries items: arms, belts, sorters
     * @param doing how many seconds it spent on each {@link Doing}, by ordinal
     */
    public record Machine(String kind, boolean mover, int[] doing) {
    }

    /**
     * All machines of one kind.
     *
     * @param permille the share of the time spent on each {@link Doing}, by ordinal
     */
    public record Step(String kind, boolean mover, int machines, int[] permille) {
        public int share(Doing doing) {
            return permille[doing.ordinal()];
        }
    }

    /** @param step the place in {@code steps} the verdict is about, or -1 */
    public record Result(Verdict verdict, int step, List<Step> steps) {
    }

    /** From this share on, trouble is worth naming. */
    private static final int TROUBLE = 250;
    /** From this share on, a step can't do more. */
    private static final int FLAT_OUT = 800;

    private LineAnalysis() {
    }

    public static Result of(List<Machine> machines) {
        List<Step> steps = steps(machines);
        if (steps.isEmpty()) {
            return new Result(Verdict.EMPTY, -1, steps);
        }
        if (total(steps, Doing.HELD) > 500) {
            return new Result(Verdict.HELD, -1, steps);
        }
        int dark = most(steps, Doing.NO_POWER);
        if (steps.get(dark).share(Doing.NO_POWER) > TROUBLE) {
            return new Result(Verdict.NO_POWER, dark, steps);
        }
        int hot = most(steps, Doing.HOT);
        if (steps.get(hot).share(Doing.HOT) > TROUBLE) {
            return new Result(Verdict.OVERHEATING, hot, steps);
        }
        int busiest = most(steps, Doing.WORKING);
        int full = most(steps, Doing.OUTPUT_FULL);
        int hungry = most(steps, Doing.NO_INPUT);
        boolean waiting = steps.get(full).share(Doing.OUTPUT_FULL) > TROUBLE
                || steps.get(hungry).share(Doing.NO_INPUT) > TROUBLE;
        if (steps.get(busiest).share(Doing.WORKING) >= FLAT_OUT) {
            // One step can't keep up while others wait for it: that is the narrow place.
            return waiting && steps.size() > 1
                    ? new Result(steps.get(busiest).mover() ? Verdict.SLOW_MOVING : Verdict.SLOW_STEP, busiest, steps)
                    : new Result(Verdict.HEALTHY, -1, steps);
        }
        if (waiting) {
            return steps.get(full).share(Doing.OUTPUT_FULL) >= steps.get(hungry).share(Doing.NO_INPUT)
                    ? new Result(Verdict.OUTPUT_FULL, full, steps) : new Result(Verdict.NO_INPUT, hungry, steps);
        }
        return new Result(steps.get(busiest).share(Doing.WORKING) < 50 ? Verdict.NOT_RUNNING : Verdict.HEALTHY,
                -1, steps);
    }

    private static List<Step> steps(List<Machine> machines) {
        Map<String, List<Machine>> kinds = new LinkedHashMap<>();
        for (Machine machine : machines) {
            kinds.computeIfAbsent(machine.kind(), k -> new ArrayList<>()).add(machine);
        }
        List<Step> steps = new ArrayList<>();
        kinds.forEach((kind, members) -> {
            int[] sums = new int[Doing.values().length];
            int seconds = 0;
            for (Machine machine : members) {
                for (int i = 0; i < sums.length; i++) {
                    sums[i] += machine.doing()[i];
                    seconds += machine.doing()[i];
                }
            }
            for (int i = 0; i < sums.length; i++) {
                sums[i] = seconds == 0 ? 0 : (int) (sums[i] * 1000L / seconds);
            }
            steps.add(new Step(kind, members.get(0).mover(), members.size(), sums));
        });
        return steps;
    }

    private static int most(List<Step> steps, Doing doing) {
        int best = 0;
        for (int i = 1; i < steps.size(); i++) {
            if (steps.get(i).share(doing) > steps.get(best).share(doing)) {
                best = i;
            }
        }
        return best;
    }

    private static int total(List<Step> steps, Doing doing) {
        return steps.stream().mapToInt(s -> s.share(doing)).sum() / steps.size();
    }
}
