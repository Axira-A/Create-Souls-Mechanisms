package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.mechanism.config.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WrenchConfigurationGameTests {
    private static final BlockPos ORIGIN = new BlockPos(6, 2, 6);
    private static ServerPlayer player(GameTestHelper h) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "wrench_test"));
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        return player;
    }
    private static SoulGateBlockEntity gate(GameTestHelper h, GateVariant variant, GateSize size, GateOrientation orientation) {
        var pos = h.absolutePos(ORIGIN);
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, orientation, variant, size, null), "Gate placement succeeds");
        return (SoulGateBlockEntity)h.getLevel().getBlockEntity(pos);
    }
    private static void pose(GameTestHelper h, SoulGateBlockEntity gate, boolean open, int sign) {
        var tag = gate.saveWithFullMetadata(h.getLevel().registryAccess());
        tag.putInt("GateState", (open ? GateState.OPEN : GateState.CLOSED).ordinal());
        tag.putInt("OpeningSign", sign);
        gate.loadWithComponents(tag, h.getLevel().registryAccess());
    }
    private static void aim(ServerPlayer player, Vec3 eye, Vec3 point) {
        player.setPos(eye.subtract(0, player.getEyeHeight(), 0));
        Vec3 delta = point.subtract(eye);
        player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
        player.setYHeadRot(player.getYRot());
        player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z))));
    }
    private static ConfigAddress address(SoulGateBlockEntity gate, Vec3 point) {
        return new ConfigAddress(gate.getLevel().dimension().location().toString(), gate.getBlockPos(), gate.mechanismId(), BlockPos.containing(point), point);
    }

    @GameTest(template = "empty") public static void realPlayerValueBoxHandlerCannotConsumeImmediateWrenchConfiguration(GameTestHelper h) {
        // A normal ServerPlayer, deliberately not FakePlayer: Create otherwise takes its
        // special short-interact branch and would mask the real hold-to-edit interception.
        var player = new ServerPlayer(h.getLevel().getServer(), h.getLevel(), new GameProfile(UUID.randomUUID(), "real_wrench_test"),
            net.minecraft.server.level.ClientInformation.createDefault());
        // Only network output uses the harness's inert connection; the interacting entity
        // and every event retain the actual ServerPlayer runtime class.
        player.connection = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "packet_sink")).connection;
        player.setGameMode(GameType.CREATIVE);
        h.assertTrue(!(player instanceof net.neoforged.neoforge.common.util.FakePlayer), "Exercise Create's actual-player branch");
        var local = new BlockPos(2, 2, 2); var pos = h.absolutePos(local);
        for (var block : java.util.List.of(CSMBlocks.SOUL_LEVER.get(), CSMBlocks.SOUL_LEVER_GROUND.get())) {
            h.setBlock(local, Blocks.AIR); h.setBlock(local, block);
            var lever = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(pos);
            for (var hand : InteractionHand.values()) {
                player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
                player.setItemInHand(hand, AllItems.WRENCH.asStack());
                var behaviour = (com.vitalink.createsoulsmechanisms.mechanism.api.CreativeScrollValueBehaviour)lever.getAllBehaviours().stream()
                    .filter(b -> b instanceof com.vitalink.createsoulsmechanisms.mechanism.api.CreativeScrollValueBehaviour).findFirst().orElseThrow();
                h.assertTrue(!behaviour.isActive(), "The retired Create value box and native input are inactive");
                h.assertTrue(behaviour.netId() == 0, "Legacy behaviour ID remains stable");
                var originalValue = new net.minecraft.nbt.CompoundTag();
                behaviour.write(originalValue, h.getLevel().registryAccess(), false);
                var changedValue = originalValue.copy(); changedValue.putInt("Config_lever_state", 1);
                behaviour.read(changedValue, h.getLevel().registryAccess(), false);
                var roundTrip = new net.minecraft.nbt.CompoundTag();
                behaviour.write(roundTrip, h.getLevel().registryAccess(), false);
                h.assertTrue(roundTrip.getInt("Config_lever_state") == 1, "Inactive UI retains its existing Config_* persistence");
                behaviour.read(originalValue, h.getLevel().registryAccess(), false);
                var beforeNative = lever.saveWithFullMetadata(h.getLevel().registryAccess());
                behaviour.setValueSettings(player, new com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour.ValueSettings(0, 1), false);
                h.assertTrue(beforeNative.equals(lever.saveWithFullMetadata(h.getLevel().registryAccess())),
                    "Legacy UUID-less settings still cannot change lever state");
                var slot = (com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform.Sided)behaviour.getSlotPositioning();
                slot.fromSide(Direction.SOUTH);
                var icon = slot.getLocalOffset(h.getLevel(), pos, lever.getBlockState()).add(Vec3.atLowerCornerOf(pos));
                h.assertTrue(behaviour.testHit(icon), "Test deliberately hits the former Create value icon");
                var iconHit = new BlockHitResult(icon, Direction.SOUTH, pos, false);
                var event = new net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock(player, hand, pos, iconHit);
                com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsInputHandler.onBlockActivated(event);
                h.assertTrue(!event.isCanceled(), "Real Create handler leaves either-hand wrench for the block configuration path");
                var box = lever.getBlockState().getShape(h.getLevel(), pos, net.minecraft.world.phys.shapes.CollisionContext.of(player)).toAabbs().getFirst();
                var target = box.getCenter().add(Vec3.atLowerCornerOf(pos));
                aim(player, target.add(0, 1, 2), target);
                var actualHit = h.getLevel().clip(new net.minecraft.world.level.ClipContext(player.getEyePosition(),
                    player.getEyePosition().add(player.getViewVector(1).scale(player.blockInteractionRange())),
                    net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
                h.assertTrue(actualHit.getBlockPos().equals(pos), "Actual ray reaches the selected lever variant");
                var oldSession = MechanismConfigService.sessionId(player);
                var result = player.gameMode.useItemOn(player, h.getLevel(), player.getItemInHand(hand), hand, actualHit);
                h.assertTrue(result.consumesAction() && MechanismConfigService.sessionId(player).isPresent()
                    && !MechanismConfigService.sessionId(player).equals(oldSession) && !lever.isActivated(),
                    "Normal actual-player use issues a fresh configuration session without pulling either lever");
            }
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void visibleLeavesAreSelectableForEverySizeMaterialOrientationAndOpeningSide(GameTestHelper h) {
        var player = player(h);
        for (var variant : GateVariant.values()) for (var size : GateSize.values()) for (var orientation : GateOrientation.values())
            for (boolean open : new boolean[]{false, true}) for (int sign : new int[]{-1, 1}) {
                var gate = gate(h, variant, size, orientation);
                pose(h, gate, open, sign);
                boolean outsideOriginalCells = false;
                for (int side : new int[]{-1, 1}) {
                    var visibleBounds = GateSelectionGeometry.leafBox(variant, size, side);
                    var local = variant == GateVariant.PARK_IRON
                        ? new Vec3(side * 1.4245774647887322, 4.642034640274077, .11619718309859155).scale(size.modelScale())
                        : new Vec3(side * size.width() / 4.0, visibleBounds.maxY - .5 * size.modelScale(), 0);
                    var target = GateSelectionGeometry.fromLeaf(gate, side, local);
                    var normal = GateSelectionGeometry.fromLeaf(gate, side, local.add(0, 0, 1)).subtract(target);
                    // The harness encloses its 16x16 room with barrier blocks. Three blocks
                    // from the large diagonal leaf puts the eye outside that wall, so use
                    // an unobstructed two-block ray while retaining the high-part reach test.
                    var eye = target.add(normal.scale(2));
                    h.assertTrue(new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(h.absolutePos(BlockPos.ZERO)),
                        Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(16, 24, 16)))).contains(eye),
                        "Selection fixture eye stays inside the GameTest barrier room");
                    aim(player, eye, target);
                    var hit = GateSelectionGeometry.pick(player);
                    h.assertTrue(hit != null && hit.gate() == gate, "Visible upper leaf resolves master: " + variant + "/" + size + "/" + orientation
                        + ", open=" + open + ", sign=" + sign + ", leaf=" + side + ", eye=" + player.getEyePosition() + ", view=" + player.getLookAngle()
                        + ", intersection=" + GateSelectionGeometry.intersect(gate, player.getEyePosition(), player.getEyePosition().add(player.getLookAngle().scale(player.blockInteractionRange())))
                        + ", picked=" + (hit == null ? "none" : hit.gate().getBlockPos()));
                    h.assertTrue(GateSelectionGeometry.toLeaf(gate, side, target).distanceTo(local) < 1e-6, "Selection uses the renderer's inverse hinge transform");
                    h.assertTrue(MechanismConfigAccess.resolve(player, address(gate, hit.location())) == gate, "Top hit authorization is based on actual geometry, not master distance");
                    outsideOriginalCells |= !gate.occupies(hit.interactionPos());
                    if (open && variant == GateVariant.PARK_IRON) {
                        // Independent opaque center upright: original UUID 21d14ded...,
                        // from=(1,.25,-1.75), to=(2.75,64.125,1.75), unrotated.
                        // The upper alpha landmark above is nearer the hinge and can remain
                        // inside a small diagonal gate's deliberately retained occupancy.
                        var inner = new Vec3(side * .15845070422535212, 2.535211267605634, .14788732394366197).scale(size.modelScale());
                        var innerTarget = GateSelectionGeometry.fromLeaf(gate, side, inner);
                        var innerNormal = GateSelectionGeometry.fromLeaf(gate, side, inner.add(0, 0, 1)).subtract(innerTarget);
                        var room = new net.minecraft.world.phys.AABB(Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(1, 0, 1))),
                            Vec3.atLowerCornerOf(h.absolutePos(new BlockPos(15, 24, 15))));
                        var innerEye = innerTarget.add(innerNormal.scale(.75));
                        if (!room.contains(innerEye)) innerEye = innerTarget.subtract(innerNormal.scale(.75));
                        h.assertTrue(room.contains(innerEye),
                            "Inner-upright fixture eye stays beyond the solid barrier walls: " + size + "/" + orientation + "/sign=" + sign + "/leaf=" + side);
                        aim(player, innerEye, innerTarget);
                        var innerHit = GateSelectionGeometry.pick(player);
                        h.assertTrue(innerHit != null && innerHit.gate() == gate,
                            "Opaque inner upright outside original doorway remains selectable: " + size + "/" + orientation + "/sign=" + sign + "/leaf=" + side);
                        h.assertTrue(MechanismConfigAccess.resolve(player, address(gate, innerHit.location())) == gate,
                            "Opened inner upright outside original cells remains authorized by actual geometry");
                        outsideOriginalCells |= !gate.occupies(innerHit.interactionPos());
                    }
                }
                if (open) h.assertTrue(outsideOriginalCells, "Open leaves can be selected outside closed occupancy, including diagonal raster overlap: "
                    + variant + "/" + size + "/" + orientation + "/sign=" + sign);
                h.assertTrue(gate.destroyWhole(false), "Remove test gate without drops");
            }
        h.succeed();
    }

    @GameTest(template = "empty") public static void ironTopAirCannotSignSessionsButVisibleLeavesAndLegacyHandUseRemainValid(GameTestHelper h) {
        for (var size : GateSize.values()) for (var orientation : GateOrientation.values()) {
            var gate = gate(h, GateVariant.PARK_IRON, size, orientation);
            var player = player(h);
            double scale = size.modelScale();
            var localAir = new Vec3(1.5 * scale, 7.7 * scale, 0);
            var air = GateSelectionGeometry.fromLeaf(gate, 1, localAir);
            var normal = GateSelectionGeometry.fromLeaf(gate, 1, localAir.add(0, 0, 1)).subtract(air);
            aim(player, air.add(normal.scale(2)), air);
            h.assertTrue(GateSelectionGeometry.pick(player) == null, "The shorter iron leaf has no visual hit in its occupied top air");
            var eye = player.getEyePosition();
            var vanilla = h.getLevel().clip(new net.minecraft.world.level.ClipContext(eye,
                eye.add(player.getLookAngle().scale(player.blockInteractionRange())),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            h.assertTrue(vanilla.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !gate.occupies(vanilla.getBlockPos()),
                "Reserved top cells have no vanilla selection air wall after the profile migration");
            MechanismConfigService.open(player, gate.getBlockPos(), gate.mechanismId());
            h.assertTrue(MechanismConfigService.sessionId(player).isEmpty(), "Typed requests cannot sign a session from top air");
            h.assertTrue(MechanismConfigAccess.resolve(player, new ConfigAddress(h.getLevel().dimension().location().toString(),
                gate.getBlockPos(), gate.mechanismId(), BlockPos.containing(air), air)) == null,
                "Closed occupancy cannot bypass a configuration address's visible geometry check");
            var visible = GateSelectionGeometry.fromLeaf(gate, 1,
                new Vec3(1.4245774647887322, 4.642034640274077, .11619718309859155).scale(scale));
            aim(player, visible.add(normal.scale(2)), visible);
            eye = player.getEyePosition();
            vanilla = h.getLevel().clip(new net.minecraft.world.level.ClipContext(eye,
                eye.add(player.getLookAngle().scale(player.blockInteractionRange())),
                net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            h.assertTrue(vanilla.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && gate.occupies(vanilla.getBlockPos()),
                "Ordinary hand fixture hits the actual opaque arch rather than empty reserved cells");
            player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.gameMode.useItemOn(player, h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, vanilla);
            h.assertTrue(gate.state() == GateState.OPENING, "Ordinary hand interaction with visible gate geometry remains valid");
            player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
            for (var state : new GateState[]{GateState.CLOSED, GateState.OPENING, GateState.OPEN}) for (int sign : new int[]{-1, 1}) {
                var tag = gate.saveWithFullMetadata(h.getLevel().registryAccess());
                tag.putInt("GateState", state.ordinal()); tag.putInt("OpeningSign", sign);
                tag.putLong("StartedAt", h.getLevel().getGameTime() - 30);
                gate.loadWithComponents(tag, h.getLevel().registryAccess());
                for (int side : new int[]{-1, 1}) {
                    var local = new Vec3(side * 1.4245774647887322, 4.642034640274077, .11619718309859155).scale(scale);
                    var target = GateSelectionGeometry.fromLeaf(gate, side, local);
                    var viewNormal = GateSelectionGeometry.fromLeaf(gate, side, local.add(0, 0, 1)).subtract(target);
                    aim(player, target.add(viewNormal.scale(2)), target);
                    var previous = MechanismConfigService.sessionId(player);
                    MechanismConfigService.open(player, gate.getBlockPos(), gate.mechanismId());
                    h.assertTrue(MechanismConfigService.sessionId(player).isPresent() && !MechanismConfigService.sessionId(player).equals(previous)
                        && gate.state() == state, "Actual visible closed, intermediate and open leaves still sign fresh sessions without activation");
                }
            }
            h.assertTrue(gate.destroyWhole(false), "Remove gate between geometry fixtures");
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void gateWrenchNeverOpensRotatesOrRemovesAndRejectsNoncreative(GameTestHelper h) {
        var gate = gate(h, GateVariant.CHURCH_WOOD, GateSize.LARGE, GateOrientation.EAST_WEST);
        var player = player(h);
        var part = gate.getBlockPos().offset(4, 7, 0);
        var hitPoint = Vec3.atCenterOf(part).add(0, 0, .5);
        aim(player, hitPoint.add(0, 0, 2), hitPoint);
        var hit = new BlockHitResult(hitPoint, Direction.SOUTH, part, false);
        var initial = gate.saveWithFullMetadata(h.getLevel().registryAccess());
        for (var mode : new GameType[]{GameType.CREATIVE, GameType.SURVIVAL, GameType.ADVENTURE}) {
            player.setGameMode(mode);
            var result = player.gameMode.useItemOn(player, h.getLevel(), player.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            h.assertTrue(result.consumesAction(), "Wrench success/rejection consumes the chain");
            h.assertTrue(gate.state() == GateState.CLOSED && gate.orientation() == GateOrientation.EAST_WEST, "Wrench does not open or rotate a gate");
            var block = (SoulGatePartBlock)h.getLevel().getBlockState(part).getBlock();
            block.onSneakWrenched(h.getLevel().getBlockState(part), new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
            h.assertTrue(!gate.isRemoved() && gate.occupies(part), "Wrench callback never inherits Create's pickup");
        }
        h.assertTrue(gate.mechanismId().equals(initial.getUUID("MechanismId")), "Wrench interaction preserves identity");
        h.assertTrue(player.getMainHandItem().is(Tags.Items.TOOLS_WRENCH), "Actual Create wrench participates in the audited common tag");
        h.succeed();
    }

    @GameTest(template = "empty") public static void gateConfigurationRejectsStaleRevisionUuidAndChangedPermissions(GameTestHelper h) {
        var gate = gate(h, GateVariant.PARK_IRON, GateSize.LARGE, GateOrientation.EAST_WEST);
        var player = player(h);
        var point = GateSelectionGeometry.fromLeaf(gate, 1,
            new Vec3(1.4245774647887322, 4.642034640274077, .11619718309859155));
        aim(player, point.add(0, 0, 2), point);
        var valid = address(gate, point);
        long revision = gate.configRevision();
        h.assertTrue(gate.configureAt(GateAllowedSide.B, false, player, valid.interactionPos(), point, revision), "Top-part administrator can save without approaching master");
        h.assertTrue(!gate.configureAt(GateAllowedSide.A, false, player, valid.interactionPos(), point, revision), "Other administrator's stale revision cannot overwrite");
        h.assertTrue(gate.allowedSide() == GateAllowedSide.B && gate.state() == GateState.CLOSED, "Rejected update does not change settings or activate");
        var stale = new ConfigAddress(valid.dimension(), valid.masterPos(), UUID.randomUUID(), valid.interactionPos(), point);
        h.assertTrue(MechanismConfigAccess.resolve(player, stale) == null, "Wrong UUID rejected");
        var dimension = new ConfigAddress("minecraft:the_nether", valid.masterPos(), valid.mechanismId(), valid.interactionPos(), point);
        h.assertTrue(MechanismConfigAccess.resolve(player, dimension) == null, "Wrong dimension rejected");
        player.setGameMode(GameType.ADVENTURE);
        h.assertTrue(MechanismConfigAccess.resolve(player, valid) == null, "Permission change invalidates existing address");
        player.setGameMode(GameType.CREATIVE); player.setPos(point.add(20, 0, 0));
        h.assertTrue(MechanismConfigAccess.resolve(player, valid) == null, "Leaving actual hit reach invalidates address");
        var saved = gate.saveWithFullMetadata(h.getLevel().registryAccess());
        var restored = new SoulGateBlockEntity(gate.getBlockPos(), gate.getBlockState());
        restored.loadWithComponents(saved, h.getLevel().registryAccess());
        h.assertTrue(restored.configRevision() == gate.configRevision(), "Revision persists through reload");
        h.succeed();
    }

    @GameTest(template = "empty") public static void visibleGateSelectionDoesNotPassThroughWalls(GameTestHelper h) {
        var gate = gate(h, GateVariant.CHURCH_WOOD, GateSize.SMALL, GateOrientation.EAST_WEST);
        var player = player(h);
        pose(h, gate, true, -1);
        var envelope = GateSelectionGeometry.selectionBounds(gate, 0);
        var point = new Vec3(envelope.getCenter().x, envelope.getCenter().y, envelope.maxZ);
        var eye = point.add(0, 0, 3); aim(player, eye, point);
        h.assertTrue(!envelope.contains(eye), "Obstruction fixture starts outside the whole open-gate envelope");
        h.assertTrue(GateSelectionGeometry.pick(player) != null, "Open gate is visible before obstruction");
        BlockPos wall = BlockPos.containing(eye.add(point).scale(.5));
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        h.assertTrue(GateSelectionGeometry.pick(player) == null, "Wall occludes the same visible leaf");
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(h.getLevel());
        stand.setPos(eye.add(point).scale(.5).subtract(0, .8, 0));
        h.getLevel().addFreshEntity(stand);
        h.assertTrue(GateSelectionGeometry.pick(player) == null, "Pickable entity also occludes the leaf");
        stand.discard();
        aim(player, eye, eye.add(0, 1, 0));
        h.assertTrue(GateSelectionGeometry.pick(player) == null, "Looking away cannot forge a gate hit");
        h.succeed();
    }

    @GameTest(template = "empty") public static void offhandWrenchCannotFallThroughToLeverActivation(GameTestHelper h) {
        var local = new BlockPos(2, 2, 2); h.setBlock(local, CSMBlocks.SOUL_LEVER.get());
        var pos = h.absolutePos(local);
        var lever = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(pos);
        var player = player(h); player.setGameMode(GameType.SURVIVAL);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.OFF_HAND, AllItems.WRENCH.asStack());
        var point = Vec3.atCenterOf(pos); aim(player, point.add(0, 0, 2), point);
        var hit = new BlockHitResult(point, Direction.SOUTH, pos, false);
        var result = player.gameMode.useItemOn(player, h.getLevel(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, hit);
        h.assertTrue(result.consumesAction() && !lever.isActivated(), "Offhand wrench rejection consumes empty-main-hand action without activation");
        h.assertTrue(lever.mode() == com.vitalink.createsoulsmechanisms.content.lever.LeverMode.SINGLE_USE, "Refusal cannot change mode");
        h.succeed();
    }
}
