package com.vitalink.createsoulsmechanisms.registry;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateMasterBlock;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGatePartBlock;
import com.vitalink.createsoulsmechanisms.content.gate.GateSize;
import com.vitalink.createsoulsmechanisms.content.gate.GateVariant;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.SoundType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CSMBlocks {
    private static final DeferredRegister.Blocks REGISTRY = DeferredRegister.createBlocks(CreateSoulsMechanisms.MOD_ID);
    public static final DeferredBlock<SoulLeverBlock> SOUL_LEVER = REGISTRY.register("soul_lever", () -> new SoulLeverBlock(BlockBehaviour.Properties.of().strength(3).noOcclusion().sound(SoundType.STONE)));
    public static final DeferredBlock<SoulLeverBlock> SOUL_LEVER_GROUND = REGISTRY.register("soul_lever_ground", () -> new com.vitalink.createsoulsmechanisms.content.lever.SoulGroundLeverBlock(BlockBehaviour.Properties.of().strength(3).noOcclusion().dynamicShape().sound(SoundType.STONE)));
    public static final DeferredBlock<SoulGateMasterBlock> SOUL_GATE_MASTER = REGISTRY.register("soul_gate_master", () -> new SoulGateMasterBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.WOOD)));
    public static final DeferredBlock<SoulGatePartBlock> SOUL_GATE_PART = REGISTRY.register("soul_gate_part", () -> new SoulGatePartBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.WOOD)));
    public static final DeferredBlock<SoulGateMasterBlock> CHURCH_WOOD_GATE_SMALL = REGISTRY.register("church_wood_gate_small", () -> new SoulGateMasterBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.WOOD), GateVariant.CHURCH_WOOD, GateSize.SMALL));
    public static final DeferredBlock<SoulGateMasterBlock> PARK_IRON_GATE_SMALL = REGISTRY.register("park_iron_gate_small", () -> new SoulGateMasterBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.METAL), GateVariant.PARK_IRON, GateSize.SMALL));
    public static final DeferredBlock<SoulGatePartBlock> SOUL_GATE_SMALL_PART = REGISTRY.register("soul_gate_small_part", () -> new SoulGatePartBlock(BlockBehaviour.Properties.of().strength(-1, 3600000).noOcclusion().sound(SoundType.WOOD)));
    public static final DeferredBlock<SoulElevatorPlateBlock> SOUL_ELEVATOR_PLATE = REGISTRY.register("soul_elevator_plate", () -> new SoulElevatorPlateBlock(BlockBehaviour.Properties.of().strength(4).noOcclusion().sound(SoundType.STONE)));
    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
