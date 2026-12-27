package com.vitalink.createsoulsmechanisms.content.elevator;

import net.minecraft.nbt.CompoundTag;

/** Versioned configuration shared by the placed plate and its captured snapshot. */
final class SoulElevatorData {
    static final String SCHEMA_KEY = "ElevatorSchema";
    static final int SCHEMA_VERSION = 1;
    private SoulElevatorData() { }

    static boolean signed(CompoundTag tag) {
        return tag.getInt(SCHEMA_KEY) >= SCHEMA_VERSION && tag.contains("TravelOffset");
    }

    static SoulElevatorConfig readStatic(CompoundTag tag) {
        if (signed(tag)) return readSigned(tag);
        int rise = tag.contains("Setting_rise") ? tag.getInt("Setting_rise") : 8;
        int descent = tag.contains("Setting_descent") ? tag.getInt("Setting_descent") : 0;
        double speed = tag.contains("Setting_speed") ? tag.getInt("Setting_speed") / 4d : 1;
        return SoulElevatorConfig.fromLegacy(rise, descent, speed, false);
    }

    static SoulElevatorConfig readDynamic(CompoundTag tag, double originY, SoulElevatorState state) {
        if (signed(tag)) return readSigned(tag);
        int rise = distance(tag.getDouble("UpperY") - originY);
        int descent = distance(originY - tag.getDouble("LowerY"));
        double target = tag.getDouble("TargetY");
        boolean preferDescent = tag.contains("TargetY") && Double.isFinite(target) && Math.abs(target - originY) > 1.0 / 128
            ? target < originY : state == SoulElevatorState.MOVING_DOWN;
        return SoulElevatorConfig.fromLegacy(rise, descent, tag.getDouble("Speed"), preferDescent);
    }

    private static int distance(double value) {
        return Double.isFinite(value) ? (int)Math.clamp(Math.round(value), 0, 128) : 0;
    }

    private static SoulElevatorConfig readSigned(CompoundTag tag) {
        return new SoulElevatorConfig(tag.getInt("TravelOffset"), tag.contains("Speed") ? tag.getDouble("Speed") : 1);
    }

    static void writeConfig(CompoundTag tag, SoulElevatorConfig config) {
        tag.putInt(SCHEMA_KEY, SCHEMA_VERSION);
        tag.putInt("TravelOffset", config.travelOffset());
        tag.putDouble("Speed", config.speed());
        tag.remove("Setting_rise"); tag.remove("Setting_descent"); tag.remove("Setting_speed");
        tag.remove("LowerY"); tag.remove("UpperY");
    }
}
