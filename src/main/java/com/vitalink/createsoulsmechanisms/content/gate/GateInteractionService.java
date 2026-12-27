package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Creative whole-gate attacks keep vanilla/NeoForge destruction and protection hooks. */
@EventBusSubscriber(modid = CreateSoulsMechanisms.MOD_ID)
public final class GateInteractionService {
    private static final Map<UUID, Long> LAST_ATTEMPT = new HashMap<>();
    @SubscribeEvent public static void logout(PlayerEvent.PlayerLoggedOutEvent event) { LAST_ATTEMPT.remove(event.getEntity().getUUID()); }
    @SubscribeEvent public static void stopped(ServerStoppedEvent event) { LAST_ATTEMPT.clear(); }

    public static boolean attack(ServerPlayer player, BlockPos masterPos, UUID expectedId) {
        if (!player.isCreative() || player.isSpectator() || !player.isAlive() || player.hasDisconnected()) return false;
        var level = player.serverLevel();
        long now = level.getServer().getTickCount();
        var previous = LAST_ATTEMPT.get(player.getUUID());
        if (previous != null && now >= previous && now - previous < 5) return false;
        // Bound repeated invalid requests too, without extending a running cooldown.
        LAST_ATTEMPT.put(player.getUUID(), now);
        var chunk = level.getChunkSource().getChunkNow(masterPos.getX() >> 4, masterPos.getZ() >> 4);
        if (chunk == null || level.isOutsideBuildHeight(masterPos)
                || !(chunk.getBlockEntity(masterPos) instanceof SoulGateBlockEntity gate)
                || gate.isRemoved() || gate.isRemoving()
                || !gate.mechanismId().equals(expectedId) || gate.occupied().isEmpty()
                || !gate.occupies(masterPos) || !(chunk.getBlockState(masterPos).getBlock() instanceof SoulGateMasterBlock)) return false;
        // A loaded master does not imply that every reserved part is loaded.
        // getChunkNow is a non-loading FULL-chunk read, unlike a ticket-level check.
        for (var part : gate.occupied())
            if (level.isOutsideBuildHeight(part) || level.getChunkSource().getChunkNow(part.getX() >> 4, part.getZ() >> 4) == null) return false;
        var hit = GateSelectionGeometry.pick(player);
        if (hit == null || hit.gate() != gate || !GateSelectionGeometry.contains(gate, hit.location())) return false;
        double range = Math.min(64, player.blockInteractionRange());
        if (!Double.isFinite(range) || range <= 0 || player.getEyePosition().distanceToSqr(hit.location()) > range * range + 1e-7) return false;
        // Protection/event anchor is always the real Master, even for a leaf in air.
        if (!level.mayInteract(player, masterPos) || player.blockActionRestricted(level, masterPos, GameType.CREATIVE)) return false;
        Direction face = hitFace(GateSelectionGeometry.selectionBounds(gate, 0), hit.location());
        if (CommonHooks.onLeftClickBlock(player, masterPos, face,
                ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK).isCanceled()) return false;
        // A listener may have replaced or removed the original gate during the click.
        if (chunk.getBlockEntity(masterPos) != gate || gate.isRemoving() || gate.isRemoved()
                || !gate.mechanismId().equals(expectedId)) return false;
        // destroyBlock fires BreakEvent, respects item.canAttackBlock (including swords),
        // then delegates to the existing onDestroyedByPlayer -> destroyWhole transaction.
        boolean accepted = player.gameMode.destroyBlock(masterPos);
        return accepted && gate.isRemoving() && chunk.getBlockEntity(masterPos) != gate;
    }

    /** The struck envelope surface, including an exit hit when the eye is inside. */
    static Direction hitFace(AABB bounds, Vec3 point) {
        // Clip roundoff is clamped to the surface; view direction is not a face normal.
        double x = Math.clamp(point.x, bounds.minX, bounds.maxX);
        double y = Math.clamp(point.y, bounds.minY, bounds.maxY);
        double z = Math.clamp(point.z, bounds.minZ, bounds.maxZ);
        Direction result = Direction.WEST;
        double distance = x - bounds.minX;
        if (bounds.maxX - x < distance) { distance = bounds.maxX - x; result = Direction.EAST; }
        if (y - bounds.minY < distance) { distance = y - bounds.minY; result = Direction.DOWN; }
        if (bounds.maxY - y < distance) { distance = bounds.maxY - y; result = Direction.UP; }
        if (z - bounds.minZ < distance) { distance = z - bounds.minZ; result = Direction.NORTH; }
        if (bounds.maxZ - z < distance) result = Direction.SOUTH;
        // At an exact edge/corner, the fixed axis order chooses one of its real faces.
        return result;
    }
    private GateInteractionService() { throw new AssertionError(); }
}
