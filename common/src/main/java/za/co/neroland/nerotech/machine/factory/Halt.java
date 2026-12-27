package za.co.neroland.nerotech.machine.factory;

import java.util.Locale;

/** Why the robots of an Assembly Station wait. The order is sent to the client: append only. */
public enum Halt {
    NONE, MISSING, BLOCKED, NO_GROUND, FAR, NO_ENERGY, OFF;

    private static final Halt[] ALL = values();

    public static Halt of(int ordinal) {
        return ordinal >= 0 && ordinal < ALL.length ? ALL[ordinal] : NONE;
    }

    /** Lang key of the sentence the station's screen shows. */
    public String key() {
        return "gui.nerotech.assembly_station.halt." + name().toLowerCase(Locale.ROOT);
    }
}
