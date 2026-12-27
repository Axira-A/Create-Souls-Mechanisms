package com.vitalink.createsoulsmechanisms.content.lever;

import com.vitalink.createsoulsmechanisms.content.lever.generated.GroundLeverGeometry;
import net.minecraft.core.Direction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Common-side model parameters, generated geometry, and installed collision coordinates. */
public record LeverModelDefinition(String mesh, double installationY, double pivotX, double pivotY,
                                   double pivotZ, float pullDegrees) {
    public static final LeverModelDefinition CLASSIC = new LeverModelDefinition("lever",0,0,4d/16,-2d/16,-92.5f);
    public static final LeverModelDefinition GROUND = new LeverModelDefinition("lever_ground",GroundLeverGeometry.INSTALLATION_Y,
        GroundLeverGeometry.PIVOT[0],GroundLeverGeometry.PIVOT[1],GroundLeverGeometry.PIVOT[2],GroundLeverGeometry.PULL_DEGREES);
    private static final AABB CLASSIC_NS = new AABB(.25, 0, 0, .75, 1, 1);
    private static final AABB CLASSIC_EW = new AABB(0, 0, .25, 1, 1, .75);
    private static final Map<Direction,VoxelShape> CLASSIC_SHAPES = new EnumMap<>(Direction.class);
    private static final Map<Direction,VoxelShape> GROUND_INTERACTION_SHAPES = new EnumMap<>(Direction.class);
    // Tick geometry is reserved for physics. Interaction bounds are static and separately cached.
    private static final int MAX_TICK_SHAPES = 128;
    private record Pose(Direction facing, int progressBits) {}
    private static final class Geometry {
        final List<AABB> precise;
        final List<AABB> collision;
        VoxelShape shape;
        Geometry(List<AABB> precise, List<AABB> collision) {
            this.precise = precise;
            this.collision = collision;
        }
    }
    private static final Map<Pose,Geometry> ENDPOINT_SHAPES = new LinkedHashMap<>();
    private static final Map<Pose,Geometry> TICK_SHAPES = new LinkedHashMap<>(128,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Pose,Geometry> entry) { return size()>MAX_TICK_SHAPES; }
    };

    private record FixedGeometry(AABB[] precise, AABB[] collision, AABB bounds) {}
    private static final Map<Direction,FixedGeometry> FIXED_GEOMETRY = new EnumMap<>(Direction.class);
    static {
        for (var facing : Direction.Plane.HORIZONTAL) {
            var fixed = GROUND.fixedGeometry(facing);
            FIXED_GEOMETRY.put(facing, fixed);
            GROUND_INTERACTION_SHAPES.put(facing, Shapes.create(fixed.bounds()));
            CLASSIC_SHAPES.put(facing, Shapes.create(classicBounds(facing)));
        }
    }

    private FixedGeometry fixedGeometry(Direction facing) {
        var precise = new AABB[GroundLeverGeometry.VERTICES.length];
        for (int i = 0; i < precise.length; i++)
            if (!GroundLeverGeometry.MOVING[i]) precise[i] = sourceBox(i, facing, 1, 0);
        var collision = new AABB[GroundLeverGeometry.COLLISION_GROUPS.length];
        for (int i = 0; i < collision.length; i++) {
            var group = GroundLeverGeometry.COLLISION_GROUPS[i];
            if (GroundLeverGeometry.MOVING[group[0]]) continue;
            AABB bounds = precise[group[0]];
            for (int j = 1; j < group.length; j++) bounds = bounds.minmax(precise[group[j]]);
            collision[i] = bounds;
        }
        AABB bounds = null;
        for (var box : precise) if (box != null) bounds = bounds == null ? box : bounds.minmax(box);
        if (bounds == null) throw new IllegalStateException("Ground lever has no above-floor fixed geometry");
        return new FixedGeometry(precise, collision, bounds);
    }

    private static AABB classicBounds(Direction facing) {
        return facing.getAxis() == Direction.Axis.X ? CLASSIC_EW : CLASSIC_NS;
    }

    /** Static interaction envelope, independent of the moving handle and its collision proxies. */
    public AABB interactionBounds(Direction facing) {
        return this == CLASSIC ? classicBounds(facing) : FIXED_GEOMETRY.get(facing).bounds();
    }

    public VoxelShape interactionShape(Direction facing) {
        return (this == CLASSIC ? CLASSIC_SHAPES : GROUND_INTERACTION_SHAPES).get(facing);
    }

    public float rotationDegrees(float progress) {
        return pullDegrees * Math.clamp(progress,0,1);
    }

    public VoxelShape shape(Direction facing, float progress) {
        if (this == CLASSIC) return CLASSIC_SHAPES.get(facing);
        var geometry = geometry(facing, progress);
        synchronized (geometry) {
            if (geometry.shape == null) {
                VoxelShape shape = Shapes.empty();
                for (var box : geometry.collision)
                    shape = Shapes.joinUnoptimized(shape, Shapes.create(box), BooleanOp.OR);
                geometry.shape = shape.optimize();
            }
            return geometry.shape;
        }
    }

    /** Ten conservative structural proxies; never used for precise wrench picking. */
    public List<AABB> collisionBoxes(Direction facing, float progress) {
        return this == CLASSIC ? boxes(facing, progress) : geometry(facing, progress).collision;
    }

    /** Ten interpolated outline proxies. Render fractions never enter the bounded tick-geometry cache. */
    public List<AABB> renderCollisionBoxes(Direction facing, float progress) {
        if (this == CLASSIC) return boxes(facing, progress);
        double a = Math.toRadians(rotationDegrees(progress)), ca = Math.cos(a), sa = Math.sin(a);
        var fixed = FIXED_GEOMETRY.get(facing);
        var boxes = new ArrayList<AABB>(GroundLeverGeometry.COLLISION_GROUPS.length);
        for (int group = 0; group < GroundLeverGeometry.COLLISION_GROUPS.length; group++)
            boxes.add(fixed.collision()[group] != null ? fixed.collision()[group]
                : movingCollisionBox(GroundLeverGeometry.COLLISION_GROUPS[group], facing, ca, sa));
        return List.copyOf(boxes);
    }

    private AABB movingCollisionBox(int[] group, Direction facing, double ca, double sa) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        // Generated UUID groups contain only moving cubes here. Enclose their transformed source vertices
        // directly: four moving proxies, without creating the fourteen intermediate per-cube AABBs.
        for (int cube : group) for (double[] point : GroundLeverGeometry.VERTICES[cube]) {
            double x = point[0], dy = point[1] - pivotY, dz = point[2] - pivotZ;
            double y = pivotY + ca * dy - sa * dz - installationY;
            double z = pivotZ + sa * dy + ca * dz;
            double rotatedX = switch(facing) { case NORTH -> -x; case WEST -> -z; case EAST -> z; default -> x; };
            double rotatedZ = switch(facing) { case NORTH -> -z; case WEST -> x; case EAST -> -x; default -> z; };
            rotatedX += .5; rotatedZ += .5;
            minX = Math.min(minX, rotatedX); maxX = Math.max(maxX, rotatedX);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, rotatedZ); maxZ = Math.max(maxZ, rotatedZ);
        }
        return new AABB(minX, Math.max(0, minY), minZ, maxX, maxY, maxZ);
    }

    /** Exact tick-pose source boxes without a voxel union or repeated voxel decomposition. */
    public List<AABB> preciseBoxes(Direction facing, float progress) {
        return this == CLASSIC ? boxes(facing, progress) : geometry(facing, progress).precise;
    }

    /** Match vanilla's near-origin inside hit and nearest entry face using the original source boxes. */
    public @Nullable BlockHitResult clipPrecise(Direction facing, float progress, Vec3 from, Vec3 to, BlockPos pos) {
        Vec3 delta = to.subtract(from);
        if (delta.lengthSqr() < 1e-7) return null;
        var exact = preciseBoxes(facing, progress);
        Vec3 inside = from.add(delta.scale(.001));
        Vec3 local = inside.subtract(Vec3.atLowerCornerOf(pos));
        if (exact.stream().anyMatch(box -> box.contains(local)))
            return new BlockHitResult(inside, Direction.getNearest(delta.x, delta.y, delta.z).getOpposite(), pos, true);
        return AABB.clip(exact, from, to, pos);
    }

    private Geometry geometry(Direction facing, float progress) {
        progress = Math.clamp(progress, 0, 1);
        if (progress == 0) progress = 0;
        Pose key = new Pose(facing, Float.floatToIntBits(progress));
        synchronized (TICK_SHAPES) {
            var cache = progress == 0 || progress == 1 ? ENDPOINT_SHAPES : TICK_SHAPES;
            var cached = cache.get(key);
            if (cached != null) return cached;
            var precise = boxes(facing, progress);
            if (precise.size() != GroundLeverGeometry.VERTICES.length)
                throw new IllegalStateException("Audited ground collision source lost an above-floor component");
            var collision = new ArrayList<AABB>(GroundLeverGeometry.COLLISION_GROUPS.length);
            var fixed = FIXED_GEOMETRY.get(facing);
            for (int g = 0; g < GroundLeverGeometry.COLLISION_GROUPS.length; g++) {
                if (fixed.collision()[g] != null) { collision.add(fixed.collision()[g]); continue; }
                var group = GroundLeverGeometry.COLLISION_GROUPS[g];
                AABB bounds = precise.get(group[0]);
                for (int i = 1; i < group.length; i++) bounds = bounds.minmax(precise.get(group[i]));
                collision.add(bounds);
            }
            var geometry = new Geometry(precise, List.copyOf(collision));
            cache.put(key, geometry);
            return geometry;
        }
    }

    /** Original per-cube bounds; the 35 fixed cubes are precomputed for all four facings. */
    public List<AABB> boxes(Direction facing, float progress) {
        if (this == CLASSIC) return List.of(classicBounds(facing));
        double a = Math.toRadians(rotationDegrees(progress)), ca = Math.cos(a), sa = Math.sin(a);
        var fixed = FIXED_GEOMETRY.get(facing);
        List<AABB> boxes = new ArrayList<>(GroundLeverGeometry.VERTICES.length);
        for (int cube = 0; cube < GroundLeverGeometry.VERTICES.length; cube++) {
            var box = GroundLeverGeometry.MOVING[cube] ? sourceBox(cube, facing, ca, sa) : fixed.precise()[cube];
            if (box != null) boxes.add(box);
        }
        return List.copyOf(boxes);
    }

    private @Nullable AABB sourceBox(int cube, Direction facing, double ca, double sa) {
        double minX = Double.POSITIVE_INFINITY, minY = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
        double maxX = Double.NEGATIVE_INFINITY, maxY = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
        for (double[] point : GroundLeverGeometry.VERTICES[cube]) {
            double x = point[0], y = point[1], z = point[2];
            if (GroundLeverGeometry.MOVING[cube]) {
                double dy = y - pivotY, dz = z - pivotZ;
                y = pivotY + ca * dy - sa * dz; z = pivotZ + sa * dy + ca * dz;
            }
            // Exact quarter turns avoid spurious near-equal planes from sin(PI).
            double rotatedX = switch(facing) { case NORTH -> -x; case WEST -> -z; case EAST -> z; default -> x; };
            double rotatedZ = switch(facing) { case NORTH -> -z; case WEST -> x; case EAST -> -x; default -> z; };
            rotatedX += .5; rotatedZ += .5; y -= installationY;
            minX = Math.min(minX, rotatedX); maxX = Math.max(maxX, rotatedX);
            minY = Math.min(minY, y); maxY = Math.max(maxY, y);
            minZ = Math.min(minZ, rotatedZ); maxZ = Math.max(maxZ, rotatedZ);
        }
        minY = Math.max(0, minY);
        return maxY > minY + 1e-7 ? new AABB(minX, minY, minZ, maxX, maxY, maxZ) : null;
    }

    static int cachedTickShapeCount() { synchronized(TICK_SHAPES) { return TICK_SHAPES.size(); } }
}
