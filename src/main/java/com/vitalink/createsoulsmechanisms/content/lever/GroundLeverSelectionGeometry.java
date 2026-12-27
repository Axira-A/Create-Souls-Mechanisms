package com.vitalink.createsoulsmechanisms.content.lever;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Ground-only adapter for the existing configuration protocol; geometry is shared with native selection. */
public final class GroundLeverSelectionGeometry {
    public record Hit(SoulLeverBlockEntity lever, Vec3 location) { }
    public static @Nullable Hit pick(Player player) {
        var hit = LeverSelectionGeometry.pick(player, LeverVariant.GROUND);
        return hit == null ? null : new Hit(hit.lever(), hit.location());
    }
    private GroundLeverSelectionGeometry() { throw new AssertionError(); }
}
