package com.vitalink.createsoulsmechanisms.registry;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CSMBlockEntities {
    private static final DeferredRegister<BlockEntityType<?>> REGISTRY = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, CreateSoulsMechanisms.MOD_ID);
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SoulLeverBlockEntity>> LEVER = REGISTRY.register("soul_lever", () -> BlockEntityType.Builder.of(SoulLeverBlockEntity::new, CSMBlocks.SOUL_LEVER.get(), CSMBlocks.SOUL_LEVER_GROUND.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SoulGateBlockEntity>> GATE = REGISTRY.register("soul_gate", () -> BlockEntityType.Builder.of(SoulGateBlockEntity::new,
        CSMBlocks.SOUL_GATE_MASTER.get(), CSMBlocks.CHURCH_WOOD_GATE_SMALL.get(), CSMBlocks.PARK_IRON_GATE_SMALL.get()).build(null));
    public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SoulElevatorPlateBlockEntity>> ELEVATOR_PLATE = REGISTRY.register("soul_elevator_plate", () -> BlockEntityType.Builder.of(SoulElevatorPlateBlockEntity::new, CSMBlocks.SOUL_ELEVATOR_PLATE.get()).build(null));
    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
