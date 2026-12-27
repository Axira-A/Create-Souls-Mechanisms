package com.vitalink.createsoulsmechanisms.client.input;

import com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry;
import com.vitalink.createsoulsmechanisms.network.GateAttackPayload;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.ClientHooks;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/** Gate envelope attacks use the guarded whole-gate request; levers retain native mining. */
public final class GateAttackInput {
    private static final GateAttackCooldown COOLDOWN = new GateAttackCooldown();
    private static final GateAttackHold HOLD = new GateAttackHold();
    private static Object inputPlayer;
    private static long lastInputTick = Long.MIN_VALUE;

    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack()) return;
        var minecraft = Minecraft.getInstance();
        if (minecraft.level != null) {
            inputPlayer = minecraft.player;
            lastInputTick = minecraft.level.getGameTime();
        }
        boolean active = active();
        var hit = active && !event.isCanceled() ? GateSelectionGeometry.pick(minecraft.player) : null;
        if (!HOLD.consume(minecraft.player, active, event.isCanceled(), hit != null)) return;
        // Survival cannot mine these unbreakable gates, and must not hit through
        // the newly selectable transparent area into a different block/entity.
        event.setCanceled(true);
        event.setSwingHand(false);
        minecraft.gameMode.stopDestroyBlock();
        // Keep consuming this press after the server removes its gate. Otherwise
        // vanilla continueAttack immediately starts breaking the block behind it.
        if (hit != null) request(hit);
    }

    public static void tick(ClientTickEvent.Post event) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null || minecraft.player == null) {
            COOLDOWN.clear(); HOLD.clear(); inputPlayer = null; lastInputTick = Long.MIN_VALUE; return;
        }
        if (!active() || !minecraft.options.keyAttack.isDown()) { HOLD.clear(); return; }
        if (minecraft.player.isUsingItem()) return;
        if (inputPlayer == minecraft.player && lastInputTick == minecraft.level.getGameTime()) return;
        if (minecraft.hitResult != null && minecraft.hitResult.getType() != HitResult.Type.MISS) return;
        // Vanilla continueAttack only emits its event for a non-air block. An
        // open leaf outside Occupied can instead leave vanilla's pick at MISS.
        var hit = GateSelectionGeometry.pick(minecraft.player);
        // Use the real cancelable input chain, including other mods' listeners.
        // The attack handler is the sole request producer.
        if (hit != null) ClientHooks.onClickInput(0, minecraft.options.keyAttack, InteractionHand.MAIN_HAND);
    }

    // Device release callbacks also cover release/repress within one game tick.
    // Match the configured attack mapping, including a rebound keyboard key.
    public static void mouseReleased(InputEvent.MouseButton.Post event) {
        if (event.getAction() == InputConstants.RELEASE
                && Minecraft.getInstance().options.keyAttack.matchesMouse(event.getButton())) HOLD.clear();
    }

    public static void keyReleased(InputEvent.Key event) {
        if (event.getAction() == InputConstants.RELEASE
                && Minecraft.getInstance().options.keyAttack.matches(event.getKey(), event.getScanCode())) HOLD.clear();
    }

    private static boolean active() {
        var minecraft = Minecraft.getInstance();
        return minecraft.level != null && minecraft.player != null && minecraft.gameMode != null
            && minecraft.screen == null && minecraft.getOverlay() == null && minecraft.isWindowActive()
            && minecraft.mouseHandler.isMouseGrabbed() && minecraft.player.isAlive() && !minecraft.player.isSpectator()
            && !minecraft.player.isHandsBusy()
            && minecraft.player.getMainHandItem().isItemEnabled(minecraft.level.enabledFeatures());
    }

    private static void request(GateSelectionGeometry.Hit hit) {
        var minecraft = Minecraft.getInstance();
        if (!minecraft.player.isCreative() || !COOLDOWN.acquire(minecraft.player, minecraft.level.getGameTime())) return;
        PacketDistributor.sendToServer(new GateAttackPayload(hit.gate().getBlockPos(), hit.gate().mechanismId()));
        minecraft.player.swing(InteractionHand.MAIN_HAND);
    }

    private GateAttackInput() { throw new AssertionError(); }
}
