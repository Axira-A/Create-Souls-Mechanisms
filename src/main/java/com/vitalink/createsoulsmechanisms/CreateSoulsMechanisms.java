package com.vitalink.createsoulsmechanisms;

import com.mojang.logging.LogUtils;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import org.slf4j.Logger;

@Mod(CreateSoulsMechanisms.MOD_ID)
public final class CreateSoulsMechanisms {
    public static final String MOD_ID = "create_souls_mechanisms";
    public static final Logger LOGGER = LogUtils.getLogger();
    public static ResourceLocation id(String path) { return ResourceLocation.fromNamespaceAndPath(MOD_ID, path); }
    public CreateSoulsMechanisms(IEventBus bus) {
        CSMBlocks.register(bus);
        CSMItems.register(bus);
        CSMCreativeTabs.register(bus);
        CSMBlockEntities.register(bus);
        CSMEntityTypes.register(bus);
        CSMDataComponents.register(bus);
        CSMContraptionTypes.register(bus);
        bus.addListener(com.vitalink.createsoulsmechanisms.datagen.CSMDataGenerators::gather);
        bus.addListener(com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload::register);
        bus.addListener(com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads::register);
        bus.addListener(this::creativeContents);
        bus.addListener(this::setup);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(
            com.vitalink.createsoulsmechanisms.content.lever.LeverMiningValidation::leftClick);
    }
    private void setup(net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            com.simibubi.create.api.behaviour.movement.MovementBehaviour.REGISTRY.register(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), new com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateMovementBehaviour());
            com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour.REGISTRY.register(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), new com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateInteractionBehaviour());
        });
    }
    private void creativeContents(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.REDSTONE_BLOCKS) {
            event.accept(CSMItems.SOUL_LEVER);
            event.accept(CSMItems.CHURCH_WOOD_GATE);
            event.accept(CSMItems.PARK_IRON_GATE);
            event.accept(CSMItems.SOUL_ELEVATOR_PLATE);
        }
    }
}
