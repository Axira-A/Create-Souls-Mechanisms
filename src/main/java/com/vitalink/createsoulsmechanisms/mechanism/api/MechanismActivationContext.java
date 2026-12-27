package com.vitalink.createsoulsmechanisms.mechanism.api;

import java.util.UUID;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import org.jetbrains.annotations.Nullable;

public record MechanismActivationContext(ServerLevel level, @Nullable ServerPlayer player,
                                         UUID activationId, boolean remote, MechanismCommand command) {
    public MechanismActivationContext(ServerLevel level, @Nullable ServerPlayer player, UUID activationId, boolean remote) {
        this(level, player, activationId, remote, MechanismCommand.LEGACY_TOGGLE);
    }
    public MechanismActivationContext {
        java.util.Objects.requireNonNull(level);
        java.util.Objects.requireNonNull(activationId);
        java.util.Objects.requireNonNull(command);
    }
    public MechanismActivationContext withCommand(MechanismCommand command) {
        return new MechanismActivationContext(level, player, activationId, remote, command);
    }
}
