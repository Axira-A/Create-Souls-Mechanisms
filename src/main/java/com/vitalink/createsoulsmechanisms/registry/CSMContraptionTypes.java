package com.vitalink.createsoulsmechanisms.registry;

import com.simibubi.create.api.contraption.ContraptionType;
import com.simibubi.create.api.registry.CreateRegistries;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorContraption;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredHolder;

public final class CSMContraptionTypes {
    private static final DeferredRegister<ContraptionType> REGISTRY = DeferredRegister.create(CreateRegistries.CONTRAPTION_TYPE, CreateSoulsMechanisms.MOD_ID);
    public static final DeferredHolder<ContraptionType, ContraptionType> SOUL_ELEVATOR = REGISTRY.register("soul_elevator", () -> new ContraptionType(SoulElevatorContraption::new));
    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
