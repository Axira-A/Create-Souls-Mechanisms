package com.vitalink.createsoulsmechanisms.gametest;

import java.util.ArrayList;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.mechanism.api.*;
import com.vitalink.createsoulsmechanisms.registry.*;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GateCompatibilityGameTests {
    private static final BlockPos ORIGIN = new BlockPos(6, 2, 5);
    private static SoulGateBlockEntity place(GameTestHelper h, BlockPos local, GateOrientation direction, GateVariant variant, GateSize size) {
        BlockPos origin = h.absolutePos(local);
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), origin, direction, variant, size, null), "Gate placement succeeds");
        return (SoulGateBlockEntity) h.getLevel().getBlockEntity(origin);
    }
    private static ServerPlayer player(GameTestHelper h, SoulGateBlockEntity gate, boolean sideA) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "gate_test"));
        player.setGameMode(GameType.CREATIVE);
        positionPlayer(player, gate, sideA);
        return player;
    }
    private static void positionPlayer(ServerPlayer player, SoulGateBlockEntity gate, boolean sideA) {
        double distance = sideA ? 2 : -2;
        player.setPos(Vec3.atCenterOf(gate.getBlockPos()).add(-gate.orientation().dz() * distance, 0, gate.orientation().dx() * distance));
    }
    @GameTest(template = "empty") public static void smallModelsHaveRealFootprintsMastersAndSingleDrops(GameTestHelper h) {
        for (var block : new SoulGateMasterBlock[]{CSMBlocks.CHURCH_WOOD_GATE_SMALL.get(), CSMBlocks.PARK_IRON_GATE_SMALL.get()}) {
            h.setBlock(ORIGIN, block);
            var commandMaster = (SoulGateBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(ORIGIN));
            h.assertTrue(commandMaster.size() == GateSize.SMALL && commandMaster.variant() == block.defaultVariant(), "Command-created master inherits its registered model and size");
            h.assertTrue(commandMaster.footprintBounds().getXsize() == 3 && commandMaster.footprintBounds().getYsize() == 4,
                "Uninitialized master render bounds still match the small model");
            h.assertTrue(commandMaster.occupied().isEmpty(), "Default bounds never create or claim unplaced structure cells");
            h.setBlock(ORIGIN, Blocks.AIR);
        }
        for (var variant : GateVariant.values()) for (var direction : GateOrientation.values()) {
            var gate = place(h, ORIGIN, direction, variant, GateSize.SMALL);
            var expectedBlock = variant == GateVariant.CHURCH_WOOD ? CSMBlocks.CHURCH_WOOD_GATE_SMALL.get() : CSMBlocks.PARK_IRON_GATE_SMALL.get();
            var expectedItem = variant == GateVariant.CHURCH_WOOD ? CSMItems.CHURCH_WOOD_GATE_SMALL.get() : CSMItems.PARK_IRON_GATE_SMALL.get();
            h.assertTrue(gate.getBlockState().is(expectedBlock) && gate.size() == GateSize.SMALL, "Small master uses its registered block and dimensions");
            var missingModelFields = gate.saveWithFullMetadata(h.getLevel().registryAccess());
            missingModelFields.remove("Size"); missingModelFields.remove("Variant");
            gate.loadWithComponents(missingModelFields, h.getLevel().registryAccess());
            h.assertTrue(gate.size() == GateSize.SMALL && gate.variant() == variant, "Small block ID supplies omitted Size and Variant NBT");
            h.assertTrue(gate.occupied().size() == (direction.degrees() % 90 == 0 ? 12 : 28), "Small footprint uses 3 by 4 dimensions");
            h.assertTrue(gate.occupied().stream().filter(pos -> h.getLevel().getBlockEntity(pos) != null).count() == 1, "Exactly one small master BE");
            h.assertTrue(gate.footprintBounds().getYsize() == 4, "Small gate physically occupies four levels");
            if (direction == GateOrientation.EAST_WEST) h.assertTrue(gate.footprintBounds().getXsize() == 3, "Small gate physically spans three columns");
            for (var pos : gate.occupied()) {
                h.assertTrue(SoulGateLocator.find(h.getLevel(), pos) == gate, "Every small part resolves the correct master");
                h.assertTrue(SoulGatePartBlock.profile(h.getLevel().getBlockState(pos))>0,"Both materials use actual geometry, including empty reserved cells");
                if (!pos.equals(gate.getBlockPos())) h.assertTrue(h.getLevel().getBlockState(pos).is(CSMBlocks.SOUL_GATE_SMALL_PART.get()), "Small parts use the new block ID");
            }
            h.assertTrue(h.getLevel().getBlockState(gate.getBlockPos().above(4)).isAir(), "No hidden large collision above small gate");
            var bounds = gate.footprintBounds().inflate(1);
            h.assertTrue(gate.destroyWhole(true) && !gate.destroyWhole(true), "Removal is atomic and cannot duplicate drops");
            var drops = h.getLevel().getEntitiesOfClass(ItemEntity.class, bounds);
            h.assertTrue(drops.size() == 1 && drops.getFirst().getItem().is(expectedItem) && drops.getFirst().getItem().getCount() == 1, "Exactly one matching small item drops");
            drops.forEach(ItemEntity::discard);
        }
        h.succeed();
    }
    @GameTest(template = "empty") public static void smallPlacementIsAtomicForEveryDirection(GameTestHelper h) {
        BlockPos origin = h.absolutePos(ORIGIN);
        for (var direction : GateOrientation.values()) {
            var cells = direction.occupied(origin, GateSize.SMALL);
            BlockPos blocked = cells.getLast();
            h.getLevel().setBlockAndUpdate(blocked, Blocks.STONE.defaultBlockState());
            h.assertTrue(!SoulGatePlacement.place(h.getLevel(), origin, direction, GateVariant.PARK_IRON, GateSize.SMALL, null), "Small obstruction rejects complete placement");
            for (var pos : cells) h.assertTrue(!(h.getLevel().getBlockState(pos).getBlock() instanceof SoulGatePartBlock), "Failed small placement leaves no gate cells");
            h.assertTrue(h.getLevel().getBlockState(blocked).is(Blocks.STONE), "Obstruction is not consumed");
            h.getLevel().setBlockAndUpdate(blocked, Blocks.AIR.defaultBlockState());
        }
        h.succeed();
    }
    @GameTest(template = "empty") public static void manualOpeningMovesAwayForBothSizesAndAllDirections(GameTestHelper h) {
        for (var size : GateSize.values()) for (var direction : GateOrientation.values()) for (boolean sideA : new boolean[]{true, false}) {
            var gate = place(h, ORIGIN, direction, GateVariant.CHURCH_WOOD, size);
            var player = player(h, gate, sideA);
            gate.configure(sideA ? GateAllowedSide.A : GateAllowedSide.B, false, player);
            player.setGameMode(GameType.SURVIVAL);
            gate.interact(player);
            h.assertTrue(gate.state() == GateState.OPENING && gate.openingSign() == (sideA ? -1 : 1), "Manual opening is away from the permitted player side");
            int sign = gate.openingSign();
            positionPlayer(player, gate, !sideA); gate.interact(player);
            h.assertTrue(gate.openingSign() == sign, "Moving across the doorway never reverses an active animation");
            h.assertTrue(gate.destroyWhole(false), "Remove gate for next direction");
        }
        h.succeed();
    }
    @GameTest(template = "empty") public static void remoteOpeningUsesAllowedSideRatherThanRemotePlayer(GameTestHelper h) {
        for (var size : GateSize.values()) for (var side : GateAllowedSide.values()) {
            var gate = place(h, ORIGIN, GateOrientation.NORTHWEST_SOUTHEAST, GateVariant.PARK_IRON, size);
            var player = player(h, gate, true);
            gate.configure(side, false, player);
            player.setPos(Vec3.atCenterOf(gate.getBlockPos()).add(1000, 0, -1000));
            var request = new MechanismActivationContext(h.getLevel(), player, UUID.randomUUID(), true);
            h.assertTrue(gate.activate(request) == MechanismActivationResult.ACTIVATED, "Remote request opens");
            int expected = side == GateAllowedSide.A ? -1 : 1;
            h.assertTrue(gate.openingSign() == expected, "Configured entrance determines remote sign");
            player.setPos(Vec3.atCenterOf(gate.getBlockPos()).add(-1000, 0, 1000));
            h.assertTrue(gate.activate(new MechanismActivationContext(h.getLevel(), player, UUID.randomUUID(), true)) == MechanismActivationResult.ALREADY_ACTIVE
                && gate.openingSign() == expected, "Other remote positions cannot reverse an active gate");
            gate.destroyWhole(false);
            gate = place(h, ORIGIN, GateOrientation.NORTHWEST_SOUTHEAST, GateVariant.PARK_IRON, size);
            positionPlayer(player, gate, true); gate.configure(side, false, player);
            gate.activate(new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true));
            h.assertTrue(gate.openingSign() == expected, "No-player deferred request uses the same stable direction");
            gate.destroyWhole(false);
        }
        h.succeed();
    }
    @GameTest(template = "empty") public static void legacyNbtAndNewSmallDirectionRoundTrip(GameTestHelper h) {
        var gate = place(h, ORIGIN, GateOrientation.NORTHEAST_SOUTHWEST, GateVariant.PARK_IRON, GateSize.LARGE);
        var id = gate.mechanismId(); var cells = gate.occupied();
        var legacy = gate.saveWithFullMetadata(h.getLevel().registryAccess());
        legacy.remove("Size"); legacy.remove("OpeningSign"); legacy.putInt("GateState", GateState.OPENING.ordinal());
        legacy.putLong("StartedAt", h.getLevel().getGameTime() - 30);
        UUID activation = UUID.randomUUID(); legacy.putUUID("LastActivation", activation);
        gate.loadWithComponents(legacy, h.getLevel().registryAccess());
        h.assertTrue(gate.mechanismId().equals(id) && gate.occupied().equals(cells) && gate.variant() == GateVariant.PARK_IRON
            && gate.size() == GateSize.LARGE && gate.openingSign() == 1, "Legacy identity, variant, footprint and +Z visual remain intact");
        h.assertTrue(Math.abs(gate.getOpenProgress(0) - .5f) < .001f, "Legacy animation resumes at its persisted phase");
        h.assertTrue(gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation").equals(activation), "Legacy activation deduplication survives");
        var player = player(h, gate, true); gate.configure(GateAllowedSide.A, false, player); gate.interact(player);
        h.assertTrue(gate.openingSign() == -1, "Next fresh legacy activation adopts the new away direction");
        gate.destroyWhole(false);
        gate = place(h, ORIGIN, GateOrientation.NORTH_SOUTH, GateVariant.CHURCH_WOOD, GateSize.SMALL);
        gate.activate(new MechanismActivationContext(h.getLevel(), null, UUID.randomUUID(), true));
        var tag = gate.saveWithFullMetadata(h.getLevel().registryAccess());
        var restored = new SoulGateBlockEntity(gate.getBlockPos(), gate.getBlockState());
        restored.loadWithComponents(tag, h.getLevel().registryAccess());
        h.assertTrue(restored.size() == GateSize.SMALL && restored.openingSign() == -1 && restored.mechanismId().equals(gate.mechanismId())
            && restored.occupied().equals(gate.occupied()) && restored.state() == GateState.OPENING
            && restored.gateItem().is(CSMItems.CHURCH_WOOD_GATE_SMALL.get()), "New small size, signed animation, occupancy and drop survive NBT");
        h.succeed();
    }
    @GameTest(template = "empty", timeoutTicks = 90) public static void bothOpeningSignsReleaseBothSizedDoorwaysAtSameProgress(GameTestHelper h) {
        var gates = new ArrayList<SoulGateBlockEntity>();
        for (var size : GateSize.values()) for (boolean sideA : new boolean[]{true, false}) {
            var local = new BlockPos(size == GateSize.LARGE ? 2 : 10, 2, sideA ? 2 : 8);
            var gate = place(h, local, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, size);
            var player = player(h, gate, sideA);
            gate.configure(sideA ? GateAllowedSide.A : GateAllowedSide.B, false, player); gate.interact(player);
            h.assertTrue(gate.openingSign() == (sideA ? -1 : 1), "Both signed animations are represented");
            gates.add(gate);
        }
        h.runAfterDelay(51, () -> {
            for (var gate : gates) for (var pos : gate.occupied())
                h.assertTrue(!h.getLevel().getBlockState(pos).getCollisionShape(h.getLevel(), pos).isEmpty(), "Both signs still block the doorway before the release interval");
        });
        h.runAfterDelay(57, () -> {
            for (var gate : gates) for (var pos : gate.occupied())
                h.assertTrue(h.getLevel().getBlockState(pos).getCollisionShape(h.getLevel(), pos).isEmpty(), "Both signs clear the doorway near fully open");
        });
        h.runAfterDelay(65, () -> {
            for (var gate : gates) h.assertTrue(gate.state() == GateState.OPEN, "Both sizes and signs settle permanently open");
            h.succeed();
        });
    }
}
