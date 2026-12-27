package com.vitalink.createsoulsmechanisms.gametest;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MechanismAuthorityGameTests {
    private static ServerPlayer player(GameTestHelper h, BlockPos pos, GameType mode) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "authority_test"));
        player.setGameMode(mode); player.setPos(Vec3.atCenterOf(pos).add(0, 0, 2)); return player;
    }
    @GameTest(template = "empty") public static void configurationRejectsStaleUuidPermissionDistanceAndRange(GameTestHelper h) {
        var local = new BlockPos(2, 2, 2); h.setBlock(local, CSMBlocks.SOUL_LEVER.get());
        var lever = (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(local));
        var player = player(h, lever.getBlockPos(), GameType.SURVIVAL);
        var valid = new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 1, 0, 0);
        ConfigureMechanismPayload.apply(player, valid); h.assertTrue(!lever.isActivated(), "Survival rejected");
        player.setGameMode(GameType.CREATIVE);
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), UUID.randomUUID(), 0, 1, 0, 0));
        h.assertTrue(!lever.isActivated(), "Stale UUID rejected");
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 3, 0, 0));
        h.assertTrue(!lever.isActivated(), "Out of range state rejected");
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 1, 0, Double.NaN));
        h.assertTrue(!lever.isActivated(), "Nonfinite payload rejected");
        player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(30, 0, 0));
        ConfigureMechanismPayload.apply(player, valid); h.assertTrue(!lever.isActivated(), "Distant player rejected");
        player.setPos(Vec3.atCenterOf(lever.getBlockPos()).add(0, 0, 2));
        ConfigureMechanismPayload.apply(player, valid);
        h.assertTrue(!lever.isActivated(),
            "Even a matching creative legacy packet cannot bypass the separate configuration and activation services");
        player.setGameMode(GameType.SURVIVAL); lever.activate(player);
        h.assertTrue(lever.isActivated(), "Ordinary player interaction still activates the lever"); h.succeed();
    }
    @GameTest(template = "empty") public static void gateSidesNoneAndCreativeReset(GameTestHelper h) {
        var origin = h.absolutePos(new BlockPos(3, 2, 3));
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), origin, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, null), "Place gate");
        var gate = (SoulGateBlockEntity)h.getLevel().getBlockEntity(origin); var player = player(h, origin, GameType.CREATIVE);
        gate.configure(GateAllowedSide.NONE, false, player); player.setGameMode(GameType.SURVIVAL); gate.interact(player);
        h.assertTrue(gate.state() == GateState.CLOSED, "NONE rejects manual opening");
        player.setGameMode(GameType.CREATIVE); gate.configure(GateAllowedSide.B, false, player);
        player.setGameMode(GameType.SURVIVAL); gate.interact(player);
        h.assertTrue(gate.state() == GateState.CLOSED, "Wrong side rejects opening");
        player.setPos(Vec3.atCenterOf(origin).add(0, 0, -2)); gate.interact(player);
        h.assertTrue(gate.state() == GateState.OPENING, "Correct side opens");
        gate.configure(GateAllowedSide.A, false, player); h.assertTrue(gate.state() == GateState.OPENING, "Survival cannot reset");
        player.setGameMode(GameType.CREATIVE); gate.configure(GateAllowedSide.A, false, player);
        h.assertTrue(gate.state() == GateState.CLOSED, "Creative reset succeeds"); h.succeed();
    }
    @GameTest(template = "empty") public static void savedIndexAndPendingRoundTrip(GameTestHelper h) {
        var id = UUID.randomUUID(); var position = h.absolutePos(new BlockPos(4, 2, 4));
        var index = new MechanismIndexSavedData(); index.registerStatic(h.getLevel(), id, position);
        var restored = MechanismIndexSavedData.load(index.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(restored.entry(id).position().equals(position), "Saved static location restored");
        h.assertTrue(restored.resolve(h.getLevel(), id) == null && !restored.contains(id), "Loaded but absent target invalidates stale identity");
        var queue = new PendingActivationSavedData(); var activation = UUID.randomUUID();
        queue.enqueue(id, new PendingActivationSavedData.Pending(activation, null));
        var queue2 = PendingActivationSavedData.load(queue.save(new CompoundTag(), h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(queue2.remove(id).activationId().equals(activation) && queue2.remove(id) == null, "Pending NBT request consumed once"); h.succeed();
    }
}
