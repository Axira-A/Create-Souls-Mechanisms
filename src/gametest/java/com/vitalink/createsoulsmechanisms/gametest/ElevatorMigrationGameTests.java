package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsBehaviour;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.LeverBindings;
import com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate.StructureBlockInfo;
import net.minecraft.world.phys.*;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.UseItemOnBlockEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElevatorMigrationGameTests {
    private static final BlockPos PLATE = new BlockPos(4, 6, 4);

    @GameTest(template = "empty") public static void newPlateDefaultsToZeroWithoutChangingSavedRoutes(GameTestHelper h) {
        h.setBlock(PLATE, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        var plate = (SoulElevatorPlateBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(PLATE));
        h.assertTrue(plate.config().travelOffset() == 0 && plate.config().speed() == 1,
            "A newly placed plate starts at the centered zero route");
        for (int offset : new int[]{-128, -8, 0, 8, 128}) {
            plate.configure(offset, 1.75);
            var saved = plate.saveWithFullMetadata(h.getLevel().registryAccess());
            plate.loadWithComponents(saved, h.getLevel().registryAccess());
            h.assertTrue(plate.config().travelOffset() == offset && plate.config().speed() == 1.75,
                "The reversed UI projection does not rewrite persisted 0.1.1 signed routes");
        }
        var legacy = plate.saveWithFullMetadata(h.getLevel().registryAccess());
        legacy.remove("ElevatorSchema"); legacy.remove("TravelOffset"); legacy.remove("Speed");
        plate.loadWithComponents(legacy, h.getLevel().registryAccess());
        h.assertTrue(plate.config().travelOffset() == -8,
            "Pre-schema missing settings retain their historical upward eight-block default");
        h.succeed();
    }

    private static SoulElevatorPlateBlockEntity setup(GameTestHelper h) {
        h.setBlock(PLATE, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        h.setBlock(PLATE.below(), Blocks.BARREL);
        BlockPos pos = h.absolutePos(PLATE);
        ((BarrelBlockEntity)h.getLevel().getBlockEntity(pos.below())).setItem(0, new ItemStack(Items.DIAMOND, 17));
        h.getLevel().addFreshEntity(new SuperGlueEntity(h.getLevel(), SuperGlueEntity.span(pos, pos.below())));
        var plate = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(pos);
        plate.configure(-3, 4);
        return plate;
    }

    /** The actual 0.1.0 keys and quarter-unit speed, with no new schema keys. */
    private static CompoundTag legacyPlateData(CompoundTag source, int origin, int up, int down, int speed) {
        CompoundTag tag = source.copy();
        tag.remove("ElevatorSchema"); tag.remove("TravelOffset"); tag.remove("Speed");
        tag.putInt("Setting_rise", up); tag.putInt("Setting_descent", down); tag.putInt("Setting_speed", speed);
        tag.putInt("OriginY", origin); tag.putInt("LowerY", origin - down); tag.putInt("UpperY", origin + up);
        return tag;
    }

    private static void activate(GameTestHelper h, SoulElevatorContraptionEntity entity) {
        h.assertTrue(entity.activate(new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true))
            == MechanismActivationResult.ACTIVATED, "Activation starts one trip");
    }

    @GameTest(template = "empty") public static void legacyStaticConfigurationsMigrateOnceWithoutMovingOrigin(GameTestHelper h) {
        var plate = setup(h); UUID id = plate.mechanismId(); int origin = plate.getBlockPos().getY() + 2;
        int[][] cases = {{12, 0, -12}, {0, 9, 9}, {12, 9, -12}, {0, 0, 0}, {128, 128, -128}};
        for (int[] test : cases) {
            var old = legacyPlateData(plate.saveWithFullMetadata(h.getLevel().registryAccess()), origin, test[0], test[1], 7);
            plate.loadWithComponents(old, h.getLevel().registryAccess());
            h.assertTrue(plate.config().travelOffset() == test[2] && plate.config().speed() == 1.75, "Legacy values migrate with correct sign and speed");
            h.assertTrue(plate.originY() == origin && plate.mechanismId().equals(id), "Legacy origin and UUID stay unchanged");
            var current = plate.saveWithFullMetadata(h.getLevel().registryAccess());
            h.assertTrue(current.getInt("ElevatorSchema") == 1 && current.getInt("TravelOffset") == test[2], "Saved configuration has an explicit signed schema");
            h.assertTrue(!current.contains("Setting_rise") && !current.contains("Setting_descent") && !current.contains("LowerY"), "Legacy configuration is not written again");
            plate.loadWithComponents(current, h.getLevel().registryAccess());
            h.assertTrue(plate.originY() == origin && plate.config().travelOffset() == test[2] && plate.mechanismId().equals(id), "Repeated load does not re-migrate or re-anchor");
        }
        h.assertTrue(plate.getAllBehaviours().stream().noneMatch(b -> b instanceof ValueSettingsBehaviour), "Plate exposes no Create configuration markers or native settings target");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE);
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 200) public static void positiveOffsetDescendsThenReturnsToOrigin(GameTestHelper h) {
        var plate = setup(h); plate.configure(3, 4);
        var entity = SoulElevatorAssembler.create(plate, null); h.assertTrue(entity != null, "Positive route assembles");
        double origin = entity.getY(); activate(h, entity);
        h.assertTrue(entity.targetY() == origin - 3, "Positive offset selects a lower first destination");
        h.runAfterDelay(80, () -> {
            h.assertTrue(entity.getY() == origin - 3 && entity.state().idle(), "Downward trip reaches exact endpoint");
            activate(h, entity); h.assertTrue(entity.targetY() == origin, "The second destination is the original anchor");
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(entity.getY() == origin && entity.state().idle(), "Return reaches original anchor");
            h.assertTrue(entity.safelyDisassemble(), "Returned structure safely disassembles");
            assertInventoryAndGlue(h, h.absolutePos(PLATE)); h.succeed();
        });
    }

    @GameTest(template = "empty") public static void zeroOffsetLeavesStaticStructureAndInventoryIntact(GameTestHelper h) {
        var plate = setup(h); plate.configure(0, 4); UUID id = plate.mechanismId();
        h.assertTrue(!SoulElevatorAssembler.assemble(plate, null), "Zero offset cannot assemble a moving structure");
        h.assertTrue(plate.activate(new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true)) == MechanismActivationResult.INVALID, "Zero offset remote request cannot move");
        h.assertTrue(plate.mechanismId().equals(id) && !plate.assembling, "Zero offset preserves identity and unlocks assembly");
        h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(plate.getBlockPos()).inflate(2)).isEmpty(), "No zero-distance entity is spawned");
        assertInventoryAndGlue(h, plate.getBlockPos()); h.succeed();
    }

    @GameTest(template = "empty") public static void migratedDiscardedEndpointChecksTheWholeInitialPath(GameTestHelper h) {
        var plate = setup(h); int current = plate.getBlockPos().getY();
        var old = legacyPlateData(plate.saveWithFullMetadata(h.getLevel().registryAccess()), current + 2, 3, 2, 16);
        plate.loadWithComponents(old, h.getLevel().registryAccess());
        h.assertTrue(plate.lowerY() == current + 2 && plate.endpointY() == current + 5, "Legacy lower position lies outside the selected new pair");
        h.setBlock(PLATE.above(), Blocks.DIAMOND_BLOCK);
        h.assertTrue(!SoulElevatorAssembler.assemble(plate, null), "Obstacle between current position and new origin is checked");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE); h.assertBlockPresent(Blocks.DIAMOND_BLOCK, PLATE.above());
        assertInventoryAndGlue(h, plate.getBlockPos());
        h.setBlock(PLATE.above(), Blocks.AIR);
        var entity = SoulElevatorAssembler.create(plate, null); h.assertTrue(entity != null && entity.getY() == current, "Clear path assembles without teleporting");
        activate(h, entity); h.assertTrue(entity.targetY() == current + 5, "Initial legacy leg selects retained upper endpoint"); h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 350) public static void legacyDescendingTripKeepsPositionTargetInventoryAndFuturePair(GameTestHelper h) {
        verifyLegacyDynamicTrip(h, true);
    }
    @GameTest(template = "empty", timeoutTicks = 350) public static void legacyAscendingTripKeepsPositionTargetInventoryAndFuturePair(GameTestHelper h) {
        verifyLegacyDynamicTrip(h, false);
    }

    private static void verifyLegacyDynamicTrip(GameTestHelper h, boolean descending) {
        var plate = setup(h); UUID id = plate.mechanismId(); int origin = plate.originY();
        var oldEntity = SoulElevatorAssembler.create(plate, null); h.assertTrue(oldEntity != null, "Fixture assembles through Create");
        var oldContraption = (SoulElevatorContraption)oldEntity.getContraption();
        var info = oldContraption.getBlocks().get(oldEntity.plateLocalPos());
        var oldPlate = legacyPlateData(info.nbt(), origin, 3, 2, 16);
        var oldUpdateTag = oldPlate.copy(); oldUpdateTag.remove("id");
        oldContraption.updatePlateSnapshot(new StructureBlockInfo(info.pos(), info.state().setValue(SoulElevatorPlateBlock.PRESS_DEPTH, 3), oldPlate));
        double current = origin + (descending ? 1.5 : -1.25);
        oldEntity.setPos(oldEntity.getX(), current, oldEntity.getZ());
        CompoundTag snapshot = oldEntity.saveWithoutId(new CompoundTag());
        snapshot.remove("ElevatorSchema"); snapshot.remove("TravelOffset");
        snapshot.putDouble("LowerY", origin - 2); snapshot.putDouble("UpperY", origin + 3);
        double endpoint = origin + (descending ? -2 : 3);
        snapshot.putDouble("TargetY", endpoint); snapshot.putDouble("VelocityY", descending ? -.1 : .1);
        snapshot.putString("SoulState", (descending ? SoulElevatorState.MOVING_DOWN : SoulElevatorState.MOVING_UP).name());
        snapshot.putInt("PressDepth", 3); snapshot.putBoolean("RearmLock", true); snapshot.putLong("StateElapsed", 4);
        // Create keeps a distinct updateTags cache. A real 0.1.0 save contains
        // legacy settings there too, not just in StructureBlockInfo.nbt().
        storedBlock(snapshot.getCompound("Contraption"), oldEntity.plateLocalPos()).put("UpdateTag", oldUpdateTag.copy());
        CompoundTag originalBarrel = storedBlock(snapshot.getCompound("Contraption"), oldEntity.plateLocalPos().below()).copy();
        oldEntity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        var firstLoad = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
        firstLoad.load(snapshot); h.getLevel().addFreshEntity(firstLoad);
        int offset = descending ? 2 : -3;
        h.assertTrue(firstLoad.getY() == current && firstLoad.targetY() == endpoint && firstLoad.originY() == origin, "Loading preserves actual position, origin and committed destination");
        h.assertTrue(firstLoad.config().travelOffset() == offset && firstLoad.mechanismId().equals(id), "Old destination chooses signed side and preserves identity");
        h.assertTrue(firstLoad.pressDepth() == 3 && firstLoad.synchronizedVelocity() == 0, "Legacy pressure and safe recovery pause survive");
        var captured = (SoulElevatorContraption)firstLoad.getContraption();
        var actor = captured.getActorAt(firstLoad.plateLocalPos());
        h.assertTrue(captured.getBlocks().size() == 2 && actor != null && actor.left.nbt().getInt("TravelOffset") == offset
            && actor.right.blockEntityData.getInt("TravelOffset") == offset, "Captured plate and actor share the migrated configuration");
        var savedAgain = firstLoad.saveWithoutId(new CompoundTag());
        h.assertTrue(savedAgain.getInt("ElevatorSchema") == 1 && savedAgain.getDouble("TargetY") == endpoint, "Saving during recovery keeps the committed legacy leg");
        var diskPlate = storedBlock(savedAgain.getCompound("Contraption"), firstLoad.plateLocalPos());
        assertSignedSnapshot(h, diskPlate.getCompound("Data"), offset, id);
        assertSignedSnapshot(h, diskPlate.getCompound("UpdateTag"), offset, id);
        var spawnPlate = storedBlock(captured.writeNBT(h.getLevel().registryAccess(), true), firstLoad.plateLocalPos());
        assertSignedSnapshot(h, spawnPlate.getCompound("Data"), offset, id);
        h.assertTrue(storedBlock(savedAgain.getCompound("Contraption"), firstLoad.plateLocalPos().below()).equals(originalBarrel), "Migration leaves every captured barrel field unchanged");
        h.assertTrue(savedAgain.getCompound("Contraption").get("Superglue").equals(snapshot.getCompound("Contraption").get("Superglue")), "Migration leaves captured glue unchanged");

        // Also repair saves created by the early 0.1.1 implementation: main Data
        // already has the signed schema but UpdateTag still contains old values.
        diskPlate.put("UpdateTag", oldUpdateTag.copy());
        firstLoad.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
        restored.load(savedAgain); h.getLevel().addFreshEntity(restored);
        var repaired = restored.saveWithoutId(new CompoundTag());
        assertSignedSnapshot(h, storedBlock(repaired.getCompound("Contraption"), restored.plateLocalPos()).getCompound("UpdateTag"), offset, id);
        assertSignedSnapshot(h, storedBlock(restored.getContraption().writeNBT(h.getLevel().registryAccess(), true), restored.plateLocalPos()).getCompound("Data"), offset, id);
        h.assertTrue(restored.getY() == current && restored.targetY() == endpoint && restored.mechanismId().equals(id), "Repairing only the stale client cache preserves motion and identity");
        h.runAfterDelay(100, () -> {
            h.assertTrue(restored.getY() == endpoint && restored.state().idle(), "Legacy leg finishes at its original target");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, restored.getBoundingBox().inflate(2)).size() == 1, "Migration leaves exactly one entity");
            activate(h, restored); h.assertTrue(restored.targetY() == origin, "Next leg returns to origin rather than discarded old endpoint");
        });
        h.runAfterDelay(180, () -> {
            h.assertTrue(restored.getY() == origin && restored.state().idle(), "New pair reaches original anchor");
            activate(h, restored); h.assertTrue(restored.targetY() == endpoint, "New pair repeatedly selects retained endpoint");
        });
        h.runAfterDelay(260, () -> {
            h.assertTrue(restored.getY() == endpoint && restored.state().idle() && restored.safelyDisassemble(), "Migrated structure disassembles at selected endpoint");
            BlockPos position = h.absolutePos(PLATE).offset(0, (int)(endpoint - origin), 0);
            var placed = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(position);
            h.assertTrue(placed != null && placed.mechanismId().equals(id) && placed.originY() == origin
                && placed.config().travelOffset() == offset, "Disassembly restores migrated snapshot instead of old settings");
            assertInventoryAndGlue(h, position);
            var reassembled = SoulElevatorAssembler.create(placed, null);
            h.assertTrue(reassembled != null && reassembled.mechanismId().equals(id), "Migrated endpoint can reassemble with same identity");
            activate(h, reassembled); h.assertTrue(reassembled.targetY() == origin, "Reassembly retains route origin"); h.succeed();
        });
    }

    @GameTest(template = "empty") public static void signedConfigurationRequiresValidServerAuthority(GameTestHelper h) {
        var plate = setup(h); var player = player(h, plate.getBlockPos());
        var initial = plate.config(); var pos = plate.getBlockPos(); UUID id = plate.mechanismId();
        ConfigureMechanismPayload[] rejected = {
            new ConfigureMechanismPayload(pos, UUID.randomUUID(), 2, 2, 0, 1),
            new ConfigureMechanismPayload(pos, id, 0, 1, 0, 1),
            new ConfigureMechanismPayload(pos, id, 2, -129, 0, 1),
            new ConfigureMechanismPayload(pos, id, 2, 129, 0, 1),
            new ConfigureMechanismPayload(pos, id, 2, 2, 1, 1),
            new ConfigureMechanismPayload(pos, id, 2, 2, 0, Double.NaN),
            new ConfigureMechanismPayload(pos, id, 2, 2, 0, Double.POSITIVE_INFINITY),
            new ConfigureMechanismPayload(pos, id, 2, 2, 0, .24),
            new ConfigureMechanismPayload(pos, id, 2, 2, 0, 8.01)
        };
        for (var payload : rejected) {
            ConfigureMechanismPayload.apply(player, payload);
            h.assertTrue(plate.config().equals(initial), "Invalid type, UUID, signed range, reserved field or speed is rejected");
        }
        var valid = new ConfigureMechanismPayload(pos, id, 2, 2, 0, 1);
        player.setGameMode(GameType.SURVIVAL); ConfigureMechanismPayload.apply(player, valid);
        h.assertTrue(plate.config().equals(initial), "Survival cannot configure signed travel");
        player.setGameMode(GameType.SPECTATOR); ConfigureMechanismPayload.apply(player, valid);
        h.assertTrue(plate.config().equals(initial), "Spectator cannot configure signed travel");
        player.setGameMode(GameType.CREATIVE); player.setPos(Vec3.atCenterOf(pos).add(20, 0, 0));
        ConfigureMechanismPayload.apply(player, valid); h.assertTrue(plate.config().equals(initial), "Distant creative player is rejected");
        player.setPos(Vec3.atCenterOf(pos).add(2, 0, 0)); plate.assembling = true;
        ConfigureMechanismPayload.apply(player, valid); h.assertTrue(plate.config().equals(initial), "Assembly cannot be reconfigured concurrently");
        plate.assembling = false;
        for (int offset : new int[]{-128, 128, 0}) {
            double speed = offset < 0 ? .25 : offset > 0 ? 8 : 1.5;
            ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(pos, id, 2, offset, 0, speed));
            h.assertTrue(plate.config().travelOffset() == offset && plate.config().speed() == speed, "Authorized boundary values and neutral zero are accepted");
        }
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 40) public static void directConfigurationYieldsToBindingAndWrench(GameTestHelper h) {
        var plate = setup(h); var player = player(h, plate.getBlockPos());
        var hit = new BlockHitResult(Vec3.atCenterOf(plate.getBlockPos()), Direction.UP, plate.getBlockPos(), false);
        var state = plate.getBlockState();
        h.assertTrue(state.useWithoutItem(h.getLevel(), player, hit).consumesAction(), "Creative empty-hand right click is consumed for configuration");
        player.setGameMode(GameType.SURVIVAL);
        h.assertTrue(state.useWithoutItem(h.getLevel(), player, hit) == InteractionResult.PASS, "Survival right click does not enter configuration");
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.OFF_HAND, AllItems.WRENCH.asStack());
        h.assertTrue(!SoulElevatorPlateBlock.canOpenConfiguration(player), "Offhand wrench keeps its interaction priority");
        player.setItemInHand(InteractionHand.OFF_HAND, ItemStack.EMPTY);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(CSMItems.SOUL_LEVER.get()));
        h.assertTrue(state.useWithoutItem(h.getLevel(), player, hit) == InteractionResult.PASS, "Lever binding reaches the item interaction");
        player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        var bindings = player.getMainHandItem().getOrDefault(CSMDataComponents.LEVER_BINDINGS.get(), LeverBindings.EMPTY);
        h.assertTrue(bindings.targets().stream().anyMatch(target -> target.mechanismId().equals(plate.mechanismId())), "Ordinary lever binding still records the plate identity");
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        h.assertTrue(state.useWithoutItem(h.getLevel(), player, hit) == InteractionResult.PASS, "Wrench assembly reaches the item interaction");
        var pos = plate.getBlockPos(); var initial = plate.config();
        h.assertTrue(h.getLevel().getPoiManager().existsAtPosition(PoiTypes.FISHERMAN, pos.below()), "Placed barrel is initially a registered POI");
        AtomicInteger multiPlaceEvents = new AtomicInteger();
        Consumer<BlockEvent.EntityMultiPlaceEvent> placementListener = event -> {
            if (event.getEntity() == player) multiPlaceEvents.incrementAndGet();
        };
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityMultiPlaceEvent.class, placementListener);
        try {
            h.assertTrue(player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction(), "Real ItemStack.useOn queues wrench assembly");
            player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
        } finally { NeoForge.EVENT_BUS.unregister(placementListener); }
        h.assertTrue(plate.isAssemblyPending() && plate.isAssemblyBusy() && !plate.assembling, "Pending request blocks other entry points without self-blocking the executor");
        h.assertTrue(multiPlaceEvents.get() == 0, "Wrench request makes no block placement transaction to replay or roll back");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE); assertInventoryAndGlue(h, pos);
        h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(pos).inflate(2)).isEmpty(), "No entity or structure changes occur in the item-use tick");
        h.assertTrue(SoulElevatorAssembler.create(plate, player) == null, "Direct second assembly cannot bypass the pending request");
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(pos, plate.mechanismId(), 2, 10, 0, 8));
        h.assertTrue(plate.config().equals(initial), "Configuration cannot replace a queued route");
        var reloaded = new SoulElevatorPlateBlockEntity(pos, state);
        reloaded.loadWithComponents(plate.saveWithFullMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(!reloaded.isAssemblyPending(), "Transient assembly request is not persisted");
        h.runAfterDelay(3, () -> {
            h.assertBlockPresent(Blocks.AIR, PLATE);
            var entities = h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(pos).inflate(2));
            h.assertTrue(entities.size() == 1, "Repeated wrench clicks produce exactly one entity after the next tick");
            h.assertTrue(!h.getLevel().getPoiManager().existsAtPosition(PoiTypes.FISHERMAN, pos.below()), "Assembled barrel POI is removed once");
            h.assertTrue(entities.getFirst().safelyDisassemble(), "Deferred structure can disassemble safely");
            assertInventoryAndGlue(h, pos);
            h.assertTrue(h.getLevel().getPoiManager().existsAtPosition(PoiTypes.FISHERMAN, pos.below()), "Disassembled barrel POI is restored");
            h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40) public static void cancelledNeoForgeItemUseDoesNotQueueAssembly(GameTestHelper h) {
        var plate = setup(h); var player = player(h, plate.getBlockPos());
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        AtomicInteger cancellations = new AtomicInteger();
        Consumer<UseItemOnBlockEvent> listener = event -> {
            if (event.getPlayer() == player && event.getUsePhase() == UseItemOnBlockEvent.UsePhase.ITEM_AFTER_BLOCK) {
                cancellations.incrementAndGet(); event.cancelWithResult(ItemInteractionResult.FAIL);
            }
        };
        NeoForge.EVENT_BUS.addListener(UseItemOnBlockEvent.class, listener);
        try {
            h.assertTrue(useWrench(player, plate.getBlockPos()) == InteractionResult.FAIL, "ItemStack.useOn returns the real NeoForge cancellation result");
        } finally { NeoForge.EVENT_BUS.unregister(listener); }
        h.assertTrue(cancellations.get() == 1 && !plate.isAssemblyPending(), "Cancelled ITEM_AFTER_BLOCK never invokes WrenchItem or queues a request");
        h.runAfterDelay(3, () -> {
            h.assertTrue(h.getLevel().getBlockEntity(plate.getBlockPos()) == plate && !plate.isAssemblyPending(), "Cancelled interaction stays static after the execution tick");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(plate.getBlockPos()).inflate(2)).isEmpty(), "Cancelled interaction creates no entity");
            assertInventoryAndGlue(h, plate.getBlockPos()); h.succeed();
        });
    }

    @GameTest(template = "empty", timeoutTicks = 60) public static void queuedWrenchRechecksPlayerAtExecution(GameTestHelper h) {
        setup(h);
        rejectChangedRequester(h, List.of(
            player -> player.setPos(player.position().add(20, 0, 0)),
            player -> player.setServerLevel(h.getLevel().getServer().getLevel(net.minecraft.world.level.Level.NETHER)),
            player -> player.setGameMode(GameType.SPECTATOR),
            player -> player.setGameMode(GameType.ADVENTURE),
            player -> player.setHealth(0)), 0);
    }
    private static void rejectChangedRequester(GameTestHelper h, List<Consumer<FakePlayer>> changes, int index) {
        var plate = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(PLATE));
        var player = player(h, plate.getBlockPos()); player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        h.assertTrue(useWrench(player, plate.getBlockPos()).consumesAction() && plate.isAssemblyPending(), "Valid requester queues through ItemStack.useOn");
        changes.get(index).accept(player);
        h.runAfterDelay(3, () -> {
            h.assertTrue(h.getLevel().getBlockEntity(plate.getBlockPos()) == plate && !plate.isAssemblyBusy(), "Invalidated requester is rejected and releases the pending slot");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(plate.getBlockPos()).inflate(2)).isEmpty(), "Invalidated requester cannot create an entity");
            assertInventoryAndGlue(h, plate.getBlockPos());
            if (index + 1 == changes.size()) h.succeed(); else rejectChangedRequester(h, changes, index + 1);
        });
    }

    @GameTest(template = "empty", timeoutTicks = 40) public static void queuedWrenchDoesNotFollowReplacementIdentity(GameTestHelper h) {
        var plate = setup(h); var pos = plate.getBlockPos(); var id = plate.mechanismId(); var player = player(h, pos);
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        h.assertTrue(useWrench(player, pos).consumesAction() && plate.isAssemblyPending(), "Original identity queues assembly");
        h.setBlock(PLATE, Blocks.AIR); h.setBlock(PLATE, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        var replacement = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(pos);
        h.assertTrue(!replacement.mechanismId().equals(id) && !replacement.isAssemblyPending() && !plate.isAssemblyPending(), "Replacement identity receives no request and removed BE clears its queue");
        h.runAfterDelay(3, () -> {
            h.assertTrue(h.getLevel().getBlockEntity(pos) == replacement && !replacement.isAssemblyPending(), "Next tick cannot transfer old request to replacement block");
            h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(pos).inflate(2)).isEmpty(), "Stale request creates no entity");
            h.succeed();
        });
    }

    private static InteractionResult useWrench(FakePlayer player, BlockPos pos) {
        var hit = new BlockHitResult(Vec3.atCenterOf(pos), Direction.UP, pos, false);
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    private static FakePlayer player(GameTestHelper h, BlockPos pos) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "elevator_auth"));
        player.setGameMode(GameType.CREATIVE); player.setPos(Vec3.atCenterOf(pos).add(2, 0, 0)); return player;
    }
    private static CompoundTag storedBlock(CompoundTag contraption, BlockPos localPos) {
        for (Tag entry : contraption.getCompound("Blocks").getList("BlockList", Tag.TAG_COMPOUND)) {
            CompoundTag block = (CompoundTag)entry;
            if (block.getLong("Pos") == localPos.asLong()) return block;
        }
        throw new IllegalStateException("Missing captured block " + localPos);
    }
    private static void assertSignedSnapshot(GameTestHelper h, CompoundTag data, int offset, UUID id) {
        h.assertTrue(data.getInt("ElevatorSchema") == 1 && data.getInt("TravelOffset") == offset
            && data.hasUUID("MechanismId") && data.getUUID("MechanismId").equals(id), "Plate snapshot has the same schema, signed route and identity");
        h.assertTrue(!data.contains("Setting_rise") && !data.contains("Setting_descent") && !data.contains("Setting_speed")
            && !data.contains("LowerY") && !data.contains("UpperY"), "Disk and spawn snapshots contain no legacy configuration");
    }
    private static void assertInventoryAndGlue(GameTestHelper h, BlockPos plate) {
        var barrel = h.getLevel().getBlockEntity(plate.below());
        h.assertTrue(barrel instanceof BarrelBlockEntity && ((BarrelBlockEntity)barrel).getItem(0).is(Items.DIAMOND)
            && ((BarrelBlockEntity)barrel).getItem(0).getCount() == 17, "All mounted inventory items survive");
        h.assertTrue(SuperGlueEntity.isGlued(h.getLevel(), plate, Direction.DOWN, null), "Captured glue survives");
    }
}
