package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.List;
import net.minecraft.core.BlockPos;

/** Persisted placement transform. Version zero and its cell order remain immutable. */
public enum GateLayout {
    LEGACY(0), CENTERED(1);

    private final int version;
    GateLayout(int version) { this.version = version; }
    public int version() { return version; }
    public static GateLayout fromVersion(int version) {
        return version == CENTERED.version ? CENTERED : LEGACY;
    }

    public double centerOffset(GateSize size, GateOrientation orientation) {
        if (this == LEGACY || orientation.degrees() % 90 == 0) return size.centerOffset();
        // Three diagonal primary cells for small gates, five for large gates.
        // The real thickness still needs the intervening staircase cells.
        int span = (int)Math.ceil(size.width() / Math.sqrt(2));
        return (span - 1) / Math.sqrt(2);
    }

    public List<BlockPos> occupied(BlockPos origin, GateSize size, GateOrientation orientation) {
        return orientation.occupied(origin, size, centerOffset(size, orientation));
    }
}
