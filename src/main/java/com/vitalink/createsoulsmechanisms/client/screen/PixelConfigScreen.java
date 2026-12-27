package com.vitalink.createsoulsmechanisms.client.screen;

import java.util.function.BooleanSupplier;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shared native-pixel controls and a background path without Minecraft's blur pass. */
public abstract class PixelConfigScreen extends Screen {
    protected int left, top, panelHeight = 256;
    protected PixelConfigScreen(Component title) { super(title); }
    protected final void layoutPanel() {
        panelHeight = Math.min(256, Math.max(224, height - 8));
        left = (width - 320) / 2; top = (height - panelHeight) / 2;
    }
    public static net.minecraft.network.chat.MutableComponent text(String key, Object... args) {
        return Component.translatable("create_souls_mechanisms." + key, args);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) { g.fill(0, 0, width, height, 0x66000000); }
    @Override public void render(GuiGraphics g, int x, int y, float partial) {
        renderBackground(g, x, y, partial);
        if (panelHeight == 256) image(g, "lever_panel", left, top, 320, 256);
        else for (int dy = 0; dy < panelHeight; dy++) {
            int sourceY = dy < 144 ? dy : dy >= panelHeight - 32 ? 256 - (panelHeight - dy) : 144 + (dy - 144) % 80;
            g.blit(texture("lever_panel"), left, top + dy, 0, sourceY, 320, 1, 320, 256);
        }
        drawContent(g, x, y, partial);
        for (var widget : renderables) widget.render(g, x, y, partial);
    }
    protected abstract void drawContent(GuiGraphics graphics, int mouseX, int mouseY, float partialTick);
    protected PixelButton button(int x, int y, int width, Component label, String icon, Button.OnPress action) {
        return addRenderableWidget(new PixelButton(left + x, top + y, width, 20, label, icon, action));
    }
    public static void image(GuiGraphics g, String name, int x, int y, int w, int h) {
        g.blit(texture(name), x, y, 0, 0, w, h, w, h);
    }
    private static ResourceLocation texture(String name) { return CreateSoulsMechanisms.id("textures/gui/" + name + ".png"); }
    public static final class PixelButton extends Button {
        private final String icon;
        private BooleanSupplier selected;
        public PixelButton(int x, int y, int width, int height, Component label, String icon, OnPress action) {
            super(x, y, width, height, label, action, DEFAULT_NARRATION); this.icon = icon;
        }
        public PixelButton selected(BooleanSupplier selected) { this.selected = selected; return this; }
        public PixelButton hint(Component hint) { setTooltip(Tooltip.create(hint)); return this; }
        @Override public void renderWidget(GuiGraphics g, int x, int y, float partial) {
            boolean mode = selected != null;
            String name = mode ? !active ? "mode_tab_disabled" : selected.getAsBoolean() ? "mode_tab_selected"
                : isHoveredOrFocused() ? "mode_tab_hover" : "mode_tab"
                : !active ? "button_disabled" : isHoveredOrFocused() ? "button_hover" : "button";
            int nativeHeight = mode ? 24 : 20;
            // Tile/crop integer texels; do not stretch a 96-pixel button into a narrow control.
            for (int dx = 0; dx < width; dx++) {
                int sourceX = dx < 3 ? dx : dx >= width - 3 ? 96 - (width - dx) : 3 + (dx - 3) % 90;
                g.blit(texture(name), getX() + dx, getY(), sourceX, 0, 1, height, 96, nativeHeight);
            }
            if (icon != null) image(g, icon, getX() + 4, getY() + (height - 16) / 2, 16, 16);
            renderScrollingString(g, Minecraft.getInstance().font, getMessage(), getX() + (icon == null ? 4 : 24),
                getY(), getX() + width - 4, getY() + height, active ? 0xE7D4AE : 0x827A6A);
        }
    }
}
