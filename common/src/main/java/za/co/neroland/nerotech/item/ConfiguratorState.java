package za.co.neroland.nerotech.item;

import java.util.Map;
import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The shape of NeroTech's old {@code nerotech:configurator_state} data component, kept only so stacks saved
 * before 0.16.0 still load: the Configurator is Neroland Core's now ({@code nerolandcore:configurator}, with
 * its own {@code nerolandcore:configurator_state}), and Core converts old {@code nerotech:configurator}
 * stacks on load. Those converted stacks still carry this component, and an unknown component would make
 * the stack fail to load, so {@code ModDataComponents} keeps registering it. Nothing reads or writes it.
 * Remove this record and the registration at 1.0.
 *
 * <p>Routing modes, a type id and a pending link position only; no player data (POPIA/GDPR).
 */
public record ConfiguratorState(boolean copyPaste, Optional<Snapshot> clipboard, Optional<Link> linkSource) {

    public static final Codec<ConfiguratorState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.BOOL.optionalFieldOf("copy_paste", false).forGetter(ConfiguratorState::copyPaste),
            Snapshot.CODEC.optionalFieldOf("clipboard").forGetter(ConfiguratorState::clipboard),
            Link.CODEC.optionalFieldOf("link_source").forGetter(ConfiguratorState::linkSource)
    ).apply(inst, ConfiguratorState::new));

    /** An old pending Wireless Power Node pairing end: a block position and a dimension id. */
    public record Link(int x, int y, int z, String dimension) {

        public static final Codec<Link> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.INT.fieldOf("x").forGetter(Link::x),
                Codec.INT.fieldOf("y").forGetter(Link::y),
                Codec.INT.fieldOf("z").forGetter(Link::z),
                Codec.STRING.fieldOf("dimension").forGetter(Link::dimension)
        ).apply(inst, Link::new));
    }

    /** An old copied machine configuration: type id, packed per-channel modes, preset ordinal. */
    public record Snapshot(String typeKey, Map<String, Integer> packed, int preset) {

        public static final Codec<Snapshot> CODEC = RecordCodecBuilder.create(inst -> inst.group(
                Codec.STRING.fieldOf("type_key").forGetter(Snapshot::typeKey),
                Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("packed").forGetter(Snapshot::packed),
                Codec.INT.optionalFieldOf("preset", -1).forGetter(Snapshot::preset)
        ).apply(inst, Snapshot::new));
    }
}
