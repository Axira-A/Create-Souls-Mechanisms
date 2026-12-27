package com.vitalink.createsoulsmechanisms.client.screen;

import java.util.UUID;
import com.vitalink.createsoulsmechanisms.content.gate.GateSelectionGeometry;
import com.vitalink.createsoulsmechanisms.content.gate.GateState;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateBlockEntity;
import com.vitalink.createsoulsmechanisms.content.gate.SoulGateLocator;
import com.vitalink.createsoulsmechanisms.mechanism.config.ConfigResult;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.Snapshot;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.UpdateGate;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.network.PacketDistributor;

/** Entrance and state drafts are committed only by an acknowledged, versioned server update. */
public final class GateConfigScreen extends PixelConfigScreen {
    private static final String[][] DIRECTIONS = {{"south", "north"}, {"southwest", "northeast"}, {"west", "east"}, {"northwest", "southeast"}};
    private Snapshot baseline, offered;
    private int side;
    private boolean open, valid, closing, timedOut;
    private PixelButton save, revert, entranceA, entranceB, mechanismOnly, openButton, closedButton;
    private UUID pending;
    private int pendingTicks;
    private ConfigResult receipt;

    public GateConfigScreen(Snapshot snapshot) { super(text("config.title.gate")); accept(snapshot); }
    private void accept(Snapshot snapshot) { baseline = snapshot; offered = null; side = snapshot.gateSide(); open = snapshot.activated(); }
    private boolean dirty() { return side != baseline.gateSide() || open != baseline.activated(); }
    private Component entrance(int value) {
        int orientation = Math.floorMod(baseline.gateOrientation(), DIRECTIONS.length);
        return text("config.side_named", value == 0 ? "A" : "B", text("direction." + DIRECTIONS[orientation][value]));
    }
    @Override protected void init() {
        layoutPanel();
        save = revert = entranceA = entranceB = mechanismOnly = openButton = closedButton = null;
        if (closing) {
            save = button(28, 143, 84, text("config.save"), "save", b -> save());
            button(118, 143, 84, text("config.discard"), null, b -> minecraft.setScreen(null));
            button(208, 143, 84, Component.translatable("gui.cancel"), null, b -> { closing = false; rebuildWidgets(); });
            refresh(); return;
        }
        save = button(182, 10, 62, text("config.save"), "save", b -> save());
        button(250, 10, 56, text("config.close"), null, b -> onClose());
        revert = button(242, 39, 64, text("config.revert"), null, b -> {
            accept(offered == null ? baseline : offered); receipt = null; timedOut = false; rebuildWidgets();
        });
        entranceA = button(18, 69, 284, entrance(0), null, b -> { side = 0; receipt = null; refresh(); }).selected(() -> side == 0);
        entranceB = button(18, 96, 284, entrance(1), null, b -> { side = 1; receipt = null; refresh(); }).selected(() -> side == 1);
        mechanismOnly = button(18, 123, 284, text("config.side.mechanism_only"), null, b -> { side = 2; receipt = null; refresh(); }).selected(() -> side == 2);
        openButton = button(18, 172, 138, text("config.open"), null, b -> { open = true; receipt = null; refresh(); }).selected(() -> open);
        closedButton = button(164, 172, 138, text("config.closed"), null, b -> { open = false; receipt = null; refresh(); }).selected(() -> !open);
        refresh();
    }
    private void refresh() {
        var player = minecraft == null ? null : minecraft.player; var level = minecraft == null ? null : minecraft.level;
        var a = baseline.address();
        valid = player != null && level != null && player.isAlive() && player.isCreative() && !player.isSpectator()
            && level.dimension().location().toString().equals(a.dimension()) && level.hasChunkAt(a.masterPos()) && level.hasChunkAt(a.interactionPos())
            && player.getEyePosition().distanceToSqr(a.hitLocation()) <= Math.pow(player.blockInteractionRange() + .125, 2)
            && level.getBlockEntity(a.masterPos()) instanceof SoulGateBlockEntity gate && !gate.isRemoved() && !gate.isRemoving()
            && gate.mechanismId().equals(a.mechanismId())
            && GateSelectionGeometry.contains(gate,a.hitLocation());
        boolean editable = valid && pending == null;
        if (save != null) save.active = editable && receipt != ConfigResult.STALE;
        if (revert != null) revert.active = pending == null && (dirty() || offered != null || timedOut);
        if (entranceA != null) entranceA.active = entranceB.active = mechanismOnly.active = openButton.active = closedButton.active = editable;
    }
    private void save() {
        refresh(); if (save == null || !save.active) return;
        pending = UUID.randomUUID(); pendingTicks = 0; receipt = null; timedOut = false;
        PacketDistributor.sendToServer(new UpdateGate(pending, baseline.sessionId(), baseline.revision(), side, open)); refresh();
    }
    public void receive(Snapshot snapshot) {
        if (pending == null || !pending.equals(snapshot.requestId()) || !baseline.sessionId().equals(snapshot.sessionId())) return;
        pending = null;
        receipt = snapshot.result() >= 0 && snapshot.result() < ConfigResult.values().length ? ConfigResult.values()[snapshot.result()] : ConfigResult.INVALID;
        if (receipt == ConfigResult.SUCCESS && snapshot.kind() == 1) {
            accept(snapshot);
            // A saved state change can move the visible leaf away from the signed hit point.
            // Close only after acknowledgement; a later edit obtains a fresh geometric session.
            minecraft.setScreen(null); return;
        } else if (snapshot.kind() == 1) offered = snapshot;
        rebuildWidgets();
    }
    @Override public void tick() {
        super.tick();
        if (pending != null && ++pendingTicks > 200) { pending = null; timedOut = true; }
        refresh();
    }
    @Override public void onClose() {
        if (pending != null) return;
        if (closing) { closing = false; rebuildWidgets(); }
        else if (dirty()) { closing = true; rebuildWidgets(); }
        else minecraft.setScreen(null);
    }
    @Override protected void drawContent(GuiGraphics g, int x, int y, float partial) {
        g.drawString(font, title, left + 16, top + 16, 0xE7D4AE, false);
        Component status = !valid ? text("config.gate.unavailable") : pending != null ? text("config.saving")
            : timedOut ? text("config.result.timeout") : receipt != null ? Component.translatable(receipt.translationKey()) : text("config.gate.draft_hint");
        g.drawString(font, font.plainSubstrByWidth(status.getString(), 220), left + 18, top + 43,
            !valid || receipt != null && receipt != ConfigResult.SUCCESS ? 0xE5AD73 : 0xB8AE98, false);
        g.drawString(font, text("config.gate.entrance"), left + 18, top + 58, 0xE7D4AE, false);
        g.drawString(font, text("config.gate.state"), left + 18, top + 156, 0xE7D4AE, false);
        if(minecraft.level!=null && minecraft.level.getBlockEntity(baseline.address().masterPos()) instanceof SoulGateBlockEntity gate
            && gate.layoutStatus()!=com.vitalink.createsoulsmechanisms.content.gate.GateLayoutMigration.Status.READY) {
            var reason=Component.translatable(gate.layoutStatus().translationKey());
            g.drawString(font,font.plainSubstrByWidth(reason.getString(),284),left+18,top+200,0xE5AD73,false);
        }
        g.drawString(font, font.plainSubstrByWidth(text("config.gate_wrench_hint").getString(), 284), left + 18, top + panelHeight - 21, 0xB8AE98, false);
        if (closing) {
            g.fill(left + 10, top + 34, left + 310, top + panelHeight - 6, 0xE820211F);
            g.fill(left + 20, top + 93, left + 300, top + 173, 0xFF3D3D32);
            g.drawCenteredString(font, text("config.unsaved"), width / 2, top + 106, 0xE7D4AE);
            if (receipt != null && receipt != ConfigResult.SUCCESS) g.drawCenteredString(font, Component.translatable(receipt.translationKey()), width / 2, top + 123, 0xE5AD73);
        }
    }
}
