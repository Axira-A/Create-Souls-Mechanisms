package com.vitalink.createsoulsmechanisms.registry;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateItem;
import com.vitalink.createsoulsmechanisms.content.gate.GateVariant;
import com.vitalink.createsoulsmechanisms.content.gate.GateSize;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.BlockItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CSMItems {
    private static final DeferredRegister.Items REGISTRY = DeferredRegister.createItems(CreateSoulsMechanisms.MOD_ID);
    public static final DeferredItem<SoulLeverBlockItem> SOUL_LEVER = REGISTRY.register("soul_lever", () -> new SoulLeverBlockItem(CSMBlocks.SOUL_LEVER.get(), new Item.Properties()));
    public static final DeferredItem<SoulLeverBlockItem> SOUL_LEVER_GROUND = REGISTRY.register("soul_lever_ground", () -> new SoulLeverBlockItem(CSMBlocks.SOUL_LEVER_GROUND.get(), new Item.Properties()));
    public static final DeferredItem<SoulGateItem> CHURCH_WOOD_GATE = REGISTRY.register("church_wood_gate", () -> new SoulGateItem(GateVariant.CHURCH_WOOD, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SoulGateItem> PARK_IRON_GATE = REGISTRY.register("park_iron_gate", () -> new SoulGateItem(GateVariant.PARK_IRON, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SoulGateItem> CHURCH_WOOD_GATE_SMALL = REGISTRY.register("church_wood_gate_small", () -> new SoulGateItem(GateVariant.CHURCH_WOOD, GateSize.SMALL, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<SoulGateItem> PARK_IRON_GATE_SMALL = REGISTRY.register("park_iron_gate_small", () -> new SoulGateItem(GateVariant.PARK_IRON, GateSize.SMALL, new Item.Properties().stacksTo(16)));
    public static final DeferredItem<BlockItem> SOUL_ELEVATOR_PLATE = REGISTRY.registerSimpleBlockItem("soul_elevator_plate", CSMBlocks.SOUL_ELEVATOR_PLATE);
    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
