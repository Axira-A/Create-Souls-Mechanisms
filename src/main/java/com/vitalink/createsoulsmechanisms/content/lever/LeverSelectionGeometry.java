package com.vitalink.createsoulsmechanisms.content.lever;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import com.vitalink.createsoulsmechanisms.mechanism.config.MechanismSelectionRay;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** One common interaction geometry for outlines, native mining and signed configuration addresses. */
public final class LeverSelectionGeometry {
    public record Hit(SoulLeverBlockEntity lever, Vec3 location) { }

    public static AABB selectionBounds(SoulLeverBlockEntity lever) {
        var state = lever.getBlockState();
        return ((SoulLeverBlock)state.getBlock()).variant().model()
            .interactionBounds(state.getValue(SoulLeverBlock.FACING)).move(lever.getBlockPos());
    }

    public static @Nullable BlockHitResult clip(SoulLeverBlockEntity lever, Vec3 from, Vec3 to) {
        var state = lever.getBlockState();
        return ((SoulLeverBlock)state.getBlock()).variant().model()
            .interactionShape(state.getValue(SoulLeverBlock.FACING)).clip(from, to, lever.getBlockPos());
    }

    public static @Nullable Hit pick(Player player) { return pick(player, null); }

    public static @Nullable Hit pick(Player player, @Nullable LeverVariant variant) {
        if (!player.isAlive() || player.isSpectator()) return null;
        double reach = Math.min(64, player.blockInteractionRange());
        if (!Double.isFinite(reach) || reach <= 0) return null;
        var from = player.getEyePosition(); var to = from.add(player.getLookAngle().scale(reach));
        Hit closest = null; double distance = reach * reach + 1e-7;
        for (var lever : nearby(player.level(), from, to)) {
            if (variant != null && ((SoulLeverBlock)lever.getBlockState().getBlock()).variant() != variant) continue;
            var hit = clip(lever, from, to);
            if (hit == null || from.distanceToSqr(hit.getLocation()) >= distance) continue;
            distance = from.distanceToSqr(hit.getLocation()); closest = new Hit(lever, hit.getLocation());
        }
        return closest != null && MechanismSelectionRay.clear(player, from, closest.location(), closest.lever().getBlockPos()::equals)
            ? closest : null;
    }

    /** A protruding base may occlude a ray even when DDA never enters its owning cell. */
    public static boolean obstructs(Level level, Vec3 from, Vec3 to, Predicate<BlockPos> ownGeometry) {
        double distance = from.distanceToSqr(to);
        for (var lever : nearby(level, from, to)) {
            if (ownGeometry.test(lever.getBlockPos())) continue;
            var hit = clip(lever, from, to);
            if (hit != null && from.distanceToSqr(hit.getLocation()) + 1e-5 < distance) return true;
        }
        return false;
    }

    private static List<SoulLeverBlockEntity> nearby(Level level, Vec3 from, Vec3 to) {
        var scan = new AABB(from, to).inflate(1);
        int minX = ((int)Math.floor(scan.minX)) >> 4, maxX = ((int)Math.floor(scan.maxX)) >> 4;
        int minZ = ((int)Math.floor(scan.minZ)) >> 4, maxZ = ((int)Math.floor(scan.maxZ)) >> 4;
        var result = new ArrayList<SoulLeverBlockEntity>();
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var chunk = level instanceof ServerLevel server ? server.getChunkSource().getChunkNow(x, z)
                : level.getChunkSource().getChunk(x, z, false);
            if (chunk == null) continue;
            for (var be : chunk.getBlockEntities().values())
                if (be instanceof SoulLeverBlockEntity lever && !lever.isRemoved()
                    && lever.getBlockState().getBlock() instanceof SoulLeverBlock && scan.intersects(selectionBounds(lever)))
                    result.add(lever);
        }
        return result;
    }

    private LeverSelectionGeometry() { throw new AssertionError(); }
}
