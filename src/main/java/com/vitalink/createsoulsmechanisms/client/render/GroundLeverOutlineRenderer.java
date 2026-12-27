package com.vitalink.createsoulsmechanisms.client.render;

import com.vitalink.createsoulsmechanisms.client.screen.MechanismConfigKey;
import com.vitalink.createsoulsmechanisms.content.lever.LeverSelectionGeometry;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

/** Native lever targeting draws one static envelope; the wrench changes its color, not its geometry. */
public final class GroundLeverOutlineRenderer {
    public static void highlight(RenderHighlightEvent.Block event) {
        if (event.isCanceled()) return;
        var minecraft = Minecraft.getInstance(); var level = minecraft.level;
        if (level == null || minecraft.player == null) return;
        var pos = event.getTarget().getBlockPos();
        if (!(level.getBlockState(pos).getBlock() instanceof SoulLeverBlock)) return;
        // The Create oversized picker has a small historical range/occlusion tolerance.
        // Both outlines and mining must use our strict target rather than visually endorsing that tolerance.
        event.setCanceled(true);
        var selected = LeverSelectionGeometry.pick(minecraft.player);
        if (selected == null || !selected.lever().getBlockPos().equals(pos) || minecraft.options.hideGui) return;
        boolean wrench = MechanismConfigKey.wrenchSelectionActive();
        var camera = event.getCamera().getPosition(); var pose = event.getPoseStack();
        pose.pushPose(); pose.translate(-camera.x, -camera.y, -camera.z);
        LevelRenderer.renderLineBox(pose, event.getMultiBufferSource().getBuffer(RenderType.lines()),
            LeverSelectionGeometry.selectionBounds(selected.lever()),
            wrench ? .95f : 0f, wrench ? .72f : 0f, wrench ? .2f : 0f, wrench ? 1f : .4f);
        pose.popPose();
    }
    private GroundLeverOutlineRenderer() { throw new AssertionError(); }
}
