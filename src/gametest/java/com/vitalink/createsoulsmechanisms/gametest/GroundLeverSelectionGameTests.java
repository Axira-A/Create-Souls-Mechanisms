package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import com.simibubi.create.foundation.block.IHaveBigOutline;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.mechanism.config.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.protocol.game.ServerboundPlayerActionPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GroundLeverSelectionGameTests {
    private static final BlockPos POS = new BlockPos(8, 6, 8);
    private record Ray(Vec3 eye, Vec3 target) { }
    private static SoulLeverBlockEntity lever(GameTestHelper h, Direction facing, float progress) {
        h.setBlock(POS, Blocks.AIR); h.setBlock(POS.below(), Blocks.STONE);
        h.setBlock(POS, CSMBlocks.SOUL_LEVER_GROUND.get().defaultBlockState().setValue(SoulLeverBlock.FACING, facing));
        var lever = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(POS));
        var tag = lever.saveWithFullMetadata(h.getLevel().registryAccess());
        tag.putBoolean("Activated", true); tag.putFloat("AnimationFrom", progress); tag.putLong("AnimationStart", h.getLevel().getGameTime());
        lever.loadWithComponents(tag, h.getLevel().registryAccess()); return lever;
    }
    private static Ray baseOverhang(SoulLeverBlockEntity lever) {
        var b = LeverSelectionGeometry.selectionBounds(lever); var p = lever.getBlockPos();
        var center = b.getCenter(); Vec3 point, direction;
        if (Math.min(b.minZ - p.getZ(), p.getZ() + 1 - b.maxZ) < -.05) {
            double z = b.minZ < p.getZ() - .05 ? (b.minZ + p.getZ()) / 2 : (b.maxZ + p.getZ() + 1) / 2;
            point = new Vec3(center.x, center.y, z); direction = new Vec3(2, 0, 0);
        } else {
            double x = b.minX < p.getX() - .05 ? (b.minX + p.getX()) / 2 : (b.maxX + p.getX() + 1) / 2;
            point = new Vec3(x, center.y, center.z); direction = new Vec3(0, 0, 2);
        }
        return new Ray(point.add(direction), point);
    }
    private static ServerPlayer player(GameTestHelper h, Ray ray) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "lever_selection"));
        player.setGameMode(GameType.CREATIVE); player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        aim(player, ray); return player;
    }
    private static void aim(ServerPlayer player, Ray ray) {
        player.setPos(ray.eye.subtract(0, player.getEyeHeight(), 0)); var delta = ray.target.subtract(ray.eye);
        player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90)); player.setYHeadRot(player.getYRot());
        player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
    }
    private static void opens(GameTestHelper h, ServerPlayer player, SoulLeverBlockEntity lever) {
        MechanismConfigService.open(player, lever.getBlockPos(), lever.mechanismId());
        h.assertTrue(MechanismConfigService.sessionId(player).isPresent(), "Shared base envelope signs a real server-verified session");
    }
    private static void attack(ServerPlayer player, BlockPos pos, ServerboundPlayerActionPacket.Action action) {
        player.gameMode.handleBlockBreakAction(pos, action, Direction.UP, player.level().getMaxBuildHeight(), 0);
    }

    @GameTest(template = "empty") public static void fourFacingStaticBaseUsesCreateOutlineExtensionBeyondOwnerCell(GameTestHelper h) {
        h.assertTrue(CSMBlocks.SOUL_LEVER_GROUND.get() instanceof IHaveBigOutline, "Use Create public extended native picker");
        h.assertTrue(!(CSMBlocks.SOUL_LEVER.get() instanceof IHaveBigOutline), "Classic block keeps its original native picker");
        for (var facing : Direction.Plane.HORIZONTAL) for (float progress : new float[]{0, .5f, 1}) {
            var lever = lever(h, facing, progress); var player = player(h, baseOverhang(lever));
            var eye = player.getEyePosition(); var end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
            var nativeRay = h.getLevel().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
            h.assertTrue(nativeRay.getType() != HitResult.Type.BLOCK || !nativeRay.getBlockPos().equals(lever.getBlockPos()),
                "Fixture ray bypasses the owner cell: " + facing);
            var direct = lever.getBlockState().getInteractionShape(h.getLevel(), lever.getBlockPos()).clip(eye, end, lever.getBlockPos());
            var selected = GroundLeverSelectionGeometry.pick(player);
            h.assertTrue(direct != null && selected != null && selected.lever() == lever && !new AABB(lever.getBlockPos()).contains(selected.location()),
                "Create interaction shape and strict picker agree on the external base strip: " + facing);
            h.assertTrue(direct.getLocation().distanceToSqr(selected.location()) < 1e-12, "Both paths use the identical base envelope");
            var address = new ConfigAddress(h.getLevel().dimension().location().toString(), lever.getBlockPos(), lever.mechanismId(), lever.getBlockPos(), selected.location());
            h.assertTrue(MechanismConfigAccess.resolve(player, address) == lever, "Configuration access accepts the shared static envelope");
            opens(h, player, lever);
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void baseAirGapsSelectButAnimatedHandleAboveBaseDoesNot(GameTestHelper h) {
        var lever = lever(h, Direction.NORTH, .5f); var origin = Vec3.atLowerCornerOf(lever.getBlockPos());
        Ray gap = null;
        for (int ix = 18; ix <= 82 && gap == null; ix++) for (int iy = 5; iy <= 39; iy++) {
            var from = origin.add(ix / 100d, iy / 100d, 2.5); var to = from.add(0, 0, -5);
            var envelope = LeverSelectionGeometry.clip(lever, from, to);
            if (envelope != null && LeverModelDefinition.GROUND.clipPrecise(Direction.NORTH, .5f, from, to, lever.getBlockPos()) == null) {
                gap = new Ray(from, envelope.getLocation()); break;
            }
        }
        h.assertTrue(gap != null, "Artwork has transparent gaps inside its static base envelope");
        var insideGap = player(h, gap); opens(h, insideGap, lever);
        var selected = GroundLeverSelectionGeometry.pick(insideGap);
        h.assertTrue(selected != null, "Base gap is intentionally selectable while physical collision remains independent");
        var shape = lever.getBlockState().getShape(h.getLevel(), lever.getBlockPos());
        var collision = lever.getBlockState().getCollisionShape(h.getLevel(), lever.getBlockPos());
        h.assertTrue(shape.toAabbs().size() == 1 && shape.bounds().maxY < .402 && collision.bounds().maxY > 1,
            "Interaction is one low base box; current moving-handle collision is retained");
        var handle = LeverModelDefinition.GROUND.preciseBoxes(Direction.NORTH, .5f).stream()
            .max(java.util.Comparator.comparingDouble(b -> b.maxY)).orElseThrow();
        var point = origin.add(handle.getCenter().x, Math.max(1.01, handle.getCenter().y), handle.getCenter().z);
        var onlyHandle = player(h, new Ray(point.add(2, 0, 0), point));
        h.assertTrue(GroundLeverSelectionGeometry.pick(onlyHandle) == null, "Raised handle alone is no longer a selection surface");
        h.succeed();
    }

    @GameTest(template = "empty") public static void baseSelectionRejectsWallsEntitiesWrongIdentityRangeAndEditPermissions(GameTestHelper h) {
        var lever = lever(h, Direction.NORTH, 1); var ray = baseOverhang(lever); opens(h, player(h, ray), lever);
        var midpoint = ray.eye.add(ray.target).scale(.5); var wall = BlockPos.containing(midpoint);
        h.assertTrue(!wall.equals(lever.getBlockPos()), "Occluding wall is outside the owner cell");
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        var blocked = player(h, ray);
        h.assertTrue(GroundLeverSelectionGeometry.pick(blocked) == null, "Wall blocks the external base");
        MechanismConfigService.open(blocked, lever.getBlockPos(), lever.mechanismId());
        h.assertTrue(MechanismConfigService.sessionId(blocked).isEmpty(), "Typed request cannot bypass wall");
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        var entity = EntityType.ARMOR_STAND.create(h.getLevel()); entity.setPos(midpoint.subtract(0, .8, 0)); h.getLevel().addFreshEntity(entity);
        h.assertTrue(GroundLeverSelectionGeometry.pick(player(h, ray)) == null, "Entity blocks the base"); entity.discard();
        var forged = player(h, ray); MechanismConfigService.open(forged, lever.getBlockPos(), UUID.randomUUID());
        h.assertTrue(MechanismConfigService.sessionId(forged).isEmpty(), "UUID remains mandatory");
        var distant = player(h, new Ray(ray.target.add(ray.eye.subtract(ray.target).scale(8)), ray.target));
        h.assertTrue(GroundLeverSelectionGeometry.pick(distant) == null, "Create extended search does not extend actual reach");
        for (var mode : java.util.List.of(GameType.SURVIVAL, GameType.ADVENTURE)) {
            var denied = player(h, ray); denied.setGameMode(mode);
            MechanismConfigService.open(denied, lever.getBlockPos(), lever.mechanismId());
            h.assertTrue(MechanismConfigService.sessionId(denied).isEmpty(), "Noncreative configuration denied");
            var before = lever.saveWithFullMetadata(h.getLevel().registryAccess());
            h.assertTrue(WrenchInteractions.tryUse(denied.getMainHandItem(), h.getLevel(), lever.getBlockPos(), denied, InteractionHand.MAIN_HAND).consumesAction(), "Rejected wrench is consumed");
            h.assertTrue(before.equals(lever.saveWithFullMetadata(h.getLevel().registryAccess())), "Wrench rejection does not activate or modify the lever");
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void protrudingBaseOccludesAnotherLeverWithoutEnteringEitherOwnerCell(GameTestHelper h) {
        var near = lever(h, Direction.NORTH, 0); var ray = baseOverhang(near);
        var rearPos = POS.offset(-2, 0, 0);
        h.setBlock(rearPos, CSMBlocks.SOUL_LEVER_GROUND.get().defaultBlockState().setValue(SoulLeverBlock.FACING, Direction.NORTH));
        var rear = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(rearPos));
        var player = player(h, ray); var end = player.getEyePosition().add(player.getLookAngle().scale(player.blockInteractionRange()));
        h.assertTrue(LeverSelectionGeometry.clip(rear, player.getEyePosition(), end) != null, "Both bases lie on the ray");
        h.assertTrue(!MechanismSelectionRay.clear(player, player.getEyePosition(), LeverSelectionGeometry.clip(rear, player.getEyePosition(), end).getLocation(), rear.getBlockPos()::equals),
            "Near external base occludes farther target even without a DDA owner-cell visit");
        MechanismConfigService.open(player, rear.getBlockPos(), rear.mechanismId());
        h.assertTrue(MechanismConfigService.sessionId(player).isEmpty(), "Request cannot choose the rear lever instead");
        opens(h, player(h, ray), near); h.succeed();
    }

    @GameTest(template = "empty") public static void groundNativeSurvivalMiningKeepsHardnessAndNormalDrop(GameTestHelper h) {
        var lever = lever(h, Direction.NORTH, 0); var player = player(h, baseOverhang(lever));
        player.setGameMode(GameType.SURVIVAL); player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.setOnGround(true);
        var state = lever.getBlockState(); float step = state.getDestroyProgress(player, h.getLevel(), lever.getBlockPos());
        h.assertTrue(state.getDestroySpeed(h.getLevel(), lever.getBlockPos()) == 3 && step > 0 && step < 1, "Existing strength three is retained");
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockEntity(lever.getBlockPos()) == lever, "START cannot instantly destroy a survival lever");
        int ticks = (int)Math.ceil(1 / step) + 2;
        for (int i = 0; i < ticks; i++) player.gameMode.tick();
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockState(lever.getBlockPos()).isAir(), "Standard START, hardness time and STOP destroy the actual owner");
        var drops = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(lever.getBlockPos()).inflate(1));
        h.assertTrue(drops.stream().filter(e -> e.getItem().is(CSMBlocks.SOUL_LEVER_GROUND.get().asItem())).mapToInt(e -> e.getItem().getCount()).sum() == 1,
            "Native survival destruction drops exactly one lever");
        h.succeed();
    }

    @GameTest(template = "empty") public static void nativeCreativeMiningHonorsSwordProtectionAndAdventureRestrictions(GameTestHelper h) {
        var lever = lever(h, Direction.NORTH, 0); var player = player(h, baseOverhang(lever));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockEntity(lever.getBlockPos()) == lever, "Creative sword cannot mine the abstract base");
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY); player.setGameMode(GameType.ADVENTURE);
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockEntity(lever.getBlockPos()) == lever, "Adventure restrictions remain native");
        player.setGameMode(GameType.CREATIVE);
        Consumer<BlockEvent.BreakEvent> protection = event -> { if (event.getPlayer() == player) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, protection);
        try {
            attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
            h.assertTrue(h.getLevel().getBlockEntity(lever.getBlockPos()) == lever, "BreakEvent cancellation remains authoritative");
        } finally { NeoForge.EVENT_BUS.unregister(protection); }
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockState(lever.getBlockPos()).isAir(), "Unprotected creative owner destruction succeeds");
        h.succeed();
    }

    @GameTest(template = "empty") public static void strictMiningRejectsOccludedAndDistantRequestsButAlwaysLetsAbortCleanUp(GameTestHelper h) {
        var lever = lever(h, Direction.NORTH, 0); var ray = baseOverhang(lever); var player = player(h, ray);
        h.assertTrue(!CommonHooks.onLeftClickBlock(player, lever.getBlockPos(), Direction.UP, ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK).isCanceled(),
            "Strict validator accepts genuine external base hit");
        var wall = BlockPos.containing(ray.eye.add(ray.target).scale(.5)); h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        for (var action : new ServerboundPlayerActionPacket.Action[]{ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK, ServerboundPlayerActionPacket.Action.STOP_DESTROY_BLOCK})
            h.assertTrue(CommonHooks.onLeftClickBlock(player, lever.getBlockPos(), Direction.UP, action).isCanceled(), "Occluded START/STOP rejected");
        h.assertTrue(CommonHooks.onClientMineHold(player, lever.getBlockPos(), Direction.UP).isCanceled(), "Occluded client hold rejected too");
        h.assertTrue(!CommonHooks.onLeftClickBlock(player, lever.getBlockPos(), Direction.UP, ServerboundPlayerActionPacket.Action.ABORT_DESTROY_BLOCK).isCanceled(),
            "ABORT still clears native mining after target becomes occluded");
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        aim(player, new Ray(ray.eye.add(ray.eye.subtract(ray.target).scale(8)), ray.target));
        attack(player, lever.getBlockPos(), ServerboundPlayerActionPacket.Action.START_DESTROY_BLOCK);
        h.assertTrue(h.getLevel().getBlockEntity(lever.getBlockPos()) == lever, "Oversized Create search cannot authorize a distant attack");
        h.succeed();
    }

    @GameTest(template = "empty") public static void classicOutlineAndCollisionRotateWithFacingAndRemainConfigurable(GameTestHelper h) {
        for (var facing : Direction.Plane.HORIZONTAL) {
            h.setBlock(POS, Blocks.AIR); h.setBlock(POS, CSMBlocks.SOUL_LEVER.get().defaultBlockState().setValue(SoulLeverBlock.FACING, facing));
            var lever = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(POS)); var state = lever.getBlockState();
            var bounds = state.getShape(h.getLevel(), lever.getBlockPos()).bounds();
            h.assertTrue(bounds.equals(LeverModelDefinition.CLASSIC.interactionBounds(facing)) && bounds.equals(state.getCollisionShape(h.getLevel(), lever.getBlockPos()).bounds()),
                "Native black, wrench gold and physical classic box share the facing transform");
            var center = LeverSelectionGeometry.selectionBounds(lever).getCenter();
            opens(h, player(h, new Ray(center.add(0, 0, 2), center)), lever);
        }
        h.succeed();
    }
}
