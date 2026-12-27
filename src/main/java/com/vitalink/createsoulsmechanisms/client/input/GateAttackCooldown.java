package com.vitalink.createsoulsmechanisms.client.input;

/** Coalesces initial-click and held-key callbacks into the creative five-tick cadence. */
public final class GateAttackCooldown {
    private Object session;
    private long lastTick;
    private boolean sent;

    public boolean acquire(Object currentSession, long tick) {
        if (currentSession != session) { session = currentSession; sent = false; }
        if (sent && tick >= lastTick && tick - lastTick < 5) return false;
        lastTick = tick; sent = true;
        return true;
    }

    public void clear() { session = null; sent = false; }
}
