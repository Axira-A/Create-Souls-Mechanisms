package com.vitalink.createsoulsmechanisms.mechanism.binding;

import java.util.UUID;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;

public record BoundMechanismTarget(UUID mechanismId, String dimension, BlockPos lastKnownPos, MechanismCommand command) {
    public record Identity(UUID mechanismId, String dimension) { }
    public static final Codec<BoundMechanismTarget> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        UUIDUtil.CODEC.fieldOf("id").forGetter(BoundMechanismTarget::mechanismId),
        Codec.STRING.fieldOf("dimension").forGetter(BoundMechanismTarget::dimension),
        BlockPos.CODEC.fieldOf("position").forGetter(BoundMechanismTarget::lastKnownPos),
        MechanismCommand.CODEC.optionalFieldOf("command", MechanismCommand.LEGACY_TOGGLE).forGetter(BoundMechanismTarget::command)
    ).apply(instance, BoundMechanismTarget::new));

    public BoundMechanismTarget(UUID mechanismId, String dimension, BlockPos lastKnownPos) {
        this(mechanismId, dimension, lastKnownPos, MechanismCommand.LEGACY_TOGGLE);
    }
    public BoundMechanismTarget {
        java.util.Objects.requireNonNull(mechanismId); java.util.Objects.requireNonNull(dimension);
        java.util.Objects.requireNonNull(command); lastKnownPos = lastKnownPos.immutable();
    }
    public Identity identity() { return new Identity(mechanismId, dimension); }
    public boolean sameIdentity(BoundMechanismTarget other) { return identity().equals(other.identity()); }
    public BoundMechanismTarget withCommand(MechanismCommand command) {
        return new BoundMechanismTarget(mechanismId, dimension, lastKnownPos, command);
    }
}
