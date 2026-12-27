package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.List;
import java.util.Optional;
import com.vitalink.createsoulsmechanisms.content.gate.generated.GateModelGeometry;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Prepared immutable OBBs from the generated alpha mask, never a texture read in gameplay. */
public final class GateSolidGeometry {
    public static final class Solid {
        private final Vec3[] vertices;
        private final Vec3 origin;
        private final Vec3[] edges;
        private final double[] lengths;
        private final Vec3 center;
        private final AABB bounds;
        private final Vec3[] axes;
        private final double[] radii;

        public Solid(Vec3[] points) {
            vertices = points.clone(); origin = vertices[0];
            edges = new Vec3[]{vertices[4].subtract(origin), vertices[2].subtract(origin), vertices[1].subtract(origin)};
            lengths = new double[]{edges[0].lengthSqr(), edges[1].lengthSqr(), edges[2].lengthSqr()};
            for (double length : lengths) if (length < 1e-16) throw new IllegalArgumentException("Degenerate gate solid");
            center = origin.add(edges[0].add(edges[1]).add(edges[2]).scale(.5));
            AABB box = new AABB(vertices[0], vertices[0]);
            for (Vec3 point : vertices) box = box.minmax(new AABB(point, point));
            bounds = box;
            var separating = new java.util.ArrayList<Vec3>();
            var world = new Vec3[]{new Vec3(1,0,0), new Vec3(0,1,0), new Vec3(0,0,1)};
            separating.addAll(List.of(world));
            for (Vec3 edge : edges) {
                separating.add(edge.normalize());
                for (Vec3 direction : world) {
                    Vec3 axis = edge.cross(direction);
                    if (axis.lengthSqr() > 1e-16) separating.add(axis.normalize());
                }
            }
            axes = separating.toArray(Vec3[]::new); radii = new double[axes.length];
            for (int i=0;i<axes.length;i++) radii[i] = .5 * (Math.abs(edges[0].dot(axes[i]))
                + Math.abs(edges[1].dot(axes[i])) + Math.abs(edges[2].dot(axes[i])));
        }
        public Vec3 vertex(int index) { return vertices[index]; }
        public AABB bounds() { return bounds; }
        public boolean axisAligned() {
            for(Vec3 edge:edges) {
                int components=(Math.abs(edge.x)>1e-9?1:0)+(Math.abs(edge.y)>1e-9?1:0)+(Math.abs(edge.z)>1e-9?1:0);
                if(components!=1) return false;
            }
            return true;
        }
        public Solid transform(java.util.function.UnaryOperator<Vec3> transform) {
            return new Solid(java.util.Arrays.stream(vertices).map(transform).toArray(Vec3[]::new));
        }
        private Vec3 coordinates(Vec3 point) {
            Vec3 offset = point.subtract(origin);
            return new Vec3(offset.dot(edges[0])/lengths[0], offset.dot(edges[1])/lengths[1], offset.dot(edges[2])/lengths[2]);
        }
        public boolean contains(Vec3 point, double padding) {
            Vec3 q = coordinates(point);
            for (int i=0;i<3;i++) {
                double p = padding / Math.sqrt(lengths[i]);
                double v = i==0 ? q.x : i==1 ? q.y : q.z;
                if (v < -p || v > 1+p) return false;
            }
            return true;
        }
        public Optional<Vec3> clip(Vec3 from, Vec3 to) {
            if (contains(from, 1e-9)) return Optional.of(from);
            Vec3 a = coordinates(from), b = coordinates(to);
            return new AABB(0,0,0,1,1,1).clip(a,b).map(p -> origin.add(edges[0].scale(p.x))
                .add(edges[1].scale(p.y)).add(edges[2].scale(p.z)));
        }
        /** Exact separating-axis OBB/cube overlap; only used while baking finite profiles. */
        public boolean intersectsCube(double x, double y, double z, double half) {
            double dx=x-center.x, dy=y-center.y, dz=z-center.z;
            for (int i=0;i<axes.length;i++) {
                Vec3 a=axes[i];
                if (Math.abs(dx*a.x+dy*a.y+dz*a.z) >= radii[i] + half*(Math.abs(a.x)+Math.abs(a.y)+Math.abs(a.z))-1e-10)
                    return false;
            }
            return true;
        }
    }

    private static final class Prepared {
        static final java.util.Map<GateVariant, List<List<Solid>>> PARTS = parts();
        private static java.util.Map<GateVariant, List<List<Solid>>> parts() {
            var result = new java.util.EnumMap<GateVariant, List<List<Solid>>>(GateVariant.class);
            for (var variant : GateVariant.values()) result.put(variant, List.of(
                prepare(GateModelGeometry.frameVolumes(variant.id())),
                prepare(GateModelGeometry.leafVolumes(variant.id(), -1)),
                prepare(GateModelGeometry.leafVolumes(variant.id(), 1))));
            return java.util.Map.copyOf(result);
        }
    }
    private static List<Solid> prepare(List<GateModelGeometry.Volume> volumes) {
        return volumes.stream().map(volume -> {
            double[] data=volume.vertices(); var points=new Vec3[8];
            if (data.length != 24) throw new IllegalArgumentException("Gate volume must have eight ordered vertices");
            for (int i=0;i<8;i++) points[i]=new Vec3(data[i*3],data[i*3+1],data[i*3+2]);
            return new Solid(points);
        }).toList();
    }
    public static List<Solid> part(int side) {
        return part(GateVariant.PARK_IRON, side);
    }
    public static List<Solid> part(GateVariant variant, int side) {
        if (side < -1 || side > 1) throw new IllegalArgumentException("Invalid gate part");
        return Prepared.PARTS.get(variant).get(side == 0 ? 0 : side == -1 ? 1 : 2);
    }
    private GateSolidGeometry() { throw new AssertionError(); }
}
