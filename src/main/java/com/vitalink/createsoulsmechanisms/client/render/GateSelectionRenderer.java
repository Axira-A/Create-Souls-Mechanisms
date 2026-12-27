package com.vitalink.createsoulsmechanisms.client.render;

import com.vitalink.createsoulsmechanisms.client.screen.MechanismConfigKey;
import com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateLocator;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/** All gate variants and lever variants render the same interaction envelope used by their input path. */
public final class GateSelectionRenderer {
    private static final RenderFrameSelectionCache<View, MechanismConfigKey.VisibleTarget> SELECTION = new RenderFrameSelectionCache<>();

    // Both render hooks share only this frame's pick. Input and server queries remain independent.
    public static void beginFrame(RenderFrameEvent.Pre event) { SELECTION.beginFrame(); }
    public static void endFrame(RenderFrameEvent.Post event) { SELECTION.beginFrame(); }

    private record View(ClientLevel level, LocalPlayer player, Camera camera, Entity cameraEntity,
                        Vec3 cameraPosition, float cameraYaw, float cameraPitch, float cameraRoll,
                        Vec3 eye, Vec3 look, double reach, HitResult vanilla, float partialTick, boolean wrench) { }

    private static MechanismConfigKey.VisibleTarget selected(Camera camera, DeltaTracker deltaTracker) {
        var minecraft = Minecraft.getInstance(); var player = minecraft.player;
        if (player == null || minecraft.level == null || minecraft.screen != null || !player.isAlive() || player.isSpectator()) return null;
        // A changed view/level or a second render pass cannot reuse another view's target.
        var view = new View(minecraft.level, player, camera, camera.getEntity(), camera.getPosition(),
            camera.getYRot(), camera.getXRot(), camera.getRoll(), player.getEyePosition(), player.getLookAngle(),
            player.blockInteractionRange(), minecraft.hitResult, deltaTracker.getGameTimeDeltaPartialTick(false), MechanismConfigKey.wrenchSelectionActive());
        return SELECTION.get(view, () -> {
            if (view.wrench()) return MechanismConfigKey.visibleTarget(view.partialTick());
            var gate = GateSelectionGeometry.pick(player, view.partialTick());
            return gate == null ? null : new MechanismConfigKey.VisibleTarget(gate.gate().getBlockPos(),
                gate.gate().mechanismId(), gate.location(), gate, null);
        });
    }

    public static void hideDoorwayOutline(RenderHighlightEvent.Block event) {
        if (event.isCanceled()) return;
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return;
        var selected = selected(event.getCamera(), event.getDeltaTracker());
        var hitGate = SoulGateLocator.find(minecraft.level, event.getTarget().getBlockPos());
        // The old collision-based outline may remain in the doorway during opening.
        // Gate selection is drawn separately, even when vanilla's ray hit empty space.
        if (selected != null || hitGate != null)
            event.setCanceled(true);
    }
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES) return;
        var selected = selected(event.getCamera(), event.getPartialTick());
        if (selected == null) return;
        if (selected.ground() != null) { renderGround(event, selected.ground().lever()); return; }
        renderGate(event, selected.gate().gate());
    }
    private static void renderGate(RenderLevelStageEvent event,
            com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity gate) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui) return;
        var camera = event.getCamera().getPosition();
        var box = GateSelectionGeometry.selectionBounds(gate, event.getPartialTick().getGameTimeDeltaPartialTick(false));
        var buffers = minecraft.renderBuffers().bufferSource(); var pose = event.getPoseStack();
        boolean wrench = MechanismConfigKey.wrenchSelectionActive();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), box,
            wrench ? .95f : 0f, wrench ? .72f : 0f, wrench ? .2f : 0f, wrench ? 1f : .4f);
        pose.popPose(); buffers.endBatch(RenderType.lines());
    }
    private static void renderGround(RenderLevelStageEvent event,
            com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity lever) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.options.hideGui) return;
        var camera = event.getCamera().getPosition();
        var pose = event.getPoseStack(); var buffers = minecraft.renderBuffers().bufferSource();
        var box = com.vitalink.createsoulsmechanisms.content.lever.LeverSelectionGeometry.selectionBounds(lever);
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(pose, buffers.getBuffer(RenderType.lines()), box, .95f, .72f, .2f, 1f);
        pose.popPose(); buffers.endBatch(RenderType.lines());
    }
    private GateSelectionRenderer() { throw new AssertionError(); }
}
