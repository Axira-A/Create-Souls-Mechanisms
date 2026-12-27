package com.vitalink.createsoulsmechanisms.mechanism.api;

import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;

public interface SoulMechanismController {
    LeverBindings bindings();

    default long activateTargets(MechanismActivationContext context) {
        var summary = activateTargetsSummary(context);
        return summary.activated() + summary.queued();
    }
    default ActivationSummary activateTargetsSummary(MechanismActivationContext context) {
        return BindingService.activateAll(bindings(), context);
    }
}
