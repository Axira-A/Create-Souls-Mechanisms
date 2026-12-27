package com.vitalink.createsoulsmechanisms.mechanism.api;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringRepresentable;

/** Legacy is a read-compatibility command, never a new elevator binding default. */
public enum MechanismCommand implements StringRepresentable {
    LEGACY_TOGGLE, GO_UPPER, GO_LOWER;

    public static final Codec<MechanismCommand> CODEC = StringRepresentable.fromEnum(MechanismCommand::values);
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    public boolean directional() { return this != LEGACY_TOGGLE; }
    public double destination(double origin, double endpoint) {
        return switch (this) {
            case GO_UPPER -> Math.max(origin, endpoint);
            case GO_LOWER -> Math.min(origin, endpoint);
            case LEGACY_TOGGLE -> throw new IllegalStateException("Legacy command requires the current endpoint");
        };
    }
    public static MechanismCommand read(String name) {
        for (var command : values()) if (command.getSerializedName().equals(name)) return command;
        throw new IllegalArgumentException("Unknown mechanism command: " + name);
    }
}
