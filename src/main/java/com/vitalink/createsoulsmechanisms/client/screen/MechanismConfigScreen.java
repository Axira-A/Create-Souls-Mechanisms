package com.vitalink.createsoulsmechanisms.client.screen;

import java.util.Locale;
import java.util.UUID;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleFunction;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorPlateBlockEntity;
import com.vitalink.createsoulsmechanisms.network.ConfigureMechanismPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import static com.vitalink.createsoulsmechanisms.client.screen.PixelConfigScreen.*;

/** Unassembled elevator configuration. Lever activation/state controls no longer exist in this screen. */
public final class MechanismConfigScreen extends Screen {
    private final BlockPos pos;
    private final UUID id;
    private int travel;
    private double speed;
    private PixelButton apply;
    public MechanismConfigScreen(BlockPos pos, UUID id, int travel, double speed) {
        super(text("config.title.elevator")); this.pos = pos.immutable(); this.id = id; this.travel = travel; this.speed = speed;
    }
    @Override protected void init() {
        int left = (width - 256) / 2, top = (height - 192) / 2;
        var slider = new PixelSlider(left + 32, top + 74, -travel, -128, 128, 1, true,
            value -> travel = -(int) value, value -> text("elevator.travel").append(": ").append(value > 0 ? "+" + (int) value : Integer.toString((int) value)));
        slider.setTooltip(Tooltip.create(text("elevator.travel_hint"))); addRenderableWidget(slider);
        addRenderableWidget(new PixelSlider(left + 32, top + 117, speed, .25, 8, .25, false, value -> speed = value,
            value -> text("elevator.speed").append(": ").append(String.format(Locale.ROOT, "%.2f", value))));
        apply = addRenderableWidget(new PixelButton(left + 28, top + 158, 96, 20, text("config.apply"), null, b -> {
            tick(); if (!apply.active) return;
            PacketDistributor.sendToServer(new ConfigureMechanismPayload(pos, id, 2, travel, 0, speed)); onClose();
        }));
        addRenderableWidget(new PixelButton(left + 132, top + 158, 96, 20, Component.translatable("gui.cancel"), null, b -> onClose()));
    }
    @Override public void tick() {
        var player = minecraft.player; var level = minecraft.level;
        if (apply != null) apply.active = player != null && level != null && player.isCreative() && player.isAlive()
            && !player.isSpectator() && level.hasChunkAt(pos) && player.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(pos)) <= 64
            && level.getBlockEntity(pos) instanceof SoulElevatorPlateBlockEntity plate && !plate.isRemoved()
            && plate.mechanismId().equals(id) && !plate.isAssemblyBusy();
    }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) { g.fill(0, 0, width, height, 0x66000000); }
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g, x, y, partial); int left = (width - 256) / 2, top = (height - 192) / 2;
        image(g, "elevator_panel", left, top, 256, 192); g.drawCenteredString(font, title, width / 2, top + 18, 0xE7D4AE);
        g.drawCenteredString(font, travel < 0 ? text("elevator.direction.up", -travel) : travel > 0
            ? text("elevator.direction.down", travel) : text("elevator.direction.zero"), width / 2, top + 40, 0xE7D4AE);
        image(g, "down", left + 12, top + 74, 16, 16); image(g, "up", left + 228, top + 74, 16, 16);
        image(g, "speed", left + 12, top + 117, 16, 16);
        g.drawString(font, "-128", left + 32, top + 92, 0xB8AE98, false); g.drawCenteredString(font, "0", width / 2, top + 92, 0xE7D4AE);
        g.drawString(font, "+128", left + 224 - font.width("+128"), top + 92, 0xB8AE98, false);
        g.drawString(font, "0.25", left + 32, top + 135, 0xB8AE98, false); g.drawString(font, "8", left + 224 - font.width("8"), top + 135, 0xB8AE98, false);
        for (var widget : renderables) widget.render(g, x, y, partial);
    }
    @Override public boolean isPauseScreen() { return false; }
    private static final class PixelSlider extends AbstractSliderButton {
        private final double min, max, step; private final boolean signed;
        private final DoubleConsumer setter; private final DoubleFunction<Component> label;
        PixelSlider(int x, int y, double initial, double min, double max, double step, boolean signed, DoubleConsumer setter, DoubleFunction<Component> label) {
            super(x, y, 192, 16, Component.empty(), Math.clamp((initial - min) / (max - min), 0, 1));
            this.min = min; this.max = max; this.step = step; this.signed = signed; this.setter = setter; this.label = label; updateMessage();
        }
        private double number() { return Math.clamp(Math.round((min + value * (max - min)) / step) * step, min, max); }
        private void setNumber(double number) { value = (Math.clamp(Math.round(number / step) * step, min, max) - min) / (max - min); applyValue(); updateMessage(); }
        private void setFromMouse(double mouseX) {
            double fraction = Math.clamp((mouseX - getX() - 6) / (width - 12), 0, 1);
            setNumber(signed && Math.abs(mouseX - getX() - width / 2d) <= 2 ? 0 : min + fraction * (max - min));
        }
        @Override public void onClick(double mouseX, double mouseY) { setFromMouse(mouseX); }
        @Override protected void onDrag(double mouseX, double mouseY, double dragX, double dragY) { setFromMouse(mouseX); }
        @Override public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
            if (keyCode == GLFW.GLFW_KEY_LEFT || keyCode == GLFW.GLFW_KEY_RIGHT) { setNumber(number() + (keyCode == GLFW.GLFW_KEY_LEFT ? -step : step)); return true; }
            if (keyCode == GLFW.GLFW_KEY_HOME || keyCode == GLFW.GLFW_KEY_END) { setNumber(keyCode == GLFW.GLFW_KEY_HOME ? min : max); return true; }
            return super.keyPressed(keyCode, scanCode, modifiers);
        }
        @Override protected void updateMessage() { setMessage(label.apply(number())); }
        @Override protected void applyValue() { setter.accept(number()); }
        @Override public void renderWidget(GuiGraphics g, int x, int y, float partial) {
            image(g, "signed_track", getX(), getY() + 2, 192, 12);
            if (signed) image(g, "zero_marker", getX() + 94, getY(), 5, 16);
            int thumb = getX() + (int) Math.round(value * (width - 12)); image(g, "slider_thumb", thumb, getY(), 12, 16);
            if (isHoveredOrFocused()) g.fill(thumb + 3, getY() + 2, thumb + 9, getY() + 3, 0xFFFFE7B0);
            g.drawCenteredString(Minecraft.getInstance().font, getMessage(), getX() + width / 2, getY() - 14, 0xE7D4AE);
        }
    }
}
