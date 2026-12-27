package com.vitalink.createsoulsmechanisms.content.elevator;

import java.util.List;
import java.util.UUID;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BindingService;
import com.vitalink.createsoulsmechanisms.registry.CSMBlockEntities;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

public final class SoulElevatorPlateBlockEntity extends SmartBlockEntity implements SoulMechanismTarget {
    private UUID mechanismId = UUID.randomUUID();
    private UUID lastActivation;
    private int originY = Integer.MIN_VALUE;
    private SoulElevatorConfig config = new SoulElevatorConfig(0, 1);
    private AssemblyRequest pendingAssembly;
    public boolean assembling;
    private record AssemblyRequest(UUID expectedId, ServerPlayer player, ServerLevel requesterLevel,
                                   Vec3 requesterPosition, long requestedAt, MechanismActivationContext activation) { }
    public SoulElevatorPlateBlockEntity(BlockPos pos, BlockState state) { super(CSMBlockEntities.ELEVATOR_PLATE.get(), pos, state); }
    public UUID mechanismId() { return mechanismId; }
    public UUID lastActivationId() { return lastActivation; }
    public SoulElevatorConfig config() { return config; }
    public boolean isAssemblyPending() { return pendingAssembly != null; }
    public boolean isAssemblyBusy() { return assembling || isAssemblyPending(); }
    public int originY() {
        if (originY == Integer.MIN_VALUE) { originY = worldPosition.getY(); setChanged(); }
        return originY;
    }
    public int endpointY() { return originY() - config.travelOffset(); }
    public int lowerY() { return Math.min(originY(), endpointY()); }
    public int upperY() { return Math.max(originY(), endpointY()); }
    public void configure(int travelOffset, double blocksPerSecond) {
        config = new SoulElevatorConfig(travelOffset, blocksPerSecond);
        originY = worldPosition.getY();
        setChanged(); sendData();
    }
    @Override public void initialize() {
        super.initialize();
        if (level instanceof ServerLevel server) {
            originY();
            BindingService.registerStatic(server, this, worldPosition);
        }
    }
    @Override public MechanismActivationResult activate(MechanismActivationContext context) {
        if (!(level instanceof ServerLevel server) || config.travelOffset() == 0) return MechanismActivationResult.INVALID;
        if (context.activationId().equals(lastActivation)) return MechanismActivationResult.ALREADY_ACTIVE;
        if (isAssemblyBusy() || isRemoved()) {
            if (pendingAssembly != null && pendingAssembly.activation() != null
                && context.command().directional() && context.command() == pendingAssembly.activation().command())
                return MechanismActivationResult.MERGED;
            return MechanismActivationResult.BUSY;
        }
        if (context.command().directional()
            && Math.abs(worldPosition.getY() - context.command().destination(originY(), endpointY())) < 1.0 / 128) {
            lastActivation = context.activationId(); setChanged();
            return MechanismActivationResult.ALREADY_AT_TARGET;
        }
        // Ordinary lever block interactions run outside the item transaction.
        // Also handle callers entering through another item's useOn safely.
        if (server.captureBlockSnapshots || context.level().captureBlockSnapshots) {
            queueAssembly(context.player(), context);
            return MechanismActivationResult.QUEUED;
        }
        SoulElevatorContraptionEntity entity = SoulElevatorAssembler.create(this, context.player());
        return entity == null ? MechanismActivationResult.INVALID : entity.activate(context);
    }
    public boolean requestWrenchAssembly(Player player) {
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer serverPlayer)
            || isAssemblyBusy() || isRemoved() || config.travelOffset() == 0
            || !validPlayer(serverPlayer) || player.level() != server
            || player.distanceToSqr(Vec3.atCenterOf(worldPosition)) > 64) return false;
        queueAssembly(serverPlayer, null);
        return true;
    }
    private void queueAssembly(ServerPlayer player, MechanismActivationContext activation) {
        ServerLevel requesterLevel = player != null ? player.serverLevel() : activation.level();
        pendingAssembly = new AssemblyRequest(mechanismId, player, requesterLevel,
            player == null ? Vec3.ZERO : player.position(), level.getGameTime(), activation);
    }
    private static boolean validPlayer(ServerPlayer player) {
        return player.isAlive() && !player.hasDisconnected() && !player.isSpectator() && player.mayBuild();
    }
    @Override public void tick() {
        super.tick();
        if (!(level instanceof ServerLevel server) || pendingAssembly == null) return;
        AssemblyRequest request = pendingAssembly;
        if (server.getGameTime() <= request.requestedAt() || server.captureBlockSnapshots
            || request.activation() != null && request.activation().level().captureBlockSnapshots) return;
        pendingAssembly = null;
        if (isRemoved() || !server.hasChunkAt(worldPosition) || server.getBlockEntity(worldPosition) != this
            || !mechanismId.equals(request.expectedId())) return;
        ServerPlayer player = request.player();
        if (player != null) {
            if (!validPlayer(player) || player.level() != request.requesterLevel()) return;
            boolean local = request.activation() == null || !request.activation().remote();
            if (local && (player.level() != server || player.distanceToSqr(Vec3.atCenterOf(worldPosition)) > 64)) return;
            // A remote binding may legitimately target another dimension. Recheck
            // its requester at the source, never require proximity to the elevator.
            if (!local && player.distanceToSqr(request.requesterPosition()) > 64) return;
        }
        SoulElevatorContraptionEntity entity = SoulElevatorAssembler.create(this, player);
        if (entity != null && request.activation() != null) entity.activate(request.activation());
    }
    @Override public void invalidate() {
        pendingAssembly = null;
        super.invalidate();
    }
    @Override public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
        // Configuration is owned by the UUID-checked payload. Registering no value
        // behaviour also removes Create's ValueBox, long-press and clipboard entry points.
    }
    @Override protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.write(tag, registries, clientPacket);
        tag.putUUID("MechanismId", mechanismId);
        if (lastActivation != null) tag.putUUID("LastActivation", lastActivation);
        tag.putInt("OriginY", originY());
        SoulElevatorData.writeConfig(tag, config);
        tag.putString("ModelVariant", "stone");
    }
    @Override protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        super.read(tag, registries, clientPacket);
        if (!clientPacket) pendingAssembly = null;
        if (tag.hasUUID("MechanismId")) mechanismId = tag.getUUID("MechanismId");
        lastActivation = tag.hasUUID("LastActivation") ? tag.getUUID("LastActivation") : null;
        originY = tag.contains("OriginY") ? tag.getInt("OriginY") : Integer.MIN_VALUE;
        config = SoulElevatorData.readStatic(tag);
    }
}
