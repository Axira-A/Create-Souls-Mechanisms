package com.vitalink.createsoulsmechanisms.mechanism.api;

import java.util.UUID;

public interface SoulMechanismTarget {
    UUID mechanismId();
    MechanismActivationResult activate(MechanismActivationContext context);
}
