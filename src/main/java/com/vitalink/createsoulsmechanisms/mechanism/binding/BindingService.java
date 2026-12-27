package com.vitalink.createsoulsmechanisms.mechanism.binding;

import java.util.UUID;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorContraptionEntity;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;

public final class BindingService {
    public enum Kind { UNKNOWN, GATE, ELEVATOR }
    public record TargetInfo(Kind kind, boolean loaded, boolean valid, BlockPos currentPos, String state) { }
    private record Outcome(MechanismActivationResult result, boolean gateOpened) { }

    public static BoundMechanismTarget newBinding(ServerLevel level, SoulMechanismTarget target, BlockPos pos) {
        return new BoundMechanismTarget(target.mechanismId(), level.dimension().location().toString(), pos,
            kind(target) == Kind.ELEVATOR ? MechanismCommand.GO_UPPER : MechanismCommand.LEGACY_TOGGLE);
    }
    private static Kind kind(SoulMechanismTarget target) {
        return target instanceof SoulGateBlockEntity ? Kind.GATE
            : target instanceof SoulElevatorPlateBlockEntity || target instanceof SoulElevatorContraptionEntity ? Kind.ELEVATOR : Kind.UNKNOWN;
    }
    public static TargetInfo describe(ServerLevel level, BoundMechanismTarget bound) {
        var index = MechanismIndexSavedData.get(level);
        var entry = index.entry(bound.mechanismId());
        if (entry == null || !entry.dimension().equals(bound.dimension()))
            return new TargetInfo(Kind.UNKNOWN, false, false, bound.lastKnownPos(), "invalid");
        var target = index.resolve(level, bound.mechanismId());
        if (target == null) return new TargetInfo(Kind.UNKNOWN, false, index.contains(bound.mechanismId()), entry.position(), "unloaded");
        var position = target instanceof Entity entity ? entity.blockPosition() : entry.position();
        String state = target instanceof SoulGateBlockEntity gate ? gate.state().name()
            : target instanceof SoulElevatorContraptionEntity elevator ? elevator.state().name() : "static";
        return new TargetInfo(kind(target), true, true, position, state);
    }
    public static void registerStatic(ServerLevel level, SoulMechanismTarget target, BlockPos pos) {
        MechanismIndexSavedData.get(level).registerStatic(level, target.mechanismId(), pos);
        consumePending(level, target);
    }
    public static void registerDynamic(ServerLevel level, SoulMechanismTarget target, Entity entity) {
        MechanismIndexSavedData.get(level).registerDynamic(level, target.mechanismId(), entity);
        consumePending(level, target);
    }
    public static void invalidate(ServerLevel level, UUID id) {
        MechanismIndexSavedData.get(level).invalidate(id);
        PendingActivationSavedData.get(level).forget(id);
    }
    private static void consumePending(ServerLevel level, SoulMechanismTarget target) {
        var saved = PendingActivationSavedData.get(level);
        var pending = saved.remove(target.mechanismId());
        if (pending == null) return;
        if (!pending.dimension().isEmpty() && !pending.dimension().equals(level.dimension().location().toString())) return;
        if (pending.command().directional() && kind(target) != Kind.ELEVATOR) return;
        var player = pending.playerId() == null ? null : level.getServer().getPlayerList().getPlayer(pending.playerId());
        var result = target.activate(new MechanismActivationContext(level, player, pending.activationId(), true, pending.command()));
        saved.remember(target.mechanismId(), pending.activationId());
        if (result == MechanismActivationResult.QUEUED
            || result == MechanismActivationResult.BUSY && !pending.command().directional()) saved.restorePending(target.mechanismId(), pending);
    }
    public static MechanismActivationResult activate(BoundMechanismTarget bound, MechanismActivationContext context) {
        return activateDetailed(bound, context).result();
    }
    public static ActivationSummary activateAll(LeverBindings bindings, MechanismActivationContext context) {
        var summary = ActivationSummary.EMPTY;
        for (var bound : bindings.targets()) {
            var outcome = activateDetailed(bound, context);
            summary = summary.add(outcome.result(), outcome.gateOpened());
        }
        return summary;
    }
    private static Outcome activateDetailed(BoundMechanismTarget bound, MechanismActivationContext context) {
        var index = MechanismIndexSavedData.get(context.level());
        var entry = index.entry(bound.mechanismId());
        if (entry == null || !entry.dimension().equals(bound.dimension())) return new Outcome(MechanismActivationResult.INVALID, false);
        var saved = PendingActivationSavedData.get(context.level());
        if (saved.seen(bound.mechanismId(), context.activationId())) {
            var queued = saved.peek(bound.mechanismId());
            return new Outcome(queued != null && queued.activationId().equals(context.activationId())
                ? MechanismActivationResult.QUEUED : MechanismActivationResult.ALREADY_ACTIVE, false);
        }
        var target = index.resolve(context.level(), bound.mechanismId());
        var request = new PendingActivationSavedData.Pending(context.activationId(),
            context.player() == null ? null : context.player().getUUID(), bound.command(), bound.dimension());
        if (target != null) {
            if (bound.command().directional() && kind(target) != Kind.ELEVATOR) return new Outcome(MechanismActivationResult.INVALID, false);
            var result = target.activate(context.withCommand(bound.command()));
            if (result == MechanismActivationResult.QUEUED) saved.enqueue(bound.mechanismId(), request);
            else {
                saved.remember(bound.mechanismId(), context.activationId());
                // A newly accepted loaded recall supersedes an older unloaded snapshot too.
                if (bound.command().directional() && (result == MechanismActivationResult.ACTIVATED
                    || result == MechanismActivationResult.MERGED || result == MechanismActivationResult.ALREADY_AT_TARGET))
                    saved.remove(bound.mechanismId());
            }
            return new Outcome(result, target instanceof SoulGateBlockEntity && result == MechanismActivationResult.ACTIVATED);
        }
        if (!index.contains(bound.mechanismId())) return new Outcome(MechanismActivationResult.INVALID, false);
        saved.enqueue(bound.mechanismId(), request);
        return new Outcome(MechanismActivationResult.QUEUED, false);
    }
    private BindingService() { throw new AssertionError(); }
}
