package com.vitalink.createsoulsmechanisms.client.screen.widget;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import com.vitalink.createsoulsmechanisms.client.screen.PixelConfigScreen;
import com.vitalink.createsoulsmechanisms.mechanism.binding.BoundMechanismTarget;
import com.vitalink.createsoulsmechanisms.network.MechanismConfigPayloads.Target;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/** One clipped, keyboard-focusable list; off-screen rows never leave hidden buttons behind. */
public final class BoundElevatorList extends AbstractWidget {
    private static final int ROW = 30;
    private final List<Target> targets;
    private final Map<BoundMechanismTarget.Identity, Integer> commands;
    private final Consumer<Boolean> changed;
    private int scroll, selected;
    private boolean editable;
    private String hoverTip = "";
    public BoundElevatorList(int x, int y, int width, int height, List<Target> targets,
                            Map<BoundMechanismTarget.Identity, Integer> commands, Consumer<Boolean> changed) {
        super(x, y, width, height, PixelConfigScreen.text("config.bound_elevators"));
        this.targets = List.copyOf(targets); this.commands = commands; this.changed = changed;
    }
    public void setEditable(boolean editable) { this.editable = editable; }
    private BoundMechanismTarget.Identity identity(Target target) { return new BoundMechanismTarget.Identity(target.id(), target.dimension()); }
    private void choose(int index, int command) {
        if (!editable || index < 0 || index >= targets.size()) return;
        var target = targets.get(index);
        if (target.kind() != 2 || !target.loaded() || !target.valid()) return;
        commands.put(identity(target), command); selected = index; changed.accept(true);
    }
    @Override protected void renderWidget(GuiGraphics g, int mouseX, int mouseY, float partial) {
        var font = Minecraft.getInstance().font;
        String nextTip = "";
        g.fill(getX(), getY(), getX() + width, getY() + height, 0xFF202421);
        g.enableScissor(getX(), getY(), getX() + width, getY() + height);
        for (int i = 0; i < targets.size(); i++) {
            int y = getY() + i * ROW - scroll;
            if (y + ROW <= getY() || y >= getY() + height) continue;
            var target = targets.get(i); int command = commands.get(identity(target));
            if (isFocused() && i == selected) g.fill(getX() + 1, y, getX() + width - 4, y + ROW - 1, 0xFF383B31);
            Component label = PixelConfigScreen.text(target.kind() == 2 ? "config.elevator_number" : "config.unknown_number", i + 1);
            String position = target.position().getX() + ", " + target.position().getY() + ", " + target.position().getZ();
            g.drawString(font, font.plainSubstrByWidth(label.getString() + " · " + position, width - 84), getX() + 4, y + 2, 0xE7D4AE, false);
            Component detail = !target.valid() ? PixelConfigScreen.text("config.target.invalid") : !target.loaded()
                ? PixelConfigScreen.text("config.target.unloaded") : command == 0 ? PixelConfigScreen.text("config.target.legacy")
                : PixelConfigScreen.text("config.target.state." + target.state().toLowerCase(java.util.Locale.ROOT));
            g.drawString(font, font.plainSubstrByWidth(detail.getString(), width - 84), getX() + 4, y + 15, 0xB8AE98, false);
            if (isMouseOver(mouseX, mouseY) && mouseY >= y && mouseY < y + ROW)
                nextTip = label.getString() + " · " + position + "\n" + target.dimension() + "\n" + detail.getString();
            for (int direction = 1; direction <= 2; direction++) {
                int bx = getX() + width - 78 + (direction - 1) * 36;
                boolean enabled = editable && target.kind() == 2 && target.loaded() && target.valid();
                g.fill(bx, y + 4, bx + 32, y + 25, command == direction ? 0xFF796336 : enabled ? 0xFF484A40 : 0xFF30332F);
                PixelConfigScreen.image(g, direction == 1 ? "up" : "down", bx + 8, y + 6, 16, 16);
                if (isMouseOver(mouseX, mouseY) && mouseX >= bx && mouseX < bx + 32 && mouseY >= y + 4 && mouseY < y + 25)
                    nextTip += "\n" + PixelConfigScreen.text(direction == 1 ? "config.command.upper" : "config.command.lower").getString();
            }
        }
        g.disableScissor();
        if (!nextTip.equals(hoverTip)) {
            hoverTip = nextTip; setTooltip(nextTip.isEmpty() ? null : Tooltip.create(Component.literal(nextTip)));
        }
        if (targets.size() * ROW > height) {
            int thumb = Math.max(10, height * height / (targets.size() * ROW));
            int y = getY() + (height - thumb) * scroll / (targets.size() * ROW - height);
            g.fill(getX() + width - 3, y, getX() + width, y + thumb, 0xFFB99C62);
        }
    }
    @Override public void onClick(double mouseX, double mouseY) {
        int index = (int) (mouseY - getY() + scroll) / ROW;
        if (index >= targets.size()) return;
        selected = index;
        if (mouseX >= getX() + width - 78 && mouseX < getX() + width - 46) choose(index, 1);
        else if (mouseX >= getX() + width - 42 && mouseX < getX() + width - 10) choose(index, 2);
    }
    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (!isMouseOver(x, y)) return false;
        scroll = Math.clamp(scroll - (int) (vertical * ROW), 0, Math.max(0, targets.size() * ROW - height)); return true;
    }
    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (targets.isEmpty()) return false;
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_RIGHT) { choose(selected, key == GLFW.GLFW_KEY_LEFT ? 1 : 2); return true; }
        if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_DOWN) {
            selected = Math.clamp(selected + (key == GLFW.GLFW_KEY_UP ? -1 : 1), 0, targets.size() - 1);
            scroll = Math.clamp(selected * ROW, 0, Math.max(0, targets.size() * ROW - height)); return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }
    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
