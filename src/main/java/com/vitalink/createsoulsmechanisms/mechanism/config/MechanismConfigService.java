package com.vitalink.createsoulsmechanisms.mechanism.config;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Ephemeral per-player edit sessions; configuration writes never use a client-selected target address. */
@EventBusSubscriber(modid = CreateSoulsMechanisms.MOD_ID)
public final class MechanismConfigService {
    private static final UUID OPEN_REQUEST = new UUID(0, 0);
    private record Session(UUID id, ConfigAddress address, long expires) { }
    private static final Map<UUID, Session> SESSIONS = new HashMap<>();
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { SESSIONS.remove(event.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { SESSIONS.clear(); }
    public static void open(ServerPlayer player, BlockPos requestedPos) { open(player, requestedPos, null); }
    public static void open(ServerPlayer player, BlockPos requestedPos, UUID expectedId) {
        if (!player.isCreative() || player.isSpectator() || !player.isAlive() || player.hasDisconnected()) return;
        var level = player.serverLevel();
        var visibleGate = GateSelectionGeometry.pick(player);
        var visibleGround = GroundLeverSelectionGeometry.pick(player);
        if (visibleGate != null && visibleGround != null) {
            var eye = player.getEyePosition();
            if (eye.distanceToSqr(visibleGround.location()) < eye.distanceToSqr(visibleGate.location())) visibleGate = null;
            else visibleGround = null;
        }
        ConfigAddress address = null;
        if (visibleGround != null) {
            if (!requestedPos.equals(visibleGround.lever().getBlockPos())) return;
            address = new ConfigAddress(level.dimension().location().toString(), requestedPos,
                visibleGround.lever().mechanismId(), requestedPos, visibleGround.location());
        } else if (visibleGate != null) {
            if (!requestedPos.equals(visibleGate.gate().getBlockPos()) && !requestedPos.equals(visibleGate.interactionPos())
                && !visibleGate.gate().occupies(requestedPos)) return;
            address = new ConfigAddress(level.dimension().location().toString(), visibleGate.gate().getBlockPos(),
                visibleGate.gate().mechanismId(), visibleGate.interactionPos(), visibleGate.location());
        } else {
            var eye = player.getEyePosition(); var end = eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
            var hit = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            if (hit.getType() != HitResult.Type.BLOCK || !hit.getBlockPos().equals(requestedPos) || !level.hasChunkAt(requestedPos)) return;
            // A typed request must not bypass the entity which vanilla would select first.
            var point = hit.getLocation(); double distance = eye.distanceToSqr(point);
            for (var entity : level.getEntities(player, new net.minecraft.world.phys.AABB(eye, point).inflate(.5),
                    entity -> entity.isPickable() && !entity.isSpectator())) {
                var bounds = entity.getBoundingBox().inflate(entity.getPickRadius());
                if (bounds.contains(eye)) return;
                var entityHit = bounds.clip(eye, point);
                if (entityHit.isPresent() && eye.distanceToSqr(entityHit.get()) + 1e-5 < distance) return;
            }
            if (level.getBlockEntity(requestedPos) instanceof SoulLeverBlockEntity lever) {
                // Ground levers require the common base-envelope picker above, including its out-of-cell reach and occlusion checks.
                if (lever.getBlockState().getBlock() instanceof SoulLeverBlock block && block.variant() == LeverVariant.GROUND) return;
                address = new ConfigAddress(level.dimension().location().toString(), requestedPos, lever.mechanismId(), requestedPos, hit.getLocation());
            }
            // Gate occupancy remains a legacy collision/hand-interaction surface, not a visible configuration target.
            // A gate can only sign a session through visibleGate above, including while closed.
        }
        if (address == null || expectedId != null && !expectedId.equals(address.mechanismId())) return;
        var be = MechanismConfigAccess.resolve(player, address);
        if (!(be instanceof SoulLeverBlockEntity) && !(be instanceof SoulGateBlockEntity)) return;
        var session = new Session(UUID.randomUUID(), address, level.getGameTime() + 12000);
        SESSIONS.put(player.getUUID(), session);
        reply(player, session, OPEN_REQUEST, true, ConfigResult.SUCCESS, be);
    }
    private static Session session(ServerPlayer player, UUID token) {
        var value = SESSIONS.get(player.getUUID());
        return value != null && value.id.equals(token) && player.serverLevel().getGameTime() <= value.expires ? value : null;
    }
    public static java.util.Optional<UUID> sessionId(ServerPlayer player) {
        var value = SESSIONS.get(player.getUUID());
        return value == null || player.serverLevel().getGameTime() > value.expires ? java.util.Optional.empty() : java.util.Optional.of(value.id);
    }
    public static ConfigResult updateLever(ServerPlayer player, UpdateLever request) {
        var session = session(player, request.sessionId());
        var be = session == null ? null : MechanismConfigAccess.resolve(player, session.address);
        ConfigResult result = ConfigResult.FORBIDDEN;
        if (be instanceof SoulLeverBlockEntity lever) {
            result = ConfigResult.INVALID;
            if (request.mode() >= 0 && request.mode() < LeverMode.values().length && request.feedbackKind() >= 0
                && request.feedbackKind() < LeverFeedbackConfig.Kind.values().length && request.commands().size() <= LeverBindings.MAX_TARGETS) {
                try {
                    var feedback = new LeverFeedbackConfig(LeverFeedbackConfig.Kind.values()[request.feedbackKind()], request.feedbackText());
                    Map<BoundMechanismTarget.Identity, MechanismCommand> commands = new HashMap<>();
                    for (var edit : request.commands()) {
                        if (edit.command() < 0 || edit.command() >= MechanismCommand.values().length)
                            throw new IllegalArgumentException("Invalid command");
                        var key = new BoundMechanismTarget.Identity(edit.targetId(), edit.dimension());
                        if (commands.put(key, MechanismCommand.values()[edit.command()]) != null)
                            throw new IllegalArgumentException("Duplicate target");
                    }
                    result = lever.saveConfiguration(LeverMode.values()[request.mode()], feedback, commands, request.revision(), player);
                } catch (IllegalArgumentException invalid) { result = ConfigResult.INVALID; }
            }
        }
        finish(player, session, request.requestId(), request.sessionId(), result, be); return result;
    }
    public static ConfigResult resetLever(ServerPlayer player, ResetLever request) {
        var session = session(player, request.sessionId());
        var be = session == null ? null : MechanismConfigAccess.resolve(player, session.address);
        var result = be instanceof SoulLeverBlockEntity lever ? lever.resetState(request.revision(), player) : ConfigResult.FORBIDDEN;
        finish(player, session, request.requestId(), request.sessionId(), result, be); return result;
    }
    public static ConfigResult updateGate(ServerPlayer player, UpdateGate request) {
        var session = session(player, request.sessionId());
        var be = session == null ? null : MechanismConfigAccess.resolve(player, session.address);
        var result = ConfigResult.FORBIDDEN;
        if (be instanceof SoulGateBlockEntity gate) {
            if (gate.configRevision() != request.revision()) result = ConfigResult.STALE;
            else if (request.allowedSide() < 0 || request.allowedSide() >= GateAllowedSide.values().length) result = ConfigResult.INVALID;
            else result = gate.configureAt(GateAllowedSide.values()[request.allowedSide()], request.open(), player,
                session.address.interactionPos(), session.address.hitLocation(), request.revision()) ? ConfigResult.SUCCESS : ConfigResult.INVALID;
        }
        finish(player, session, request.requestId(), request.sessionId(), result, be); return result;
    }
    private static void finish(ServerPlayer player, Session session, UUID request, UUID token, ConfigResult result, BlockEntity be) {
        if (session == null) {
            var pos = player.blockPosition();
            var address = new ConfigAddress(player.level().dimension().location().toString(), pos, OPEN_REQUEST, pos, player.position());
            PacketDistributor.sendToPlayer(player, new Snapshot(request, token, address, false, result.ordinal(), -1,
                0, false, false, false, 0, 0, "", 0, 0, List.of()));
            return;
        }
        reply(player, session, request, false, result, be);
    }
    private static void reply(ServerPlayer player, Session session, UUID request, boolean opening, ConfigResult result, BlockEntity be) {
        Snapshot payload;
        if (be instanceof SoulLeverBlockEntity lever) {
            var targets = lever.bindings().targets().stream().map(bound -> {
                var info = BindingService.describe(player.serverLevel(), bound);
                return new Target(bound.mechanismId(), bound.dimension(), info.currentPos(), bound.command().ordinal(),
                    info.kind().ordinal(), info.loaded(), info.valid(), info.state());
            }).toList();
            payload = new Snapshot(request, session.id, session.address, opening, result.ordinal(), 0, lever.configRevision(),
                lever.isActivated(), lever.isLocked(), lever.isBusy(), lever.mode().ordinal(), lever.feedback().kind().ordinal(), lever.feedback().text(),
                0, 0, targets);
        } else if (be instanceof SoulGateBlockEntity gate) {
            payload = new Snapshot(request, session.id, session.address, opening, result.ordinal(), 1, gate.configRevision(),
                gate.state() != GateState.CLOSED, false, false, 0, 0, "", gate.allowedSide().ordinal(), gate.orientation().ordinal(), List.of());
        } else {
            payload = new Snapshot(request, session.id, session.address, false, result.ordinal(), -1, 0, false, false, false, 0, 0, "", 0, 0, List.of());
        }
        PacketDistributor.sendToPlayer(player, payload);
    }
    private MechanismConfigService() { throw new AssertionError(); }
}
