package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.mechanism.config.ConfigResult;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeverComponentGameTests {
    private static List<SoulLeverBlock> variants() {
        return List.of(CSMBlocks.SOUL_LEVER.get(), CSMBlocks.SOUL_LEVER_GROUND.get());
    }
    private static FakePlayer player(GameTestHelper h, BlockPos local) {
        var player = new FakePlayer(h.getLevel(), new GameProfile(UUID.randomUUID(), "lever_components"));
        player.setGameMode(GameType.CREATIVE);
        player.setPos(Vec3.atBottomCenterOf(h.absolutePos(local)).add(0, 0, 3));
        player.setYRot(180);
        return player;
    }
    private static SoulLeverBlockEntity place(GameTestHelper h, BlockPos local, ItemStack stack) {
        h.setBlock(local.below(), Blocks.STONE);
        var player = player(h, local);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        BlockPos support = h.absolutePos(local.below());
        var hit = new BlockHitResult(Vec3.atCenterOf(support).add(0, .5, 0), Direction.UP, support, false);
        var result = ((BlockItem) stack.getItem()).place(new BlockPlaceContext(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)));
        h.assertTrue(result.consumesAction(), "Real BlockItem placement succeeded");
        var be = h.getLevel().getBlockEntity(h.absolutePos(local));
        h.assertTrue(be instanceof SoulLeverBlockEntity, "Placement made a shared lever BE");
        return (SoulLeverBlockEntity) be;
    }
    private static BoundMechanismTarget target(GameTestHelper h) {
        BlockPos local = new BlockPos(12, 2, 2);
        h.setBlock(local, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        var plate = (SoulElevatorPlateBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(local));
        BindingService.registerStatic(h.getLevel(), plate, plate.getBlockPos());
        return BindingService.newBinding(h.getLevel(), plate, plate.getBlockPos());
    }
    private static LeverBindings one(BoundMechanismTarget target) { return new LeverBindings(List.of(target)); }
    private static void assertLower(GameTestHelper h, LeverBindings bindings, BoundMechanismTarget target, String stage) {
        h.assertTrue(bindings != null && bindings.targets().size() == 1
            && bindings.targets().getFirst().sameIdentity(target)
            && bindings.targets().getFirst().command() == MechanismCommand.GO_LOWER, stage);
    }

    @GameTest(template = "empty") public static void serverAndClientPortableCopiesKeepEditedDirectionAndGetNewSourceIdentity(GameTestHelper h) {
        var target = target(h);
        int z = 2;
        for (var block : variants()) {
            var local = new BlockPos(2, 2, z);
            var initial = new ItemStack(block);
            initial.set(CSMDataComponents.LEVER_BINDINGS.get(), one(target));
            var source = place(h, local, initial);
            var player = player(h, local);
            h.assertTrue(source.saveConfiguration(LeverMode.REPEATABLE, LeverFeedbackConfig.SILENT,
                Map.of(target.identity(), MechanismCommand.GO_LOWER), source.configRevision(), player) == ConfigResult.SUCCESS,
                "Normal authoritative config saves lower without activating");
            h.assertTrue(!source.isActivated(), "Saving components never activates");
            assertLower(h, source.collectComponents().get(CSMDataComponents.LEVER_BINDINGS.get()), target, "Server collect uses edited direction");
            var serverItem = new ItemStack(block);
            source.saveToItem(serverItem, h.getLevel().registryAccess());
            assertLower(h, serverItem.get(CSMDataComponents.LEVER_BINDINGS.get()), target, "saveToItem exports edited direction");
            h.assertTrue(!serverItem.get(DataComponents.BLOCK_ENTITY_DATA).copyTag().contains("Bindings"), "Portable custom NBT has no second binding copy");
            var serverCopy = place(h, new BlockPos(6, 2, z), serverItem);
            assertLower(h, serverCopy.bindings(), target, "Server portable item survives actual BlockItem.place");
            h.assertTrue(!serverCopy.mechanismId().equals(source.mechanismId()), "New placed controller cannot reuse source UUID");
            h.assertTrue(serverCopy.mode() == source.mode() && serverCopy.feedback().equals(source.feedback()) && !serverCopy.isActivated(),
                "Identity renewal does not rewrite mode, feedback or activation state");

            var clientView = new SoulLeverBlockEntity(source.getBlockPos(), source.getBlockState());
            clientView.readClient(source.getUpdateTag(h.getLevel().registryAccess()), h.getLevel().registryAccess());
            assertLower(h, clientView.collectComponents().get(CSMDataComponents.LEVER_BINDINGS.get()), target, "Create client-style synchronization exports current direction");
            // Exact vanilla Ctrl-pick sequence, without loading Minecraft client classes on the server.
            var clientItem = new ItemStack(block);
            var custom = clientView.saveCustomAndMetadata(h.getLevel().registryAccess());
            clientView.removeComponentsFromTag(custom);
            BlockItem.setBlockEntityData(clientItem, clientView.getType(), custom);
            clientItem.applyComponents(clientView.collectComponents());
            var clientCopy = place(h, new BlockPos(10, 2, z + 2), clientItem);
            assertLower(h, clientCopy.bindings(), target, "Client-style Ctrl-pick survives actual BlockItem.place");
            h.assertTrue(!clientCopy.mechanismId().equals(source.mechanismId()) && !clientCopy.mechanismId().equals(serverCopy.mechanismId()),
                "Every item placement gets a distinct source identity");
            z += 6;
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void clearingPortableBindingDoesNotRestoreHiddenNbtAndLegacyCustomNbtStillLoads(GameTestHelper h) {
        var target = target(h).withCommand(MechanismCommand.GO_LOWER);
        int z = 2;
        for (var block : variants()) {
            h.setBlock(new BlockPos(2, 2, z), block);
            var source = (SoulLeverBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(2, 2, z)));
            source.setBindings(one(target));
            var copy = new ItemStack(block);
            source.saveToItem(copy, h.getLevel().registryAccess());
            copy.remove(CSMDataComponents.LEVER_BINDINGS.get()); // Existing creative clear-binding action.
            var cleared = place(h, new BlockPos(6, 2, z), copy);
            h.assertTrue(cleared.bindings().targets().isEmpty(), "Cleared component cannot resurrect hidden custom-NBT binding");
            h.assertTrue(!cleared.mechanismId().equals(source.mechanismId()), "Cleared copy still gets its own identity");

            var legacy = new ItemStack(block);
            // Old portable NBT may carry bindings without an item component at all.
            BlockItem.setBlockEntityData(legacy, source.getType(), source.saveCustomOnly(h.getLevel().registryAccess()));
            var legacyPlaced = place(h, new BlockPos(10, 2, z), legacy);
            assertLower(h, legacyPlaced.bindings(), target, "Absent item component does not erase valid legacy custom-NBT binding");
            h.assertTrue(!legacyPlaced.mechanismId().equals(source.mechanismId()), "Legacy item placement renews source identity only");
            var oldCopy = new ItemStack(block);
            BlockItem.setBlockEntityData(oldCopy, source.getType(), source.saveCustomOnly(h.getLevel().registryAccess()));
            oldCopy.set(CSMDataComponents.LEVER_BINDINGS.get(), one(target));
            var clearer = player(h, new BlockPos(2, 2, z + 2));
            clearer.setShiftKeyDown(true);
            clearer.setItemInHand(InteractionHand.MAIN_HAND, oldCopy);
            h.assertTrue(oldCopy.getItem().use(h.getLevel(), clearer, InteractionHand.MAIN_HAND).getResult().consumesAction(),
                "Actual creative shift-air use clears legacy portable bindings");
            h.assertTrue(!oldCopy.has(CSMDataComponents.LEVER_BINDINGS.get())
                && !oldCopy.get(DataComponents.BLOCK_ENTITY_DATA).copyTag().contains("Bindings"), "Clear removes both legacy representations");
            var oldCleared = place(h, new BlockPos(2, 2, z + 2), oldCopy);
            h.assertTrue(oldCleared.bindings().targets().isEmpty(), "Cleared legacy portable cannot restore its hidden binding");
            var secondPlacement = place(h, new BlockPos(6, 2, z + 2), oldCopy);
            h.assertTrue(secondPlacement.bindings().targets().isEmpty(), "Remaining creative stack stays cleared on another placement");
            h.assertTrue(!oldCleared.mechanismId().equals(secondPlacement.mechanismId()), "Repeated cleared placements remain distinct controllers");
            z += 6;
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void staleOpaqueComponentCannotOverrideReloadCaptureOrClearedBindings(GameTestHelper h) {
        var target = target(h);
        for (var block : variants()) {
            var source = new SoulLeverBlockEntity(h.absolutePos(new BlockPos(2, 2, 2)), block.defaultBlockState());
            source.setBindings(one(target.withCommand(MechanismCommand.GO_LOWER)));
            var saved = source.saveWithFullMetadata(h.getLevel().registryAccess());
            var opaque = new CompoundTag();
            opaque.put("create_souls_mechanisms:lever_bindings", LeverBindings.CODEC.encodeStart(NbtOps.INSTANCE, one(target)).getOrThrow());
            saved.put("components", opaque);
            var loaded = new SoulLeverBlockEntity(source.getBlockPos(), source.getBlockState());
            loaded.loadWithComponents(saved, h.getLevel().registryAccess());
            h.assertTrue(loaded.mechanismId().equals(source.mechanismId()), "Ordinary saved-NBT load retains mechanism UUID");
            assertLower(h, loaded.bindings(), target, "Top-level saved bindings remain authoritative over stale opaque components");
            assertLower(h, loaded.collectComponents().get(CSMDataComponents.LEVER_BINDINGS.get()), target, "Portable collector overrides stale inherited data");
            // Create capture/unmount uses these exact full-NBT public APIs, not BlockItem placement.
            var captured = loaded.saveWithFullMetadata(h.getLevel().registryAccess());
            var unmounted = new SoulLeverBlockEntity(source.getBlockPos().east(4), source.getBlockState());
            unmounted.loadWithComponents(captured, h.getLevel().registryAccess());
            h.assertTrue(unmounted.mechanismId().equals(source.mechanismId()), "Create full-NBT unmount retains existing controller identity");
            assertLower(h, unmounted.bindings(), target, "Create full-NBT capture/unmount preserves lower command");
            unmounted.setBindings(LeverBindings.EMPTY);
            var empty = new ItemStack(block);
            unmounted.saveToItem(empty, h.getLevel().registryAccess());
            h.assertTrue(empty.get(CSMDataComponents.LEVER_BINDINGS.get()).targets().isEmpty(), "Cleared authority overrides stale raw upper binding on export");
        }
        h.succeed();
    }
}
