package com.vitalink.createsoulsmechanisms.content.elevator;

/** Two consecutive observations debounce occupancy; a completed trip requires a full clear. */
public final class SoulElevatorPressController {
    private int occupiedTicks;
    private boolean occupied;
    private boolean rearmLock;
    public boolean observe(boolean present) {
        occupiedTicks = present ? Math.min(occupiedTicks + 1, 2) : 0;
        boolean now = occupiedTicks >= 2;
        boolean edge = now && !occupied && !rearmLock;
        occupied = now;
        if (!present) rearmLock = false;
        return edge;
    }
    public void lock() { rearmLock = true; }
    public boolean locked() { return rearmLock; }
    public void restoreLock(boolean locked) { rearmLock = locked; occupied = false; occupiedTicks = 0; }
    public static float smooth(float value) {
        float t = Math.clamp(value, 0, 1);
        return t * t * (3 - 2 * t);
    }
}
