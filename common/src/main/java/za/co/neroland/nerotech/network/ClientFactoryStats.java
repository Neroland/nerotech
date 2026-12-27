package za.co.neroland.nerotech.network;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jetbrains.annotations.Nullable;

/** Client mailbox of the two factory screens, keyed by container id (the {@link ClientTerminalStats} pattern). */
public final class ClientFactoryStats {

    private static final Map<Integer, AssemblyStationPayload> STATIONS = new ConcurrentHashMap<>();
    private static final Map<Integer, ControlConsolePayload> CONSOLES = new ConcurrentHashMap<>();

    private ClientFactoryStats() {
    }

    public static void accept(AssemblyStationPayload payload) {
        STATIONS.put(payload.containerId(), payload);
    }

    public static void accept(ControlConsolePayload payload) {
        CONSOLES.put(payload.containerId(), payload);
    }

    public static @Nullable AssemblyStationPayload station(int containerId) {
        return STATIONS.remove(containerId);
    }

    public static @Nullable ControlConsolePayload console(int containerId) {
        return CONSOLES.remove(containerId);
    }
}
