package za.co.neroland.nerotech.machine;

/**
 * A boost another block lends a machine for a short while (NeroPower's Field Booster): how much faster it works
 * and how much more energy each tick of work costs. Minecraft-free, so the rules are unit-tested.
 *
 * <p>The state is never saved and lapses by itself: whoever lends the boost repeats it, so a machine whose booster
 * is gone, unloaded or out of power is ordinary again a moment later. Two boosters never add up: while one boost
 * is running, a weaker one is ignored, and an equal or stronger one takes its place.
 */
public final class FieldBoost {

    /** No boost: a factor of one. */
    public static final int NONE = 1000;
    /** The most a machine can be sped up (permille). */
    public static final int MAX_SPEED = 4000;
    /** The most its energy use can be raised (permille). */
    public static final int MAX_ENERGY = 16000;

    private long until = Long.MIN_VALUE;
    private int speed = NONE;
    private int energy = NONE;

    /**
     * Lend a boost until {@code gameTime}. Values below {@link #NONE} count as {@link #NONE}: a boost never slows
     * a machine down and never makes its work cheaper.
     *
     * @return whether the boost was taken (false when it changes nothing or a stronger one is running)
     */
    public boolean lend(long now, long gameTime, int speedPermille, int energyPermille) {
        int newSpeed = Math.max(NONE, Math.min(MAX_SPEED, speedPermille));
        int newEnergy = Math.max(NONE, Math.min(MAX_ENERGY, energyPermille));
        if (gameTime <= now || newSpeed == NONE || (active(now) && newSpeed < this.speed)) {
            return false;
        }
        this.until = gameTime;
        this.speed = newSpeed;
        this.energy = newEnergy;
        return true;
    }

    /** Whether a boost is running at {@code now}. */
    public boolean active(long now) {
        return this.until > now;
    }

    /** The work-rate factor at {@code now}; 1 without a boost. */
    public double speedFactor(long now) {
        return active(now) ? this.speed / (double) NONE : 1.0D;
    }

    /** The energy-per-tick factor at {@code now}; 1 without a boost. */
    public double energyFactor(long now) {
        return active(now) ? this.energy / (double) NONE : 1.0D;
    }
}
