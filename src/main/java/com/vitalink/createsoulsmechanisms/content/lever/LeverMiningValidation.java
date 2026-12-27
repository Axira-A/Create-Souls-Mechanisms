package com.vitalink.createsoulsmechanisms.content.lever;

import net.minecraft.network.protocol.game.ClientboundBlockUpdatePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/** Tightens Create's oversized-outline search tolerance without replacing vanilla hardness or protection hooks. */
public final class LeverMiningValidation {
    public static void leftClick(PlayerInteractEvent.LeftClickBlock event) {
        // ABORT must always reach vanilla so its mining state and crack overlay can be cleared.
        if (event.isCanceled() || event.getAction() == PlayerInteractEvent.LeftClickBlock.Action.ABORT) return;
        var level = event.getLevel(); var pos = event.getPos();
        var chunk = level instanceof ServerLevel server ? server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4)
            : level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, false);
        if (chunk == null || !(chunk.getBlockState(pos).getBlock() instanceof SoulLeverBlock)) return;
        var hit = LeverSelectionGeometry.pick(event.getEntity());
        if (hit != null && hit.lever().getBlockPos().equals(pos)) {
            // An opened gate's interaction envelope may also extend beyond every occupied cell.
            // Do not let a forged native packet mine a lever through the gate selected in front of it.
            var gate = com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry.pick(event.getEntity());
            var eye = event.getEntity().getEyePosition();
            if (gate == null || eye.distanceToSqr(hit.location()) <= eye.distanceToSqr(gate.location()) + 1e-5) return;
        }
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer player)
            player.connection.send(new ClientboundBlockUpdatePacket(pos, chunk.getBlockState(pos)));
    }
    private LeverMiningValidation() { throw new AssertionError(); }
}
