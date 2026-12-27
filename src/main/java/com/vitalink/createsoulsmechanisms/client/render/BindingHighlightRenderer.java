package com.vitalink.createsoulsmechanisms.client.render;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.mechanism.api.SoulMechanismTarget;
import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import com.vitalink.createsoulsmechanisms.registry.CSMDataComponents;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** Client presentation only; coordinates never authorize or resolve an activation. */
public final class BindingHighlightRenderer {
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.level == null) return;
        ItemStack stack = minecraft.player.getMainHandItem();
        if (!(stack.getItem() instanceof SoulLeverBlockItem)) stack = minecraft.player.getOffhandItem();
        if (!(stack.getItem() instanceof SoulLeverBlockItem)) return;
        var bindings = stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY);
        if (bindings.targets().isEmpty()) return;
        Map<UUID,AABB> dynamic = new HashMap<>();
        for (var entity : minecraft.level.entitiesForRendering()) {
            if (entity instanceof SoulMechanismTarget mechanism) dynamic.put(mechanism.mechanismId(),entity.getBoundingBox());
        }
        var pose = event.getPoseStack(); var camera = event.getCamera().getPosition();
        pose.pushPose(); pose.translate(-camera.x,-camera.y,-camera.z);
        var buffers = minecraft.renderBuffers().bufferSource();
        var lines = buffers.getBuffer(RenderType.lines());
        for (var target : bindings.targets()) {
            if (!target.dimension().equals(minecraft.level.dimension().location().toString())) continue;
            AABB bounds = dynamic.get(target.mechanismId());
            if (bounds == null && minecraft.level.hasChunkAt(target.lastKnownPos())) {
                var blockEntity = minecraft.level.getBlockEntity(target.lastKnownPos());
                if (blockEntity instanceof SoulMechanismTarget mechanism && mechanism.mechanismId().equals(target.mechanismId())) {
                    bounds = new AABB(target.lastKnownPos());
                    if (blockEntity instanceof SoulGateBlockEntity gate) {
                        bounds = gate.footprintBounds();
                    }
                }
            }
            if (bounds != null && bounds.getCenter().distanceToSqr(camera)<256*256)
                LevelRenderer.renderLineBox(pose,lines,bounds.inflate(.015),.95f,.72f,.2f,1f);
        }
        pose.popPose(); buffers.endBatch(RenderType.lines());
    }
}
