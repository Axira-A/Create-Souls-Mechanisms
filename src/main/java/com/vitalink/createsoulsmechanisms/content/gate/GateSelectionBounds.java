package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.WeakHashMap;
import com.vitalink.createsoulsmechanisms.content.gate.generated.GateModelGeometry;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Exact selection envelope of the opaque model; does not change physical collision. */
public final class GateSelectionBounds {
    private record Point(double x, double z) { }
    private record Part(int side, double hinge, List<Point> hull, double minY, double maxY) { }
    private record Pose(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, int sign, int progressBits, BlockPos pos) { }
    private record Cached(Pose pose, AABB bounds) { }

    // At most one current pose per live block entity. Values never retain their weak keys.
    private static final Map<SoulGateBlockEntity, Cached> CURRENT = new WeakHashMap<>();

    private static final class Prepared {
        static final Map<GateVariant,List<Part>> PARTS = parts();
        static final Map<Endpoint,AABB> ENDPOINTS = endpoints();
    }

    public static AABB current(SoulGateBlockEntity gate, float partialTick) {
        float progress = gate.getOpenProgress(partialTick);
        Pose pose = new Pose(gate.variant(), gate.layout(), gate.size(), gate.orientation(), gate.openingSign(),
            Float.floatToIntBits(progress), gate.getBlockPos());
        synchronized (CURRENT) {
            Cached cached = CURRENT.get(gate);
            if (cached != null && cached.pose.equals(pose)) return cached.bounds;
            AABB result = bounds(pose.variant, pose.layout, pose.size, pose.orientation, pose.sign, progress, pose.pos);
            CURRENT.put(gate, new Cached(pose, result));
            return result;
        }
    }

    /** All coordinates are world coordinates; progress is the renderer's already-eased value. */
    public static AABB bounds(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, int sign, float progress, BlockPos pos) {
        if (sign != -1 && sign != 1) throw new IllegalArgumentException("Invalid opening sign");
        if (!Float.isFinite(progress)) throw new IllegalArgumentException("Non-finite gate progress");
        float clamped = Math.clamp(progress, 0f, 1f);
        AABB local = clamped == 0 || clamped == 1
            ? Prepared.ENDPOINTS.get(new Endpoint(variant, layout, size, orientation, sign, clamped == 0 ? 0 : 1))
            : calculate(variant, layout, size, orientation, sign, clamped);
        return local.move(pos.getX(), pos.getY(), pos.getZ());
    }

    private record Endpoint(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, int sign, int endpoint) { }

    private static Map<GateVariant,List<Part>> parts() {
        var result = new java.util.EnumMap<GateVariant,List<Part>>(GateVariant.class);
        for (var variant : GateVariant.values()) {
            var parts = new ArrayList<Part>();
            for (int side : new int[]{0,-1,1})
                if (!GateSolidGeometry.part(variant,side).isEmpty()) parts.add(prepare(variant,side));
            if (parts.isEmpty()) throw new IllegalStateException("Missing gate geometry: " + variant);
            result.put(variant,List.copyOf(parts));
        }
        return Map.copyOf(result);
    }

    private static Map<Endpoint,AABB> endpoints() {
        var result = new java.util.HashMap<Endpoint,AABB>();
        for (var variant : GateVariant.values()) for (var layout : GateLayout.values())
            for (GateSize size : GateSize.values()) for (GateOrientation orientation : GateOrientation.values())
                for (int sign : new int[]{-1, 1}) for (int endpoint = 0; endpoint <= 1; endpoint++)
                    result.put(new Endpoint(variant,layout,size,orientation,sign,endpoint), calculate(variant,layout,size,orientation,sign,endpoint));
        return Map.copyOf(result);
    }

    private static Part prepare(GateVariant variant, int side) {
        List<Point> points = new ArrayList<>();
        double minY = Double.POSITIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY;
        for (var solid : GateSolidGeometry.part(variant,side)) for (int i = 0; i < 8; i++) {
            Vec3 vertex = solid.vertex(i);
            points.add(new Point(vertex.x, vertex.z));
            minY = Math.min(minY, vertex.y); maxY = Math.max(maxY, vertex.y);
        }
        if (points.isEmpty()) throw new IllegalStateException("Missing gate geometry");
        List<Point> sorted = points.stream().distinct()
            .sorted(Comparator.comparingDouble(Point::x).thenComparingDouble(Point::z)).toList();
        List<Point> lower = new ArrayList<>(), upper = new ArrayList<>();
        for (Point point : sorted) appendHull(lower, point);
        for (int i = sorted.size() - 1; i >= 0; i--) appendHull(upper, sorted.get(i));
        lower.removeLast(); upper.removeLast(); lower.addAll(upper);
        double hinge = side == 0 ? 0 : GateModelGeometry.leaf(variant.id(), side).pivotX();
        return new Part(side, hinge, List.copyOf(lower), minY, maxY);
    }

    private static void appendHull(List<Point> hull, Point point) {
        while (hull.size() >= 2) {
            Point a = hull.get(hull.size() - 2), b = hull.getLast();
            double cross = (b.x - a.x) * (point.z - a.z) - (b.z - a.z) * (point.x - a.x);
            if (cross > 0) break;
            hull.removeLast();
        }
        hull.add(point);
    }

    private static AABB calculate(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, int sign, float progress) {
        double scale = size.modelScale(), yaw = -Math.toRadians(orientation.degrees());
        double cosine = Math.cos(yaw), sine = Math.sin(yaw);
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        // A Y rotation never couples height to XZ. Hull support plus Y extrema is exact.
        for (Part part : Prepared.PARTS.get(variant)) {
            double angle = part.side == 0 ? 0 : Math.toRadians(GateOpening.leafAngleDegrees(part.side, sign, progress));
            double leafCosine = Math.cos(angle), leafSine = Math.sin(angle);
            for (Point point : part.hull) {
                double x = ((point.x - part.hinge) * leafCosine + point.z * leafSine + part.hinge) * scale + layout.centerOffset(size,orientation);
                double z = (-(point.x - part.hinge) * leafSine + point.z * leafCosine) * scale;
                double worldX = x * cosine + z * sine + .5, worldZ = -x * sine + z * cosine + .5;
                minX = Math.min(minX, worldX); maxX = Math.max(maxX, worldX);
                minZ = Math.min(minZ, worldZ); maxZ = Math.max(maxZ, worldZ);
            }
            minY = Math.min(minY, part.minY * scale); maxY = Math.max(maxY, part.maxY * scale);
        }
        return new AABB(minX, minY, minZ, maxX, maxY, maxZ);
    }

    /** Return the forward surface, including the exit when the eye starts inside the box. */
    public static Optional<Vec3> clip(AABB box, Vec3 from, Vec3 to) {
        double[] origin = {from.x, from.y, from.z};
        double[] delta = {to.x - from.x, to.y - from.y, to.z - from.z};
        double[] min = {box.minX, box.minY, box.minZ}, max = {box.maxX, box.maxY, box.maxZ};
        double enter = Double.NEGATIVE_INFINITY, exit = Double.POSITIVE_INFINITY;
        boolean inside = true, moving = false;
        for (int axis = 0; axis < 3; axis++) {
            inside &= origin[axis] >= min[axis] && origin[axis] <= max[axis];
            if (delta[axis] == 0) {
                if (origin[axis] < min[axis] || origin[axis] > max[axis]) return Optional.empty();
                continue;
            }
            moving = true;
            double a = (min[axis] - origin[axis]) / delta[axis], b = (max[axis] - origin[axis]) / delta[axis];
            enter = Math.max(enter, Math.min(a, b)); exit = Math.min(exit, Math.max(a, b));
            if (enter > exit) return Optional.empty();
        }
        double distance = inside ? exit : enter;
        if (!moving || !Double.isFinite(distance) || distance < 0 || distance > 1) return Optional.empty();
        return Optional.of(new Vec3(Math.clamp(from.x + delta[0] * distance, box.minX, box.maxX),
            Math.clamp(from.y + delta[1] * distance, box.minY, box.maxY),
            Math.clamp(from.z + delta[2] * distance, box.minZ, box.maxZ)));
    }

    private GateSelectionBounds() { throw new AssertionError(); }
}
