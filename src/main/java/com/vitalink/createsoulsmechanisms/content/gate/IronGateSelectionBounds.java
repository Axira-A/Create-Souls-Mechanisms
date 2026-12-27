package com.vitalink.createsoulsmechanisms.content.gate;

import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Compatibility facade for the alpha iron-only API. New callers use GateSelectionBounds. */
public final class IronGateSelectionBounds {
    public static AABB current(SoulGateBlockEntity gate, float partialTick) {
        if (gate.variant() != GateVariant.PARK_IRON) throw new IllegalArgumentException("Expected an iron gate");
        return GateSelectionBounds.current(gate, partialTick);
    }
    /** Existing pure-geometry callers retain the original legacy placement transform. */
    public static AABB bounds(GateSize size, GateOrientation orientation, int sign, float progress, BlockPos pos) {
        return GateSelectionBounds.bounds(GateVariant.PARK_IRON, GateLayout.LEGACY, size, orientation, sign, progress, pos);
    }
    public static Optional<Vec3> clip(AABB box, Vec3 from, Vec3 to) {
        return GateSelectionBounds.clip(box, from, to);
    }
    private IronGateSelectionBounds() { throw new AssertionError(); }
}
