package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class IronGateAttackGameTests {
    private static SoulGateBlockEntity place(GameTestHelper h, GateSize size) {
        return place(h,size,GateVariant.PARK_IRON);
    }
    private static SoulGateBlockEntity place(GameTestHelper h, GateSize size,GateVariant variant) {
        var origin = h.absolutePos(new BlockPos(6, 2, 5));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), origin, GateOrientation.EAST_WEST,
            variant, size, null), "Real gate placement succeeds");
        return (SoulGateBlockEntity) h.getLevel().getBlockEntity(origin);
    }
    private static ServerPlayer player(GameTestHelper h, SoulGateBlockEntity gate) {
        var result = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "gate_attack"));
        result.setGameMode(GameType.CREATIVE);
        result.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var bounds = GateSelectionGeometry.selectionBounds(gate, 0);
        aim(result, new Vec3(bounds.getCenter().x, bounds.getCenter().y, bounds.maxZ + 2), bounds.getCenter());
        return result;
    }
    private static void aim(ServerPlayer player, Vec3 eye, Vec3 point) {
        player.setPos(eye.subtract(0, player.getEyeHeight(), 0));
        var delta = point.subtract(eye);
        player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
        player.setYHeadRot(player.getYRot());
        player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
    }
    private static boolean attack(ServerPlayer player, SoulGateBlockEntity gate) {
        return GateInteractionService.attack(player, gate.getBlockPos(), gate.mechanismId());
    }
    private static void intact(GameTestHelper h, SoulGateBlockEntity gate) {
        h.assertTrue(h.getLevel().getBlockEntity(gate.getBlockPos()) == gate && !gate.isRemoving(),
            "Rejected attack leaves the original master intact");
        for (var pos : gate.occupied()) h.assertTrue(h.getLevel().getBlockState(pos).getBlock() instanceof SoulGatePartBlock,
            "Rejected attack leaves every occupied part intact");
    }

    @GameTest(template="empty") public static void creativeRectangleAttackUsesHooksAndRemovesWholeGateWithoutDrops(GameTestHelper h) {
        for (var variant:GateVariant.values()) for (var size : GateSize.values()) for (boolean opened : new boolean[]{false, true}) {
            var gate = place(h, size,variant);
            if (opened) {
                var data = gate.saveWithFullMetadata(h.getLevel().registryAccess());
                data.putInt("GateState", GateState.OPEN.ordinal()); data.putInt("OpeningSign", 1);
                gate.loadWithComponents(data, h.getLevel().registryAccess());
            }
            var player = player(h, gate);
            var hit = GateSelectionGeometry.pick(player);
            h.assertTrue(hit != null && hit.gate() == gate, "Real server ray picks the whole current-pose rectangle");
            if (opened) h.assertTrue(!gate.occupies(BlockPos.containing(hit.location())),
                "Open rectangle attack actually hits outside the original occupied doorway");
            var clicks = new AtomicInteger(); var breaks = new AtomicInteger();
            Consumer<PlayerInteractEvent.LeftClickBlock> click = event -> {
                if (event.getEntity() == player) { h.assertTrue(event.getPos().equals(gate.getBlockPos()), "Click anchor is Master"); clicks.incrementAndGet(); }
            };
            Consumer<BlockEvent.BreakEvent> breaking = event -> {
                if (event.getPlayer() == player) { h.assertTrue(event.getPos().equals(gate.getBlockPos()), "BreakEvent anchor is Master"); breaks.incrementAndGet(); }
            };
            NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.LeftClickBlock.class, click);
            NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, breaking);
            try { h.assertTrue(attack(player, gate), "Creative attack succeeds through gameMode.destroyBlock"); }
            finally { NeoForge.EVENT_BUS.unregister(click); NeoForge.EVENT_BUS.unregister(breaking); }
            for (var pos : gate.occupied()) h.assertTrue(h.getLevel().getBlockState(pos).isAir(), "Whole original Occupied clears");
            h.assertTrue(clicks.get() == 1 && breaks.get() == 1, "Exactly one normal click and BreakEvent fired");
            h.assertTrue(!attack(player, gate), "Duplicate request cannot destroy again");
            h.assertTrue(h.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(gate.getBlockPos()).inflate(10)).isEmpty(),
                "Creative demolition preserves the existing zero-drop behavior");
        }
        h.succeed();
    }

    @GameTest(template="empty") public static void clickEventUsesActualObliqueEntryAndInsideExitSurfaceNormals(GameTestHelper h) {
        var gate = place(h, GateSize.LARGE);
        var bounds = GateSelectionGeometry.selectionBounds(gate, 0);
        var center = bounds.getCenter();
        var point = new Vec3(center.x, center.y, bounds.maxZ);
        for (boolean inside : new boolean[]{false, true}) {
            var player = player(h, gate);
            var eye = inside ? center : point.add(2, 0, .75);
            aim(player, eye, inside ? point.add(0, 0, 1) : point.subtract(2, 0, .75));
            var hit = GateSelectionGeometry.pickIron(player);
            h.assertTrue(hit != null && hit.gate() == gate && Math.abs(hit.location().z - bounds.maxZ) < 1e-7,
                "Fixture actually hits SOUTH envelope face: inside=" + inside);
            if (!inside) h.assertTrue(Math.abs(eye.x - hit.location().x) > Math.abs(eye.z - hit.location().z),
                "Oblique entry has dominant X view component but strikes the Z face");
            var clicks = new AtomicInteger();
            Consumer<PlayerInteractEvent.LeftClickBlock> listener = event -> {
                if (event.getEntity() != player) return;
                h.assertTrue(event.getPos().equals(gate.getBlockPos()) && event.getFace() == Direction.SOUTH,
                    "Actual LeftClickBlock keeps Master anchor and the true outward SOUTH normal: inside=" + inside);
                clicks.incrementAndGet(); event.setCanceled(true);
            };
            NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.LeftClickBlock.class, listener);
            try { h.assertTrue(!attack(player, gate), "Observed real click remains cancellable"); }
            finally { NeoForge.EVENT_BUS.unregister(listener); }
            h.assertTrue(clicks.get() == 1, "Exactly one event observed for each real ray");
            intact(h, gate);
        }
        gate.destroyWhole(false); h.succeed();
    }

    @GameTest(template="empty") public static void survivalAdventureSpectatorAndCreativeSwordCannotUseAttackPacket(GameTestHelper h) {
        var gate = place(h, GateSize.LARGE);
        for (var mode : new GameType[]{GameType.SURVIVAL, GameType.ADVENTURE, GameType.SPECTATOR}) {
            var player = player(h, gate); player.setGameMode(mode);
            h.assertTrue(!attack(player, gate), "Non-creative packet rejected: " + mode); intact(h, gate);
        }
        var sword = player(h, gate); sword.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        h.assertTrue(!attack(sword, gate), "Creative sword still cannot attack blocks"); intact(h, gate);
        h.assertTrue(h.getLevel().getBlockState(gate.getBlockPos()).getDestroySpeed(h.getLevel(), gate.getBlockPos()) == -1,
            "Existing unbreakable survival hardness remains unchanged");
        gate.destroyWhole(false); h.succeed();
    }

    @GameTest(template="empty") public static void cancelledLeftClickAndBreakEventPreserveEveryPart(GameTestHelper h) {
        var gate = place(h, GateSize.LARGE);
        var first = player(h, gate); var clicks = new AtomicInteger(); var breaks = new AtomicInteger();
        Consumer<PlayerInteractEvent.LeftClickBlock> click = event -> {
            if (event.getEntity() == first) { clicks.incrementAndGet(); event.setCanceled(true); }
        };
        NeoForge.EVENT_BUS.addListener(PlayerInteractEvent.LeftClickBlock.class, click);
        try { h.assertTrue(!attack(first, gate), "Left-click cancellation rejects attack"); }
        finally { NeoForge.EVENT_BUS.unregister(click); }
        intact(h, gate);
        var second = player(h, gate);
        Consumer<BlockEvent.BreakEvent> breaking = event -> {
            if (event.getPlayer() == second) { breaks.incrementAndGet(); event.setCanceled(true); }
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, breaking);
        try { h.assertTrue(!attack(second, gate), "BreakEvent cancellation rejects attack"); }
        finally { NeoForge.EVENT_BUS.unregister(breaking); }
        h.assertTrue(clicks.get() == 1 && breaks.get() == 1, "Both actual framework cancellation hooks ran");
        intact(h, gate); gate.destroyWhole(false); h.succeed();
    }

    @GameTest(template="empty") public static void wallEntityRangeLookAndIdentityRejectForgedAttacks(GameTestHelper h) {
        var gate = place(h, GateSize.LARGE); var player = player(h, gate);
        var bounds = GateSelectionGeometry.selectionBounds(gate, 0);
        var wall = BlockPos.containing(player.getEyePosition().add(0, 0, -1));
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        h.assertTrue(!attack(player, gate), "Wall blocks rectangle attack"); intact(h, gate);
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        player = player(h, gate);
        var stand = EntityType.ARMOR_STAND.create(h.getLevel());
        stand.setPos(player.getEyePosition().add(0, -.8, -1)); h.getLevel().addFreshEntity(stand);
        h.assertTrue(!attack(player, gate), "Pickable entity blocks rectangle attack"); stand.discard(); intact(h, gate);
        player = player(h, gate); aim(player, new Vec3(bounds.getCenter().x, bounds.getCenter().y, bounds.maxZ + 8), bounds.getCenter());
        h.assertTrue(!attack(player, gate), "Actual block interaction range is enforced");
        player = player(h, gate); aim(player, player.getEyePosition(), player.getEyePosition().add(0, 0, 1));
        h.assertTrue(!attack(player, gate), "Looking away cannot claim a client hit");
        player = player(h, gate);
        h.assertTrue(!GateInteractionService.attack(player, gate.getBlockPos(), UUID.randomUUID()), "Forged UUID rejected");
        player = player(h, gate);
        h.assertTrue(!GateInteractionService.attack(player, gate.getBlockPos().offset(100000, 0, 100000), gate.mechanismId()), "Unloaded requested master rejected");
        intact(h, gate); gate.destroyWhole(false); h.succeed();
    }

    @GameTest(template="empty") public static void aValidFartherGateUuidCannotSkipTheNearestIronRectangle(GameTestHelper h) {
        var far = place(h, GateSize.SMALL);
        var nearPos = far.getBlockPos().south(2);
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), nearPos, GateOrientation.EAST_WEST,
            GateVariant.PARK_IRON, GateSize.SMALL, null), "Second separate doorway fits in front of first");
        var near = (SoulGateBlockEntity) h.getLevel().getBlockEntity(nearPos);
        var player = player(h, near);
        var farIntersection = GateSelectionGeometry.intersect(far, player.getEyePosition(),
            player.getEyePosition().add(player.getLookAngle().scale(player.blockInteractionRange())));
        h.assertTrue(farIntersection.isPresent(), "Both gate rectangles are genuinely within this ray and reach");
        h.assertTrue(GateSelectionGeometry.pickIron(player).gate() == near, "Server resolves nearest gate identity");
        h.assertTrue(!attack(player, far), "Correct UUID of farther target cannot skip nearer gate");
        intact(h, far); intact(h, near);
        h.assertTrue(attack(player(h, near), near), "Nearest gate can be removed normally");
        h.assertTrue(attack(player(h, far), far), "Far gate becomes available after foreground gate is gone");
        h.succeed();
    }

    @GameTest(template="empty") public static void staleUuidCannotAttackReplacementAndFailedRequestsExpireAfterFiveTicks(GameTestHelper h) {
        var old = place(h, GateSize.SMALL); var previousId = old.mechanismId(); old.destroyWhole(false);
        var gate = place(h, GateSize.SMALL); var player = player(h, gate);
        h.assertTrue(!GateInteractionService.attack(player, gate.getBlockPos(), previousId), "Stale UUID cannot attack replacement at same position");
        intact(h, gate);
        h.assertTrue(!attack(player, gate), "A burst cannot bypass five-tick rate limit with corrected UUID");
        h.startSequence().thenExecuteAfter(5, () -> {
            h.assertTrue(attack(player, gate), "Rejected request expires: valid request works five ticks later");
            for (var pos : gate.occupied()) h.assertTrue(h.getLevel().getBlockState(pos).isAir(), "Replacement only removes after current UUID acceptance");
        }).thenSucceed();
    }

    @GameTest(template="empty", timeoutTicks=800) public static void unloadedOccupiedChunkRejectsAttackWithoutLoadingIt(GameTestHelper h) {
        var level = h.getLevel(); var source = level.getChunkSource();
        int x = (h.absolutePos(BlockPos.ZERO).getX() >> 4) + 2048;
        int z = (h.absolutePos(BlockPos.ZERO).getZ() >> 4) + 2048;
        var origin = new BlockPos(x * 16 + 15, 80, z * 16 + 8);
        source.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
        source.getChunk(x + 1, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
        h.assertTrue(SoulGatePlacement.place(level, origin, GateOrientation.EAST_WEST, GateVariant.PARK_IRON, GateSize.LARGE, null),
            "Cross-chunk attack fixture is genuinely placed");
        var old = (SoulGateBlockEntity) level.getBlockEntity(origin); var id = old.mechanismId();
        source.save(true);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(source.getChunkNow(x, z) == null && source.getChunkNow(x + 1, z) == null,
            "Both remote fixture chunks really unload")).thenExecute(() -> {
            source.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
            var gate = (SoulGateBlockEntity) source.getChunkNow(x, z).getBlockEntity(origin);
            h.assertTrue(gate != null && gate != old && gate.mechanismId().equals(id), "Original master identity reloads from disk");
            h.assertTrue(source.getChunkNow(x + 1, z) == null, "Part chunk remains unloaded before attack");
            h.assertTrue(!attack(player(h, gate), gate), "No partial teardown when any original occupied chunk is unloaded");
            h.assertTrue(source.getChunkNow(x + 1, z) == null && source.getChunkNow(x, z).getBlockEntity(origin) == gate,
                "Attack neither loads remote part chunk nor deletes master");
            source.getChunk(x + 1, z, net.minecraft.world.level.chunk.status.ChunkStatus.FULL, true);
            h.assertTrue(attack(player(h, gate), gate), "Loaded original complete gate can now be removed through normal hooks");
            for (var pos : gate.occupied()) h.assertTrue(level.getBlockState(pos).isAir(), "Cross-chunk complete teardown leaves no original parts");
        }).thenSucceed();
    }
}
