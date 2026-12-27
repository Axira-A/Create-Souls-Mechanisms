package com.vitalink.createsoulsmechanisms.gametest;

import java.util.List;
import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.simibubi.create.AllItems;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.gate.*;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.mechanism.config.*;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.*;
import com.vitalink.createsoulsmechanisms.registry.CSMBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ConfigSessionVisibilityGameTests {
    private record Fixture(BlockEntity source, ServerPlayer player, ConfigAddress address, UUID session) { }
    private static Fixture fixture(GameTestHelper h, int kind) {
        var local = new BlockPos(6, 5, 6); var pos = h.absolutePos(local);
        if (h.getLevel().getBlockEntity(pos) instanceof SoulGateBlockEntity old) old.destroyWhole(false);
        h.setBlock(local, Blocks.AIR);
        if (kind < 2) h.setBlock(local, kind == 0 ? CSMBlocks.SOUL_LEVER.get() : CSMBlocks.SOUL_LEVER_GROUND.get());
        else h.assertTrue(SoulGatePlacement.place(h.getLevel(), pos, GateOrientation.EAST_WEST,
            kind == 2 ? GateVariant.CHURCH_WOOD : GateVariant.PARK_IRON, GateSize.SMALL, null), "Place gate configuration fixture");
        var source = h.getLevel().getBlockEntity(pos);
        var box = source instanceof SoulLeverBlockEntity lever ? LeverSelectionGeometry.selectionBounds(lever)
            : GateSelectionGeometry.selectionBounds((SoulGateBlockEntity)source, 0);
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "session_sight"));
        player.setGameMode(GameType.CREATIVE); player.setItemInHand(InteractionHand.MAIN_HAND, AllItems.WRENCH.asStack());
        aim(player, new Vec3(box.getCenter().x, box.getCenter().y, box.maxZ + 2), box.getCenter());
        var end = player.getEyePosition().add(player.getLookAngle().scale(player.blockInteractionRange()));
        var point = source instanceof SoulLeverBlockEntity lever ? LeverSelectionGeometry.clip(lever, player.getEyePosition(), end).getLocation()
            : GateSelectionGeometry.intersect((SoulGateBlockEntity)source, player.getEyePosition(), end).orElseThrow();
        var id = source instanceof SoulLeverBlockEntity lever ? lever.mechanismId() : ((SoulGateBlockEntity)source).mechanismId();
        var address = new ConfigAddress(h.getLevel().dimension().location().toString(), pos, id,
            source instanceof SoulLeverBlockEntity ? pos : BlockPos.containing(point), point);
        MechanismConfigService.open(player, pos, id);
        var session = MechanismConfigService.sessionId(player);
        h.assertTrue(session.isPresent() && MechanismConfigAccess.resolve(player, address) == source, "Real visible source opens an editable session");
        return new Fixture(source, player, address, session.orElseThrow());
    }
    private static void aim(ServerPlayer player, Vec3 eye, Vec3 point) {
        player.setPos(eye.subtract(0, player.getEyeHeight(), 0)); var delta = point.subtract(eye);
        player.setYRot((float)(Math.toDegrees(Math.atan2(delta.z, delta.x)) - 90)); player.setYHeadRot(player.getYRot());
        player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y, Math.hypot(delta.x, delta.z))));
    }
    private static ConfigResult save(Fixture f) {
        if (f.source instanceof SoulLeverBlockEntity lever)
            return MechanismConfigService.updateLever(f.player, new UpdateLever(UUID.randomUUID(), f.session, lever.configRevision(),
                lever.mode().ordinal(), LeverFeedbackConfig.Kind.CUSTOM.ordinal(), "Visibility checked", List.of()));
        var gate = (SoulGateBlockEntity)f.source;
        return MechanismConfigService.updateGate(f.player, new UpdateGate(UUID.randomUUID(), f.session,
            gate.configRevision(), GateAllowedSide.B.ordinal(), false));
    }

    @GameTest(template = "empty") public static void wallsAndEntitiesAddedAfterOpeningRejectBothLeverAndGateSaves(GameTestHelper h) {
        for (int kind = 0; kind < 4; kind++) {
            var f = fixture(h, kind); var midpoint = f.player.getEyePosition().add(f.address.hitLocation()).scale(.5);
            var wall = BlockPos.containing(midpoint);
            h.assertTrue(!wall.equals(f.source.getBlockPos()) && h.getLevel().getBlockState(wall).isAir(), "Wall is outside the source");
            h.getLevel().setBlockAndUpdate(wall, Blocks.STONE.defaultBlockState());
            h.assertTrue(MechanismConfigAccess.resolve(f.player, f.address) == null && save(f) == ConfigResult.FORBIDDEN,
                "An already-open UI cannot save through a newly placed wall, kind=" + kind);
            h.getLevel().setBlockAndUpdate(wall, Blocks.AIR.defaultBlockState());
            var stand = EntityType.ARMOR_STAND.create(h.getLevel()); stand.setPos(midpoint.subtract(0, .8, 0)); h.getLevel().addFreshEntity(stand);
            h.assertTrue(save(f) == ConfigResult.FORBIDDEN, "A newly arrived pickable entity invalidates saving too");
            stand.discard();
            h.assertTrue(save(f) == ConfigResult.SUCCESS, "Removing the obstruction permits the same valid session to save");
            if (f.source instanceof SoulLeverBlockEntity lever) h.assertTrue(!lever.isActivated(), "Save does not pull the lever");
            else h.assertTrue(((SoulGateBlockEntity)f.source).state() == GateState.CLOSED, "Side-only save does not open the gate");
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void sessionRangeUsesTheExactCurrentInteractionAttributeWithoutExtraAllowance(GameTestHelper h) {
        for (int kind = 0; kind < 4; kind++) {
            var f = fixture(h, kind); var point = f.address.hitLocation(); double reach = f.player.blockInteractionRange();
            aim(f.player, point.add(0, 0, reach - .01), point);
            h.assertTrue(MechanismConfigAccess.resolve(f.player, f.address) == f.source, "Point just within real reach remains valid");
            aim(f.player, point.add(0, 0, reach + .01), point);
            h.assertTrue(MechanismConfigAccess.resolve(f.player, f.address) == null && save(f) == ConfigResult.FORBIDDEN,
                "No old 0.125-block allowance survives for an already-open UI");
        }
        h.succeed();
    }

    @GameTest(template = "empty") public static void configurationLookupNeverLoadsMissingSourceOrInteractionChunks(GameTestHelper h) {
        var f = fixture(h, 1); var chunks = h.getLevel().getChunkSource();
        var absent = new BlockPos(1000000, 100, 1000000); int cx = absent.getX() >> 4, cz = absent.getZ() >> 4;
        h.assertTrue(chunks.getChunkNow(cx, cz) == null, "Fixture chunk starts unloaded");
        var missingSource = new ConfigAddress(f.address.dimension(), absent, f.address.mechanismId(), absent, f.address.hitLocation());
        var missingHit = new ConfigAddress(f.address.dimension(), f.address.masterPos(), f.address.mechanismId(), absent, f.address.hitLocation());
        h.assertTrue(MechanismConfigAccess.resolve(f.player, missingSource) == null && MechanismConfigAccess.resolve(f.player, missingHit) == null,
            "Both missing source and interaction chunks reject immediately");
        h.assertTrue(chunks.getChunkNow(cx, cz) == null, "Validation did not request a FULL chunk");
        var wrongId = new ConfigAddress(f.address.dimension(), f.address.masterPos(), UUID.randomUUID(), f.address.interactionPos(), f.address.hitLocation());
        h.assertTrue(MechanismConfigAccess.resolve(f.player, wrongId) == null, "Source identity still rejects stale or forged UUIDs");
        h.succeed();
    }
}
