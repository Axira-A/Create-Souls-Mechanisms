package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElevatorDirectionalCommandGameTests {
    private static final BlockPos PLATE = new BlockPos(4, 6, 4);
    static SoulElevatorPlateBlockEntity plate(GameTestHelper h, BlockPos local, int offset) {
        h.setBlock(local, CSMBlocks.SOUL_ELEVATOR_PLATE.get()); h.setBlock(local.below(), Blocks.STONE);
        var pos = h.absolutePos(local);
        h.getLevel().addFreshEntity(new SuperGlueEntity(h.getLevel(), SuperGlueEntity.span(pos, pos.below())));
        var plate = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(pos); plate.configure(offset, 8);
        BindingService.registerStatic(h.getLevel(), plate, pos); return plate;
    }
    static MechanismActivationContext request(GameTestHelper h, MechanismCommand command) {
        return new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true, command);
    }
    private static void route(GameTestHelper h, int offset) {
        var plate = plate(h, PLATE, offset); var entity = SoulElevatorAssembler.create(plate, null);
        h.assertTrue(entity != null, "Real glued platform assembles");
        double origin = entity.originY(), endpoint = entity.endpointY();
        var outward = offset < 0 ? MechanismCommand.GO_UPPER : MechanismCommand.GO_LOWER;
        var inward = offset < 0 ? MechanismCommand.GO_LOWER : MechanismCommand.GO_UPPER;
        h.assertTrue(entity.activate(request(h, outward)) == MechanismActivationResult.ACTIVATED, "Directional first leg starts");
        h.assertTrue(entity.targetY() == endpoint && outward.destination(origin, endpoint) == endpoint, "Direction uses physical endpoints");
        h.runAfterDelay(55, () -> {
            h.assertTrue(Math.abs(entity.getY() - endpoint) < .0001 && entity.pressDepth() == 0, "Arrival is exact and released");
            long started = entity.saveWithoutId(new CompoundTag()).getLong("StateStarted");
            h.assertTrue(entity.activate(request(h, outward)) == MechanismActivationResult.ALREADY_AT_TARGET, "Repeated recall stays at target");
            h.assertTrue(entity.pressDepth() == 0 && entity.saveWithoutId(new CompoundTag()).getLong("StateStarted") == started, "No-op does not restart downpress");
            h.assertTrue(entity.activate(request(h, inward)) == MechanismActivationResult.ACTIVATED && entity.targetY() == origin, "Other physical endpoint selected");
            h.runAfterDelay(55, () -> {
                h.assertTrue(Math.abs(entity.getY() - origin) < .0001 && entity.pressDepth() == 0, "Return arrival exact");
                h.assertTrue(entity.config().travelOffset() == offset, "Commands do not rewrite route sign"); h.succeed();
            });
        });
    }
    @GameTest(template = "empty", timeoutTicks = 160) public static void negativeOffsetUpperAndLowerUseActualCoordinates(GameTestHelper h) { route(h, -3); }
    @GameTest(template = "empty", timeoutTicks = 160) public static void positiveOffsetUpperAndLowerUseActualCoordinates(GameTestHelper h) { route(h, 3); }

    @GameTest(template = "empty", timeoutTicks = 160) public static void twoPlacedLeversRecallOneElevatorWithoutOverwritingEachOther(GameTestHelper h) {
        var plate = plate(h, PLATE, -3);
        var upperPos = new BlockPos(9, 9, 9); var lowerPos = new BlockPos(2, 6, 9);
        h.setBlock(upperPos.below(), Blocks.STONE); h.setBlock(lowerPos.below(), Blocks.STONE);
        h.setBlock(upperPos, CSMBlocks.SOUL_LEVER_GROUND.get()); h.setBlock(lowerPos, CSMBlocks.SOUL_LEVER.get());
        var upper = (com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(upperPos));
        var lower = (com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(lowerPos));
        var target = BindingService.newBinding(h.getLevel(), plate, plate.getBlockPos());
        upper.setBindings(new LeverBindings(java.util.List.of(target.withCommand(MechanismCommand.GO_UPPER))));
        lower.setBindings(new LeverBindings(java.util.List.of(target.withCommand(MechanismCommand.GO_LOWER))));
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),
            new com.mojang.authlib.GameProfile(UUID.randomUUID(), "two_call_levers"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(upper.getBlockPos()).add(0, 0, 2));
        h.assertTrue(upper.activate(player), "Upper placed ground lever accepts one normal pull");
        var entity = (SoulElevatorContraptionEntity)MechanismIndexSavedData.get(h.getLevel()).resolve(h.getLevel(), plate.mechanismId());
        h.assertTrue(entity != null && entity.targetY() == entity.endpointY(), "Actual lever binding safely assembles and recalls the upper endpoint");
        UUID firstActivation = entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation");
        h.assertTrue(!upper.activate(player) && entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation").equals(firstActivation),
            "A second click on the moving single-use lever cannot dispatch another activation");
        double origin = entity.originY(), endpoint = entity.endpointY();
        UUID[] secondActivation = new UUID[1];
        // Full release enters WAIT_FOR_CLEAR for one tick before the no-rider idle state.
        // Wait for the actual state contract, not the older route test's 55-tick position-only check.
        h.startSequence().thenWaitUntil(() -> h.assertTrue(entity.state().idle() && entity.pressDepth() == 0
            && Math.abs(entity.getY() - endpoint) < .0001, "Upper call reaches released idle; state=" + entity.state()
                + ", y=" + entity.getY() + ", target=" + endpoint + ", depth=" + entity.pressDepth()))
            .thenExecute(() -> {
            h.assertTrue(!upper.activate(player) && entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation").equals(firstActivation),
                "Latched single-use lever cannot dispatch after arrival either");
            player.setPos(net.minecraft.world.phys.Vec3.atCenterOf(lower.getBlockPos()).add(0, 0, 2));
            h.assertTrue(lower.activate(player) && entity.targetY() == origin, "Independent lower placed lever recalls the same moved UUID downward");
            secondActivation[0] = entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation");
            h.assertTrue(!secondActivation[0].equals(firstActivation) && !lower.activate(player)
                && entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation").equals(secondActivation[0]),
                "Lower pull has one distinct command identity and rejects duplicate manual pulls");
            h.assertTrue(upper.bindings().targets().getFirst().command() == MechanismCommand.GO_UPPER
                && lower.bindings().targets().getFirst().command() == MechanismCommand.GO_LOWER,
                "Each lever retains its own per-target direction");
            }).thenWaitUntil(() -> h.assertTrue(entity.state().idle() && entity.pressDepth() == 0
                && Math.abs(entity.getY() - origin) < .0001, "Lower call reaches released idle; state=" + entity.state()
                    + ", y=" + entity.getY() + ", target=" + origin + ", depth=" + entity.pressDepth()))
            .thenExecuteAfter(20, () -> {
                h.assertTrue(entity.state().idle() && entity.pressDepth() == 0 && Math.abs(entity.getY() - origin) < .0001,
                    "Lower call remains at rest for twenty more ticks without an unintended extra return");
                h.assertTrue(entity.config().travelOffset() == -3 && upper.isActivated() && lower.isActivated()
                    && entity.saveWithoutId(new CompoundTag()).getUUID("LastActivation").equals(secondActivation[0])
                    && PendingActivationSavedData.get(h.getLevel()).peek(entity.mechanismId()) == null,
                    "Route sign, both one-shot latches and exactly two total activations persist without a hidden queue");
            }).thenSucceed();
    }

    @GameTest(template = "empty", timeoutTicks = 110) public static void releasingRejectsBothDirectionsWithoutQueuingAReversal(GameTestHelper h) {
        var ascending = SoulElevatorAssembler.create(plate(h, new BlockPos(3, 6, 4), -3), null);
        var descending = SoulElevatorAssembler.create(plate(h, new BlockPos(10, 6, 4), 3), null);
        var up = request(h, MechanismCommand.GO_UPPER); var down = request(h, MechanismCommand.GO_LOWER);
        h.assertTrue(ascending.activate(up) == MechanismActivationResult.ACTIVATED
            && descending.activate(down) == MechanismActivationResult.ACTIVATED, "Opposite-sign real platforms begin opposite journeys");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(ascending.state() == SoulElevatorState.RELEASING
            && descending.state() == SoulElevatorState.RELEASING, "Both real trips reach their release phase"))
            .thenExecute(() -> {
                for (var entity : java.util.List.of(ascending, descending)) {
                    double destination = entity.targetY(); int depth = entity.pressDepth();
                    var before = entity.saveWithoutId(new CompoundTag());
                    var bound = BindingService.newBinding(h.getLevel(), entity, entity.blockPosition());
                    for (var command : java.util.List.of(MechanismCommand.GO_UPPER, MechanismCommand.GO_LOWER))
                        h.assertTrue(BindingService.activate(bound.withCommand(command), request(h, command)) == MechanismActivationResult.BUSY,
                            "Same and opposite endpoint requests are both BUSY during release");
                    var after = entity.saveWithoutId(new CompoundTag());
                    h.assertTrue(entity.targetY() == destination && entity.pressDepth() == depth
                        && before.getLong("StateStarted") == after.getLong("StateStarted")
                        && before.getUUID("LastActivation").equals(after.getUUID("LastActivation"))
                        && PendingActivationSavedData.get(h.getLevel()).peek(entity.mechanismId()) == null,
                        "Rejected release requests change neither timer, pressure, direction, activation nor deferred queue");
                }
            }).thenExecuteAfter(30, () -> {
                for (var entity : java.util.List.of(ascending, descending))
                    h.assertTrue(entity.state().idle() && entity.pressDepth() == 0 && Math.abs(entity.getY() - entity.endpointY()) < .0001
                        && PendingActivationSavedData.get(h.getLevel()).peek(entity.mechanismId()) == null,
                        "Release completes at its original destination and no rejected command runs later");
            }).thenSucceed();
    }

    @GameTest(template = "empty") public static void staticAlreadyAtTargetAndZeroTravelNeverAssemble(GameTestHelper h) {
        var plate = plate(h, PLATE, 3);
        h.assertTrue(plate.activate(request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.ALREADY_AT_TARGET, "High origin already satisfies upper");
        h.assertTrue(h.getLevel().getBlockEntity(plate.getBlockPos()) == plate && !plate.isAssemblyPending(), "No-op retains static blocks");
        plate.configure(0, 4);
        h.assertTrue(plate.activate(request(h, MechanismCommand.GO_LOWER)) == MechanismActivationResult.INVALID, "Zero route refuses commands");
        h.assertTrue(h.getLevel().getBlockEntity(plate.getBlockPos()) == plate, "Zero route remains static"); h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 100) public static void sameDestinationMergesAndOnlyMovingReverseStartsBraking(GameTestHelper h) {
        var entity = SoulElevatorAssembler.create(plate(h, PLATE, -8), null);
        var first = request(h, MechanismCommand.GO_UPPER);
        h.assertTrue(entity.activate(first) == MechanismActivationResult.ACTIVATED, "First call starts");
        long started = entity.saveWithoutId(new CompoundTag()).getLong("StateStarted");
        h.assertTrue(entity.activate(first) == MechanismActivationResult.ALREADY_ACTIVE, "Same activation UUID does not start twice");
        h.assertTrue(entity.activate(request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.MERGED, "Same destination merges during pressing");
        h.assertTrue(entity.activate(request(h, MechanismCommand.GO_LOWER)) == MechanismActivationResult.BUSY, "Reverse rejects during pressing");
        h.assertTrue(entity.saveWithoutId(new CompoundTag()).getLong("StateStarted") == started, "No timer restart");
        h.runAfterDelay(16, () -> {
            h.assertTrue(entity.state() == SoulElevatorState.MOVING_UP, "Moving on original route");
            h.assertTrue(entity.activate(request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.MERGED, "Same destination merges while moving");
            h.assertTrue(entity.activate(request(h, MechanismCommand.GO_LOWER)) == MechanismActivationResult.ACTIVATED
                && entity.targetY() == entity.originY() && entity.state() == SoulElevatorState.BRAKING
                && entity.velocityY() > 0, "Moving reverse starts signed braking toward the original endpoint");
            h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 80) public static void fullyReleasedSensorLatchDoesNotBlockDirectionalRecall(GameTestHelper h) {
        var entity = SoulElevatorAssembler.create(plate(h, PLATE, -3), null);
        CompoundTag tag = entity.saveWithoutId(new CompoundTag());
        tag.putString("SoulState", "WAIT_FOR_CLEAR"); tag.putInt("PressDepth", 0); tag.putBoolean("RearmLock", true);
        entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
        restored.load(tag); h.getLevel().addFreshEntity(restored);
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(),
            new com.mojang.authlib.GameProfile(UUID.randomUUID(), "direction_rider"));
        player.setNoGravity(true); player.getAbilities().flying = false;
        player.setPos(restored.getX() + .5, restored.getY() + 6.5 / 16, restored.getZ() + .5);
        h.getLevel().addNewPlayer(player);
        h.runAfterDelay(14, () -> {
            h.assertTrue(restored.state() == SoulElevatorState.WAIT_FOR_CLEAR && restored.pressDepth() == 0,
                "Actual standing player holds the released sensor latch");
            h.assertTrue(restored.activate(request(h, MechanismCommand.LEGACY_TOGGLE)) == MechanismActivationResult.BUSY,
                "Legacy/manual toggle still respects the held sensor latch");
            h.assertTrue(restored.activate(request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.ACTIVATED,
                "Directional recall bypasses only the sensor latch");
            h.runAfterDelay(8, () -> {
                h.assertTrue(restored.pressDepth() == 3, "Directional recall still executes normal downpress collision");
                player.discard(); h.succeed();
            });
        });
    }
    @GameTest(template = "empty", timeoutTicks = 80) public static void commandIdPersistsInEntityAndCapturedPlate(GameTestHelper h) {
        var entity = SoulElevatorAssembler.create(plate(h, PLATE, -3), null);
        var command = request(h, MechanismCommand.GO_UPPER); entity.activate(command);
        var saved = entity.saveWithoutId(new CompoundTag());
        var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel()); restored.load(saved);
        h.assertTrue(restored.activate(command) == MechanismActivationResult.ALREADY_ACTIVE, "Reload does not replay accepted activation");
        var captured = entity.getContraption().getBlocks().get(entity.plateLocalPos()).nbt();
        h.assertTrue(captured != null && captured.getUUID("LastActivation").equals(command.activationId()), "Captured plate retains dedupe identity");
        h.assertTrue(saved.getUUID("LastActivation").equals(command.activationId()), "Entity disk state retains command identity"); h.succeed();
    }
}
