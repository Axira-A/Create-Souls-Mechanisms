package com.vitalink.createsoulsmechanisms.gametest;

import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeverVariantGameTests {
    private static SoulLeverBlockEntity setup(GameTestHelper h, BlockPos p, SoulLeverBlock block) {
        h.setBlock(p.below(),Blocks.STONE);h.setBlock(p,block);
        return (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(p));
    }
    @GameTest(template="empty") public static void variantsHaveDistinctItemsAndOneSharedEntityType(GameTestHelper h) {
        var old=setup(h,new BlockPos(2,2,2),CSMBlocks.SOUL_LEVER.get());
        var ground=setup(h,new BlockPos(5,2,2),CSMBlocks.SOUL_LEVER_GROUND.get());
        h.assertTrue(old.getType()==ground.getType()&&ground.getType()==CSMBlockEntities.LEVER.get(),"Both variants share the existing BE type");
        h.assertTrue(!old.mechanismId().equals(ground.mechanismId()),"Placed variants have independent identities");
        h.assertTrue(CSMItems.SOUL_LEVER.get()!=CSMItems.SOUL_LEVER_GROUND.get(),"Old item is preserved as a distinct item");
        h.assertTrue(CSMCreativeTabs.orderedItems().get(1)==CSMItems.SOUL_LEVER_GROUND.get(),"Ground lever follows the old lever within the shared catalogue");
        h.assertTrue(CSMBlocks.SOUL_LEVER.get().variant()==LeverVariant.CLASSIC&&CSMBlocks.SOUL_LEVER_GROUND.get().variant()==LeverVariant.GROUND,"Variants retain distinct geometry definitions");
        h.succeed();
    }
    @GameTest(template="empty",timeoutTicks=40) public static void groundVariantRetainsTenTickPulseReturnAndSelfOutputExclusion(GameTestHelper h) {
        var lever=setup(h,new BlockPos(3,2,3),CSMBlocks.SOUL_LEVER_GROUND.get());
        var saved=lever.saveWithFullMetadata(h.getLevel().registryAccess());saved.putInt("Mode",1);
        lever.loadWithComponents(saved,h.getLevel().registryAccess());lever.initialize();
        var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"ground_pulse"));
        player.setGameMode(GameType.SURVIVAL);player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(0,0,-2));
        h.assertTrue(lever.activate(player),"Ground variant accepts a normal pull");
        h.assertTrue(!LeverRedstoneInput.isPowered(h.getLevel(),lever.getBlockPos()),"Own output is not an external lock");
        h.runAfterDelay(9,()->h.assertTrue(lever.isActivated(),"Pulse is still high before tick 10"));
        h.runAfterDelay(11,()->h.assertTrue(!lever.isActivated()&&lever.isBusy()&&!lever.activate(player),"Return has no pulse and rejects re-entry"));
        h.runAfterDelay(21,()->{
            h.assertTrue(!lever.isBusy()&&lever.getOpenProgress(0)==0,"Return restores the original source pose");
            h.assertTrue(h.getLevel().getBlockState(lever.getBlockPos()).getSignal(h.getLevel(),lever.getBlockPos(),Direction.UP)==0,"No sustained repeat output");
            h.succeed();
        });
    }
    @GameTest(template="empty",timeoutTicks=40) public static void groundSingleUseKeepsTwentyEightTickLatch(GameTestHelper h) {
        var lever=setup(h,new BlockPos(3,2,3),CSMBlocks.SOUL_LEVER_GROUND.get());
        var player=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"ground_single"));
        player.setGameMode(GameType.SURVIVAL);player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(0,0,-2));
        h.assertTrue(lever.activate(player),"Single-use ground pull succeeds");
        h.runAfterDelay(27,()->h.assertTrue(lever.isBusy()&&lever.getOpenProgress(0)<1,"Single pull has not ended before tick 28"));
        h.runAfterDelay(29,()->{
            h.assertTrue(!lever.isBusy()&&lever.getOpenProgress(0)==1&&lever.isActivated(),"Single pull reaches and retains its endpoint");
            h.assertTrue(!lever.activate(player),"Normal player cannot reset or repeat the latched single-use lever");
            h.succeed();
        });
    }
}
