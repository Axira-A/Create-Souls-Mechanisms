package com.vitalink.createsoulsmechanisms.content.lever;

/** Appearance only: every variant uses the same block entity and authority paths. */
public enum LeverVariant {
    CLASSIC, GROUND;
    public LeverModelDefinition model() {
        return this == GROUND ? LeverModelDefinition.GROUND : LeverModelDefinition.CLASSIC;
    }
}
