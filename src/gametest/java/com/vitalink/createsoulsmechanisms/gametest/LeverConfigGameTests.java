package com.vitalink.createsoulsmechanisms.gametest;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;
import com.vitalink.createsoulsmechanisms.mechanism.binding.*;
import com.vitalink.createsoulsmechanisms.mechanism.config.*;
import com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LeverConfigGameTests {
    private static final BlockPos LEVER = new BlockPos(2, 2, 2);
    private static final class RecordingPlayer extends FakePlayer {
        private final List<Component> messages = new ArrayList<>();
        RecordingPlayer(ServerLevel level) { super(level, new GameProfile(UUID.randomUUID(), "config_test")); }
        @Override public void displayClientMessage(Component message, boolean actionBar) {
            if (actionBar) messages.add(message);
        }
    }
    private static SoulLeverBlockEntity lever(GameTestHelper h) {
        h.setBlock(LEVER, CSMBlocks.SOUL_LEVER.get());
        return (SoulLeverBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(LEVER));
    }
    private static RecordingPlayer player(GameTestHelper h, SoulLeverBlockEntity lever) {
        var player = new RecordingPlayer(h.getLevel());
        player.setGameMode(GameType.CREATIVE);
        player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        var shape = lever.getBlockState().getShape(h.getLevel(), lever.getBlockPos(), CollisionContext.of(player));
        Vec3 target = shape.toAabbs().getFirst().getCenter().add(Vec3.atLowerCornerOf(lever.getBlockPos()));
        Vec3 eye = target.add(0, 1, 2);
        player.setPos(eye.subtract(0, player.getEyeHeight(), 0));
        Vec3 delta = target.subtract(eye);
        player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90));
        player.setYHeadRot(player.getYRot());
        player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, Math.sqrt(delta.x * delta.x + delta.z * delta.z))));
        return player;
    }
    private static SoulGateBlockEntity gate(GameTestHelper h, BlockPos local) {
        var pos = h.absolutePos(local);
        h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, GateOrientation.EAST_WEST, GateVariant.CHURCH_WOOD, GateSize.SMALL, null), "Place bound gate");
        return (SoulGateBlockEntity)h.getLevel().getBlockEntity(pos);
    }
    private static BoundMechanismTarget bound(GameTestHelper h, SoulGateBlockEntity gate) {
        return BindingService.newBinding(h.getLevel(), gate, gate.getBlockPos());
    }
    private static UUID session(GameTestHelper h, RecordingPlayer player, SoulLeverBlockEntity lever) {
        MechanismConfigService.open(player, lever.getBlockPos(), lever.mechanismId());
        var token = MechanismConfigService.sessionId(player);
        h.assertTrue(token.isPresent(), "Real server ray/identity validation issues a session; eye=" + player.getEyePosition()
            + ", view=" + player.getViewVector(1) + ", target=" + lever.getBlockPos());
        return token.orElseThrow();
    }
    private static UpdateLever update(UUID token, long revision, LeverMode mode, LeverFeedbackConfig feedback, List<CommandEdit> edits) {
        return new UpdateLever(UUID.randomUUID(), token, revision, mode.ordinal(), feedback.kind().ordinal(), feedback.text(), edits);
    }

    @GameTest(template = "empty") public static void configurationSessionsRespectEntityAndWallOcclusion(GameTestHelper h) {
        var lever = lever(h); var clear = player(h, lever);
        session(h, clear, lever);
        var blocked = player(h, lever); var eye = blocked.getEyePosition();
        var hit = h.getLevel().clip(new net.minecraft.world.level.ClipContext(eye,
            eye.add(blocked.getViewVector(1).scale(blocked.blockInteractionRange())),
            net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, blocked));
        h.assertTrue(hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK && hit.getBlockPos().equals(lever.getBlockPos()),
            "Occlusion fixture starts with a real lever shape hit");
        var middle = eye.add(hit.getLocation()).scale(.5);
        var stand = net.minecraft.world.entity.EntityType.ARMOR_STAND.create(h.getLevel());
        stand.setPos(middle.subtract(0, .8, 0)); h.getLevel().addFreshEntity(stand);
        MechanismConfigService.open(blocked, lever.getBlockPos(), lever.mechanismId());
        h.assertTrue(MechanismConfigService.sessionId(blocked).isEmpty(), "Forged typed request cannot open through a pickable entity");
        stand.discard();
        var wallPlayer = player(h, lever); var wall = BlockPos.containing(middle);
        h.assertTrue(!wall.equals(lever.getBlockPos()), "Wall fixture does not replace the lever");
        h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
        MechanismConfigService.open(wallPlayer, lever.getBlockPos(), lever.mechanismId());
        h.assertTrue(MechanismConfigService.sessionId(wallPlayer).isEmpty(), "Forged typed request cannot open through a wall");
        h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
        session(h, player(h, lever), lever);
        h.assertTrue(!lever.isActivated(), "Session opening and rejection never pulls the lever");
        h.succeed();
    }

    @GameTest(template = "empty") public static void savingDraftsNeverActivatesAndConcurrentEditorsCannotOverwrite(GameTestHelper h) {
        var lever = lever(h); var gate = gate(h, new BlockPos(6, 2, 6));
        lever.setBindings(new LeverBindings(List.of(bound(h, gate))));
        var first = player(h, lever); var second = player(h, lever);
        var tokenA = session(h, first, lever); var tokenB = session(h, second, lever);
        long revision = lever.configRevision();
        var text = new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, "机关\"甲\"：已拉动");
        h.assertTrue(MechanismConfigService.updateLever(first, update(tokenA, revision, LeverMode.REPEATABLE, text, List.of())) == ConfigResult.SUCCESS,
            "Save updates mode and ordinary Chinese text");
        h.assertTrue(!lever.isActivated() && !lever.isBusy() && gate.state() == GateState.CLOSED
            && h.getLevel().getBestNeighborSignal(lever.getBlockPos().above()) == 0, "Save has no mechanical output or binding activation");
        h.assertTrue(first.messages.isEmpty(), "Save does not issue a pull success message");
        h.assertTrue(MechanismConfigService.updateLever(second, update(tokenB, revision, LeverMode.SINGLE_USE, LeverFeedbackConfig.SILENT, List.of())) == ConfigResult.STALE,
            "Stale administrator revision is rejected");
        h.assertTrue(lever.feedback().equals(text) && lever.mode() == LeverMode.REPEATABLE, "Rejected save does not display or persist stale data");
        var restored = new SoulLeverBlockEntity(lever.getBlockPos(), lever.getBlockState());
        restored.loadWithComponents(lever.saveWithFullMetadata(h.getLevel().registryAccess()), h.getLevel().registryAccess());
        h.assertTrue(restored.feedback().equals(text) && restored.bindings().equals(lever.bindings())
            && restored.configRevision() == lever.configRevision() && restored.mechanismId().equals(lever.mechanismId()), "Feedback/revision/identities round trip");
        h.succeed();
    }

    @GameTest(template = "empty", timeoutTicks = 100) public static void resetOnlyChangesTheLeverAndModeRequiresAnIdleUnpulledState(GameTestHelper h) {
        var lever = lever(h); var gate = gate(h, new BlockPos(6, 2, 6)); var player = player(h, lever);
        lever.setBindings(new LeverBindings(List.of(bound(h, gate))));
        var text = new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, "开始召回");
        h.assertTrue(lever.saveConfiguration(LeverMode.SINGLE_USE, text, Map.of(), lever.configRevision(), player) == ConfigResult.SUCCESS, "Save custom feedback");
        h.assertTrue(lever.activate(player), "Manual action starts once");
        h.assertTrue(lever.configureMode(LeverMode.REPEATABLE, player) == ConfigResult.BUSY, "Motion forbids changing mode");
        h.assertTrue(lever.resetState(lever.configRevision(), player) == ConfigResult.BUSY, "Cannot reset during pull animation");
        var gateActivation = gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation");
        h.runAfterDelay(30, () -> {
            h.assertTrue(lever.configureMode(LeverMode.REPEATABLE, player) == ConfigResult.RESET_REQUIRED, "Pulled single-use mode requires explicit reset first");
            var redstone = lever.getBlockPos().below(); h.getLevel().setBlockAndUpdate(redstone, Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.assertTrue(lever.resetState(lever.configRevision(), player) == ConfigResult.LOCKED, "External power forbids reset");
            h.getLevel().setBlockAndUpdate(redstone, Blocks.AIR.defaultBlockState());
            player.messages.clear(); long revision = lever.configRevision();
            h.assertTrue(lever.resetState(revision, player) == ConfigResult.SUCCESS, "Finished unpowered single-use lever resets");
            h.assertTrue(!lever.isActivated() && player.messages.isEmpty(), "Reset stops output and does not show success feedback");
            h.assertTrue(lever.feedback().equals(text) && lever.bindings().targets().size() == 1, "Reset retains feedback and target command");
            h.assertTrue(gate.state() != GateState.CLOSED && gate.saveWithFullMetadata(h.getLevel().registryAccess()).getUUID("LastActivation").equals(gateActivation),
                "Reset neither closes nor reactivates a bound gate");
        });
        h.runAfterDelay(61, () -> {
            h.assertTrue(lever.configureMode(LeverMode.REPEATABLE, player) == ConfigResult.SUCCESS, "After reset animation, idle mode can switch");
            h.assertTrue(lever.resetState(lever.configRevision(), player) == ConfigResult.NOT_RESETTABLE, "Repeatable has no reset action");
            h.succeed();
        });
    }

    @GameTest(template = "empty") public static void typedPacketsRejectMalformedEnumsTextTargetsAndLegacyActivationBackdoor(GameTestHelper h) {
        var lever = lever(h); var gate = gate(h, new BlockPos(6, 2, 6)); var player = player(h, lever);
        var target = bound(h, gate); lever.setBindings(new LeverBindings(List.of(target)));
        var token = session(h, player, lever); long revision = lever.configRevision();
        for (var invalid : List.of(
            new UpdateLever(UUID.randomUUID(), token, revision, 99, 0, "", List.of()),
            new UpdateLever(UUID.randomUUID(), token, revision, 0, 99, "", List.of()),
            new UpdateLever(UUID.randomUUID(), token, revision, 0, 1, "x".repeat(129), List.of()),
            new UpdateLever(UUID.randomUUID(), token, revision, 0, 1, "a\nb", List.of()),
            new UpdateLever(UUID.randomUUID(), token, revision, 0, 1, "\ud800", List.of()),
            update(token, revision, LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT, List.of(new CommandEdit(UUID.randomUUID(), target.dimension(), MechanismCommand.GO_UPPER.ordinal()))),
            update(token, revision, LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT, List.of(new CommandEdit(target.mechanismId(), target.dimension(), 99))),
            update(token, revision, LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT, List.of(new CommandEdit(target.mechanismId(), target.dimension(), MechanismCommand.GO_UPPER.ordinal()))),
            update(token, revision, LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT, List.of(new CommandEdit(target.mechanismId(), target.dimension(), 0), new CommandEdit(target.mechanismId(), target.dimension(), 0)))
        )) h.assertTrue(MechanismConfigService.updateLever(player, invalid) == ConfigResult.INVALID, "Malformed or forged edit rejected atomically");
        h.assertTrue(MechanismConfigService.updateLever(player, update(UUID.randomUUID(), revision, LeverMode.REPEATABLE, LeverFeedbackConfig.SILENT, List.of())) == ConfigResult.FORBIDDEN,
            "Unknown session cannot write a nearby lever");
        ConfigureMechanismPayload.apply(player, new ConfigureMechanismPayload(lever.getBlockPos(), lever.mechanismId(), 0, 1, 0, 0));
        h.assertTrue(!lever.isActivated() && gate.state() == GateState.CLOSED && lever.configRevision() == revision, "Old numeric activation packet is no longer a backdoor");
        player.setGameMode(GameType.ADVENTURE);
        h.assertTrue(MechanismConfigService.updateLever(player, update(token, revision, LeverMode.REPEATABLE, LeverFeedbackConfig.SILENT, List.of())) == ConfigResult.FORBIDDEN,
            "Permission loss invalidates an already opened session");
        h.succeed();
    }

    @GameTest(template = "empty") public static void savedSilenceDoesNotRestoreDefaultAndStillShowsLockErrors(GameTestHelper h) {
        var lever = lever(h); var player = player(h, lever);
        var clear = new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, " \u3000 ");
        h.assertTrue(lever.saveConfiguration(LeverMode.SINGLE_USE, clear, Map.of(), lever.configRevision(), player) == ConfigResult.SUCCESS, "Whitespace saves as SILENT");
        var tag = lever.saveWithFullMetadata(h.getLevel().registryAccess());
        lever.loadWithComponents(tag, h.getLevel().registryAccess());
        h.assertTrue(lever.feedback().equals(LeverFeedbackConfig.SILENT), "Reload never backfills deliberate empty text");
        h.getLevel().setBlockAndUpdate(lever.getBlockPos().below(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        h.assertTrue(!lever.activate(player) && player.messages.size() == 1, "SILENT does not suppress external-lock rejection");
        h.getLevel().setBlockAndUpdate(lever.getBlockPos().below(), Blocks.AIR.defaultBlockState());
        player.messages.clear();
        h.assertTrue(lever.activate(player) && player.messages.isEmpty(), "Successful SILENT pull has no success message");
        var legacy = lever.saveWithFullMetadata(h.getLevel().registryAccess()); legacy.remove("Feedback"); legacy.remove("ConfigRevision"); legacy.remove("LeverSchema");
        var restored = new SoulLeverBlockEntity(lever.getBlockPos(), lever.getBlockState()); restored.loadWithComponents(legacy, h.getLevel().registryAccess());
        h.assertTrue(restored.feedback().equals(LeverFeedbackConfig.DEFAULT) && restored.isActivated()
            && restored.mechanismId().equals(lever.mechanismId()) && restored.mode() == lever.mode(), "Legacy missing feedback migrates DEFAULT without resetting state/identity");
        h.succeed();
    }

    @GameTest(template = "empty") public static void multiTargetCustomFeedbackIsOneLiteralAndDefaultOnlyReportsActualOpenedGates(GameTestHelper h) {
        var lever = lever(h); var player = player(h, lever);
        var gateA = gate(h, new BlockPos(6, 2, 3)); var gateB = gate(h, new BlockPos(10, 2, 7));
        lever.setBindings(new LeverBindings(List.of(bound(h, gateA), bound(h, gateB))));
        String text = "{\"clickEvent\":{\"action\":\"run_command\",\"value\":\"/say hi\"}}";
        lever.saveConfiguration(LeverMode.SINGLE_USE, new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, text), Map.of(), lever.configRevision(), player);
        h.assertTrue(lever.activate(player) && gateA.state() == GateState.OPENING && gateB.state() == GateState.OPENING, "One pull opens both actual gates");
        h.assertTrue(player.messages.size() == 1 && player.messages.getFirst().getString().equals(text)
            && player.messages.getFirst().getStyle().getClickEvent() == null && player.messages.getFirst().getSiblings().isEmpty(), "Custom multi-target feedback is exactly one ordinary literal component");
        h.setBlock(LEVER, Blocks.AIR); lever = lever(h); player = player(h, lever);
        h.assertTrue(lever.activate(player) && player.messages.isEmpty(), "DEFAULT with no targets never claims a gate opened");
        h.setBlock(LEVER, Blocks.AIR); lever = lever(h); player = player(h, lever);
        var plateLocal = new BlockPos(2, 2, 9); h.setBlock(plateLocal, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        var plate = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(plateLocal));
        BindingService.registerStatic(h.getLevel(), plate, plate.getBlockPos());
        lever.setBindings(new LeverBindings(List.of(BindingService.newBinding(h.getLevel(), plate, plate.getBlockPos()))));
        lever.activate(player);
        h.assertTrue(player.messages.stream().noneMatch(message -> message.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents
            && contents.getKey().equals("create_souls_mechanisms.gates_opened")), "DEFAULT pure elevator result never reports gates opened");
        h.succeed();
    }

    @GameTest(template = "empty") public static void silentFeedbackStillReportsInvalidBindingAndDefaultGateSuccessIsAggregated(GameTestHelper h) {
        var lever = lever(h); var player = player(h, lever);
        lever.setBindings(new LeverBindings(List.of(new BoundMechanismTarget(UUID.randomUUID(), h.getLevel().dimension().location().toString(), h.absolutePos(new BlockPos(8, 2, 8))))));
        lever.saveConfiguration(LeverMode.SINGLE_USE, LeverFeedbackConfig.SILENT, Map.of(), lever.configRevision(), player);
        h.assertTrue(lever.activate(player) && player.messages.size() == 1, "SILENT preserves the independent invalid-target error");
        h.setBlock(LEVER, Blocks.AIR); lever = lever(h); player = player(h, lever);
        var first = gate(h, new BlockPos(6, 2, 3)); var second = gate(h, new BlockPos(10, 2, 7));
        lever.setBindings(new LeverBindings(List.of(bound(h, first), bound(h, second))));
        lever.activate(player);
        h.assertTrue(player.messages.size() == 1
            && player.messages.getFirst().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents contents
            && contents.getKey().equals("create_souls_mechanisms.gates_opened"), "DEFAULT emits one localized gate success for multiple actually opened gates");
        h.succeed();
    }

    @GameTest(template = "empty") public static void eachExistingElevatorDirectionIsEditableWithoutMovementOrGlobalConfigChange(GameTestHelper h) {
        var lever = lever(h); var player = player(h, lever);
        var firstPos = new BlockPos(2, 2, 8); var secondPos = new BlockPos(5, 2, 8);
        h.setBlock(firstPos, CSMBlocks.SOUL_ELEVATOR_PLATE.get()); h.setBlock(secondPos, CSMBlocks.SOUL_ELEVATOR_PLATE.get());
        var first = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(firstPos));
        var second = (SoulElevatorPlateBlockEntity)h.getLevel().getBlockEntity(h.absolutePos(secondPos));
        first.configure(-4, 1); second.configure(4, 2);
        BindingService.registerStatic(h.getLevel(), first, first.getBlockPos()); BindingService.registerStatic(h.getLevel(), second, second.getBlockPos());
        var firstBound = BindingService.newBinding(h.getLevel(), first, first.getBlockPos());
        var secondBound = BindingService.newBinding(h.getLevel(), second, second.getBlockPos());
        lever.setBindings(new LeverBindings(List.of(firstBound, secondBound)));
        h.assertTrue(lever.saveConfiguration(LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT,
            Map.of(firstBound.identity(), MechanismCommand.GO_LOWER, secondBound.identity(), MechanismCommand.GO_UPPER), lever.configRevision(), player) == ConfigResult.SUCCESS,
            "Each existing elevator entry accepts its own direction");
        h.assertTrue(lever.bindings().targets().get(0).command() == MechanismCommand.GO_LOWER && lever.bindings().targets().get(1).command() == MechanismCommand.GO_UPPER,
            "Directions live on separate binding entries");
        h.assertTrue(first.config().travelOffset() == -4 && second.config().travelOffset() == 4 && !first.assembling && !second.assembling && !lever.isActivated(),
            "Saving does not alter elevator routes, assemble or trigger");
        h.assertTrue(lever.saveConfiguration(LeverMode.SINGLE_USE, LeverFeedbackConfig.DEFAULT,
            Map.of(firstBound.identity(), MechanismCommand.LEGACY_TOGGLE), lever.configRevision(), player) == ConfigResult.INVALID,
            "Directional bindings cannot be silently reverted to legacy mode");
        h.assertTrue(lever.bindings().toggle(firstBound).targets().size() == 1, "Cancelling uses UUID+dimension identity after direction edits");
        h.succeed();
    }

    @GameTest(template = "empty") public static void configurationWireCodecPreservesUnicodeAndBoundsTargetLists(GameTestHelper h) {
        var wire = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), h.getLevel().registryAccess());
        try {
            String text = "\ud83d\udd27".repeat(128);
            var payload = update(UUID.randomUUID(), 42, LeverMode.REPEATABLE,
                new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, text), List.of());
            UpdateLever.CODEC.encode(wire, payload);
            h.assertTrue(UpdateLever.CODEC.decode(wire).equals(payload), "128 supplementary code points survive the actual UTF-8 wire codec");
            for (int count : new int[]{-1, 65, Integer.MAX_VALUE}) {
                wire.clear(); wire.writeUUID(UUID.randomUUID()); wire.writeUUID(UUID.randomUUID()); wire.writeVarLong(0);
                wire.writeVarInt(0); wire.writeVarInt(0); wire.writeUtf(""); wire.writeVarInt(count);
                boolean rejected = false;
                try { UpdateLever.CODEC.decode(wire); }
                catch (io.netty.handler.codec.DecoderException expected) { rejected = true; }
                h.assertTrue(rejected, "Invalid list count is rejected before allocating/reading entries");
            }
        } finally { wire.release(); }
        h.succeed();
    }
}
