package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GateGameTests {
    private static final BlockPos ORIGIN = new BlockPos(6, 2, 5);
    private static SoulGateBlockEntity setup(GameTestHelper h, GateOrientation direction, GateVariant variant) {
        var pos = h.absolutePos(ORIGIN);
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, direction, variant, null), "Gate placement succeeds");
        return (SoulGateBlockEntity)h.getLevel().getBlockEntity(pos);
    }
    @GameTest(template = "empty") public static void placementAtomicWhenBlocked(GameTestHelper h) {
        var origin = h.absolutePos(ORIGIN); h.setBlock(ORIGIN.offset(4, 5, 0), Blocks.STONE);
        h.assertTrue(!SoulGatePlacement.place(h.getLevel(), origin, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, null), "Obstruction rejects full placement");
        for (var pos : GateOrientation.EAST_WEST.occupied(origin)) h.assertTrue(!h.getLevel().getBlockState(pos).is(CSMBlocks.SOUL_GATE_MASTER.get())
            && !h.getLevel().getBlockState(pos).is(CSMBlocks.SOUL_GATE_PART.get()), "No partial gate remains"); h.succeed();
    }
    @GameTest(template = "empty") public static void cardinalMasterAndSingleDrop(GameTestHelper h) {
        var gate = setup(h, GateOrientation.EAST_WEST, GateVariant.PARK_IRON);
        h.assertTrue(gate.occupied().size() == 48, "Cardinal gate occupies 6 by 8");
        h.assertTrue(gate.occupied().stream().filter(p -> h.getLevel().getBlockEntity(p) != null).count() == 1, "Only master has BE");
        for (var pos : gate.occupied()) h.assertTrue(SoulGateLocator.find(h.getLevel(), pos) == gate, "Part resolves owner");
        h.assertTrue(gate.destroyWhole(true), "Whole gate removed");
        h.assertTrue(!gate.destroyWhole(true), "Repeated destruction cannot duplicate drops");
        h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(gate.getBlockPos()).inflate(2)).stream()
            .filter(e -> e.getItem().is(CSMItems.PARK_IRON_GATE.get())).mapToInt(e -> e.getItem().getCount()).sum() == 1, "Exactly one variant item dropped"); h.succeed();
    }
    @GameTest(template = "empty") public static void allFourOrientations(GameTestHelper h) {
        for (var direction : GateOrientation.values()) {
            var gate = setup(h, direction, GateVariant.CHURCH_WOOD);
            int count = direction.degrees() % 90 == 0 ? 48 : 104;
            h.assertTrue(gate.occupied().size() == count, "Footprint count matches rasterized geometry");
            h.assertTrue(new java.util.HashSet<>(gate.occupied()).size() == count, "No duplicate cells");
            h.assertTrue(gate.destroyWhole(false), "Gate can be removed before next orientation");
        } h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 90) public static void opensOnceCollisionAndReload(GameTestHelper h) {
        var gate = setup(h, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD);
        var context = new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true);
        h.assertTrue(gate.activate(context) == MechanismActivationResult.ACTIVATED, "Remote open succeeds");
        h.assertTrue(gate.activate(context) == MechanismActivationResult.ALREADY_ACTIVE, "Duplicate activation rejected");
        h.assertTrue(!gate.getBlockState().getValue(SoulGatePartBlock.OPEN), "Opening initially blocks");
        h.runAfterDelay(65, () -> {
            h.assertTrue(gate.state() == GateState.OPEN, "Animation reaches open");
            for (var pos : gate.occupied()) h.assertTrue(h.getLevel().getBlockState(pos).getCollisionShape(h.getLevel(), pos).isEmpty(), "Open gate has no collision");
            var restored = new SoulGateBlockEntity(gate.getBlockPos(), gate.getBlockState());
            restored.loadWithComponents(gate.saveWithFullMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
            h.assertTrue(restored.state() == GateState.OPEN && restored.mechanismId().equals(gate.mechanismId())
                && restored.occupied().equals(gate.occupied()), "Gate state and complete occupancy survive NBT"); h.succeed();
        });
    }
    @GameTest(template = "empty") public static void staleUuidNeverActivatesReplacement(GameTestHelper h) {
        var old = setup(h, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD); var id = old.mechanismId();
        var bound = new BoundMechanismTarget(id, h.getLevel().dimension().location().toString(), old.getBlockPos());
        old.destroyWhole(false); var next = setup(h, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD);
        var result = BindingService.activate(bound, new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true));
        h.assertTrue(result == MechanismActivationResult.INVALID && next.state() == GateState.CLOSED && !next.mechanismId().equals(id), "Old UUID does not address reused coordinates"); h.succeed();
    }
    @GameTest(template = "empty") public static void pendingActivationIsCoalescedAndConsumedOnce(GameTestHelper h) {
        var gate = setup(h, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD);
        var pending = PendingActivationSavedData.get(h.getLevel()); var id = gate.mechanismId(); var request = UUID.randomUUID();
        pending.enqueue(id, new PendingActivationSavedData.Pending(request, null));
        pending.enqueue(id, new PendingActivationSavedData.Pending(UUID.randomUUID(), null));
        BindingService.registerStatic(h.getLevel(), gate, gate.getBlockPos());
        h.assertTrue(gate.state() == GateState.OPENING, "Deferred request executes on registration");
        h.assertTrue(pending.remove(id) == null, "Deferred request consumed once");
        BindingService.registerStatic(h.getLevel(), gate, gate.getBlockPos());
        h.assertTrue(gate.state() == GateState.OPENING, "Repeated registration leaves active gate unchanged"); h.succeed();
    }
}
