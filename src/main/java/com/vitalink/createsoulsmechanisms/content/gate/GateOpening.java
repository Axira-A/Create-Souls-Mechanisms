package com.vitalink.createsoulsmechanisms.content.gate;

/** +1 opens towards local +Z (side A); -1 opens towards side B. */
public final class GateOpening {
    public static int awayFrom(boolean playerOnSideA) { return playerOnSideA ? -1 : 1; }
    public static int remote(GateAllowedSide allowedSide) { return allowedSide == GateAllowedSide.A ? -1 : 1; }
    public static float leafAngleDegrees(int leafSide, int openingSign, float progress) {
        return leafSide * openingSign * 100 * Math.clamp(progress, 0f, 1f);
    }
    private GateOpening() { throw new AssertionError(); }
}
