package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import com.simibubi.create.content.contraptions.AssemblyException;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElevatorGameTests {
    private static final BlockPos PLATE = new BlockPos(4, 3, 4);
    private static SoulElevatorPlateBlockEntity setup(GameTestHelper h) {
        h.setBlock(PLATE, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        h.setBlock(PLATE.below(), Blocks.STONE);
        var level = h.getLevel();
        level.addFreshEntity(new SuperGlueEntity(level, SuperGlueEntity.span(h.absolutePos(PLATE), h.absolutePos(PLATE.below()))));
        var be = (SoulElevatorPlateBlockEntity)level.getBlockEntity(h.absolutePos(PLATE));
        be.configure(-3, 4); return be;
    }
    private static SoulElevatorContraptionEntity assemble(GameTestHelper h) {
        var entity = SoulElevatorAssembler.create(setup(h), null);
        h.assertTrue(entity != null, "Assembly must succeed"); return entity;
    }
    private static void activate(GameTestHelper h, SoulElevatorContraptionEntity entity) {
        h.assertTrue(entity.activate(new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true)) == MechanismActivationResult.ACTIVATED, "Remote trigger accepted");
    }
    @GameTest(template = "empty") public static void glueCollectsOnlyConnectedStructure(GameTestHelper h) throws AssemblyException {
        var be = setup(h); h.setBlock(PLATE.east(), Blocks.GOLD_BLOCK);
        var c = new SoulElevatorContraption(); h.assertTrue(c.assemble(h.getLevel(), be.getBlockPos()), "Search succeeds");
        h.assertTrue(c.getBlocks().size() == 2, "Only glued plate and stone are captured");
        h.assertTrue(h.getLevel().getBlockState(be.getBlockPos()).is(CSMBlocks.SOUL_ELEVATOR_PLATE.get()), "Search leaves world unchanged"); h.succeed();
    }
    @GameTest(template = "empty") public static void duplicatePlateRejectedAtomically(GameTestHelper h) {
        var be = setup(h); h.setBlock(PLATE.below(), CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        h.assertTrue(!SoulElevatorAssembler.assemble(be, null), "Two plates rejected");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE); h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE.below()); h.succeed();
    }
    @GameTest(template = "empty") public static void immovableGlueRejectedAtomically(GameTestHelper h) {
        var be = setup(h); h.setBlock(PLATE.below(), Blocks.OBSIDIAN);
        h.assertTrue(!SoulElevatorAssembler.assemble(be, null), "Immovable glued boundary rejected");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE); h.assertBlockPresent(Blocks.OBSIDIAN, PLATE.below()); h.succeed();
    }
    @GameTest(template = "empty") public static void assemblyPreservesUuidAndCreatesOneEntity(GameTestHelper h) {
        var be = setup(h); UUID id = be.mechanismId();
        var entity = SoulElevatorAssembler.create(be, null);
        h.assertTrue(entity != null && entity.mechanismId().equals(id), "UUID preserved");
        h.assertTrue(!SoulElevatorAssembler.assemble(be, null), "Removed BE cannot assemble twice");
        h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(h.absolutePos(PLATE)).inflate(2)).size() == 1, "Only one elevator");
        h.assertBlockPresent(Blocks.AIR, PLATE); h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 300) public static void roundTripPressDepthAndExactEndpoints(GameTestHelper h) {
        var entity = assemble(h); double origin = entity.getY(); activate(h, entity);
        h.runAfterDelay(7, () -> {
            h.assertTrue(entity.pressDepth() == 3, "Press depth reaches 3");
            var c = (SoulElevatorContraption)entity.getContraption();
            h.assertTrue(c.getActorAt(entity.plateLocalPos()).left.state().getValue(SoulElevatorPlateBlock.PRESS_DEPTH) == 3, "Actor state updated");
            h.assertTrue(c.simplifiedEntityColliders.size > 0, "Server colliders remain available");
            double highest = -Double.MAX_VALUE;
            for (int i = 0; i < c.simplifiedEntityColliders.size; i++)
                highest = Math.max(highest, c.simplifiedEntityColliders.centerY[i] + c.simplifiedEntityColliders.extentsY[i]);
            h.assertTrue(Math.abs(highest - 3.5 / 16) < 1e-6, "Server collision top actually descends three pixels");
        });
        h.runAfterDelay(80, () -> {
            h.assertTrue(entity.getY() == origin + 3 && entity.pressDepth() == 0 && entity.state().idle(), "Upper endpoint exact and released");
            activate(h, entity);
        });
        h.runAfterDelay(160, () -> {
            h.assertTrue(entity.getY() == origin && entity.state().idle(), "Lower endpoint exact");
            h.assertTrue(entity.safelyDisassemble(), "Idle can disassemble");
            h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE); h.assertBlockPresent(Blocks.STONE, PLATE.below()); h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 300) public static void obstructionStallsAndResumesWithoutDestruction(GameTestHelper h) {
        var entity = assemble(h); double origin = entity.getY();
        h.setBlock(PLATE.above(2), Blocks.DIAMOND_BLOCK); activate(h, entity);
        h.runAfterDelay(80, () -> {
            h.assertTrue(entity.state() == SoulElevatorState.STALLED && entity.isAlive(), "Obstacle stalls intact entity");
            h.assertBlockPresent(Blocks.DIAMOND_BLOCK, PLATE.above(2)); h.setBlock(PLATE.above(2), Blocks.AIR);
        });
        h.runAfterDelay(180, () -> { h.assertTrue(entity.getY() == origin + 3 && entity.state().idle(), "Resumes after obstruction removed"); h.succeed(); });
    }
    @GameTest(template = "empty", timeoutTicks = 300) public static void midTravelNbtReloadResumesSingleEntity(GameTestHelper h) {
        var entity = assemble(h); double origin = entity.getY(); UUID id = entity.mechanismId(); activate(h, entity);
        h.runAfterDelay(18, () -> {
            h.assertTrue(entity.state().moving(), "Save occurs during movement");
            CompoundTag tag = entity.saveWithoutId(new CompoundTag());
            entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
            restored.load(tag); h.getLevel().addFreshEntity(restored);
            h.assertTrue(restored.mechanismId().equals(id), "Persistence retains UUID");
            h.runAfterDelay(100, () -> {
                h.assertTrue(restored.getY() == origin + 3 && restored.state().idle(), "Restored trip arrives");
                h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, restored.getBoundingBox().inflate(2)).size() == 1, "Reload does not duplicate"); h.succeed();
            });
        });
    }
    @GameTest(template = "empty", timeoutTicks = 80) public static void recoveryPublishesZeroVelocityUntilSafeResume(GameTestHelper h) {
        var entity = assemble(h); activate(h, entity);
        h.runAfterDelay(18, () -> {
            h.assertTrue(entity.state().moving() && entity.velocityY() > 0, "Snapshot has a nonzero resume velocity");
            CompoundTag snapshot = entity.saveWithoutId(new CompoundTag());
            double resumeVelocity = entity.velocityY();
            entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
            restored.load(snapshot); h.getLevel().addFreshEntity(restored);
            double savedY = restored.getY();
            h.assertTrue(restored.velocityY() == resumeVelocity, "Internal resume velocity survives persistence");
            h.assertTrue(restored.synchronizedVelocity() == 0, "Client prediction initially receives zero");
            h.runAfterDelay(5, () -> {
                h.assertTrue(restored.getY() == savedY && restored.getDeltaMovement().lengthSqr() == 0, "Recovery delay holds physical position");
                h.assertTrue(restored.synchronizedVelocity() == 0, "Periodic correction remains stationary during delay");
                h.assertTrue(restored.saveWithoutId(new CompoundTag()).getDouble("VelocityY") == resumeVelocity, "Saving during delay retains resume speed");
            });
            h.runAfterDelay(12, () -> {
                h.assertTrue(restored.getY() > savedY && restored.synchronizedVelocity() > 0, "End of recovery publishes actual movement again");
                h.succeed();
            });
        });
    }
    @GameTest(template = "empty") public static void unsafeDisassemblyLeavesStructureIntact(GameTestHelper h) {
        var entity = assemble(h); h.setBlock(PLATE.below(), Blocks.DIAMOND_BLOCK);
        h.assertTrue(!entity.safelyDisassemble() && entity.isAlive(), "Occupied destination rejects disassembly");
        h.assertBlockPresent(Blocks.DIAMOND_BLOCK, PLATE.below());
        h.assertTrue(entity.getContraption().getBlocks().size() == 2, "All captured blocks retained"); h.succeed();
    }
    @GameTest(template = "empty") public static void movingPlateRequiresSneakWrenchToDisassemble(GameTestHelper h) {
        var entity = assemble(h);
        var player = fakePlayer(h);
        player.setPos(entity.getX() + 1.25, entity.getY() + 6.5 / 16, entity.getZ() + .5);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, com.simibubi.create.AllItems.WRENCH.asStack());
        var interaction = new SoulElevatorPlateInteractionBehaviour();
        player.setShiftKeyDown(false);
        h.assertTrue(!interaction.handlePlayerInteraction(player, net.minecraft.world.InteractionHand.MAIN_HAND, entity.plateLocalPos(), entity), "Ordinary wrench interaction is not a dismantling request");
        h.assertTrue(entity.isAlive() && entity.getContraption().getBlocks().size() == 2, "Ordinary wrench preserves the complete contraption");
        h.assertBlockPresent(Blocks.AIR, PLATE);
        player.setShiftKeyDown(true);
        h.assertTrue(interaction.handlePlayerInteraction(player, net.minecraft.world.InteractionHand.MAIN_HAND, entity.plateLocalPos(), entity), "Sneaking wrench submits dismantling request");
        h.assertTrue(!entity.isAlive(), "Safe idle contraption is dismantled");
        h.assertBlockPresent(CSMBlocks.SOUL_ELEVATOR_PLATE.get(), PLATE);
        h.assertBlockPresent(Blocks.STONE, PLATE.below());
        player.discard(); h.succeed();
    }
    @GameTest(template = "empty") public static void destroyInvalidatesBindingButChunkUnloadPreservesIt(GameTestHelper h) {
        var entity = assemble(h);
        var index = com.vitalink.createsoulsmechanisms.mechanism.binding.MechanismIndexSavedData.get(h.getLevel());
        UUID id = entity.mechanismId();
        h.assertTrue(index.contains(id), "Assembled identity indexed");
        CompoundTag snapshot = entity.saveWithoutId(new CompoundTag());
        entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
        h.assertTrue(index.contains(id), "Chunk unload retains identity");
        var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
        restored.load(snapshot); h.getLevel().addFreshEntity(restored);
        restored.remove(Entity.RemovalReason.KILLED);
        h.assertTrue(!index.contains(id), "Permanent removal invalidates identity"); h.succeed();
    }
    @GameTest(template = "empty") public static void mountedInventoryAndGlueSurviveDisassembly(GameTestHelper h) {
        var be = setup(h); h.setBlock(PLATE.below(), Blocks.BARREL);
        ((BarrelBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(PLATE.below()))).setItem(0, new ItemStack(Items.DIAMOND, 17));
        var entity = SoulElevatorAssembler.create(be, null);
        h.assertTrue(entity != null && entity.safelyDisassemble(), "Inventory structure roundtrip");
        var barrel = (BarrelBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(PLATE.below()));
        h.assertTrue(barrel.getItem(0).is(Items.DIAMOND) && barrel.getItem(0).getCount() == 17, "Inventory count conserved");
        h.assertTrue(SuperGlueEntity.isGlued(h.getLevel(), h.absolutePos(PLATE), Direction.DOWN, null), "Glue restored"); h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 40) public static void twoFakeServerPlayersTriggerOnceAndFeetDescend(GameTestHelper h) {
        var entity = assemble(h);
        var first = fakePlayer(h);
        var second = fakePlayer(h);
        double initialFeet = entity.getY() + 6.5 / 16;
        first.setNoGravity(true); second.setNoGravity(true);
        first.getAbilities().flying = false; second.getAbilities().flying = false;
        first.setPos(entity.getX() + .35, initialFeet, entity.getZ() + .5);
        second.setPos(entity.getX() + .65, initialFeet, entity.getZ() + .5);
        h.runAfterDelay(9, () -> {
            h.assertTrue(entity.pressDepth() == 3, "Two stable standing observations trigger press");
            h.assertTrue(Math.abs(first.getY() - (initialFeet - 3.0 / 16)) < .01, "First server player's feet descend with collision");
            h.assertTrue(Math.abs(second.getY() - (initialFeet - 3.0 / 16)) < .01, "Second server player's feet descend with collision");
            h.assertTrue(entity.activate(new MechanismActivationContext(h.getLevel(), first, UUID.randomUUID(), true)) == MechanismActivationResult.BUSY, "Concurrent activation cannot duplicate trip");
            first.discard(); second.discard(); h.succeed();
        });
    }
    @GameTest(template = "empty", timeoutTicks = 120) public static void releasingWaitsForHeadroomThenRaisesPlayer(GameTestHelper h) {
        var entity = assemble(h); activate(h, entity);
        h.runAfterDelay(7, () -> {
            CompoundTag snapshot = entity.saveWithoutId(new CompoundTag());
            snapshot.putString("SoulState", SoulElevatorState.RELEASING.name());
            snapshot.putLong("StateElapsed", 0); snapshot.putDouble("VelocityY", 0);
            entity.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            var restored = new SoulElevatorContraptionEntity(CSMEntityTypes.SOUL_ELEVATOR.get(), h.getLevel());
            restored.load(snapshot); h.getLevel().addFreshEntity(restored);
            var player = fakePlayer(h);
            player.setNoGravity(true); player.getAbilities().flying = false;
            double feet = restored.getY() + 3.5 / 16;
            player.setPos(restored.getX() + .5, feet, restored.getZ() + .5);
            // Hanging lantern starts at 1/16 above its cell: a real 1.8-high player
            // fits at depth 3, but cannot rise by the next 1/16 step.
            h.setBlock(PLATE.above(3), Blocks.STONE);
            h.setBlock(PLATE.above(2), Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
            h.assertTrue(h.getLevel().noCollision(player), "Normal player initially fits below hanging lantern");
            h.runAfterDelay(35, () -> {
                h.assertTrue(restored.state() == SoulElevatorState.RELEASING && restored.pressDepth() > 0, "Release pauses under ceiling");
                h.assertTrue(h.getLevel().noCollision(player), "Player never enters ceiling");
                h.setBlock(PLATE.above(2), Blocks.AIR);
                h.runAfterDelay(15, () -> {
                    h.assertTrue(restored.pressDepth() == 0, "Release completes after ceiling removed");
                    h.assertTrue(Math.abs(player.getY() - (feet + 3.0 / 16)) < .01, "Player rises with the released plate");
                    player.discard(); h.succeed();
                });
            });
        });
    }
    private static net.neoforged.neoforge.common.util.FakePlayer fakePlayer(GameTestHelper h) {
        UUID id = UUID.randomUUID();
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(id, "csmtest_" + id.toString().substring(0, 8)));
        h.getLevel().addNewPlayer(player);
        return player;
    }
}

