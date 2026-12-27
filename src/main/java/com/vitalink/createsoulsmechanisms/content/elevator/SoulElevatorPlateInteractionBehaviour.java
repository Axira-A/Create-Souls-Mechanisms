package com.vitalink.createsoulsmechanisms.content.elevator;

import com.simibubi.create.AllItems;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockItem;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.CSMDataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

public final class SoulElevatorPlateInteractionBehaviour extends MovingInteractionBehaviour {
    @Override public boolean handlePlayerInteraction(Player player, InteractionHand hand, BlockPos localPos, AbstractContraptionEntity contraption) {
        if (!(contraption instanceof SoulElevatorContraptionEntity elevator) || !localPos.equals(elevator.plateLocalPos())) return false;
        var stack = player.getItemInHand(hand);
        boolean binding = stack.getItem() instanceof SoulLeverBlockItem && player.isCreative() && !player.isShiftKeyDown();
        boolean dismantling = player.isShiftKeyDown() && AllItems.WRENCH.isIn(stack);
        if (!binding && !dismantling) return false;
        if (contraption.level().isClientSide) return true;
        if (!player.isAlive() || player.isSpectator() || !player.mayBuild() || player.level() != contraption.level()
            || player.distanceToSqr(contraption.toGlobalVector(net.minecraft.world.phys.Vec3.atCenterOf(localPos), 1)) > 64) return false;
        if (binding) {
            BindingService.registerDynamic((ServerLevel)contraption.level(), elevator, elevator);
            var bindings = stack.getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY)
                .toggle(BindingService.newBinding((ServerLevel)contraption.level(), elevator, elevator.blockPosition()));
            stack.set(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.bound_targets", bindings.targets().size()), true);
            return true;
        }
        if (!elevator.safelyDisassemble()) player.displayClientMessage(Component.translatable("create_souls_mechanisms.elevator.cannot_disassemble"), true);
        return true;
    }
    @Override public void handleEntityCollision(Entity entity, BlockPos localPos, AbstractContraptionEntity contraption) {
        if (entity instanceof Player player && contraption instanceof SoulElevatorContraptionEntity elevator
            && localPos.equals(elevator.plateLocalPos()) && player.isAlive() && !player.isSpectator())
            contraption.registerColliding(player);
    }
}
