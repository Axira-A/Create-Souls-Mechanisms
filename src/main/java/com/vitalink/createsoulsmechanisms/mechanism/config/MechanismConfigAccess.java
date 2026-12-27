package com.vitalink.createsoulsmechanisms.mechanism.config;

import com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import com.vitalink.createsoulsmechanisms.mechanism.api.SoulMechanismTarget;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

/** Revalidate the address signed by the server when a configuration session opened. */
public final class MechanismConfigAccess {
    public static @Nullable BlockEntity resolve(ServerPlayer player, ConfigAddress address) {
        if (!player.isCreative() || !player.isAlive() || player.isSpectator() || player.hasDisconnected()
            || !player.level().dimension().location().toString().equals(address.dimension())) return null;
        var level = player.serverLevel(); var chunks = level.getChunkSource();
        var sourceChunk = chunks.getChunkNow(address.masterPos().getX() >> 4, address.masterPos().getZ() >> 4);
        if (sourceChunk == null || chunks.getChunkNow(address.interactionPos().getX() >> 4, address.interactionPos().getZ() >> 4) == null) return null;
        var location = address.hitLocation();
        double reach = Math.min(64, player.blockInteractionRange());
        if (!Double.isFinite(location.x) || !Double.isFinite(location.y) || !Double.isFinite(location.z)
            || !Double.isFinite(reach) || reach <= 0 || player.getEyePosition().distanceToSqr(location) > reach * reach) return null;
        var be = sourceChunk.getBlockEntity(address.masterPos());
        if (be == null || be.isRemoved()) return null;
        var identity = be instanceof SoulLeverBlockEntity lever ? lever.mechanismId()
            : be instanceof SoulMechanismTarget target ? target.mechanismId() : null;
        if (!address.mechanismId().equals(identity)) return null;
        java.util.function.Predicate<net.minecraft.core.BlockPos> ownGeometry;
        if (be instanceof SoulGateBlockEntity gate) {
            if (!(sourceChunk.getBlockState(address.masterPos()).getBlock() instanceof com.vitalink.createsoulsmechanisms.content.gate.SoulGateMasterBlock)
                || gate.isRemoving() || !GateSelectionGeometry.contains(gate, location)) return null;
            ownGeometry = pos -> {
                if (!gate.occupies(pos)) return false;
                var chunk = chunks.getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                return chunk != null && chunk.getBlockState(pos).getBlock() instanceof com.vitalink.createsoulsmechanisms.content.gate.SoulGatePartBlock;
            };
        } else {
            if (!(be instanceof SoulLeverBlockEntity lever) || !address.masterPos().equals(address.interactionPos())
                || !(sourceChunk.getBlockState(address.masterPos()).getBlock() instanceof SoulLeverBlock)) return null;
            var box = com.vitalink.createsoulsmechanisms.content.lever.LeverSelectionGeometry.selectionBounds(lever);
            if (location.x < box.minX || location.x > box.maxX || location.y < box.minY || location.y > box.maxY
                || location.z < box.minZ || location.z > box.maxZ) return null;
            ownGeometry = address.masterPos()::equals;
        }
        return MechanismSelectionRay.clear(player, player.getEyePosition(), location, ownGeometry) ? be : null;
    }
    private MechanismConfigAccess() { throw new AssertionError(); }
}
