package za.co.neroland.nerotech.factory;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;

/** The corners a player clicked with a blueprint. The first one waits for the second; a share code has neither. */
public record BlueprintMarks(String dimension, BlockPos first, Optional<BlockPos> second) {

    public static final Codec<BlueprintMarks> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("dimension").forGetter(BlueprintMarks::dimension),
            BlockPos.CODEC.fieldOf("first").forGetter(BlueprintMarks::first),
            BlockPos.CODEC.optionalFieldOf("second").forGetter(BlueprintMarks::second)
    ).apply(i, BlueprintMarks::new));
}
