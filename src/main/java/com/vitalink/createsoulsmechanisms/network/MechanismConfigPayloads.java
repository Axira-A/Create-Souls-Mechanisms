package com.vitalink.createsoulsmechanisms.network;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.mechanism.config.*;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Explicit configuration messages. A server-issued session owns the address; writes cannot replace it. */
public final class MechanismConfigPayloads {
    public record CommandEdit(UUID targetId, String dimension, int command) { }
    public record Target(UUID id, String dimension, BlockPos position, int command,
                         int kind, boolean loaded, boolean valid, String state) { }
    public record Request(BlockPos targetPos, UUID expectedId) implements CustomPacketPayload {
        public static final Type<Request> TYPE = new Type<>(CreateSoulsMechanisms.id("config_request"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Request> CODEC = codec(
            b -> new Request(b.readBlockPos(), b.readUUID()), (b, p) -> { b.writeBlockPos(p.targetPos); b.writeUUID(p.expectedId); });
        @Override public Type<Request> type() { return TYPE; }
    }
    public record UpdateLever(UUID requestId, UUID sessionId, long revision, int mode,
                              int feedbackKind, String feedbackText, List<CommandEdit> commands) implements CustomPacketPayload {
        public UpdateLever { commands = List.copyOf(commands); }
        public static final Type<UpdateLever> TYPE = new Type<>(CreateSoulsMechanisms.id("lever_config_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateLever> CODEC = codec(b -> {
            var request = b.readUUID(); var session = b.readUUID(); long revision = b.readVarLong();
            int mode = b.readVarInt(), feedback = b.readVarInt(); String text = b.readUtf(256);
            var commands = new ArrayList<CommandEdit>(); int count = count(b);
            for (int i = 0; i < count; i++) commands.add(new CommandEdit(b.readUUID(), b.readUtf(128), b.readVarInt()));
            return new UpdateLever(request, session, revision, mode, feedback, text, commands);
        }, (b, p) -> {
            b.writeUUID(p.requestId); b.writeUUID(p.sessionId); b.writeVarLong(p.revision); b.writeVarInt(p.mode);
            b.writeVarInt(p.feedbackKind); b.writeUtf(p.feedbackText, 256); b.writeVarInt(p.commands.size());
            for (var c : p.commands) { b.writeUUID(c.targetId); b.writeUtf(c.dimension, 128); b.writeVarInt(c.command); }
        });
        @Override public Type<UpdateLever> type() { return TYPE; }
    }
    public record ResetLever(UUID requestId, UUID sessionId, long revision) implements CustomPacketPayload {
        public static final Type<ResetLever> TYPE = new Type<>(CreateSoulsMechanisms.id("lever_reset"));
        public static final StreamCodec<RegistryFriendlyByteBuf, ResetLever> CODEC = codec(
            b -> new ResetLever(b.readUUID(), b.readUUID(), b.readVarLong()),
            (b, p) -> { b.writeUUID(p.requestId); b.writeUUID(p.sessionId); b.writeVarLong(p.revision); });
        @Override public Type<ResetLever> type() { return TYPE; }
    }
    public record UpdateGate(UUID requestId, UUID sessionId, long revision, int allowedSide, boolean open) implements CustomPacketPayload {
        public static final Type<UpdateGate> TYPE = new Type<>(CreateSoulsMechanisms.id("gate_config_update"));
        public static final StreamCodec<RegistryFriendlyByteBuf, UpdateGate> CODEC = codec(
            b -> new UpdateGate(b.readUUID(), b.readUUID(), b.readVarLong(), b.readVarInt(), b.readBoolean()),
            (b, p) -> { b.writeUUID(p.requestId); b.writeUUID(p.sessionId); b.writeVarLong(p.revision); b.writeVarInt(p.allowedSide); b.writeBoolean(p.open); });
        @Override public Type<UpdateGate> type() { return TYPE; }
    }
    public record Snapshot(UUID requestId, UUID sessionId, ConfigAddress address, boolean opening,
                           int result, int kind, long revision, boolean activated, boolean locked, boolean busy,
                           int mode, int feedbackKind, String feedbackText, int gateSide, int gateOrientation,
                           List<Target> targets) implements CustomPacketPayload {
        public Snapshot { targets = List.copyOf(targets); }
        public static final Type<Snapshot> TYPE = new Type<>(CreateSoulsMechanisms.id("config_snapshot"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Snapshot> CODEC = codec(b -> {
            var request = b.readUUID(); var session = b.readUUID(); var address = readAddress(b);
            boolean opening = b.readBoolean(); int result = b.readVarInt(), kind = b.readVarInt(); long revision = b.readVarLong();
            boolean activated = b.readBoolean(), locked = b.readBoolean(), busy = b.readBoolean();
            int mode = b.readVarInt(), feedback = b.readVarInt(); String text = b.readUtf(256);
            int side = b.readVarInt(), orientation = b.readVarInt(); int count = count(b); var targets = new ArrayList<Target>();
            for (int i = 0; i < count; i++) targets.add(new Target(b.readUUID(), b.readUtf(128), b.readBlockPos(),
                b.readVarInt(), b.readVarInt(), b.readBoolean(), b.readBoolean(), b.readUtf(64)));
            return new Snapshot(request, session, address, opening, result, kind, revision, activated, locked, busy,
                mode, feedback, text, side, orientation, targets);
        }, (b, p) -> {
            b.writeUUID(p.requestId); b.writeUUID(p.sessionId); writeAddress(b, p.address); b.writeBoolean(p.opening);
            b.writeVarInt(p.result); b.writeVarInt(p.kind); b.writeVarLong(p.revision);
            b.writeBoolean(p.activated); b.writeBoolean(p.locked); b.writeBoolean(p.busy);
            b.writeVarInt(p.mode); b.writeVarInt(p.feedbackKind); b.writeUtf(p.feedbackText, 256);
            b.writeVarInt(p.gateSide); b.writeVarInt(p.gateOrientation); b.writeVarInt(p.targets.size());
            for (var t : p.targets) {
                b.writeUUID(t.id); b.writeUtf(t.dimension, 128); b.writeBlockPos(t.position); b.writeVarInt(t.command);
                b.writeVarInt(t.kind); b.writeBoolean(t.loaded); b.writeBoolean(t.valid); b.writeUtf(t.state, 64);
            }
        });
        @Override public Type<Snapshot> type() { return TYPE; }
    }
    private static Consumer<Snapshot> clientReceiver;
    public static void setClientReceiver(Consumer<Snapshot> receiver) { clientReceiver = java.util.Objects.requireNonNull(receiver); }
    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(CSMNetworkProtocol.VERSION);
        GateAttackPayload.register(event);
        registrar.playToServer(Request.TYPE, Request.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player) MechanismConfigService.open(player, p.targetPos, p.expectedId);
        });
        registrar.playToServer(UpdateLever.TYPE, UpdateLever.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player) MechanismConfigService.updateLever(player, p);
        });
        registrar.playToServer(ResetLever.TYPE, ResetLever.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player) MechanismConfigService.resetLever(player, p);
        });
        registrar.playToServer(UpdateGate.TYPE, UpdateGate.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer player) MechanismConfigService.updateGate(player, p);
        });
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (p, c) -> {
            if (clientReceiver == null) throw new IllegalStateException("Client configuration handler was not installed");
            clientReceiver.accept(p);
        });
    }
    private static ConfigAddress readAddress(RegistryFriendlyByteBuf b) {
        return new ConfigAddress(b.readUtf(128), b.readBlockPos(), b.readUUID(), b.readBlockPos(), new Vec3(b.readDouble(), b.readDouble(), b.readDouble()));
    }
    private static void writeAddress(RegistryFriendlyByteBuf b, ConfigAddress a) {
        b.writeUtf(a.dimension(), 128); b.writeBlockPos(a.masterPos()); b.writeUUID(a.mechanismId());
        b.writeBlockPos(a.interactionPos()); b.writeDouble(a.hitLocation().x); b.writeDouble(a.hitLocation().y); b.writeDouble(a.hitLocation().z);
    }
    private static int count(RegistryFriendlyByteBuf b) {
        int value = b.readVarInt();
        if (value < 0 || value > 64) throw new io.netty.handler.codec.DecoderException("Invalid configuration list size");
        return value;
    }
    private static <T> StreamCodec<RegistryFriendlyByteBuf, T> codec(java.util.function.Function<RegistryFriendlyByteBuf, T> reader,
            java.util.function.BiConsumer<RegistryFriendlyByteBuf, T> writer) {
        return new StreamCodec<>() {
            public T decode(RegistryFriendlyByteBuf b) { return reader.apply(b); }
            public void encode(RegistryFriendlyByteBuf b, T value) { writer.accept(b, value); }
        };
    }
    private MechanismConfigPayloads() { throw new AssertionError(); }
}
