package za.co.neroland.nerotech.factory;

import net.minecraft.world.InteractionHand;

import org.jetbrains.annotations.Nullable;

/** How the blueprint asks the client for its screen without naming a client class. */
public final class BlueprintClientHook {

    /** Opens the screen of the blueprint in {@code hand} (installed once by the client). */
    public interface Opener {
        void open(InteractionHand hand);
    }

    private static volatile @Nullable Opener opener;

    private BlueprintClientHook() {
    }

    public static void install(Opener screen) {
        opener = screen;
    }

    static void open(InteractionHand hand) {
        Opener screen = opener;
        if (screen != null) {
            screen.open(hand);
        }
    }
}
