package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeverRepeatGameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);
    private static SoulLeverBlockEntity setup(GameTestHelper h, BlockPos local) {
        h.setBlock(local.below(), Blocks.STONE); h.setBlock(local, CSMBlocks.SOUL_LEVER.get());
        return (SoulLeverBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(local));
    }
    private static ServerPlayer player(GameTestHelper h, SoulLeverBlockEntity lever) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "repeat_lever"));
        player.setGameMode(GameType.CREATIVE); player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(0, 0, -2));
        return player;
    }
    private static void wire(GameTestHelper h, BlockPos absolute) {
        h.getLevel().setBlockAndUpdate(absolute.below(), Blocks.STONE.defaultBlockState());
        h.getLevel().setBlockAndUpdate(absolute, Blocks.REDSTONE_WIRE.defaultBlockState());
    }
    private static void output(GameTestHelper h, SoulLeverBlockEntity lever, int expected) {
        for (var side : Direction.values()) {
            var state = h.getLevel().getBlockState(lever.getBlockPos());
            h.assertTrue(state.getSignal(h.getLevel(), lever.getBlockPos(), side) == expected, "Weak output has the expected pulse level");
            h.assertTrue(state.getDirectSignal(h.getLevel(), lever.getBlockPos(), side) == expected, "Strong output has the expected pulse level");
        }
    }
    @GameTest(template = "empty", timeoutTicks = 50) public static void repeatHasOneTenTickPulseAndTwentyTickCycle(GameTestHelper h) {
        var lever = setup(h, POS); var player = player(h, lever);
        lever.configureMode(LeverMode.REPEATABLE, player); player.setGameMode(GameType.SURVIVAL);
        h.assertTrue(lever.activate(player), "First repeat activation succeeds"); output(h, lever, 15);
        h.assertTrue(!lever.activate(player), "Repeated interaction cannot restart the pulse");
        h.runAfterDelay(9, () -> { output(h, lever, 15); h.assertTrue(lever.isBusy(), "Pull remains busy before the falling edge"); });
        h.runAfterDelay(11, () -> {
            output(h, lever, 0); h.assertTrue(lever.isBusy() && !lever.activate(player), "Return has no power and cannot be retriggered");
            h.assertTrue(lever.getOpenProgress(0) > .9f, "The return starts at the actual pulled endpoint");
        });
        h.runAfterDelay(21, () -> {
            h.assertTrue(!lever.isBusy() && lever.getOpenProgress(0) == 0, "At rest again after the complete cycle");
            h.assertTrue(lever.activate(player), "A second independent activation is allowed"); output(h, lever, 15);
        });
        h.runAfterDelay(32, () -> { output(h, lever, 0); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 55) public static void repeatReloadPreservesIdentityBindingsAndDoesNotReplayTargets(GameTestHelper h) {
        var lever = setup(h, POS); var player = player(h, lever);
        BlockPos target = h.absolutePos(new BlockPos(7, 2, 7));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), target, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, GateSize.SMALL, null), "Bound gate placed");
        var gate = (SoulGateBlockEntity) h.getLevel().getBlockEntity(target);
        lever.setBindings(new LeverBindings(List.of(new BoundMechanismTarget(gate.mechanismId(), h.getLevel().dimension().location().toString(), target))));
        lever.configureMode(LeverMode.REPEATABLE, player); lever.activate(player);
        UUID leverId = lever.mechanismId();
        UUID firstRequest = gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation");
        h.runAfterDelay(5, () -> {
            var saved = lever.saveWithFullMetadata(h.getLevel().registryAccess());
            float before = lever.getOpenProgress(0);
            lever.loadWithComponents(saved, h.getLevel().registryAccess()); lever.initialize();
            h.assertTrue(lever.mechanismId().equals(leverId) && lever.mode() == LeverMode.REPEATABLE && lever.bindings().targets().size() == 1,
                "Mid-cycle NBT retains identity, mode and bindings");
            h.assertTrue(Math.abs(lever.getOpenProgress(0) - before) < .001, "Reload continues the same phase, without resetting time");
        });
        h.runAfterDelay(21, () -> {
            output(h, lever, 0);
            h.assertTrue(!lever.isBusy() && gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation").equals(firstRequest),
                "Return and reload do not create another target request");
            player.setPos(Vec3.atCenterOf(target).add(0, 0, 2)); gate.configure(GateAllowedSide.A, false, player);
            player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(0, 0, -2));
            h.assertTrue(lever.activate(player), "Second cycle starts after reload");
            h.assertTrue(!gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation").equals(firstRequest), "Second deliberate cycle has its own activation identity");
            h.succeed();
        });
    }
    @GameTest(template = "empty") public static void legacySingleAndExpiredRepeatNbtRecoverWithoutNewPulse(GameTestHelper h) {
        var lever = setup(h, POS);
        var old = lever.saveWithFullMetadata(h.getLevel().registryAccess()); UUID id = lever.mechanismId();
        old.remove("LeverSchema"); old.remove("Mode"); old.remove("RepeatRunning"); old.remove("RepeatCycleStart");
        old.putBoolean("Activated", true); old.putLong("AnimationStart", h.getLevel().getGameTime() - 100); old.putFloat("AnimationFrom", 0);
        lever.loadWithComponents(old, h.getLevel().registryAccess()); lever.initialize();
        h.assertTrue(lever.mode() == LeverMode.SINGLE_USE && lever.mechanismId().equals(id) && lever.isActivated() && !lever.isBusy(), "Old saves remain latched single-use levers");
        output(h, lever, 15);
        var expired = lever.saveWithFullMetadata(h.getLevel().registryAccess());
        expired.putInt("Mode", 1); expired.putBoolean("RepeatRunning", true);
        expired.putLong("RepeatCycleStart", h.getLevel().getGameTime() - 100); expired.putBoolean("Activated", true);
        lever.loadWithComponents(expired, h.getLevel().registryAccess()); lever.initialize();
        h.assertTrue(lever.mode() == LeverMode.REPEATABLE && !lever.isBusy() && !lever.isActivated() && lever.getOpenProgress(0) == 0,
            "Expired unloaded repeat cycle settles at rest instead of replaying its pulse");
        output(h, lever, 0); h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 90) public static void modePayloadRejectsInvalidLockedAndBusyMutations(GameTestHelper h) {
        var lever = setup(h, POS); var player = player(h, lever);
        for (int invalid : new int[]{-1, 2, Integer.MAX_VALUE})
            ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 0, invalid, 0));
        h.assertTrue(lever.mode() == LeverMode.SINGLE_USE && !lever.isActivated(), "Invalid mode values are rejected");
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 1, 0, 0));
        h.assertTrue(!lever.isActivated(), "Legacy state payload cannot activate the lever");
        lever.activate(player);
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 0, 1, 0));
        lever.configureMode(LeverMode.REPEATABLE, player);
        h.assertTrue(lever.mode() == LeverMode.SINGLE_USE && lever.isActivated(), "Busy request cannot change either mode or state");
        h.runAfterDelay(30, () -> {
            var source = lever.getBlockPos().west(); h.getLevel().setBlockAndUpdate(source, Blocks.REDSTONE_BLOCK.defaultBlockState());
            ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 0, 1, 0));
            lever.configureMode(LeverMode.REPEATABLE, player); lever.resetState(lever.configRevision(), player);
            h.assertTrue(lever.isLocked() && lever.mode() == LeverMode.SINGLE_USE && lever.isActivated(), "Powered lever rejects mode and reset atomically");
            h.getLevel().setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
            lever.configureMode(LeverMode.REPEATABLE, player);
            h.assertTrue(!lever.isLocked() && lever.mode() == LeverMode.SINGLE_USE && lever.isActivated(), "Latched one-shot must be explicitly reset before changing mode");
            lever.resetState(lever.configRevision(), player);
        });
        h.runAfterDelay(60, () -> {
            lever.configureMode(LeverMode.REPEATABLE, player);
            h.assertTrue(lever.mode() == LeverMode.REPEATABLE && !lever.isActivated(), "After independent reset, a mode save is safe and emits no pulse"); h.succeed();
        });
    }
    @GameTest(template = "empty") public static void directAndConductedExternalSourcesLockWithoutTriggering(GameTestHelper h) {
        var lever = setup(h, POS); var player = player(h, lever); BlockPos pos = lever.getBlockPos();
        h.getLevel().setBlockAndUpdate(pos.west(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(!lever.activate(player) && lever.isLocked() && !lever.isActivated(), "Direct external source locks without fabricating a manual activation");
        h.getLevel().setBlockAndUpdate(pos.west(), Blocks.AIR.defaultBlockState());
        lever.resetState(lever.configRevision(), player); h.assertTrue(!lever.isLocked(), "Direct-source removal unlocks");
        h.getLevel().setBlockAndUpdate(pos.east(), Blocks.STONE.defaultBlockState());
        var source = pos.east().above();
        h.getLevel().setBlockAndUpdate(source, Blocks.LEVER.defaultBlockState().setValue(LeverBlock.FACE, AttachFace.FLOOR).setValue(LeverBlock.POWERED, true));
        h.assertTrue(!lever.activate(player) && lever.isLocked(), "An independently powered solid block also locks");
        h.getLevel().setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        h.assertTrue(lever.activate(player) && !lever.isLocked(), "An unpowered conductor does not reflect the lever's own output into a lock");
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(), pos), "Self strong-power through the supporting and adjacent blocks is excluded");
        h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 90) public static void latchedOwnOutputStillDetectsAndReleasesFarDustSource(GameTestHelper h) {
        var lever = setup(h, POS); var player = player(h, lever); BlockPos pos = lever.getBlockPos();
        for (int i = 1; i <= 5; i++) wire(h, pos.east(i));
        h.assertTrue(lever.activate(player), "Self-only dust line permits activation");
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(), pos), "Powered own dust never becomes an external lock");
        h.runAfterDelay(30, () -> {
            h.assertTrue(!lever.isLocked(), "Single-use output remains unlocked after it settles");
            h.assertTrue(h.getLevel().getBlockState(pos.east()).getValue(RedStoneWireBlock.POWER) == 15, "Local wire is saturated by the lever");
            h.getLevel().setBlockAndUpdate(pos.east(6), Blocks.REDSTONE_BLOCK.defaultBlockState());
        });
        h.runAfterDelay(45, () -> {
            h.assertTrue(lever.isLocked() && lever.isActivated(), "Periodic source probe notices external power despite unchanged local saturation");
            lever.resetState(lever.configRevision(), player); h.assertTrue(lever.isActivated(), "External dust source blocks creative reset");
            h.getLevel().setBlockAndUpdate(pos.east(6), Blocks.AIR.defaultBlockState());
        });
        h.runAfterDelay(60, () -> {
            h.assertTrue(!lever.isLocked() && lever.isActivated(), "External removal unlocks while the lever continues powering its own dust");
            lever.resetState(lever.configRevision(), player); output(h, lever, 0); h.succeed();
        });
    }
    @GameTest(template = "empty") public static void dustJunctionAndLoopPreserveConnectivityWithoutSelfLock(GameTestHelper h) {
        var lever = setup(h, new BlockPos(3, 2, 5)); var player = player(h, lever); BlockPos pos = lever.getBlockPos();
        // First dust has north, south and west (lever) connections. Masking the
        // lever for connection geometry would incorrectly remove that west arm.
        for (int x = 1; x <= 3; x++) for (int z = -1; z <= 1; z++)
            if (x == 1 || x == 3 || z != 0) wire(h, pos.offset(x, 0, z));
        h.assertTrue(lever.activate(player) && !LeverRedstoneInput.isPowered(h.getLevel(), pos), "Cyclic own-powered dust terminates without self-lock");
        BlockPos source = pos.offset(4, 0, -1);
        h.getLevel().setBlockAndUpdate(source, Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(LeverRedstoneInput.isPowered(h.getLevel(), pos), "External source travels through the loop and the real T connection");
        h.getLevel().setBlockAndUpdate(source, Blocks.AIR.defaultBlockState());
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(), pos), "Removing the source leaves only excluded self feedback in the loop"); h.succeed();
    }
    @GameTest(template = "empty") public static void dustTraceRespectsFifteenWireSignalRange(GameTestHelper h) {
        var lever = setup(h, new BlockPos(2, 2, 2)); BlockPos pos = lever.getBlockPos();
        for (int x = 1; x <= 11; x++) wire(h, pos.east(x));
        for (int z = 1; z <= 5; z++) wire(h, pos.offset(11, 0, z));
        BlockPos farSource = pos.offset(11, 0, 6);
        h.getLevel().setBlockAndUpdate(farSource, Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(), pos), "Sixteen dust cells attenuate a strength-15 external source to zero");
        h.getLevel().setBlockAndUpdate(farSource, Blocks.AIR.defaultBlockState());
        h.getLevel().setBlockAndUpdate(pos.offset(11, 0, 5), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(LeverRedstoneInput.isPowered(h.getLevel(), pos), "Fifteen dust cells still deliver strength one"); h.succeed();
    }
    @GameTest(template = "empty") public static void dustTraceFollowsSlopesAndRespectsCoveredSteps(GameTestHelper h) {
        var lower = setup(h, POS); BlockPos pos = lower.getBlockPos();
        wire(h, pos.east()); wire(h, pos.east(2).above()); wire(h, pos.east(3).above());
        h.getLevel().setBlockAndUpdate(pos.east(4).above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(LeverRedstoneInput.isPowered(h.getLevel(), pos), "External source travels down an exposed wire step");
        h.getLevel().setBlockAndUpdate(pos.east().above(), Blocks.STONE.defaultBlockState());
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(), pos), "Covered step blocks that wire connection");
        var upper = setup(h, new BlockPos(3, 4, 10)); BlockPos upperPos = upper.getBlockPos();
        wire(h, upperPos.east()); wire(h, upperPos.east(2).below());
        h.getLevel().setBlockAndUpdate(upperPos.east(3).below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(LeverRedstoneInput.isPowered(h.getLevel(), upperPos), "Probe also follows the lower neighbor dependency from an upper wire"); h.succeed();
    }
}
