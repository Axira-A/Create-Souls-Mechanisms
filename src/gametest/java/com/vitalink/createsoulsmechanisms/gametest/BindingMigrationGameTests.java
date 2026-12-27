package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BindingMigrationGameTests {
    @GameTest(template = "empty") public static void oldBindingsAndItemComponentKeepLegacyUntilExplicitChoice(GameTestHelper h) {
        var plate = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(4, 6, 4), -3);
        var fresh = BindingService.newBinding(h.getLevel(), plate, plate.getBlockPos());
        h.assertTrue(fresh.command() == MechanismCommand.GO_UPPER, "New elevator bindings default to upper");
        CompoundTag old = (CompoundTag)BoundMechanismTarget.CODEC.encodeStart(NbtOps.INSTANCE, fresh).getOrThrow();
        old.remove("command");
        var legacy = BoundMechanismTarget.CODEC.parse(NbtOps.INSTANCE, old).getOrThrow();
        h.assertTrue(legacy.command() == MechanismCommand.LEGACY_TOGGLE && legacy.sameIdentity(fresh), "Old binding keeps legacy identity and command");
        var bindings = new LeverBindings(List.of(legacy));
        var item = new ItemStack(CSMItems.SOUL_LEVER.get()); item.set(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
        var loaded = ItemStack.parse(h.getLevel().registryAccess(), item.save(h.getLevel().registryAccess())).orElseThrow();
        var migrated = loaded.get(CSMDataComponents.LEVER_BINDINGS.get());
        h.assertTrue(migrated.targets().getFirst().command() == MechanismCommand.LEGACY_TOGGLE, "Item component preserves legacy");
        var selected = migrated.withCommands(Map.of(legacy.identity(), MechanismCommand.GO_LOWER));
        h.assertTrue(selected.targets().getFirst().command() == MechanismCommand.GO_LOWER, "Explicit choice stored per binding");
        h.assertTrue(selected.toggle(fresh).targets().isEmpty(), "Cancel still matches after direction differs");
        h.succeed();
    }
    @GameTest(template = "empty") public static void commandsCannotAddIdentityOrReturnToLegacy(GameTestHelper h) {
        var original = new BoundMechanismTarget(UUID.randomUUID(), "minecraft:overworld", BlockPos.ZERO, MechanismCommand.GO_UPPER);
        var bindings = new LeverBindings(List.of(original));
        boolean unknownRejected = false, legacyRejected = false;
        try { bindings.withCommands(Map.of(new BoundMechanismTarget.Identity(UUID.randomUUID(), original.dimension()), MechanismCommand.GO_LOWER)); }
        catch (IllegalArgumentException expected) { unknownRejected = true; }
        try { bindings.withCommands(Map.of(original.identity(), MechanismCommand.LEGACY_TOGGLE)); }
        catch (IllegalArgumentException expected) { legacyRejected = true; }
        h.assertTrue(unknownRejected && legacyRejected && bindings.targets().size() == 1, "Configuration cannot invent target or undo migration");
        var otherDimension = new BoundMechanismTarget(original.mechanismId(), "minecraft:the_nether", BlockPos.ZERO, MechanismCommand.GO_LOWER);
        h.assertTrue(bindings.with(otherDimension).targets().size() == 2, "Binding identity includes dimension"); h.succeed();
    }
    @GameTest(template = "empty") public static void oneControllerCanCommandMixedTargetsIndependently(GameTestHelper h) {
        var a = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(3, 6, 3), -3);
        var b = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(9, 6, 3), 3);
        var gatePos = h.absolutePos(new BlockPos(4, 2, 9));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), gatePos, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, GateSize.SMALL, null), "Gate fixture placed");
        var gate = (SoulGateBlockEntity)h.getLevel().getBlockEntity(gatePos);
        var targets = new LeverBindings(List.of(BindingService.newBinding(h.getLevel(), a, a.getBlockPos()),
            BindingService.newBinding(h.getLevel(), b, b.getBlockPos()).withCommand(MechanismCommand.GO_LOWER),
            BindingService.newBinding(h.getLevel(), gate, gatePos)));
        var context = ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.LEGACY_TOGGLE);
        var summary = BindingService.activateAll(targets, context);
        h.assertTrue(summary.gatesOpened() == 1 && summary.activated() == 3, "Only the real opening contributes gate feedback");
        var first = (SoulElevatorContraptionEntity)MechanismIndexSavedData.get(h.getLevel()).resolve(h.getLevel(), a.mechanismId());
        var second = (SoulElevatorContraptionEntity)MechanismIndexSavedData.get(h.getLevel()).resolve(h.getLevel(), b.mechanismId());
        h.assertTrue(first.targetY() > first.originY() && second.targetY() < second.originY(), "Independent directions do not overwrite elevator configuration");
        var replay = BindingService.activateAll(targets, context);
        h.assertTrue(replay.gatesOpened() == 0 && replay.activated() == 0 && replay.already() == 3, "One activation cannot replay mixed targets");
        h.succeed();
    }
    @GameTest(template = "empty") public static void dimensionMismatchAndOldCoordinatesCannotRedirectIdentity(GameTestHelper h) {
        var plate = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(4, 6, 4), -3);
        var bound = BindingService.newBinding(h.getLevel(), plate, BlockPos.ZERO);
        var forged = new BoundMechanismTarget(bound.mechanismId(), "minecraft:the_nether", bound.lastKnownPos(), bound.command());
        h.assertTrue(BindingService.activate(forged, ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.INVALID,
            "Correct UUID with wrong dimension cannot dispatch");
        var entity = SoulElevatorAssembler.create(plate, null);
        entity.setPos(entity.getX(), entity.getY() + 1, entity.getZ());
        var info = BindingService.describe(h.getLevel(), bound);
        h.assertTrue(info.loaded() && info.kind() == BindingService.Kind.ELEVATOR && info.currentPos().equals(entity.blockPosition()), "Current entity position is resolved instead of old bound coordinates");
        h.assertTrue(BindingService.activate(bound, ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_UPPER)) == MechanismActivationResult.ACTIVATED,
            "Old position remains a hint, not target identity"); h.succeed();
    }
    @GameTest(template = "empty") public static void unloadedDirectionalRequestsCoalesceLatestAndPersistSnapshot(GameTestHelper h) {
        var plate = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(4, 6, 4), -3);
        var entity = SoulElevatorAssembler.create(plate, null);
        var bound = BindingService.newBinding(h.getLevel(), entity, entity.blockPosition());
        // Register a disk-loaded but not yet tracked instance to represent an unloaded UUID.
        var unloaded = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
        unloaded.load(entity.saveWithoutId(new CompoundTag())); unloaded.setUUID(UUID.randomUUID());
        MechanismIndexSavedData.get(h.getLevel()).registerDynamic(h.getLevel(), entity.mechanismId(), unloaded);
        h.assertTrue(!BindingService.describe(h.getLevel(), bound).loaded() && BindingService.describe(h.getLevel(), bound).kind() == BindingService.Kind.UNKNOWN,
            "Unloaded type is not guessed from the saved command");
        var up = ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_UPPER);
        var down = ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_LOWER);
        h.assertTrue(BindingService.activate(bound, up) == MechanismActivationResult.QUEUED, "Unloaded command queued without loading");
        h.assertTrue(BindingService.activate(bound.withCommand(MechanismCommand.GO_LOWER), down) == MechanismActivationResult.QUEUED, "Newer recall replaces previous endpoint");
        h.assertTrue(BindingService.activate(bound, up) == MechanismActivationResult.ALREADY_ACTIVE, "Old duplicate cannot overwrite newer recall");
        var saved = PendingActivationSavedData.get(h.getLevel());
        var loaded = PendingActivationSavedData.load(saved.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        var snapshot = loaded.peek(entity.mechanismId());
        h.assertTrue(snapshot.command() == MechanismCommand.GO_LOWER && snapshot.activationId().equals(down.activationId())
            && snapshot.dimension().equals(bound.dimension()) && loaded.seen(entity.mechanismId(), up.activationId()), "Pending direction, identity and receipts survive disk roundtrip");
        BindingService.registerDynamic(h.getLevel(), entity, entity);
        h.assertTrue(entity.state().idle() && entity.pressDepth() == 0 && saved.peek(entity.mechanismId()) == null,
            "Loading at requested lower origin consumes latest command without moving");
        h.succeed();
    }
    @GameTest(template = "empty") public static void queuedReverseAtBusyTargetIsConsumedWithoutLaterReturn(GameTestHelper h) {
        var entity = SoulElevatorAssembler.create(ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(4, 6, 4), -3), null);
        entity.activate(ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_UPPER));
        var saved = PendingActivationSavedData.get(h.getLevel());
        saved.enqueue(entity.mechanismId(), new PendingActivationSavedData.Pending(UUID.randomUUID(), null, MechanismCommand.GO_LOWER,
            h.getLevel().dimension().location().toString()));
        double destination = entity.targetY();
        BindingService.registerDynamic(h.getLevel(), entity, entity);
        h.assertTrue(saved.peek(entity.mechanismId()) == null && entity.targetY() == destination, "Busy reverse consumed, no secret reversal queue"); h.succeed();
    }
    @GameTest(template = "empty") public static void transactionDeferredCommandSurvivesPlateReloadAndStillTargetsUpper(GameTestHelper h) {
        var plate = ElevatorDirectionalCommandGameTests.plate(h, new BlockPos(4, 6, 4), -3);
        var binding = BindingService.newBinding(h.getLevel(), plate, plate.getBlockPos());
        var context = ElevatorDirectionalCommandGameTests.request(h, MechanismCommand.GO_UPPER);
        try {
            h.getLevel().captureBlockSnapshots = true;
            h.assertTrue(BindingService.activate(binding, context) == MechanismActivationResult.QUEUED, "Unsafe transaction schedules command");
        } finally { h.getLevel().captureBlockSnapshots = false; }
        var persisted = plate.saveWithFullMetadata(h.getLevel().registryAccess());
        plate.loadWithComponents(persisted, h.getLevel().registryAccess());
        h.assertTrue(!plate.isAssemblyPending(), "Transient wrench/assembly state clears on read");
        h.assertTrue(PendingActivationSavedData.get(h.getLevel()).peek(plate.mechanismId()).command() == MechanismCommand.GO_UPPER, "Durable remote snapshot still exists");
        BindingService.registerStatic(h.getLevel(), plate, plate.getBlockPos());
        var entity = (SoulElevatorContraptionEntity)MechanismIndexSavedData.get(h.getLevel()).resolve(h.getLevel(), plate.mechanismId());
        h.assertTrue(entity != null && entity.targetY() == entity.endpointY() && entity.state() == SoulElevatorState.PRESSING, "Assembly resumes exact command once");
        h.assertTrue(BindingService.activate(binding, context) == MechanismActivationResult.ALREADY_ACTIVE, "Reloaded deferred activation cannot replay"); h.succeed();
    }
}
