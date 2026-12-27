package com.vitalink.createsoulsmechanisms.content.lever;

public final class SoulLeverAnimation {
    public static final int DURATION = 28;
    public static final int PULSE_TICKS = 10;
    public static final int RETURN_TICKS = 10;
    public static final int CYCLE_TICKS = PULSE_TICKS + RETURN_TICKS;
    /** Leave the source handle's forward lean intact; keep the previous pulled endpoint. */
    public static final float SOURCE_FORWARD_TILT_DEGREES = 32.5f;
    public static final float BACKWARD_SWEEP_DEGREES = 60f;
    public static float rotationDegrees(float progress) {
        return -(SOURCE_FORWARD_TILT_DEGREES + BACKWARD_SWEEP_DEGREES) * Math.clamp(progress, 0, 1);
    }
    public static float repeatProgress(float elapsedTicks) {
        if (elapsedTicks <= PULSE_TICKS) return ease(elapsedTicks / PULSE_TICKS);
        return 1 - ease((elapsedTicks - PULSE_TICKS) / RETURN_TICKS);
    }
    public static float ease(float progress) {
        float t = Math.clamp(progress, 0, 1);
        return t * t * t * (t * (6 * t - 15) + 10);
    }
    private SoulLeverAnimation() { throw new AssertionError(); }
}
