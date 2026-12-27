package com.vitalink.createsoulsmechanisms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vitalink.createsoulsmechanisms.client.model.generated.GeneratedModels;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverAnimation;
import com.vitalink.createsoulsmechanisms.content.lever.LeverVariant;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

public final class SoulLeverRenderer implements BlockEntityRenderer<SoulLeverBlockEntity> {
    public SoulLeverRenderer(BlockEntityRendererProvider.Context context) { }
    @Override public void render(SoulLeverBlockEntity entity, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose(); pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-entity.getBlockState().getValue(SoulLeverBlock.FACING).toYRot()));
        renderLever(((SoulLeverBlock)entity.getBlockState().getBlock()).variant(),pose,buffers,light,overlay,entity.getOpenProgress(partialTick));
        pose.popPose();
    }
    public static void renderLever(PoseStack pose, MultiBufferSource buffers, int light, int overlay, float progress) {
        renderLever(LeverVariant.CLASSIC,pose,buffers,light,overlay,progress);
    }
    public static void renderLever(LeverVariant variant, PoseStack pose, MultiBufferSource buffers, int light, int overlay, float progress) {
        var model=variant.model();
        pose.pushPose(); pose.translate(0,-model.installationY(),0);
        GeneratedModels.render(model.mesh()+"/base",pose,buffers,light,overlay);
        pose.pushPose(); pose.translate(model.pivotX(),model.pivotY(),model.pivotZ());
        pose.mulPose(Axis.XP.rotationDegrees(model.rotationDegrees(progress)));
        pose.translate(-model.pivotX(),-model.pivotY(),-model.pivotZ());
        GeneratedModels.render(model.mesh()+"/axle",pose,buffers,light,overlay);
        GeneratedModels.render(model.mesh()+"/handle",pose,buffers,light,overlay);
        pose.popPose();
        pose.popPose();
    }
    @Override public boolean shouldRenderOffScreen(SoulLeverBlockEntity entity) { return true; }
    @Override public AABB getRenderBoundingBox(SoulLeverBlockEntity entity) { return entity.getRenderBoundingBox(); }
}
