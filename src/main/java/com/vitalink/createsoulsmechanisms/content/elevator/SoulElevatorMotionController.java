package com.vitalink.createsoulsmechanisms.content.elevator;

/** A bounded, braking velocity integrator in blocks per game tick. */
public final class SoulElevatorMotionController {
    private SoulElevatorMotionController() { }
    public record BrakingStep(double movement, double velocity) { }
    /** Fixed on entry, so changing the destination cannot prolong braking. */
    public static double brakingDeceleration(double initialVelocity, double acceleration) {
        return Math.max(acceleration, Math.abs(initialVelocity) / 6);
    }
    public static BrakingStep brake(double velocity, double deceleration, double remainingToLimit) {
        double magnitude = Math.max(0, Math.abs(velocity) - deceleration);
        if (magnitude < 1e-9 || Math.signum(remainingToLimit) != Math.signum(velocity))
            return new BrakingStep(0, 0);
        double movement = Math.copySign(Math.min(magnitude, Math.abs(remainingToLimit)), velocity);
        return new BrakingStep(movement, magnitude >= Math.abs(remainingToLimit) ? 0 : movement);
    }
    public static double nextVelocity(double remaining, double velocity, double speed, double acceleration) {
        if (Math.abs(remaining) < 1.0 / 128) return remaining;
        double limit = Math.min(speed / 20, Math.sqrt(2 * Math.abs(remaining) * acceleration));
        double desired = Math.copySign(limit, remaining);
        double next = Math.clamp(desired, velocity - acceleration, velocity + acceleration);
        return Math.copySign(Math.min(Math.abs(next), Math.abs(remaining)), remaining);
    }
}
