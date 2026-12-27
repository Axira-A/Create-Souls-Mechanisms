package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.CSMEntityTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElevatorReversalGameTests {
    private static final BlockPos PLATE = new BlockPos(4, 10, 4);
    private static MechanismActivationContext request(GameTestHelper h, MechanismCommand command) {
        return ElevatorDirectionalCommandGameTests.request(h, command);
    }
    private static SoulElevatorContraptionEntity assemble(GameTestHelper h, BlockPos pos, int offset) {
        var entity = SoulElevatorAssembler.create(ElevatorDirectionalCommandGameTests.plate(h, pos, offset), null);
        h.assertTrue(entity != null, "Real glued platform assembles"); return entity;
    }
    private static BoundMechanismTarget binding(GameTestHelper h, SoulElevatorContraptionEntity entity, MechanismCommand command) {
        return BindingService.newBinding(h.getLevel(), entity, entity.blockPosition()).withCommand(command);
    }
    private static final class Reload {
        CompoundTag tag;
        SoulElevatorContraptionEntity entity;
        double savedY;
        void unload(SoulElevatorContraptionEntity original) {
            tag = original.saveWithoutId(new CompoundTag()); savedY = original.getY();
            original.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        }
        void restore(GameTestHelper h) {
            entity = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
            entity.load(tag);
            h.assertTrue(h.getLevel().addFreshEntity(entity), "Restored UUID is added after the old entity has been untracked");
        }
    }
    // Register every callback before GameTestInfo starts iterating its mutable schedule map.
    private static void reverses(GameTestHelper h, int offset) {
        var entity = assemble(h, PLATE, offset);
        var outward = offset < 0 ? MechanismCommand.GO_UPPER : MechanismCommand.GO_LOWER;
        var inward = offset < 0 ? MechanismCommand.GO_LOWER : MechanismCommand.GO_UPPER;
        entity.activate(request(h, outward));
        boolean[] zeroSeen = {false}, reversed = {false};
        double[] originalVelocity = {0}, previous = {0};
        h.runAtTickTime(26, () -> {
            double beforeY = entity.getY(), beforeVelocity = entity.velocityY();
            originalVelocity[0] = previous[0] = beforeVelocity;
            h.assertTrue(entity.state().moving() && beforeVelocity != 0, "Recall occurs in flight");
            h.assertTrue(BindingService.activate(binding(h, entity, inward), request(h, inward)) == MechanismActivationResult.ACTIVATED,
                "Opposite call accepted immediately");
            h.assertTrue(entity.state() == SoulElevatorState.BRAKING && entity.getY() == beforeY
                && entity.velocityY() == beforeVelocity && entity.pressDepth() == 3, "Acceptance neither teleports nor flips velocity or pressure");
        });
        for (int tick = 27; tick <= 38; tick++) h.runAtTickTime(tick, () -> {
            double velocity = entity.velocityY();
            if (velocity == 0) zeroSeen[0] = true;
            else if (Math.signum(velocity) != Math.signum(originalVelocity[0])) {
                h.assertTrue(zeroSeen[0], "A zero-speed tick precedes reverse motion"); reversed[0] = true;
            } else if (!reversed[0]) h.assertTrue(Math.abs(velocity) <= Math.abs(previous[0]) + 1e-9, "Braking speed never increases");
            h.assertTrue(entity.getY() > Math.min(entity.originY(), entity.endpointY())
                && entity.getY() < Math.max(entity.originY(), entity.endpointY()), "Reversal remains airborne within both endpoints");
            h.assertTrue(entity.pressDepth() == 3, "Reversal does not release the plate"); previous[0] = velocity;
        });
        h.runAtTickTime(39, () -> h.assertTrue(zeroSeen[0] && reversed[0], "Brief braking finishes and reverses"));
        h.runAtTickTime(126, () -> {
            h.assertTrue(entity.getY() == entity.originY() && entity.state().idle(), "Latest recalled endpoint is reached and released");
            h.assertTrue(PendingActivationSavedData.get(h.getLevel()).peek(entity.mechanismId()) == null, "No delayed return remains"); h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 160) public static void ascendingPlatformBrakesAndReturnsWithoutReachingUpper(GameTestHelper h) { reverses(h, -8); }
    @GameTest(template = "empty", timeoutTicks = 160) public static void descendingPlatformBrakesAndReturnsWithoutReachingLower(GameTestHelper h) { reverses(h, 8); }

    @GameTest(template = "empty", timeoutTicks = 160) public static void latestDirectionalCallWinsAndOlderReceiptsCannotTurnAgain(GameTestHelper h) {
        var entity = assemble(h, PLATE, -8); entity.activate(request(h, MechanismCommand.GO_UPPER));
        h.runAtTickTime(26, () -> {
            var down = binding(h, entity, MechanismCommand.GO_LOWER); var up = down.withCommand(MechanismCommand.GO_UPPER);
            var first = request(h, MechanismCommand.GO_LOWER);
            h.assertTrue(BindingService.activate(down, first) == MechanismActivationResult.ACTIVATED, "First caller starts braking");
            var before = entity.saveWithoutId(new CompoundTag());
            h.assertTrue(BindingService.activate(down, request(h, MechanismCommand.GO_LOWER)) == MechanismActivationResult.MERGED, "Same destination merges");
            h.assertTrue(BindingService.activate(up, request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.ACTIVATED, "Newest opposite caller changes destination");
            h.assertTrue(BindingService.activate(down, first) == MechanismActivationResult.ALREADY_ACTIVE, "Old request cannot replay");
            var after = entity.saveWithoutId(new CompoundTag());
            h.assertTrue(before.getLong("StateStarted") == after.getLong("StateStarted")
                && before.getDouble("BrakeDeceleration") == after.getDouble("BrakeDeceleration")
                && before.getDouble("BrakeLimitY") == after.getDouble("BrakeLimitY")
                && entity.targetY() == entity.endpointY(), "Merging and replacing never restart or prolong the brake");
        });
        h.runAtTickTime(126, () -> { h.assertTrue(entity.getY() == entity.endpointY() && entity.state().idle(), "Newest destination wins exactly once"); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 170) public static void brakingReloadPreservesRateLimitAndRecoveryFreeze(GameTestHelper h) {
        var entity = assemble(h, PLATE, -8); entity.activate(request(h, MechanismCommand.GO_UPPER));
        var call = request(h, MechanismCommand.GO_LOWER); var bound = binding(h, entity, MechanismCommand.GO_LOWER); var reload = new Reload();
        h.runAtTickTime(26, () -> BindingService.activate(bound, call));
        h.runAtTickTime(28, () -> reload.unload(entity));
        h.runAtTickTime(29, () -> {
            reload.restore(h); var restored = reload.entity; BindingService.registerDynamic(h.getLevel(), restored, restored);
            var before = reload.tag; var after = restored.saveWithoutId(new CompoundTag());
            h.assertTrue(restored.state() == SoulElevatorState.BRAKING
                && before.getDouble("BrakeDeceleration") == after.getDouble("BrakeDeceleration")
                && before.getDouble("BrakeLimitY") == after.getDouble("BrakeLimitY")
                && before.getDouble("VelocityY") == after.getDouble("VelocityY"), "Disk preserves the unfinished brake exactly");
            h.assertTrue(BindingService.activate(bound, call) == MechanismActivationResult.ALREADY_ACTIVE, "Reload retains activation receipts");
        });
        h.runAtTickTime(34, () -> h.assertTrue(reload.entity.getY() == reload.savedY && reload.entity.synchronizedVelocity() == 0, "Recovery freezes physical and published motion"));
        h.runAtTickTime(139, () -> {
            var restored = reload.entity;
            h.assertTrue(restored.getY() == restored.originY() && restored.state().idle(), "Recovered brake resumes toward requested endpoint");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, restored.getBoundingBox().inflate(2)).size() == 1, "Reload does not duplicate structure"); h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 170) public static void unloadedRecallIsAcceptedDuringRecoveryAndNewRecallClearsOldPending(GameTestHelper h) {
        var entity = assemble(h, PLATE, -8); entity.activate(request(h, MechanismCommand.GO_UPPER));
        var reload = new Reload(); var saved = PendingActivationSavedData.get(h.getLevel());
        h.runAtTickTime(26, () -> {
            reload.unload(entity);
            var down = request(h, MechanismCommand.GO_LOWER);
            saved.enqueue(entity.mechanismId(), new PendingActivationSavedData.Pending(down.activationId(), null,
                MechanismCommand.GO_LOWER, h.getLevel().dimension().location().toString()));
        });
        h.runAtTickTime(27, () -> {
            reload.restore(h); var restored = reload.entity; BindingService.registerDynamic(h.getLevel(), restored, restored);
            h.assertTrue(restored.state() == SoulElevatorState.BRAKING && restored.targetY() == restored.originY()
                && saved.peek(restored.mechanismId()) == null, "Pending reverse survives recovery without BUSY loss");
            var stale = request(h, MechanismCommand.GO_UPPER);
            saved.enqueue(restored.mechanismId(), new PendingActivationSavedData.Pending(stale.activationId(), null,
                MechanismCommand.GO_UPPER, h.getLevel().dimension().location().toString()));
            var bound = binding(h, restored, MechanismCommand.GO_LOWER);
            h.assertTrue(BindingService.activate(bound, request(h, MechanismCommand.GO_LOWER)) == MechanismActivationResult.MERGED
                && saved.peek(restored.mechanismId()) == null, "New successful loaded command clears older pending intent");
            BindingService.registerDynamic(h.getLevel(), restored, restored);
            h.assertTrue(BindingService.activate(bound.withCommand(MechanismCommand.GO_UPPER), stale) == MechanismActivationResult.ALREADY_ACTIVE,
                "Clearing pending preserves old receipts");
        });
        h.runAtTickTime(32, () -> h.assertTrue(reload.entity.getY() == reload.savedY && reload.entity.synchronizedVelocity() == 0, "Recall cannot bypass recovery freeze"));
        h.runAtTickTime(137, () -> { h.assertTrue(reload.entity.getY() == reload.entity.originY() && reload.entity.state().idle(), "Latest recall survives re-registration"); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 180) public static void brakingAndReverseStillRespectTerrainAndStalledPlatformCanRecall(GameTestHelper h) {
        var escaped = assemble(h, PLATE, -8); var blocked = assemble(h, PLATE.east(6), -8); BlockPos[] ahead = {null};
        for (var entity : List.of(escaped, blocked)) entity.activate(request(h, MechanismCommand.GO_UPPER));
        h.runAtTickTime(26, () -> {
            ahead[0] = escaped.blockPosition().above(); h.getLevel().setBlockAndUpdate(ahead[0], Blocks.DIAMOND_BLOCK.defaultBlockState());
            h.setBlock(PLATE.east(6).below(), Blocks.DIAMOND_BLOCK);
            var summary = BindingService.activateAll(new LeverBindings(List.of(
                binding(h, escaped, MechanismCommand.GO_LOWER), binding(h, blocked, MechanismCommand.GO_LOWER))), request(h, MechanismCommand.GO_LOWER));
            h.assertTrue(summary.activated() == 2 && summary.busy() == 0, "One multi-target pull accepts both recalls without BUSY feedback");
        });
        h.runAtTickTime(126, () -> {
            h.assertTrue(escaped.getY() == escaped.originY() && escaped.state().idle(), "Old direction obstacle permits checked reverse escape");
            h.assertTrue(h.getLevel().getBlockState(ahead[0]).is(Blocks.DIAMOND_BLOCK), "Brake never destroys obstruction");
            h.assertTrue(blocked.state() == SoulElevatorState.STALLED && blocked.getY() > blocked.originY(), "Return obstruction stalls intact platform");
            h.assertBlockPresent(Blocks.DIAMOND_BLOCK, PLATE.east(6).below());
            h.assertTrue(blocked.activate(request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.ACTIVATED, "Stalled platform accepts opposite endpoint");
        });
        h.runAtTickTime(166, () -> { h.assertTrue(blocked.getY() > blocked.originY() + 1 && blocked.isAlive(), "Safe reverse leaves blocked side without removing terrain"); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 80) public static void recoveryPublishesZeroThroughLastFrozenTickAndSyncsFirstMovement(GameTestHelper h) {
        var entity = assemble(h, PLATE, -8); entity.activate(request(h, MechanismCommand.GO_UPPER)); var reload = new Reload();
        boolean[] resumed = {false};
        h.runAtTickTime(26, () -> reload.unload(entity));
        h.runAtTickTime(27, () -> reload.restore(h));
        for (int tick = 28; tick <= 41; tick++) h.runAtTickTime(tick, () -> {
            if (resumed[0]) return;
            var restored = reload.entity;
            if (restored.getY() == reload.savedY)
                h.assertTrue(restored.synchronizedVelocity() == 0, "Every physically frozen tick publishes zero, including the last");
            else {
                h.assertTrue(restored.velocityY() > 0 && Math.abs(restored.synchronizedVelocity() - restored.velocityY()) < 1e-7,
                    "First physical movement immediately publishes its actual velocity"); resumed[0] = true;
            }
        });
        h.runAtTickTime(42, () -> { h.assertTrue(resumed[0], "Recovery actually resumes"); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 70) public static void finalSubPixelArrivalCannotBypassNewObstacle(GameTestHelper h) {
        var entity = assemble(h, PLATE, -8); entity.activate(request(h, MechanismCommand.GO_UPPER)); var reload = new Reload();
        h.runAtTickTime(16, () -> {
            entity.setPos(entity.getX(), entity.endpointY() - 1.0 / 256, entity.getZ()); reload.unload(entity);
            h.setBlock(PLATE.above(8), Blocks.DIAMOND_BLOCK);
        });
        h.runAtTickTime(17, () -> reload.restore(h));
        h.runAtTickTime(37, () -> {
            h.assertTrue(reload.entity.getY() == reload.savedY && reload.entity.state() == SoulElevatorState.STALLED,
                "Sub-pixel arrival remains collision checked instead of snapping through new terrain");
            h.assertBlockPresent(Blocks.DIAMOND_BLOCK, PLATE.above(8)); h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 100) public static void actualSeatPassengerRemainsAttachedThroughBrakingAndReversal(GameTestHelper h) {
        var plate = ElevatorDirectionalCommandGameTests.plate(h, PLATE, -8); BlockPos seat = PLATE.east();
        h.setBlock(seat, AllBlocks.SEATS.get(DyeColor.WHITE).getDefaultState());
        h.getLevel().addFreshEntity(new SuperGlueEntity(h.getLevel(), SuperGlueEntity.span(h.absolutePos(PLATE), h.absolutePos(seat))));
        var entity = SoulElevatorAssembler.create(plate, null);
        h.assertTrue(entity != null && entity.getContraption().getSeats().size() == 1, "Real seat is part of glued platform");
        // FakePlayer.startRiding is always false, so only the network sink uses FakePlayer.
        var rider = new net.minecraft.server.level.ServerPlayer(h.getLevel().getServer(), h.getLevel(),
            new GameProfile(UUID.randomUUID(), "reverse_rider"), net.minecraft.server.level.ClientInformation.createDefault());
        rider.connection = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "reverse_sink")).connection;
        rider.setPos(entity.getX() + 1.5, entity.getY() + 1, entity.getZ() + .5);
        h.getLevel().addNewPlayer(rider); entity.addSittingPassenger(rider, 0);
        h.assertTrue(rider.getVehicle() == entity, "Actual server player boards the real seat before the trip");
        entity.activate(request(h, MechanismCommand.GO_UPPER)); double[] localY = {0};
        h.runAtTickTime(26, () -> { localY[0] = rider.getY() - entity.getY(); entity.activate(request(h, MechanismCommand.GO_LOWER)); });
        for (int tick = 27; tick <= 41; tick++) h.runAtTickTime(tick, () -> {
            h.assertTrue(rider.getVehicle() == entity && entity.getPassengers().contains(rider), "Passenger remains attached during direction change");
            h.assertTrue(Math.abs(rider.getY() - entity.getY() - localY[0]) < .05, "Passenger follows real platform rather than teleporting independently");
            h.assertTrue(entity.getContraption().getBlocks().size() == 3, "Seat, plate and base remain intact");
        });
        h.runAtTickTime(42, () -> { rider.discard(); h.succeed(); });
    }
}
