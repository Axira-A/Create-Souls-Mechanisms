package com.vitalink.createsoulsmechanisms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vitalink.createsoulsmechanisms.client.model.generated.GeneratedModels;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.gate.GateVariant;
import com.vitalink.createsoulsmechanisms.content.gate.GateSize;
import com.vitalink.createsoulsmechanisms.content.gate.GateOpening;
import com.vitalink.createsoulsmechanisms.content.gate.generated.GateModelGeometry;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.phys.AABB;

public final class SoulGateRenderer implements BlockEntityRenderer<SoulGateBlockEntity> {
    public SoulGateRenderer(BlockEntityRendererProvider.Context context) { }
    @Override public void render(SoulGateBlockEntity entity, float partialTick, PoseStack pose,
                                 MultiBufferSource buffers, int light, int overlay) {
        pose.pushPose(); pose.translate(.5,0,.5);
        pose.mulPose(Axis.YP.rotationDegrees(-entity.orientation().degrees()));
        pose.translate(entity.layout().centerOffset(entity.size(),entity.orientation()),0,0);
        renderGate(entity.variant(),entity.size(),pose,buffers,light,overlay,entity.getOpenProgress(partialTick),entity.openingSign());
        pose.popPose();
    }
    public static void renderGate(String variant, PoseStack pose, MultiBufferSource buffers, int light, int overlay, float progress) {
        renderGate(variant,GateSize.LARGE,pose,buffers,light,overlay,progress,1);
    }
    public static void renderGate(GateVariant variant, GateSize size, PoseStack pose, MultiBufferSource buffers,
                                  int light, int overlay, float progress, int openingSign) {
        renderGate(variant.id(),size,pose,buffers,light,overlay,progress,openingSign);
    }
    private static void renderGate(String variant, GateSize size, PoseStack pose, MultiBufferSource buffers,
                                   int light, int overlay, float progress, int openingSign) {
        pose.pushPose();
        float scale = size.modelScale();
        pose.scale(scale,scale,scale);
        if (variant.equals("park_iron"))
            GeneratedModels.render(variant+"/frame",pose,buffers,light,overlay);
        for (int side : new int[]{-1,1}) {
            double hinge = GateModelGeometry.leaf(variant, side).pivotX();
            pose.pushPose(); pose.translate(hinge,0,0);
            pose.mulPose(Axis.YP.rotationDegrees(GateOpening.leafAngleDegrees(side,openingSign,progress)));
            pose.translate(-hinge,0,0);
            GeneratedModels.render(variant+(side>0 ? "/left_leaf" : "/right_leaf"),pose,buffers,light,overlay);
            pose.popPose();
        }
        pose.popPose();
    }
    @Override public boolean shouldRenderOffScreen(SoulGateBlockEntity entity) { return true; }
    @Override public AABB getRenderBoundingBox(SoulGateBlockEntity entity) { return entity.getRenderBoundingBox(); }
    @Override public int getViewDistance() { return 192; }
}
