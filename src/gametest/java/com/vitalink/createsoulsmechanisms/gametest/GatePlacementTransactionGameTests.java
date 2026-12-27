package com.vitalink.createsoulsmechanisms.gametest;

import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.MechanismIndexSavedData;
import com.vitalink.createsoulsmechanisms.registry.CSMItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

/** Exercises ItemStack's actual NeoForge snapshot transaction, not Item.useOn directly. */
@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GatePlacementTransactionGameTests {
    @GameTest(template = "empty") public static void acceptedRealItemUseCommitsAllFourModelsOnce(GameTestHelper h) {
        exercise(h, false);
        h.succeed();
    }
    @GameTest(template = "empty") public static void cancelledMultiPlaceRestoresAllFourModelsWithoutDrops(GameTestHelper h) {
        exercise(h, true);
        h.succeed();
    }
    private static void exercise(GameTestHelper h, boolean cancel) {
        var level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(3, 2, 3));
        BlockPos support = origin.below();
        level.setBlockAndUpdate(support, Blocks.STONE.defaultBlockState());
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "gate_transaction"));
        player.setGameMode(GameType.SURVIVAL);
        player.setYRot(0);
        player.setPos(Vec3.atCenterOf(origin).add(0, 0, -2));
        for (var item : new SoulGateItem[]{CSMItems.CHURCH_WOOD_GATE.get(), CSMItems.PARK_IRON_GATE.get(),
            CSMItems.CHURCH_WOOD_GATE_SMALL.get(), CSMItems.PARK_IRON_GATE_SMALL.get()}) {
            var cells = GateOrientation.EAST_WEST.occupied(origin, item.size());
            // Include real replaceable non-air originals, so rollback must restore
            // their block states rather than merely remove the newly placed gate.
            level.setBlock(origin.east(), Blocks.WATER.defaultBlockState(), 2 | 16);
            var originals = new LinkedHashMap<BlockPos, BlockState>();
            for (var pos : cells) originals.put(pos, level.getBlockState(pos));
            var stack = new ItemStack(item, 3);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            var eventCount = new AtomicInteger();
            var capturedId = new AtomicReference<UUID>();
            Consumer<BlockEvent.EntityMultiPlaceEvent> listener = event -> {
                if (event.getEntity() != player || event.getLevel() != level || !event.getPos().equals(origin)) return;
                eventCount.incrementAndGet();
                h.assertTrue(!level.captureBlockSnapshots && !level.restoringBlockSnapshots, "Placement event is between capture and commit/rollback");
                h.assertTrue(event.getReplacedBlockSnapshots().size() == cells.size(), "All gate cells participate in the real multi-place transaction");
                h.assertTrue(stack.getCount() == 3, "NeoForge exposes the original hand count to placement listeners");
                var candidate = level.getBlockEntity(origin);
                h.assertTrue(candidate instanceof SoulGateBlockEntity, "Placement event sees the prepared master");
                capturedId.set(((SoulGateBlockEntity) candidate).mechanismId());
                if (cancel) event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(BlockEvent.EntityMultiPlaceEvent.class, listener);
            InteractionResult result;
            try {
                var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, .5, 0), Direction.UP, support, false);
                result = stack.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            } finally {
                NeoForge.EVENT_BUS.unregister(listener);
            }
            h.assertTrue(eventCount.get() == 1 && capturedId.get() != null, "Exactly one genuine multi-place event fired");
            var index = MechanismIndexSavedData.get(level);
            AABB region = new AABB(origin).expandTowards(item.size().width(), item.size().height(), 0).inflate(1);
            if (cancel) {
                h.assertTrue(result == InteractionResult.FAIL && stack.getCount() == 3 && stack.is(item), "Cancelled placement preserves the complete original hand stack");
                for (var entry : originals.entrySet()) {
                    h.assertTrue(level.getBlockState(entry.getKey()).equals(entry.getValue()), "Cancelled placement restores every original block state");
                    h.assertTrue(level.getBlockEntity(entry.getKey()) == null, "Cancelled placement leaves no master or ghost BE");
                }
                h.assertTrue(!index.contains(capturedId.get()), "Rollback removes the prepared mechanism UUID without relying on lazy resolution");
            } else {
                h.assertTrue(result.consumesAction() && stack.getCount() == 2, "Accepted transaction consumes exactly one gate item");
                var gate = (SoulGateBlockEntity) level.getBlockEntity(origin);
                h.assertTrue(gate != null && gate.size() == item.size() && gate.variant() == item.variant()
                    && gate.occupied().equals(cells), "Committed model and complete physical occupancy match the item");
                h.assertTrue(cells.stream().filter(pos -> level.getBlockEntity(pos) != null).count() == 1, "Committed transaction has exactly one BE");
                for (var pos : cells) h.assertTrue(SoulGateLocator.find(level, pos) == gate, "Every committed part resolves the same master");
                h.assertTrue(index.contains(capturedId.get()) && index.resolve(level, capturedId.get()) == gate, "Accepted UUID resolves to the committed master");
                h.assertTrue(gate.destroyWhole(false), "Clean up the accepted structure without drops");
                h.assertTrue(!index.contains(capturedId.get()), "Accepted structure cleanup also clears its index");
            }
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, region).isEmpty(), "Neither commit nor rollback creates gate item entities");
            h.assertTrue(!level.captureBlockSnapshots && !level.restoringBlockSnapshots && level.capturedBlockSnapshots.isEmpty(), "Snapshot flags and capture list are clean after item use");
            for (var pos : cells) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        }
    }
}
