package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.BitSet;
import java.util.List;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.ArrayVoxelShape;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraft.world.phys.shapes.BooleanOp;

/** Append-only persisted profiles: 1..416 legacy iron, 417..832 legacy wood,
 * 833..1216 centered wood, 1217..1600 centered iron. Zero remains the legacy fallback.
 * Within a family the order is size, orientation, then its immutable occupied cell order.
 * Collision reads precomputed shapes directly and performs no world lookup.
 */
public final class GateShapeProfiles {
    public static final int MAX_PROFILE = 1600;
    public static final int RESOLUTION = 32;
    public record Address(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, BlockPos offset) { }
    public record ShapesForCell(VoxelShape closed, VoxelShape frame, VoxelShape leaf, List<AABB> leafBoxes) { }
    private static final Address[] ADDRESSES = new Address[MAX_PROFILE+1];
    private static final Map<Address,Integer> IDS = new HashMap<>();
    private static final java.util.concurrent.atomic.AtomicReferenceArray<ShapesForCell> SHAPES = new java.util.concurrent.atomic.AtomicReferenceArray<>(MAX_PROFILE+1);
    private static final ShapesForCell EMPTY = new ShapesForCell(Shapes.empty(),Shapes.empty(),Shapes.empty(),List.of());
    private static volatile boolean ready;
    private static long bakeNanos;
    static {
        int index = appendFamily(1, GateVariant.PARK_IRON, GateLayout.LEGACY);
        if (index != 417) throw new IllegalStateException("Legacy iron profile IDs changed");
        index = appendFamily(index, GateVariant.CHURCH_WOOD, GateLayout.LEGACY);
        if (index != 833) throw new IllegalStateException("Legacy wood profile layout changed");
        index = appendFamily(index, GateVariant.CHURCH_WOOD, GateLayout.CENTERED);
        if (index != 1217) throw new IllegalStateException("Centered wood profile layout changed");
        index = appendFamily(index, GateVariant.PARK_IRON, GateLayout.CENTERED);
        if (index != MAX_PROFILE+1) throw new IllegalStateException("Gate profile layout changed; migrate IDs explicitly");
    }
    private static int appendFamily(int next, GateVariant variant, GateLayout layout) {
        for (GateSize size : GateSize.values()) for (GateOrientation orientation : GateOrientation.values())
            for (BlockPos offset : layout.occupied(BlockPos.ZERO, size, orientation)) {
                Address address = new Address(variant, layout, size, orientation, offset.immutable());
                ADDRESSES[next] = address; IDS.put(address, next++);
            }
        return next;
    }
    public static int id(GateSize size, GateOrientation orientation, BlockPos relative) {
        return index(GateVariant.PARK_IRON, GateLayout.LEGACY, size, orientation, relative);
    }
    public static int index(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation, BlockPos relative) {
        return IDS.getOrDefault(new Address(variant, layout, size, orientation, relative), 0);
    }
    public static Address address(int id) { return id>0 && id<=MAX_PROFILE ? ADDRESSES[id] : null; }
    /** Called during block registration, before world collision queries; never lazy in shapes(). */
    public static synchronized void prewarm() {
        if(ready) return;
        long start=System.nanoTime();
        for(var variant : GateVariant.values()) for(var layout : GateLayout.values())
            for(GateSize size:GateSize.values()) for(GateOrientation orientation:GateOrientation.values()) {
                // Centering changes only diagonal placement. Share immutable cardinal data.
                if(layout==GateLayout.CENTERED && orientation.degrees()%90==0) {
                    for(var cell:layout.occupied(BlockPos.ZERO,size,orientation))
                        SHAPES.set(index(variant,layout,size,orientation,cell),
                            SHAPES.get(index(variant,GateLayout.LEGACY,size,orientation,cell)));
                } else bake(variant,layout,size,orientation);
            }
        bakeNanos=System.nanoTime()-start;ready=true;
    }
    public static long bakeNanos() { return bakeNanos; }
    public static ShapesForCell shapes(int id) {
        if (id<=0 || id>MAX_PROFILE) return EMPTY;
        ShapesForCell cached=SHAPES.get(id);
        if(cached==null) throw new IllegalStateException("Gate profiles queried before registration prewarm");
        return cached;
    }
    private static final class Pieces {
        final BitSet voxels=new BitSet(); final java.util.ArrayList<AABB> exact=new java.util.ArrayList<>();
    }
    private static void bake(GateVariant variant, GateLayout layout, GateSize size, GateOrientation orientation) {
        var cells = layout.occupied(BlockPos.ZERO,size,orientation);
        Map<BlockPos,Pieces> frame=new HashMap<>(), leaf=new HashMap<>();
        for (BlockPos cell : cells) { frame.put(cell,new Pieces()); leaf.put(cell,new Pieces()); }
        double angle=Math.toRadians(orientation.degrees()), cos=Math.cos(angle), sin=Math.sin(angle), scale=size.modelScale();
        for (int side : new int[]{0,-1,1}) for (var original : GateSolidGeometry.part(variant,side)) {
            var solid=original.transform(point -> {
                double x=point.x*scale+layout.centerOffset(size,orientation), z=point.z*scale;
                return new Vec3(.5+x*cos-z*sin,point.y*scale,.5+x*sin+z*cos);
            });
            var bounds=solid.bounds();
            Map<BlockPos,Pieces> target=side==0 ? frame : leaf;
            if(solid.axisAligned()) {
                for(BlockPos cell:cells) {
                    double x=Math.max(bounds.minX,cell.getX()),y=Math.max(bounds.minY,cell.getY()),z=Math.max(bounds.minZ,cell.getZ());
                    double X=Math.min(bounds.maxX,cell.getX()+1),Y=Math.min(bounds.maxY,cell.getY()+1),Z=Math.min(bounds.maxZ,cell.getZ()+1);
                    if(X-x>1e-9 && Y-y>1e-9 && Z-z>1e-9) target.get(cell).exact.add(new AABB(x-cell.getX(),y-cell.getY(),z-cell.getZ(),X-cell.getX(),Y-cell.getY(),Z-cell.getZ()));
                }
                continue;
            }
            int minX=(int)Math.floor(bounds.minX*RESOLUTION+1e-8), maxX=(int)Math.ceil(bounds.maxX*RESOLUTION-1e-8);
            int minY=(int)Math.floor(bounds.minY*RESOLUTION+1e-8), maxY=(int)Math.ceil(bounds.maxY*RESOLUTION-1e-8);
            int minZ=(int)Math.floor(bounds.minZ*RESOLUTION+1e-8), maxZ=(int)Math.ceil(bounds.maxZ*RESOLUTION-1e-8);
            for (int x=minX;x<maxX;x++) for(int y=minY;y<maxY;y++) for(int z=minZ;z<maxZ;z++) {
                if (!solid.intersectsCube((x+.5)/RESOLUTION,(y+.5)/RESOLUTION,(z+.5)/RESOLUTION,.5/RESOLUTION)) continue;
                BlockPos cell=new BlockPos(Math.floorDiv(x,RESOLUTION),Math.floorDiv(y,RESOLUTION),Math.floorDiv(z,RESOLUTION));
                Pieces pieces=target.get(cell);
                if(pieces==null) throw new IllegalStateException("Generated gate geometry exceeds retained occupancy: "+cell);
                int bx=Math.floorMod(x,RESOLUTION),by=Math.floorMod(y,RESOLUTION),bz=Math.floorMod(z,RESOLUTION);
                pieces.voxels.set((bx*RESOLUTION+by)*RESOLUTION+bz);
            }
        }
        for(BlockPos cell:cells) {
            Pieces both=new Pieces();both.voxels.or(frame.get(cell).voxels);both.voxels.or(leaf.get(cell).voxels);
            both.exact.addAll(frame.get(cell).exact);both.exact.addAll(leaf.get(cell).exact);
            VoxelShape leafShape=shape(leaf.get(cell));
            SHAPES.set(index(variant,layout,size,orientation,cell),new ShapesForCell(shape(both),shape(frame.get(cell)),leafShape,List.copyOf(leafShape.toAabbs())));
        }
    }
    private static VoxelShape shape(Pieces pieces) {
        BitSet bits=pieces.voxels;
        if(bits.isEmpty() && pieces.exact.isEmpty()) return Shapes.empty();
        var grid=new BitSetDiscreteVoxelShape(RESOLUTION,RESOLUTION,RESOLUTION);
        for(int index=bits.nextSetBit(0);index>=0;index=bits.nextSetBit(index+1))
            grid.fill(index/(RESOLUTION*RESOLUTION),index/RESOLUTION%RESOLUTION,index%RESOLUTION);
        VoxelShape shape=bits.isEmpty() ? Shapes.empty() : new FixedGrid(grid);
        for(var box:pieces.exact) shape=Shapes.joinUnoptimized(shape,Shapes.create(box),BooleanOp.OR);
        return shape.optimize();
    }
    private static final class FixedGrid extends ArrayVoxelShape {
        private static double[] coordinates() {
            double[] points=new double[RESOLUTION+1];for(int i=0;i<points.length;i++)points[i]=(double)i/RESOLUTION;return points;
        }
        FixedGrid(BitSetDiscreteVoxelShape grid) { super(grid,coordinates(),coordinates(),coordinates()); }
    }
    private GateShapeProfiles() { throw new AssertionError(); }
}
