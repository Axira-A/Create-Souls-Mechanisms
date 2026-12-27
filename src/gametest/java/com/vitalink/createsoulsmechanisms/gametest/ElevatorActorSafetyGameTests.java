package com.vitalink.createsoulsmechanisms.gametest;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.contraptions.glue.SuperGlueEntity;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.DispenserBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ElevatorActorSafetyGameTests {
    private static SoulElevatorPlateBlockEntity setup(GameTestHelper h, BlockPos local, Block actor) {
        h.setBlock(local, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        h.setBlock(local.below(), actor);
        BlockPos pos = h.absolutePos(local);
        h.getLevel().addFreshEntity(new SuperGlueEntity(h.getLevel(), SuperGlueEntity.span(pos, pos.below())));
        var plate = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(pos);
        plate.configure(-3, 1);
        return plate;
    }
    private static void assertRejectedIntact(GameTestHelper h, SoulElevatorPlateBlockEntity plate, Block actor) {
        var pos = plate.getBlockPos(); var id = plate.mechanismId();
        h.assertTrue(!SoulElevatorAssembler.assemble(plate, null), "Terrain-changing actor must reject assembly: " + actor);
        h.assertTrue(h.getLevel().getBlockState(pos).is(CSMBlocks.SOUL_ELEVATOR_PLATE.get()), "Plate remains in world");
        h.assertTrue(h.getLevel().getBlockState(pos.below()).is(actor), "Rejected actor remains in world");
        h.assertTrue(((SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(pos)).mechanismId().equals(id), "Rejected assembly preserves identity");
        h.assertTrue(SuperGlueEntity.isGlued(h.getLevel(), pos, Direction.DOWN, null), "Rejected assembly preserves glue");
        h.assertTrue(h.getLevel().getEntitiesOfClass(SoulElevatorContraptionEntity.class, new AABB(pos).inflate(2)).isEmpty(), "Rejected assembly creates no entity");
    }
    @GameTest(template = "empty") public static void deployerCannotBypassElevatorTerrainSafety(GameTestHelper h) {
        var plate = setup(h, new BlockPos(4, 3, 4), AllBlocks.DEPLOYER.get());
        assertRejectedIntact(h, plate, AllBlocks.DEPLOYER.get()); h.succeed();
    }
    @GameTest(template = "empty") public static void dispenserRejectedWithoutLosingInventory(GameTestHelper h) {
        var plate = setup(h, new BlockPos(4, 3, 4), Blocks.DISPENSER);
        var dispenser = (DispenserBlockEntity)h.getLevel().getBlockEntity(plate.getBlockPos().below());
        dispenser.setItem(0, new ItemStack(Items.WATER_BUCKET));
        dispenser.setItem(1, new ItemStack(Items.TNT, 17));
        assertRejectedIntact(h, plate, Blocks.DISPENSER);
        h.assertTrue(dispenser.getItem(0).is(Items.WATER_BUCKET) && dispenser.getItem(0).getCount() == 1,
            "Water bucket is not dispensed or lost");
        h.assertTrue(dispenser.getItem(1).is(Items.TNT) && dispenser.getItem(1).getCount() == 17,
            "TNT is not spawned or lost"); h.succeed();
    }
    @GameTest(template = "empty") public static void allCreateTerrainToolsRejectAtomically(GameTestHelper h) {
        Block[] tools = {AllBlocks.MECHANICAL_DRILL.get(), AllBlocks.MECHANICAL_SAW.get(),
            AllBlocks.MECHANICAL_PLOUGH.get(), AllBlocks.MECHANICAL_ROLLER.get(), AllBlocks.MECHANICAL_HARVESTER.get()};
        for (int i = 0; i < tools.length; i++) {
            var plate = setup(h, new BlockPos(2 + i * 2, 3, 4), tools[i]);
            assertRejectedIntact(h, plate, tools[i]);
        }
        h.succeed();
    }
}
