package com.vitalink.createsoulsmechanisms.registry;

import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CSMDataComponents {
    private static final DeferredRegister.DataComponents TYPES = DeferredRegister.createDataComponents(
        Registries.DATA_COMPONENT_TYPE, "create_souls_mechanisms");
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<LeverBindings>> LEVER_BINDINGS =
        TYPES.registerComponentType("lever_bindings", builder -> builder.persistent(LeverBindings.CODEC));

    public static void register(IEventBus bus) { TYPES.register(bus); }
    private CSMDataComponents() { throw new AssertionError(); }
}
