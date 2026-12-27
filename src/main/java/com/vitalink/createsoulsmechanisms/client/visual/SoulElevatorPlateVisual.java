package com.vitalink.createsoulsmechanisms.client.visual;

import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.ActorVisual;
import com.simibubi.create.foundation.virtualWorld.VirtualRenderWorld;
import com.vitalink.createsoulsmechanisms.client.model.CSMFlywheelModels;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorContraptionEntity;
import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.instance.InstanceTypes;
import dev.engine_room.flywheel.lib.instance.TransformedInstance;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.renderer.LevelRenderer;

public final class SoulElevatorPlateVisual extends ActorVisual {
    private final TransformedInstance body;
    private final TransformedInstance plate;
    private final TransformedInstance support;
    public SoulElevatorPlateVisual(VisualizationContext visualization, VirtualRenderWorld world, MovementContext context) {
        super(visualization, world, context);
        body = instancerProvider.instancer(InstanceTypes.TRANSFORMED, CSMFlywheelModels.get("elevator/body")).createInstance();
        plate = instancerProvider.instancer(InstanceTypes.TRANSFORMED, CSMFlywheelModels.get("elevator/plate")).createInstance();
        support = instancerProvider.instancer(InstanceTypes.TRANSFORMED, CSMFlywheelModels.get("elevator/support")).createInstance();
        beginFrame();
    }
    @Override public void beginFrame() {
        float progress = context.contraption.entity instanceof SoulElevatorContraptionEntity elevator
            ? elevator.pressProgress(AnimationTickHolder.getPartialTicks()) : 0;
        int light = LevelRenderer.getLightColor(simulationWorld, context.localPos);
        body.setIdentityTransform().translate(context.localPos).translate(.5f,0,.5f).light(light).setChanged();
        plate.setIdentityTransform().translate(context.localPos).translate(.5f,-3f/16*progress,.5f).light(light).setChanged();
        support.setIdentityTransform().translate(context.localPos).translate(.5f,2f/16,.5f)
            .scale(1,1-.6f*progress,1).translate(0,-2f/16,0).light(light).setChanged();
    }
    @Override public void update(float partialTick) { beginFrame(); }
    @Override protected void _delete() { body.delete(); plate.delete(); support.delete(); }
}
