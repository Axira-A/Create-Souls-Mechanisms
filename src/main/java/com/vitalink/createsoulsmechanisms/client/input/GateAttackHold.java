package com.vitalink.createsoulsmechanisms.client.input;

/** A press which attacks an iron gate cannot fall through to blocks behind its removal. */
public final class GateAttackHold {
    private Object session;
    private boolean captured;

    public boolean consume(Object currentSession, boolean active, boolean canceled, boolean ironHit) {
        if (session != currentSession || !active) clear();
        session = currentSession;
        if (!active || canceled) return false;
        captured |= ironHit;
        return captured;
    }

    public void clear() { session = null; captured = false; }
}
