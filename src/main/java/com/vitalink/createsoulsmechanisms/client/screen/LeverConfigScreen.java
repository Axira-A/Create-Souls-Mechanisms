package com.vitalink.createsoulsmechanisms.client.screen;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.client.screen.widget.BoundElevatorList;
import com.vitalink.createsoulsmechanisms.content.lever.*;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BoundMechanismTarget;
import com.vitalink.createsoulsmechanisms.mechanism.config.ConfigResult;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/** Both lever variants share this server-acknowledged draft editor. */
public final class LeverConfigScreen extends PixelConfigScreen {
    private Snapshot baseline, offered;
    private int mode;
    private String draft;
    private final Map<BoundMechanismTarget.Identity, Integer> commands = new LinkedHashMap<>();
    private EditBox message;
    private PixelButton save, reset, single, repeat, revert;
    private BoundElevatorList targets;
    private boolean valid, locked, busy, activated, closing, closeAfterSave;
    private UUID pending;
    private int pendingTicks;
    private ConfigResult receipt;
    private boolean timedOut;

    public LeverConfigScreen(Snapshot snapshot) { super(text("config.title.lever")); accept(snapshot); }
    private static BoundMechanismTarget.Identity identity(Target target) { return new BoundMechanismTarget.Identity(target.id(), target.dimension()); }
    private void accept(Snapshot snapshot) {
        baseline = snapshot; offered = null; mode = snapshot.mode();
        draft = snapshot.feedbackKind() == 0 ? text("gates_opened").getString() : snapshot.feedbackText();
        commands.clear(); for (var target : snapshot.targets()) commands.put(identity(target), target.command());
        activated = snapshot.activated(); locked = snapshot.locked(); busy = snapshot.busy();
    }
    private LeverFeedbackConfig feedback() {
        if (LeverFeedbackConfig.blank(draft)) return LeverFeedbackConfig.SILENT;
        if (baseline.feedbackKind() == 0 && draft.equals(text("gates_opened").getString())) return LeverFeedbackConfig.DEFAULT;
        return new LeverFeedbackConfig(LeverFeedbackConfig.Kind.CUSTOM, draft);
    }
    private boolean dirty() {
        var value = feedback();
        if (mode != baseline.mode() || value.kind().ordinal() != baseline.feedbackKind() || !value.text().equals(baseline.feedbackText())) return true;
        return baseline.targets().stream().anyMatch(t -> commands.get(identity(t)) != t.command());
    }
    @Override protected void init() {
        layoutPanel();
        reset = null; targets = null; single = repeat = revert = save = null; message = null;
        if (closing) {
            save = button(28, 143, 84, text("config.save"), "save", b -> save(true));
            button(118, 143, 84, text("config.discard"), null, b -> minecraft.setScreen(null));
            button(208, 143, 84, Component.translatable("gui.cancel"), null, b -> { closing = false; rebuildWidgets(); });
            refresh(); return;
        }
        save = button(182, 10, 62, text("config.save"), "save", b -> save(false));
        button(250, 10, 56, text("config.close"), null, b -> onClose());
        revert = button(242, 39, 64, text("config.revert"), null, b -> {
            accept(offered == null ? baseline : offered); receipt = null; timedOut = false; rebuildWidgets();
        });
        single = addRenderableWidget(new PixelButton(left + 55, top + 64, 96, 24, text("config.lever.mode.single"),
            "mode_single", b -> { mode = 0; rebuildWidgets(); }).selected(() -> mode == 0));
        repeat = addRenderableWidget(new PixelButton(left + 167, top + 64, 96, 24, text("config.lever.mode.repeat"),
            "mode_repeat", b -> { mode = 1; rebuildWidgets(); }).selected(() -> mode == 1));
        single.hint(text("config.lever.single_hint")); repeat.hint(text("config.lever.repeat_hint"));
        message = new EditBox(font, left + 18, top + 110, 284, 18, text("config.feedback"));
        message.setMaxLength(256); message.setFilter(LeverFeedbackConfig::validText); message.setValue(draft);
        message.setResponder(value -> { draft = value; receipt = null; refresh(); });
        message.setTooltip(Tooltip.create(text("config.feedback_hint"))); addRenderableWidget(message);
        var rows = baseline.targets().stream().filter(t -> t.kind() != 1).toList();
        if (!rows.isEmpty()) targets = addRenderableWidget(new BoundElevatorList(left + 18, top + 160, 284, panelHeight - 196,
            rows, commands, changed -> { receipt = null; refresh(); }));
        if (mode == 0) reset = button(102, panelHeight - 28, 116, text("config.reset"), "reset", b -> reset());
        refresh();
    }
    private void refresh() {
        var player = minecraft == null ? null : minecraft.player; var level = minecraft == null ? null : minecraft.level;
        var a = baseline.address();
        valid = player != null && level != null && player.isAlive() && player.isCreative() && !player.isSpectator()
            && level.dimension().location().toString().equals(a.dimension()) && level.hasChunkAt(a.masterPos())
            && player.getEyePosition().distanceToSqr(a.hitLocation()) <= Math.pow(player.blockInteractionRange() + .125, 2)
            && level.getBlockEntity(a.masterPos()) instanceof SoulLeverBlockEntity lever && !lever.isRemoved() && lever.mechanismId().equals(a.mechanismId());
        if (valid && level.getBlockEntity(a.masterPos()) instanceof SoulLeverBlockEntity lever) {
            locked = lever.isLocked(); busy = lever.isBusy(); activated = lever.isActivated();
        }
        boolean editable = valid && !locked && !busy && pending == null;
        if (save != null) save.active = editable && receipt != ConfigResult.STALE;
        if (single != null) single.active = repeat.active = editable && !activated;
        if (message != null) message.setEditable(editable);
        if (targets != null) targets.setEditable(editable);
        if (revert != null) revert.active = pending == null && (dirty() || offered != null || timedOut);
        if (reset != null) {
            reset.active = editable && activated && baseline.mode() == 0 && !dirty();
            reset.hint(text(dirty() ? "config.reset_dirty" : "config.reset_hint"));
        }
    }
    private void save(boolean close) {
        refresh(); if (save == null || !save.active) return;
        var f = feedback();
        List<CommandEdit> changes = baseline.targets().stream().filter(t -> commands.get(identity(t)) != t.command())
            .map(t -> new CommandEdit(t.id(), t.dimension(), commands.get(identity(t)))).toList();
        pending = UUID.randomUUID(); pendingTicks = 0; closeAfterSave = close; receipt = null; timedOut = false;
        PacketDistributor.sendToServer(new UpdateLever(pending, baseline.sessionId(), baseline.revision(), mode, f.kind().ordinal(), f.text(), changes)); refresh();
    }
    private void reset() {
        refresh(); if (reset == null || !reset.active) return;
        // A ground lever's moving handle no longer contains the original hit after reset.
        // Close only on the acknowledgement so a subsequent edit starts from a fresh real hit.
        pending = UUID.randomUUID(); pendingTicks = 0; closeAfterSave = true; receipt = null;
        PacketDistributor.sendToServer(new ResetLever(pending, baseline.sessionId(), baseline.revision())); refresh();
    }
    public void receive(Snapshot snapshot) {
        if (pending == null || !pending.equals(snapshot.requestId()) || !baseline.sessionId().equals(snapshot.sessionId())) return;
        pending = null;
        receipt = snapshot.result() >= 0 && snapshot.result() < ConfigResult.values().length ? ConfigResult.values()[snapshot.result()] : ConfigResult.INVALID;
        if (receipt == ConfigResult.SUCCESS) {
            accept(snapshot);
            if (closeAfterSave) { minecraft.setScreen(null); return; }
        } else if (snapshot.kind() == 0) offered = snapshot;
        closeAfterSave = false; rebuildWidgets();
    }
    @Override public void tick() {
        super.tick();
        if (pending != null && ++pendingTicks > 200) { pending = null; timedOut = true; closeAfterSave = false; }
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
        image(g, locked ? "lever_locked" : busy ? "lever_pulse" : activated ? "lever_pulled" : "lever_unpulled", left + 18, top + 39, 16, 16);
        Component state = text(activated ? "config.lever.active" : "config.lever.inactive");
        g.drawString(font, state, left + 40, top + 39, 0xE7D4AE, false);
        Component status = !valid ? text("config.lever.unavailable") : locked ? text("config.lever.locked") : busy ? text("config.lever.busy")
            : pending != null ? text("config.saving") : timedOut ? text("config.result.timeout") : receipt != null ? Component.translatable(receipt.translationKey())
            : activated ? text("config.mode_reset_first") : text("config.lever.ready");
        g.drawString(font, font.plainSubstrByWidth(status.getString(), 195), left + 40, top + 51, locked || !valid || receipt != null && receipt != ConfigResult.SUCCESS ? 0xE5AD73 : 0xB8AE98, false);
        image(g, "message", left + 18, top + 92, 16, 16); g.drawString(font, text("config.feedback"), left + 38, top + 96, 0xE7D4AE, false);
        g.drawString(font, font.plainSubstrByWidth(text("config.feedback_hint").getString(), 284), left + 18, top + 133, 0xB8AE98, false);
        if (targets != null) g.drawString(font, text(baseline.targets().stream().anyMatch(t -> t.kind() == 2) ? "config.bound_elevators" : "config.unidentified_targets"), left + 18, top + 148, 0xE7D4AE, false);
        if (closing) {
            g.fill(left + 10, top + 34, left + 310, top + 250, 0xE820211F);
            g.fill(left + 20, top + 93, left + 300, top + 173, 0xFF3D3D32);
            g.drawCenteredString(font, text("config.unsaved"), width / 2, top + 106, 0xE7D4AE);
            if (receipt != null && receipt != ConfigResult.SUCCESS) g.drawCenteredString(font, Component.translatable(receipt.translationKey()), width / 2, top + 123, 0xE5AD73);
        }
    }
}
