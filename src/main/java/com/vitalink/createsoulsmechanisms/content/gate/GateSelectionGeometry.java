package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.Optional;
import com.vitalink.createsoulsmechanisms.content.gate.generated.GateModelGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Every gate uses one tight selection envelope; physical collision is independent. */
public final class GateSelectionGeometry {
    public record Hit(SoulGateBlockEntity gate, BlockPos interactionPos, Vec3 location) { }

    public static @Nullable Hit pick(Player player) {
        return pick(player, 0);
    }

    public static @Nullable Hit pick(Player player, float partialTick) {
        return pick(player, partialTick, false);
    }

    public static @Nullable Hit pickIron(Player player) {
        return pick(player, 0, true);
    }

    public static @Nullable Hit pickIron(Player player, float partialTick) {
        return pick(player, partialTick, true);
    }

    private static @Nullable Hit pick(Player player, float partialTick, boolean ironOnly) {
        Level level = player.level();
        Vec3 from = player.getEyePosition();
        double reach = Math.min(64, player.blockInteractionRange());
        if(!Double.isFinite(reach)||reach<=0) return null;
        Vec3 to = from.add(player.getLookAngle().scale(reach));
        Hit closest = null;
        double distance = reach * reach + 1e-7;
        // Masters can be up to a whole gate width away from the visible hit.
        int radius = (int)Math.ceil(reach + GateSize.LARGE.width());
        int minX = ((int)Math.floor(from.x) - radius) >> 4, maxX = ((int)Math.floor(from.x) + radius) >> 4;
        int minZ = ((int)Math.floor(from.z) - radius) >> 4, maxZ = ((int)Math.floor(from.z) + radius) >> 4;
        for (int x = minX; x <= maxX; x++) for (int z = minZ; z <= maxZ; z++) {
            var chunk = level instanceof ServerLevel server ? server.getChunkSource().getChunkNow(x, z)
                : level.getChunkSource().getChunk(x, z, false);
            if (chunk == null) continue;
            for (var be : chunk.getBlockEntities().values()) {
                if (!(be instanceof SoulGateBlockEntity gate) || gate.isRemoved() || gate.isRemoving() || gate.occupied().isEmpty()) continue;
                if (ironOnly && gate.variant() != GateVariant.PARK_IRON) continue;
                var intersection = intersect(gate, from, to, partialTick);
                if (intersection.isEmpty()) continue;
                Vec3 point = intersection.get();
                double current = from.distanceToSqr(point);
                int order = Double.compare(current, distance);
                if (order > 0 || order == 0 && closest != null
                    && Long.compare(gate.getBlockPos().asLong(), closest.gate().getBlockPos().asLong()) >= 0) continue;
                if (!clearSight(player, gate, from, point)) continue;
                distance = current;
                closest = new Hit(gate, BlockPos.containing(point), point);
            }
        }
        return closest;
    }

    public static Optional<Vec3> intersect(SoulGateBlockEntity gate, Vec3 from, Vec3 to) {
        return intersect(gate, from, to, 0);
    }

    public static Optional<Vec3> intersect(SoulGateBlockEntity gate, Vec3 from, Vec3 to, float partialTick) {
        return GateSelectionBounds.clip(selectionBounds(gate, partialTick), from, to);
    }

    public static boolean contains(SoulGateBlockEntity gate, Vec3 location) {
        AABB box = selectionBounds(gate, 0);
        // A hit on the maximum face is part of the closed selection envelope too.
        return location.x >= box.minX && location.x <= box.maxX
            && location.y >= box.minY && location.y <= box.maxY
            && location.z >= box.minZ && location.z <= box.maxZ;
    }
    /** Tight world AABB at the same interpolated pose used by the renderer. */
    public static AABB selectionBounds(SoulGateBlockEntity gate, float partialTick) {
        return GateSelectionBounds.current(gate, partialTick);
    }
    public static Vec3 fromFrame(SoulGateBlockEntity gate,Vec3 point) {
        return fromFrame(gate.getBlockPos(),gate.size(),gate.orientation(),gate.layout(),point);
    }
    public static Vec3 toFrame(SoulGateBlockEntity gate,Vec3 point) {
        return toFrame(gate.getBlockPos(),gate.size(),gate.orientation(),gate.layout(),point);
    }
    public static Vec3 fromFrame(BlockPos pos,GateSize size,GateOrientation orientation,Vec3 point) {
        return fromFrame(pos,size,orientation,GateLayout.LEGACY,point);
    }
    public static Vec3 toFrame(BlockPos pos,GateSize size,GateOrientation orientation,Vec3 point) {
        return toFrame(pos,size,orientation,GateLayout.LEGACY,point);
    }
    public static Vec3 fromFrame(BlockPos pos,GateSize size,GateOrientation orientation,GateLayout layout,Vec3 point) {
        return rotateY(point.add(layout.centerOffset(size,orientation),0,0),-Math.toRadians(orientation.degrees()))
            .add(Vec3.atBottomCenterOf(pos));
    }
    public static Vec3 toFrame(BlockPos pos,GateSize size,GateOrientation orientation,GateLayout layout,Vec3 point) {
        return rotateY(point.subtract(Vec3.atBottomCenterOf(pos)),Math.toRadians(orientation.degrees()))
            .add(-layout.centerOffset(size,orientation),0,0);
    }

    public static boolean inReach(SoulGateBlockEntity gate, Player player, Vec3 location) {
        double reach=Math.min(64,player.blockInteractionRange());
        return Double.isFinite(reach)&&reach>0&&player.level() == gate.getLevel() && contains(gate, location)
            && player.getEyePosition().distanceToSqr(location) <= reach*reach;
    }

    /** Shared for selection, regression tests and the client outline. Coordinates are in blocks. */
    public static Vec3 fromLeaf(SoulGateBlockEntity gate, int side, Vec3 point) {
        double hinge = hingeX(gate.variant(), gate.size(), side);
        double angle = Math.toRadians(GateOpening.leafAngleDegrees(side, gate.openingSign(), gate.getOpenProgress(0)));
        Vec3 leaf = rotateY(point.add(-hinge, 0, 0), angle).add(hinge, 0, 0);
        return fromFrame(gate,leaf);
    }

    public static Vec3 toLeaf(SoulGateBlockEntity gate, int side, Vec3 point) {
        Vec3 local = toFrame(gate,point);
        double hinge = hingeX(gate.variant(), gate.size(), side);
        double angle = Math.toRadians(GateOpening.leafAngleDegrees(side, gate.openingSign(), gate.getOpenProgress(0)));
        return rotateY(local.add(-hinge, 0, 0), -angle).add(hinge, 0, 0);
    }

    public static double hingeX(GateVariant variant, GateSize size, int side) {
        return GateModelGeometry.leaf(variant.id(), side).pivotX() * size.modelScale();
    }

    public static AABB leafBox(GateVariant variant, GateSize size, int side) {
        var leaf = GateModelGeometry.leaf(variant.id(), side);
        double scale = size.modelScale();
        return new AABB(leaf.minX() * scale, leaf.minY() * scale, leaf.minZ() * scale,
            leaf.maxX() * scale, leaf.maxY() * scale, leaf.maxZ() * scale);
    }

    private static Vec3 rotateY(Vec3 vector, double angle) {
        double cosine = Math.cos(angle), sine = Math.sin(angle);
        return new Vec3(vector.x * cosine + vector.z * sine, vector.y, -vector.x * sine + vector.z * cosine);
    }

    private static boolean clearSight(Player player, SoulGateBlockEntity gate, Vec3 from, Vec3 target) {
        return com.vitalink.createsoulsmechanisms.mechanism.config.MechanismSelectionRay.clear(player, from, target,
            pos -> gate.occupies(pos) && player.level().getBlockState(pos).getBlock() instanceof SoulGatePartBlock);
    }

    private GateSelectionGeometry() { throw new AssertionError(); }
}
