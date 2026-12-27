package com.vitalink.createsoulsmechanisms.client.screen;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;
import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueSettingsScreen;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlock;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateLocator;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlockEntity;
import com.vitalink.createsoulsmechanisms.content.lever.SoulLeverBlock;
import com.vitalink.createsoulsmechanisms.content.lever.LeverVariant;
import com.vitalink.createsoulsmechanisms.content.lever.GroundLeverSelectionGeometry;
import com.vitalink.createsoulsmechanisms.mechanism.config.WrenchInteractions;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.Request;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Inputs only request a server-verified session; they never construct lever/gate state locally. */
public final class MechanismConfigKey {
    public record VisibleTarget(net.minecraft.core.BlockPos pos, java.util.UUID id, net.minecraft.world.phys.Vec3 location,
                                GateSelectionGeometry.Hit gate, GroundLeverSelectionGeometry.Hit ground) { }
    public static final KeyMapping CONFIGURE = new KeyMapping("key.create_souls_mechanisms.configure", InputConstants.Type.KEYSYM,
        GLFW.GLFW_KEY_G, "key.categories.create_souls_mechanisms");
    public static void tick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        while (CONFIGURE.consumeClick()) {
            if (minecraft.screen != null) continue;
            if (requestVisibleTarget()) continue;
            var plate = targetedPlate();
            if (plate != null) minecraft.setScreen(plate);
            else requestTarget();
        }
    }
    public static void opening(ScreenEvent.Opening event) {
        if (!(event.getNewScreen() instanceof ValueSettingsScreen)) return;
        var plate = targetedPlate();
        if (plate != null) event.setNewScreen(plate);
        else if (requestTarget()) event.setCanceled(true);
    }
    public static void rightClick(PlayerInteractEvent.RightClickBlock event) {
        var minecraft = Minecraft.getInstance();
        var player = event.getEntity();
        if (!event.getLevel().isClientSide || player != minecraft.player || minecraft.screen != null
            || event.getHand() != InteractionHand.MAIN_HAND || !SoulElevatorPlateBlock.canOpenConfiguration(player)) return;
        var pos = event.getPos();
        if (!event.getLevel().hasChunkAt(pos) || player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) > 64
            || !(event.getLevel().getBlockEntity(pos) instanceof SoulElevatorPlateBlockEntity plate)
            || plate.isRemoved() || plate.assembling) return;
        var config = plate.config();
        minecraft.setScreen(new MechanismConfigScreen(pos, plate.mechanismId(), config.travelOffset(), config.speed()));
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }
    /** Only this mod's visible out-of-cell geometry bypasses vanilla block picking. */
    public static void interact(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isUseItem() || !wrenchSelectionActive()) return;
        var hit = visibleTarget();
        if (hit == null) return;
        if (event.getHand() == InteractionHand.MAIN_HAND)
            PacketDistributor.sendToServer(new Request(hit.pos(), hit.id()));
        event.setSwingHand(false);
        event.setCanceled(true);
    }
    public static boolean wrenchSelectionActive() {
        var minecraft = Minecraft.getInstance();
        return minecraft.screen == null && editablePlayer() && !minecraft.player.isShiftKeyDown()
            && WrenchInteractions.hasWrench(minecraft.player);
    }
    public static @Nullable GateSelectionGeometry.Hit visibleGateTarget() {
        var selected = visibleTarget(); return selected == null ? null : selected.gate();
    }
    public static @Nullable VisibleTarget visibleTarget() {
        return visibleTarget(0);
    }
    public static @Nullable VisibleTarget visibleTarget(float partialTick) {
        var minecraft = Minecraft.getInstance();
        if (!editablePlayer()) return null;
        var gate = GateSelectionGeometry.pick(minecraft.player, partialTick);
        var ground = GroundLeverSelectionGeometry.pick(minecraft.player);
        if (gate == null && ground == null) return null;
        var eye = minecraft.player.getEyePosition();
        VisibleTarget visible = ground != null && (gate == null || eye.distanceToSqr(ground.location()) < eye.distanceToSqr(gate.location()))
            ? new VisibleTarget(ground.lever().getBlockPos(), ground.lever().mechanismId(), ground.location(), null, ground)
            : new VisibleTarget(gate.gate().getBlockPos(), gate.gate().mechanismId(), gate.location(), gate, null);
        var vanilla = minecraft.hitResult;
        // The fresh ground pick already verified the shared static base envelope and its occlusion.
        if (visible.ground() != null && vanilla instanceof BlockHitResult sameGround
            && sameGround.getBlockPos().equals(visible.pos())) return visible;
        if (vanilla instanceof BlockHitResult coarse
            && minecraft.level.getBlockEntity(coarse.getBlockPos()) instanceof SoulLeverBlockEntity lever
            && lever.getBlockState().getBlock() instanceof SoulLeverBlock block && block.variant() == LeverVariant.GROUND) {
            // Use the same static interaction envelope as native selection, never the physical handle proxies.
            vanilla = com.vitalink.createsoulsmechanisms.content.lever.LeverSelectionGeometry.clip(lever,
                eye, eye.add(minecraft.player.getLookAngle().scale(Math.min(64, minecraft.player.blockInteractionRange()))));
        }
        if (vanilla == null || vanilla.getType() == HitResult.Type.MISS) return visible;
        if (vanilla instanceof BlockHitResult block && (block.getBlockPos().equals(visible.pos())
            || visible.gate() != null && SoulGateLocator.find(minecraft.level, block.getBlockPos()) == visible.gate().gate())) return visible;
        return eye.distanceToSqr(visible.location()) <= eye.distanceToSqr(vanilla.getLocation()) + 1e-5 ? visible : null;
    }
    private static boolean requestVisibleTarget() {
        var visible = visibleTarget();
        if (visible == null) return false;
        PacketDistributor.sendToServer(new Request(visible.pos(), visible.id())); return true;
    }
    private static boolean requestTarget() {
        var minecraft = Minecraft.getInstance();
        if (!editablePlayer()) return false;
        if (requestVisibleTarget()) return true;
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
            || !minecraft.level.hasChunkAt(hit.getBlockPos())) return false;
        var pos = hit.getBlockPos();
        if (minecraft.level.getBlockEntity(pos) instanceof SoulLeverBlockEntity lever) {
            if (lever.getBlockState().getBlock() instanceof SoulLeverBlock block && block.variant() == LeverVariant.GROUND) return false;
            PacketDistributor.sendToServer(new Request(pos, lever.mechanismId())); return true;
        }
        return false;
    }
    private static boolean editablePlayer() {
        var minecraft = Minecraft.getInstance();
        return minecraft.player != null && minecraft.level != null && minecraft.player.isAlive()
            && minecraft.player.isCreative() && !minecraft.player.isSpectator();
    }
    private static @Nullable MechanismConfigScreen targetedPlate() {
        var minecraft = Minecraft.getInstance();
        if (!editablePlayer() || !(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK
            || !minecraft.level.hasChunkAt(hit.getBlockPos())) return null;
        if (minecraft.level.getBlockEntity(hit.getBlockPos()) instanceof SoulElevatorPlateBlockEntity plate && !plate.assembling) {
            var config = plate.config();
            return new MechanismConfigScreen(hit.getBlockPos(), plate.mechanismId(), config.travelOffset(), config.speed());
        }
        return null;
    }
    private MechanismConfigKey() { throw new AssertionError(); }
}
