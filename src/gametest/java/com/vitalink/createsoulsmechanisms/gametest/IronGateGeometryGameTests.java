package com.vitalink.createsoulsmechanisms.gametest;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IronGateGeometryGameTests {
    @GameTest(template = "empty")
    public static void sourceHingesVisibleBoundsAndOldOccupancyAgreeAfterNbtReload(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(6, 2, 5));
        for (var size : GateSize.values()) for (var orientation : GateOrientation.values()) {
            h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, orientation, GateVariant.PARK_IRON, size, null), "Iron gate places in the existing footprint");
            var gate = (SoulGateBlockEntity) h.getLevel().getBlockEntity(pos);
            var id = gate.mechanismId(); var occupied = gate.occupied();
            double scale = size.modelScale();
            for (var state : new GateState[]{GateState.CLOSED, GateState.OPENING, GateState.OPEN}) for (int sign : new int[]{-1, 1}) {
                var tag = gate.saveWithFullMetadata(h.getLevel().registryAccess());
                tag.putInt("GateState", state.ordinal()); tag.putInt("OpeningSign", sign);
                tag.putLong("StartedAt", h.getLevel().getGameTime() - 30);
                gate.loadWithComponents(tag, h.getLevel().registryAccess());
                h.assertTrue(gate.mechanismId().equals(id) && gate.occupied().equals(occupied), "Geometry update preserves persistent identity and occupied cells");
                for (int side : new int[]{-1, 1}) {
                    var sourceHinge = new Vec3(side * 28.5 * 6 / 71 * scale, 2 * scale, 0);
                    var actualHinge = GateSelectionGeometry.fromLeaf(gate, side, sourceHinge);
                    double localX = sourceHinge.x + gate.layout().centerOffset(size,orientation);
                    var expectedHinge = Vec3.atBottomCenterOf(pos).add(localX * orientation.dx(), sourceHinge.y, localX * orientation.dz());
                    h.assertTrue(actualHinge.distanceTo(expectedHinge) < 1e-6, "Source hinge stays fixed in every opening pose and orientation");
                    var local = new Vec3(side * 1.4245774647887322 * scale, 4.642034640274077 * scale, .11619718309859155*scale);
                    var world = GateSelectionGeometry.fromLeaf(gate, side, local);
                    h.assertTrue(GateSelectionGeometry.toLeaf(gate, side, world).distanceTo(local) < 1e-6, "Leaf selection inverts the actual render transform");
                    var from = GateSelectionGeometry.fromLeaf(gate, side, local.add(0, 0, -2));
                    var to = GateSelectionGeometry.fromLeaf(gate, side, local.add(0, 0, 2));
                    h.assertTrue(GateSelectionGeometry.intersect(gate, from, to).isPresent(), "Visible leaf remains selectable");
                    var above = new Vec3(side * scale, 7.7 * scale, 0);
                    h.assertTrue(GateSelectionGeometry.intersect(gate,
                        GateSelectionGeometry.fromLeaf(gate, side, above.add(0, 0, -2)),
                        GateSelectionGeometry.fromLeaf(gate, side, above.add(0, 0, 2))).isEmpty(), "Empty space above the shorter visual gate is not a visible-leaf hit");
                }
            }
            h.assertTrue(gate.destroyWhole(false), "The unchanged structure can be removed between fixtures");
        }
        h.succeed();
    }
}
