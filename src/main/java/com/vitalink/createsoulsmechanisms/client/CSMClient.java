package com.vitalink.createsoulsmechanisms.client;

import com.simibubi.create.content.contraptions.render.ContraptionEntityRenderer;
import com.simibubi.create.content.contraptions.render.ContraptionVisual;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.client.render.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import dev.engine_room.flywheel.lib.visualization.SimpleEntityVisualizer;
import net.createmod.ponder.foundation.PonderIndex;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import com.vitalink.createsoulsmechanisms.client.screen.MechanismConfigKey;
import com.vitalink.createsoulsmechanisms.client.screen.GateConfigScreen;
import com.vitalink.createsoulsmechanisms.client.screen.LeverConfigScreen;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;

@EventBusSubscriber(modid = CreateSoulsMechanisms.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class CSMClient {
    @SubscribeEvent public static void keyMappings(RegisterKeyMappingsEvent event) { event.register(MechanismConfigKey.CONFIGURE); }
    @SubscribeEvent public static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(CSMBlockEntities.LEVER.get(), SoulLeverRenderer::new);
        event.registerBlockEntityRenderer(CSMBlockEntities.GATE.get(), SoulGateRenderer::new);
        event.registerBlockEntityRenderer(CSMBlockEntities.ELEVATOR_PLATE.get(), SoulElevatorPlateRenderer::new);
        event.registerEntityRenderer(CSMEntityTypes.SOUL_ELEVATOR.get(), ContraptionEntityRenderer::new);
    }
    @SubscribeEvent public static void extensions(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            private CSMItemRenderer renderer;
            @Override public BlockEntityWithoutLevelRenderer getCustomRenderer() {
                if (renderer == null) renderer = new CSMItemRenderer();
                return renderer;
            }
        }, CSMItems.SOUL_LEVER.get(), CSMItems.SOUL_LEVER_GROUND.get(), CSMItems.CHURCH_WOOD_GATE.get(), CSMItems.PARK_IRON_GATE.get(),
            CSMItems.CHURCH_WOOD_GATE_SMALL.get(), CSMItems.PARK_IRON_GATE_SMALL.get(), CSMItems.SOUL_ELEVATOR_PLATE.get());
    }
    @SubscribeEvent public static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            SimpleEntityVisualizer.builder(CSMEntityTypes.SOUL_ELEVATOR.get()).factory(ContraptionVisual::new).neverSkipVanillaRender().apply();
            PonderIndex.addPlugin(new com.vitalink.createsoulsmechanisms.client.ponder.CSMPonderPlugin());
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(BindingHighlightRenderer::render);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MechanismConfigKey::tick);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MechanismConfigKey::opening);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MechanismConfigKey::rightClick);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(MechanismConfigKey::interact);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, true,
                net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class,
                com.vitalink.createsoulsmechanisms.client.input.GateAttackInput::attack);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(com.vitalink.createsoulsmechanisms.client.input.GateAttackInput::tick);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(com.vitalink.createsoulsmechanisms.client.input.GateAttackInput::mouseReleased);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(com.vitalink.createsoulsmechanisms.client.input.GateAttackInput::keyReleased);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GateSelectionRenderer::beginFrame);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GateSelectionRenderer::endFrame);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GateSelectionRenderer::render);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GateSelectionRenderer::hideDoorwayOutline);
            net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(GroundLeverOutlineRenderer::highlight);
            MechanismConfigPayloads.setClientReceiver(snapshot -> {
                var minecraft = Minecraft.getInstance();
                if (minecraft.player == null || minecraft.level == null) return;
                if (snapshot.opening()) {
                    if (snapshot.kind() == 0) minecraft.setScreen(new LeverConfigScreen(snapshot));
                    else if (snapshot.kind() == 1) minecraft.setScreen(new GateConfigScreen(snapshot));
                } else if (minecraft.screen instanceof LeverConfigScreen lever) lever.receive(snapshot);
                else if (minecraft.screen instanceof GateConfigScreen gate) gate.receive(snapshot);
            });
        });
    }
}
