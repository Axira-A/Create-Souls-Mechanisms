// Blockbench model data.
package com.vitalink.createsoulsmechanisms.client.model.generated;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Source rotations are baked once; independent parts retain exact per-face UVs. */
public final class GeneratedModels {
    private static final Map<String, Layer[]> CACHE = new ConcurrentHashMap<>();

    public static Layer[] layers(String id) {
        return CACHE.computeIfAbsent(id, key -> switch(key) {
            case "elevator/body" -> ElevatorBodyModel.layers();
            case "elevator/plate" -> ElevatorPlateModel.layers();
            case "elevator/support" -> ElevatorSupportModel.layers();
            case "lever/axle" -> LeverAxleModel.layers();
            case "lever/base" -> LeverBaseModel.layers();
            case "lever/handle" -> LeverHandleModel.layers();
            case "park_iron/frame" -> ParkIronFrameModel.layers();
            case "park_iron/left_leaf" -> ParkIronLeftLeafModel.layers();
            case "park_iron/right_leaf" -> ParkIronRightLeafModel.layers();
            case "church_wood/left_leaf" -> ChurchWoodLeftLeafModel.layers();
            case "church_wood/right_leaf" -> ChurchWoodRightLeafModel.layers();
            case "lever_ground/axle" -> LeverGroundAxleModel.layers();
            case "lever_ground/base" -> LeverGroundBaseModel.layers();
            case "lever_ground/handle" -> LeverGroundHandleModel.layers();
            case "lever_ground/axle_item" -> LeverGroundAxleItemModel.layers();
            case "lever_ground/base_item" -> LeverGroundBaseItemModel.layers();
            case "lever_ground/handle_item" -> LeverGroundHandleItemModel.layers();
            default -> throw new IllegalArgumentException("Unknown generated model: " + key);
        });
    }

    public static void render(String id, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        for (Layer layer : layers(id)) {
            layer.part().render(pose, buffers.getBuffer(RenderType.entityCutoutNoCull(layer.texture())), light, overlay);
        }
    }

    public record Layer(ResourceLocation texture, ModelPart part, float[][] quads) {
        public Layer(String texture, float[][] quads) {
            this(ResourceLocation.parse(texture), new ModelPart(List.of(new UvCube(quads)), Map.of()), quads);
        }
    }

    /** Public Cube extension avoids reflection, ATs, mixins, and lossy box-UV conversion. */
    private static final class UvCube extends ModelPart.Cube {
        private final float[][] quads;
        UvCube(float[][] quads) {
            super(0, 0, 0, 0, 0, 1, 1, 1, 0, 0, 0, false, 16, 16, Set.of());
            this.quads = quads;
        }
        @Override
        public void compile(PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int color) {
            for (float[] quad : quads) {
                for (int i = 3; i < quad.length; i += 5) {
                    buffer.addVertex(pose, quad[i], quad[i+1], quad[i+2]).setColor(color)
                        .setUv(quad[i+3], quad[i+4]).setOverlay(overlay).setLight(light)
                        .setNormal(pose, quad[0], quad[1], quad[2]);
                }
            }
        }
    }
}
