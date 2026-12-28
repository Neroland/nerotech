package za.co.neroland.nerotech.factory;

/** Whether a line runs: always, never, or until enough is in store. Plain Java. */
public final class TargetRule {

    /** What a line is told to do; the order is saved and sent. */
    public enum Mode { RUN, STOP, TARGET }

    public static final int MAX_TARGET = 1_000_000;

    private TargetRule() {
    }

    /**
     * Whether the line works now. At its target it rests, and it starts again only below three quarters of
     * it, so a line does not start and stop with every item taken.
     */
    public static boolean runs(Mode mode, boolean running, int stored, int target) {
        return switch (mode) {
            case RUN -> true;
            case STOP -> false;
            case TARGET -> target > 0 && stored < (running ? target : target - target / 4);
        };
    }

    /** Whether a line kept to a target has it in store. */
    public static boolean reached(Mode mode, int stored, int target) {
        return mode == Mode.TARGET && target > 0 && stored >= target;
    }

    public static int clamp(long target) {
        return (int) Math.max(0, Math.min(MAX_TARGET, target));
    }
}
