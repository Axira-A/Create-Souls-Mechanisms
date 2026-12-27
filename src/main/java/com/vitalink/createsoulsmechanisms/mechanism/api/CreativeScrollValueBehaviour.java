package com.vitalink.createsoulsmechanisms.mechanism.api;

import java.util.function.Consumer;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BehaviourType;
import com.simibubi.create.foundation.blockEntity.behaviour.ValueBoxTransform;
import com.simibubi.create.foundation.blockEntity.behaviour.scrollValue.ScrollValueBehaviour;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Create's value UI, with authority enforced again at its server callback. */
public final class CreativeScrollValueBehaviour extends ScrollValueBehaviour {
    private final BehaviourType<CreativeScrollValueBehaviour> type;
    private final String key;
    private final int id;

    public CreativeScrollValueBehaviour(SmartBlockEntity be, BehaviourType<CreativeScrollValueBehaviour> type,
        String key, int id, int max, double x, Consumer<Integer> callback) {
        super(Component.translatable("create_souls_mechanisms.config." + key), be, new ValueBoxTransform.Sided() {
            @Override protected Vec3 getSouthLocation() { return new Vec3(x, 0.55, 1.005); }
        });
        this.type = type; this.key = key; this.id = id;
        between(0, max); withCallback(callback); requiresWrench();
    }
    // UUID-bearing custom screens own configuration. Keep this behaviour's value/NBT identity,
    // but do not create a legacy TextValueBox or start Create's native hold-to-edit UI.
    @Override public boolean isActive() { return false; }
    @Override public BehaviourType<?> getType() { return type; }
    @Override public int netId() { return id; }
    @Override public boolean mayInteract(Player player) {
        // Create checks this before consuming RightClickBlock for its hold-to-edit UI.
        // Our wrench path must reach the block's immediate, identity-checked session opener.
        return player.isCreative() && !com.vitalink.createsoulsmechanisms.mechanism.config.WrenchInteractions.hasWrench(player);
    }
    @Override public void setValueSettings(Player player, ValueSettings settings, boolean ctrlDown) {
        // Create's native packet/clipboard carries no UUID. The client redirects this UI
        // to the identity-bearing configuration payload; never apply the legacy packet.
        if (player instanceof ServerPlayer serverPlayer && !serverPlayer.hasDisconnected())
            player.displayClientMessage(Component.translatable("create_souls_mechanisms.config.identity_required"), true);
    }
    @Override public void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        tag.putInt("Config_" + key, getValue());
    }
    @Override public void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
        value = Math.clamp(tag.getInt("Config_" + key), 0, max);
    }
    @Override public String getClipboardKey() { return "csm_" + key; }
}
