package za.co.neroland.nerotech;

import net.minecraft.server.MinecraftServer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Loader-agnostic entry point for NeroTech. Each loader entry point
 * (Fabric / Forge / NeoForge) calls {@link #init()} once during mod
 * construction. It builds the cross-loader content registries via the
 * {@link za.co.neroland.nerotech.registry.RegistrationProvider} seam; loader
 * specifics are reached through {@link za.co.neroland.nerotech.platform.Services}.
 */
public final class NeroTechCommon {

    public static final String MOD_ID = "nerotech";
    public static final Logger LOGGER = LoggerFactory.getLogger("NeroTech");

    private NeroTechCommon() {
    }

    /** Called once per loader during mod construction. */
    public static void init() {
        LOGGER.info("[NeroTech] common init");
        // Add-on seam (0.4.0): seed the public MachineTypeRegistry with NeroTech's own machines FIRST,
        // so an add-on constructed after us (NeroPower) appends to a populated registry and every
        // loader's capability wiring — which reads the registry — sees NeroTech's types in front.
        za.co.neroland.nerotech.registry.ModBlockEntities.seed();
        za.co.neroland.nerotech.config.NeroTechConfig.load();
        za.co.neroland.nerotech.registry.ModRegistries.init();
        // Declare NeroTech's payloads before each loader entry point wires them to its network API.
        za.co.neroland.nerotech.network.NeroTechNetwork.init();
        // NeroLink: register NeroTech's link module (data sections + safe actions + live events) with
        // Core's link registry, so the NeroLink companion bridge auto-serves NeroTech.
        za.co.neroland.nerotech.link.NeroTechLinkModule.register();
        // Core map API: the proximity-scoped pollution overlay (NeroMaps / the app draw it).
        za.co.neroland.nerotech.map.PollutionMapLayer.register();
        // Nero Mods Demo: NeroTech's exhibit in Core's demo world. Core's demo worlds exist on Minecraft 26.3 and newer.
        //? if >=26.3
        za.co.neroland.nerotech.demo.NeroTechDemoModule.register();
        // Quest-pack hooks: listen for the hook gates a quest mod opens when a player completes one of
        // NeroTech's own quests (Core progression events only — no quest-mod dependency).
        za.co.neroland.nerotech.progression.QuestHooks.init();
        // Event-driven milestone records (gas-fed fusion ignition), credited to the online operator.
        za.co.neroland.nerotech.progression.MilestoneGates.init();
        // NeroEconomy (optional): claim the "machine_operation" charge handle now — claims close when the
        // first server starts. Dormant (every charge free) when NeroEconomy is absent.
        za.co.neroland.nerotech.compat.neroeconomy.MachineCharges.init();
        // POPIA/GDPR: register the shared data-erasure hook so a single erase request clears every
        // per-player store NeroTech keeps — pollution attribution (UUIDs only; default attribution is
        // off), the per-player attribution opt-out preference (UUIDs only), the Tech Guide "seen"
        // bitmasks (UUID-keyed; completion itself lives in vanilla advancements and is never stored),
        // and machine OWNERSHIP: the placing player's UUID lives in each machine's block entity, which
        // an erase request cannot reach in an unloaded chunk — so the erased UUID is recorded in the
        // prefs store's pending set (30-day expiry) and every machine drops a listed owner on its next
        // tick (loaded now) or its next load (unloaded). Each store's backup is refreshed at once so
        // the erasure reaches Core's last-known-good copy too (SavedDataRecovery contract).
        za.co.neroland.nerolandcore.data.PlayerDataErasure.register((server, uuid) -> {
            za.co.neroland.nerotech.pollution.PollutionManager.erasePlayer(server, uuid);
            za.co.neroland.nerotech.pollution.PollutionAttributionPrefs prefs =
                    za.co.neroland.nerotech.pollution.PollutionAttributionPrefs.get(server);
            prefs.forgetPlayer(uuid);
            prefs.markOwnerErasure(uuid, System.currentTimeMillis() / 86_400_000L);
            za.co.neroland.nerolandcore.data.SavedDataRecovery.backupNow(server.overworld(),
                    za.co.neroland.nerotech.pollution.PollutionAttributionPrefs.TYPE, prefs,
                    za.co.neroland.nerotech.pollution.PollutionAttributionPrefs.ID.toString());
            za.co.neroland.nerotech.guide.TechGuideSeenState seen =
                    za.co.neroland.nerotech.guide.TechGuideSeenState.get(server);
            seen.forgetPlayer(uuid);
            za.co.neroland.nerolandcore.data.SavedDataRecovery.backupNow(server.overworld(),
                    za.co.neroland.nerotech.guide.TechGuideSeenState.TYPE, seen,
                    za.co.neroland.nerotech.guide.TechGuideSeenState.ID.toString());
        });
        // POPIA s23 / GDPR Art. 15 and 20: the read-side twin of the erasure hook above, so Core's
        // `/neroland data exportme` includes what NeroTech stores about the requester (nothing else).
        za.co.neroland.nerolandcore.data.PlayerDataExport.register(MOD_ID,
                za.co.neroland.nerotech.pollution.NeroTechDataExport::export);
    }

    /**
     * Server tick fan-out, wired by every loader entry point to its end-of-server-tick event: the
     * periodic pollution decay + retention sweep, and quest-hook delivery to freshly logged-in players.
     * Each callee gates its own work by interval, so the per-tick cost is a couple of modulo checks.
     */
    public static void serverTick(MinecraftServer server) {
        za.co.neroland.nerotech.pollution.PollutionManager.tick(server);
        za.co.neroland.nerotech.progression.QuestHooks.tick(server);
    }
}
