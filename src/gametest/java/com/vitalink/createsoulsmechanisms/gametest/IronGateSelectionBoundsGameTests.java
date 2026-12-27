package com.vitalink.createsoulsmechanisms.gametest;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IronGateSelectionBoundsGameTests {
    @GameTest(template = "empty", timeoutTicks = 200)
    public static void poseCacheTracksReloadedStateAndInterpolatedSelectionWithoutChangingCollision(GameTestHelper h) {
        BlockPos pos = h.absolutePos(new BlockPos(6, 2, 5));
        for (GateSize size : GateSize.values()) for (GateOrientation orientation : GateOrientation.values()) {
            h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, orientation, GateVariant.PARK_IRON, size, null), "Iron fixture places");
            var gate = (SoulGateBlockEntity) h.getLevel().getBlockEntity(pos);
            var identity = gate.mechanismId(); var occupied = gate.occupied();
            var originalStates = occupied.stream().map(h.getLevel()::getBlockState).toList();
            for (int sign : new int[]{-1, 1}) for (int elapsed : new int[]{0, 1, 13, 30, 59, 60}) {
                var tag = gate.saveWithFullMetadata(h.getLevel().registryAccess());
                tag.putInt("GateState", GateState.OPENING.ordinal()); tag.putInt("OpeningSign", sign);
                tag.putLong("StartedAt", h.getLevel().getGameTime() - elapsed);
                gate.loadWithComponents(tag, h.getLevel().registryAccess());
                for (float partial : new float[]{0, .375f, .75f, 0}) {
                    float t = Math.clamp((elapsed + partial) / 60f, 0f, 1f);
                    AABB expected = GateSelectionBounds.bounds(gate.variant(), gate.layout(), size, orientation, sign, t * t * (3 - 2 * t), pos);
                    AABB actual = GateSelectionGeometry.selectionBounds(gate, partial);
                    h.assertTrue(equalBounds(expected, actual), "Reload and fractional poses cannot reuse stale cached bounds");
                    Vec3 center = actual.getCenter();
                    var hit = GateSelectionGeometry.intersect(gate, center, center.add(20,0,0), partial);
                    h.assertTrue(hit.isPresent() && Math.abs(hit.get().x - actual.maxX) < 1e-8
                        && hit.get().distanceToSqr(center) > .01, "Inside selection returns the forward exit rather than the player's eye");
                }
            }
            h.assertTrue(gate.mechanismId().equals(identity) && gate.occupied().equals(occupied), "Selection does not mutate gate identity or occupied cells");
            h.assertTrue(occupied.stream().map(h.getLevel()::getBlockState).toList().equals(originalStates), "Reading selection does not alter fine collision profiles");
            h.assertTrue(gate.destroyWhole(false), "Fixture removes cleanly");
        }
        h.succeed();
    }

    private static boolean equalBounds(AABB a, AABB b) {
        return Math.abs(a.minX-b.minX)<1e-9 && Math.abs(a.maxX-b.maxX)<1e-9
            && Math.abs(a.minY-b.minY)<1e-9 && Math.abs(a.maxY-b.maxY)<1e-9
            && Math.abs(a.minZ-b.minZ)<1e-9 && Math.abs(a.maxZ-b.maxZ)<1e-9;
    }
}
