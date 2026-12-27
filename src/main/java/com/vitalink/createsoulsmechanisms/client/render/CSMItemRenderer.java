package com.vitalink.createsoulsmechanisms.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.vitalink.createsoulsmechanisms.registry.CSMItems;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateItem;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import com.vitalink.createsoulsmechanisms.content.lever.LeverVariant;
import com.vitalink.createsoulsmechanisms.client.model.generated.GeneratedModels;
import com.vitalink.createsoulsmechanisms.content.lever.generated.GroundLeverGeometry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BlockEntityWithoutLevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

public final class CSMItemRenderer extends BlockEntityWithoutLevelRenderer {
    public CSMItemRenderer() {
        super(Minecraft.getInstance().getBlockEntityRenderDispatcher(), Minecraft.getInstance().getEntityModels());
    }
    @Override public void renderByItem(ItemStack stack, ItemDisplayContext context, PoseStack pose,
                                       MultiBufferSource buffers, int light, int overlay) {
        MultiBufferSource originalBuffers = buffers;
        if (stack.hasFoil()) buffers = type -> ItemRenderer.getFoilBufferDirect(originalBuffers,type,false,true);
        pose.pushPose(); pose.translate(.5,.1,.5);
        if (stack.getItem() instanceof SoulGateItem gateItem) {
            GateItemDisplayTransform.applyFirstPerson(pose, context);
            pose.scale(.1f,.1f,.1f);
            pose.mulPose(Axis.YP.rotationDegrees(-20));
            SoulGateRenderer.renderGate(gateItem.variant(),gateItem.size(),pose,buffers,light,overlay,0,1);
        } else if (stack.getItem() instanceof SoulLeverBlockItem leverItem) {
            var variant=((SoulLeverBlock)leverItem.getBlock()).variant();
            if(variant==LeverVariant.GROUND) {
                // Item-only meshes clip buried geometry, and are centered independently of world placement.
                pose.translate(0,.4,0);pose.scale(GroundLeverGeometry.ITEM_SCALE,GroundLeverGeometry.ITEM_SCALE,GroundLeverGeometry.ITEM_SCALE);
                pose.mulPose(Axis.YP.rotationDegrees(-45));
                pose.translate(-GroundLeverGeometry.ITEM_CENTER[0],-GroundLeverGeometry.ITEM_CENTER[1],-GroundLeverGeometry.ITEM_CENTER[2]);
                for(String part:new String[]{"base_item","axle_item","handle_item"})
                    GeneratedModels.render("lever_ground/"+part,pose,buffers,light,overlay);
            } else {
                pose.scale(.5f,.5f,.5f);pose.mulPose(Axis.YP.rotationDegrees(-45));
                SoulLeverRenderer.renderLever(pose,buffers,light,overlay,0);
            }
        } else if (stack.is(CSMItems.SOUL_ELEVATOR_PLATE.get())) {
            pose.mulPose(Axis.XP.rotationDegrees(25)); pose.translate(-.5,0,-.5);
            SoulElevatorPlateRenderer.renderPlate(pose,buffers,light,overlay,0);
        }
        pose.popPose();
    }
}
