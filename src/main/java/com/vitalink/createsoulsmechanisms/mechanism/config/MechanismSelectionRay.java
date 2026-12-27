package com.vitalink.createsoulsmechanisms.mechanism.config;

import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Occlusion for this mod's out-of-cell configuration shapes, without loading chunks. */
public final class MechanismSelectionRay {
    public static boolean clear(Player player, Vec3 from, Vec3 target, Predicate<BlockPos> ownGeometry) {
        var level = player.level();
        var obstruction = BlockGetter.traverseBlocks(from, target, player, (ignored, pos) -> {
            // A ticket-level hasChunkAt can be true before a server chunk is FULL.
            // Visibility checks must never wait for or request that chunk's load.
            var serverChunk = level instanceof ServerLevel server
                ? server.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4) : null;
            if (level instanceof ServerLevel ? serverChunk == null : !level.hasChunkAt(pos))
                return new AABB(pos).clip(from, target).orElse(from);
            if (ownGeometry.test(pos)) return null;
            var state = serverChunk == null ? level.getBlockState(pos) : serverChunk.getBlockState(pos);
            var hit = state.getShape(level, pos, CollisionContext.of(player)).clip(from, target, pos);
            return hit == null ? null : hit.getLocation();
        }, ignored -> null);
        double distance = from.distanceToSqr(target);
        if (obstruction != null && from.distanceToSqr(obstruction) + 1e-5 < distance) return false;
        if (com.vitalink.createsoulsmechanisms.content.lever.LeverSelectionGeometry.obstructs(level, from, target, ownGeometry)) return false;
        for (var entity : level.getEntities(player, new AABB(from, target).inflate(.5), entity -> entity.isPickable() && !entity.isSpectator())) {
            var bounds = entity.getBoundingBox().inflate(entity.getPickRadius());
            if (bounds.contains(from)) return false;
            var hit = bounds.clip(from, target);
            if (hit.isPresent() && from.distanceToSqr(hit.get()) + 1e-5 < distance) return false;
        }
        return true;
    }
    private MechanismSelectionRay() { throw new AssertionError(); }
}
