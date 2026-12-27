package com.vitalink.createsoulsmechanisms.content.lever;

import java.nio.charset.StandardCharsets;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/** Missing fields mean DEFAULT; explicit empty text is durable SILENT, never a fallback. */
public record LeverFeedbackConfig(Kind kind, String text) {
    public enum Kind { DEFAULT, CUSTOM, SILENT }
    public static final int MAX_CODE_POINTS = 128;
    public static final int MAX_UTF8_BYTES = 512;
    public static final LeverFeedbackConfig DEFAULT = new LeverFeedbackConfig(Kind.DEFAULT, "");
    public static final LeverFeedbackConfig SILENT = new LeverFeedbackConfig(Kind.SILENT, "");

    public LeverFeedbackConfig {
        if (kind == null || text == null || !validText(text)) throw new IllegalArgumentException("Invalid feedback text");
        if (kind != Kind.CUSTOM && !text.isEmpty()) throw new IllegalArgumentException("Only CUSTOM carries text");
        if (kind == Kind.CUSTOM && blank(text)) { kind = Kind.SILENT; text = ""; }
    }
    public static boolean blank(String value) {
        return value.codePoints().allMatch(c -> Character.isWhitespace(c) || Character.isSpaceChar(c));
    }
    public static boolean validText(String value) {
        if (value == null || value.codePointCount(0, value.length()) > MAX_CODE_POINTS
            || value.getBytes(StandardCharsets.UTF_8).length > MAX_UTF8_BYTES) return false;
        return value.codePoints().noneMatch(c -> Character.isISOControl(c)
            || Character.getType(c) == Character.FORMAT || Character.getType(c) == Character.SURROGATE
            || Character.getType(c) == Character.LINE_SEPARATOR || Character.getType(c) == Character.PARAGRAPH_SEPARATOR);
    }
    public CompoundTag save() {
        var tag = new CompoundTag(); tag.putInt("Kind", kind.ordinal()); tag.putString("Text", text); return tag;
    }
    public static LeverFeedbackConfig load(CompoundTag tag) {
        if (!tag.contains("Kind")) return DEFAULT;
        int index = tag.getInt("Kind");
        if (index < 0 || index >= Kind.values().length) return DEFAULT;
        try { return new LeverFeedbackConfig(Kind.values()[index], tag.getString("Text")); }
        catch (IllegalArgumentException invalid) { return Kind.values()[index] == Kind.SILENT ? SILENT : DEFAULT; }
    }
    public void showAfterPull(ServerPlayer player, long gatesOpened) {
        if (player == null) return;
        if (kind == Kind.CUSTOM) player.displayClientMessage(Component.literal(text), true);
        else if (kind == Kind.DEFAULT && gatesOpened > 0)
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.gates_opened"), true);
    }
}
