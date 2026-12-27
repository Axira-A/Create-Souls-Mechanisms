package com.vitalink.createsoulsmechanisms.content.elevator;

/** Negative offsets travel upwards; positive offsets travel downwards. */
public record SoulElevatorConfig(int travelOffset, double speed) {
    public SoulElevatorConfig {
        travelOffset = Math.clamp(travelOffset, -128, 128);
        speed = Double.isFinite(speed) ? Math.clamp(speed, .25, 8) : 1;
    }

    public double endpointY(double originY) { return originY - travelOffset; }

    /** A legacy two-sided route selects one side without changing its origin. */
    public static SoulElevatorConfig fromLegacy(int rise, int descent, double speed, boolean preferDescent) {
        int up = Math.clamp(rise, 0, 128);
        int down = Math.clamp(descent, 0, 128);
        return new SoulElevatorConfig(preferDescent && down > 0 ? down : up > 0 ? -up : down, speed);
    }
}
