package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeverGameTests {
    private static final BlockPos POS = new BlockPos(2, 2, 2);
    private static SoulLeverBlockEntity setup(GameTestHelper h) {
        h.setBlock(POS, CSMBlocks.SOUL_LEVER.get());
        return (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(POS));
    }
    private static ServerPlayer player(GameTestHelper h, GameType type) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "mechanism_test"));
        player.setGameMode(type); player.setPos(h.absoluteVec(net.minecraft.world.phys.Vec3.atCenterOf(POS)).add(0, 0, 2));
        return player;
    }
    @GameTest(template = "empty") public static void survivalOneShotAndAllDirectionRedstone(GameTestHelper h) {
        var lever = setup(h); var player = player(h, GameType.SURVIVAL);
        h.assertTrue(!lever.isActivated(), "New lever starts closed");
        h.assertTrue(lever.activate(player), "First survival activation succeeds");
        h.assertTrue(!lever.activate(player), "Second survival activation rejected");
        for (Direction side : Direction.values()) {
            var state = h.getLevel().getBlockState(lever.getBlockPos());
            h.assertTrue(state.getSignal(h.getLevel(), lever.getBlockPos(), side) == 15, "Weak signal is 15");
            h.assertTrue(state.getDirectSignal(h.getLevel(), lever.getBlockPos(), side) == 15, "Strong signal is 15");
        }
        lever.resetState(lever.configRevision(), player); h.assertTrue(lever.isActivated(), "Survival configuration cannot reset"); h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 65) public static void creativeResetAndPersistence(GameTestHelper h) {
        var lever = setup(h); var player = player(h, GameType.CREATIVE); lever.activate(player);
        CompoundTag saved = lever.saveWithFullMetadata(h.getLevel().registryAccess());
        var restored = new SoulLeverBlockEntity(lever.getBlockPos(), lever.getBlockState());
        restored.loadWithComponents(saved, h.getLevel().registryAccess());
        h.assertTrue(restored.isActivated() && restored.mechanismId().equals(lever.mechanismId()), "NBT preserves state and identity");
        lever.resetState(lever.configRevision(), player); h.assertTrue(lever.isActivated(), "Creative cannot interrupt a moving lever");
        h.runAfterDelay(30, () -> {
            lever.resetState(lever.configRevision(), player); h.assertTrue(!lever.isActivated(), "Creative can reset after the pull completes"); h.succeed();
        });
    }
    @GameTest(template = "empty") public static void bindingComponentAndTwoTargets(GameTestHelper h) {
        var lever = setup(h); var player = player(h, GameType.CREATIVE);
        var level = h.getLevel(); var first = h.absolutePos(new BlockPos(2, 2, 5)); var second = first.south(5);
        h.assertTrue(SoulGatePlacement.place(level, first, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, null), "First gate placed");
        h.assertTrue(SoulGatePlacement.place(level, second, GateOrientation.EAST_WEST, GateVariant.PARK_IRON, null), "Second gate placed");
        var a = (SoulGateBlockEntity)level.getBlockEntity(first); var b = (SoulGateBlockEntity)level.getBlockEntity(second);
        var bindings = new LeverBindings(List.of(new BoundMechanismTarget(a.mechanismId(), level.dimension().location().toString(), first),
            new BoundMechanismTarget(b.mechanismId(), level.dimension().location().toString(), second)));
        var stack = new ItemStack(CSMItems.SOUL_LEVER.get()); stack.set(CSMDataComponents.LEVER_BINDINGS.get(), bindings);
        h.assertTrue(stack.hasFoil(), "Bound lever has glint");
        lever.setBindings(bindings); lever.activate(player);
        h.assertTrue(a.state() == GateState.OPENING && b.state() == GateState.OPENING, "Both bound gates activated once"); h.succeed();
    }
}
