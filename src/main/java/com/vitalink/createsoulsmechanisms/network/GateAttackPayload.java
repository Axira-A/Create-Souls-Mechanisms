package com.vitalink.createsoulsmechanisms.network;

import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.GateInteractionService;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Intent only: the client cannot choose a hit point, reach, part or destruction mode. */
public record GateAttackPayload(BlockPos masterPos, UUID expectedId) implements CustomPacketPayload {
    public static final Type<GateAttackPayload> TYPE = new Type<>(CreateSoulsMechanisms.id("gate_attack"));
    public static final StreamCodec<RegistryFriendlyByteBuf, GateAttackPayload> CODEC = new StreamCodec<>() {
        public GateAttackPayload decode(RegistryFriendlyByteBuf buffer) {
            return new GateAttackPayload(buffer.readBlockPos(), buffer.readUUID());
        }
        public void encode(RegistryFriendlyByteBuf buffer, GateAttackPayload payload) {
            buffer.writeBlockPos(payload.masterPos); buffer.writeUUID(payload.expectedId);
        }
    };
    @Override public Type<GateAttackPayload> type() { return TYPE; }
    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(CSMNetworkProtocol.VERSION).playToServer(TYPE, CODEC, (payload, context) -> {
            if (context.player() instanceof ServerPlayer player)
                GateInteractionService.attack(player, payload.masterPos, payload.expectedId);
        });
    }
}
