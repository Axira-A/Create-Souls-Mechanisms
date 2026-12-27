package com.vitalink.createsoulsmechanisms.content.elevator;

import com.simibubi.create.api.behaviour.movement.MovementBehaviour;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.*;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import com.vitalink.createsoulsmechanisms.client.render.SoulElevatorPlateRenderer;
import com.vitalink.createsoulsmechanisms.client.visual.SoulElevatorPlateVisual;
import dev.engine_room.flywheel.api.visualization.*;
import net.minecraft.client.renderer.MultiBufferSource;
import net.neoforged.api.distmarker.*;

public final class SoulElevatorPlateMovementBehaviour implements MovementBehaviour {
    @Override public boolean disableBlockEntityRendering() { return true; }
    @Override public void tick(MovementContext context) {
        if (context.contraption.entity instanceof SoulElevatorContraptionEntity elevator)
            context.data.putInt("PressDepth", elevator.pressDepth());
    }
    @Override @OnlyIn(Dist.CLIENT)
    public void renderInContraption(MovementContext context, VirtualRenderWorld world, ContraptionMatrices matrices, MultiBufferSource buffer) {
        if (!VisualizationManager.supportsVisualization(context.world)) SoulElevatorPlateRenderer.renderInContraption(context, world, matrices, buffer);
    }
    @Override @OnlyIn(Dist.CLIENT)
    public ActorVisual createVisual(VisualizationContext visualization, VirtualRenderWorld world, MovementContext context) {
        return new SoulElevatorPlateVisual(visualization, world, context);
    }
}
