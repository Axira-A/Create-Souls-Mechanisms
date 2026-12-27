package com.vitalink.createsoulsmechanisms.mechanism.api;

/** A single pull's outcomes; only confirmed immediate gate transitions count as opened gates. */
public record ActivationSummary(int gatesOpened, int activated, int queued, int already, int busy, int invalid) {
    public static final ActivationSummary EMPTY = new ActivationSummary(0, 0, 0, 0, 0, 0);
    public ActivationSummary add(MechanismActivationResult result, boolean openedGate) {
        return new ActivationSummary(gatesOpened + (openedGate ? 1 : 0),
            activated + (result == MechanismActivationResult.ACTIVATED ? 1 : 0),
            queued + (result == MechanismActivationResult.QUEUED ? 1 : 0),
            already + (result == MechanismActivationResult.ALREADY_ACTIVE || result == MechanismActivationResult.ALREADY_AT_TARGET
                || result == MechanismActivationResult.MERGED ? 1 : 0),
            busy + (result == MechanismActivationResult.BUSY ? 1 : 0), invalid + (result == MechanismActivationResult.INVALID ? 1 : 0));
    }
}
