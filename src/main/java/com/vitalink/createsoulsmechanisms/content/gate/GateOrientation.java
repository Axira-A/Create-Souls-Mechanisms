package com.vitalink.createsoulsmechanisms.content.gate;

import net.minecraft.core.BlockPos;
import net.minecraft.util.StringRepresentable;
import java.util.ArrayList;
import java.util.List;

public enum GateOrientation implements StringRepresentable {
    EAST_WEST(0), NORTHWEST_SOUTHEAST(45), NORTH_SOUTH(90), NORTHEAST_SOUTHWEST(135);
    private final int degrees;
    GateOrientation(int degrees) { this.degrees = degrees; }
    public int degrees() { return degrees; }
    public double dx() { return Math.cos(Math.toRadians(degrees)); }
    public double dz() { return Math.sin(Math.toRadians(degrees)); }
    @Override public String getSerializedName() { return name().toLowerCase(java.util.Locale.ROOT); }
    public static GateOrientation fromYaw(float yaw) { return values()[Math.floorMod(Math.round(yaw / 45f), 4)]; }
    public List<BlockPos> occupied(BlockPos origin) {
        return occupied(origin, GateSize.LARGE);
    }
    public List<BlockPos> occupied(BlockPos origin, GateSize size) {
        return occupied(origin, size, size.centerOffset());
    }
    List<BlockPos> occupied(BlockPos origin, GateSize size, double centerOffset) {
        List<BlockPos> result = new ArrayList<>();
        // Rasterize the closed model rectangle. Diagonals need extra staircase cells
        // so every part of the physical doorway is blocked, with no corner holes.
        result.add(origin);
        int radius = size.width() - 1;
        for (int x = -radius; x <= radius; x++) for (int z = -radius; z <= radius; z++) {
            if (!intersectsCell(x, z, size, centerOffset)) continue;
            for (int y = 0; y < size.height(); y++) {
                BlockPos pos = origin.offset(x, y, z);
                if (!pos.equals(origin)) result.add(pos);
            }
        }
        return List.copyOf(result);
    }
    private boolean intersectsCell(int x, int z, GateSize size, double centerOffset) {
        double ux = dx(), uz = dz(), vx = -uz, vz = ux;
        double cx = x - centerOffset * ux, cz = z - centerOffset * uz;
        double halfWidth = size.width() / 2.0, halfThickness = size.thickness() / 2;
        double eps = 1e-7;
        return Math.abs(cx) < .5 + halfWidth * Math.abs(ux) + halfThickness * Math.abs(vx) - eps
            && Math.abs(cz) < .5 + halfWidth * Math.abs(uz) + halfThickness * Math.abs(vz) - eps
            && Math.abs(cx * ux + cz * uz) < halfWidth + .5 * (Math.abs(ux) + Math.abs(uz)) - eps
            && Math.abs(cx * vx + cz * vz) < halfThickness + .5 * (Math.abs(vx) + Math.abs(vz)) - eps;
    }
    public boolean sideA(BlockPos origin, double x, double z) {
        return -(x - origin.getX() - .5) * dz() + (z - origin.getZ() - .5) * dx() >= 0;
    }
}
