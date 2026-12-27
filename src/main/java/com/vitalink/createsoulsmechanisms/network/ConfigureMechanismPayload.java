package com.vitalink.createsoulsmechanisms.network;

import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.content.lever.LeverMode;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Only fixed-size values are decoded; no client-provided NBT or registry names. */
public record ConfigureMechanismPayload(BlockPos pos, UUID mechanismId, int kind, int first, int second, double speed) implements CustomPacketPayload {
    public static final Type<ConfigureMechanismPayload> TYPE = new Type<>(CreateSoulsMechanisms.id("configure"));
    public static final StreamCodec<RegistryFriendlyByteBuf, ConfigureMechanismPayload> CODEC = new StreamCodec<>() {
        public ConfigureMechanismPayload decode(RegistryFriendlyByteBuf buf) { return new ConfigureMechanismPayload(buf.readBlockPos(), buf.readUUID(), buf.readUnsignedByte(), buf.readVarInt(), buf.readVarInt(), buf.readDouble()); }
        public void encode(RegistryFriendlyByteBuf buf, ConfigureMechanismPayload value) { buf.writeBlockPos(value.pos); buf.writeUUID(value.mechanismId); buf.writeByte(value.kind); buf.writeVarInt(value.first); buf.writeVarInt(value.second); buf.writeDouble(value.speed); }
    };
    @Override public Type<ConfigureMechanismPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) { event.registrar(CSMNetworkProtocol.VERSION).playToServer(TYPE, CODEC, ConfigureMechanismPayload::handle); }
    private static void handle(ConfigureMechanismPayload msg, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player) apply(player, msg);
    }
    /** Shared server-side validation entry for the network handler and GameTests. */
    public static void apply(ServerPlayer player, ConfigureMechanismPayload msg) {
        if (!player.isCreative() || !player.isAlive()
            || player.hasDisconnected() || player.isSpectator() || !player.serverLevel().hasChunkAt(msg.pos)
            || player.distanceToSqr(Vec3.atCenterOf(msg.pos)) > 64 || !Double.isFinite(msg.speed)) return;
        var be = player.serverLevel().getBlockEntity(msg.pos);
        if (be == null || be.isRemoved()) return;
        switch (msg.kind) {
            case 0, 1 -> player.displayClientMessage(net.minecraft.network.chat.Component.translatable(
                "create_souls_mechanisms.config.identity_required"), true);
            case 2 -> {
                if (be instanceof SoulElevatorPlateBlockEntity plate && plate.mechanismId().equals(msg.mechanismId)
                    && !plate.isAssemblyBusy() && msg.first >= -128 && msg.first <= 128 && msg.second == 0
                    && msg.speed >= .25 && msg.speed <= 8) plate.configure(msg.first, msg.speed);
            }
            default -> CreateSoulsMechanisms.LOGGER.debug("Rejected unknown mechanism configuration kind {}", msg.kind);
        }
    }
}
