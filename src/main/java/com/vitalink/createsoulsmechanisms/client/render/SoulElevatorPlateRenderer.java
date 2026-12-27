package com.vitalink.createsoulsmechanisms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.ContraptionMatrices;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import com.vitalink.createsoulsmechanisms.client.model.generated.GeneratedModels;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorContraptionEntity;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlock;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;

public final class SoulElevatorPlateRenderer implements BlockEntityRenderer<SoulElevatorPlateBlockEntity> {
    public SoulElevatorPlateRenderer(BlockEntityRendererProvider.Context context) { }
    @Override public void render(SoulElevatorPlateBlockEntity entity, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        renderPlate(pose, buffers, light, overlay, entity.getBlockState().getValue(SoulElevatorPlateBlock.PRESS_DEPTH)/3f);
    }
    public static void renderPlate(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float progress) {
        pose.pushPose(); pose.translate(.5,0,.5);
        GeneratedModels.render("elevator/body", pose,buffers,light,overlay);
        pose.pushPose(); pose.translate(0,2d/16,0);
        pose.scale(1,1-.6f*progress,1); pose.translate(0,-2d/16,0);
        GeneratedModels.render("elevator/support",pose,buffers,light,overlay);
        pose.popPose();
        pose.translate(0,-3d/16*progress,0);
        GeneratedModels.render("elevator/plate",pose,buffers,light,overlay);
        pose.popPose();
    }
    public static void renderInContraption(MovementContext context, VirtualRenderWorld world,
                                           ContraptionMatrices matrices, MultiBufferSource buffers) {
        float progress = context.contraption.entity instanceof SoulElevatorContraptionEntity elevator
            ? elevator.pressProgress(AnimationTickHolder.getPartialTicks()) : 0;
        PoseStack pose = matrices.getModelViewProjection();
        pose.pushPose(); pose.translate(context.localPos.getX(),context.localPos.getY(),context.localPos.getZ());
        Vec3 lightPosition = context.contraption.entity.toGlobalVector(
            Vec3.atCenterOf(context.localPos), AnimationTickHolder.getPartialTicks());
        int light = LevelRenderer.getLightColor(context.world, BlockPos.containing(lightPosition));
        renderPlate(pose,buffers,light,OverlayTexture.NO_OVERLAY,progress);
        pose.popPose();
    }
}
