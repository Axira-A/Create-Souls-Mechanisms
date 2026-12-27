package com.vitalink.createsoulsmechanisms.mechanism.binding;

import java.util.HashMap;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.UUID;
import com.vitalink.createsoulsmechanisms.mechanism.api.MechanismCommand;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

public final class PendingActivationSavedData extends SavedData {
    public record Pending(UUID activationId, @Nullable UUID playerId, MechanismCommand command, String dimension) {
        public Pending(UUID activationId, @Nullable UUID playerId) {
            this(activationId, playerId, MechanismCommand.LEGACY_TOGGLE, "");
        }
    }
    private final Map<UUID, Pending> pending = new HashMap<>();
    private final Map<UUID, LinkedHashMap<UUID, Boolean>> receipts = new HashMap<>();
    public static PendingActivationSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(PendingActivationSavedData::new, PendingActivationSavedData::load), "csm_pending");
    }
    public void enqueue(UUID target, Pending activation) {
        if (seen(target, activation.activationId())) return;
        remember(target, activation.activationId());
        // Each target has one snapshot; a newer directional recall supersedes
        // older intents while legacy toggles retain their historical coalescing.
        if (!pending.containsKey(target) || activation.command().directional()) {
            pending.put(target, activation); setDirty();
        }
    }
    public void restorePending(UUID target, Pending activation) { pending.put(target, activation); setDirty(); }
    public @Nullable Pending peek(UUID target) { return pending.get(target); }
    public boolean seen(UUID target, UUID activation) {
        return receipts.containsKey(target) && receipts.get(target).containsKey(activation);
    }
    public void remember(UUID target, UUID activation) {
        var history = receipts.computeIfAbsent(target, ignored -> new LinkedHashMap<>());
        if (history.putIfAbsent(activation, true) == null) {
            setDirty();
        }
    }
    public void forget(UUID target) { remove(target); if (receipts.remove(target) != null) setDirty(); }
    public @Nullable Pending remove(UUID id) {
        Pending value = pending.remove(id); if (value != null) setDirty(); return value;
    }
    public int size() { return pending.size(); }
    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        pending.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            CompoundTag item = new CompoundTag(); item.putUUID("Target", e.getKey());
            item.putUUID("Activation", e.getValue().activationId());
            if (e.getValue().playerId() != null) item.putUUID("Player", e.getValue().playerId());
            item.putString("Command", e.getValue().command().getSerializedName());
            item.putString("Dimension", e.getValue().dimension());
            list.add(item);
        }); tag.put("Pending", list);
        ListTag history = new ListTag();
        receipts.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(entry -> {
            CompoundTag item = new CompoundTag(); item.putUUID("Target", entry.getKey());
            ListTag ids = new ListTag();
            for (UUID id : entry.getValue().keySet()) { CompoundTag receipt = new CompoundTag(); receipt.putUUID("Id", id); ids.add(receipt); }
            item.put("Ids", ids); history.add(item);
        });
        tag.putInt("Schema", 2); tag.put("Receipts", history); return tag;
    }
    public static PendingActivationSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new PendingActivationSavedData();
        for (Tag raw : tag.getList("Pending", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) raw;
            if (!item.hasUUID("Target") || !item.hasUUID("Activation")) continue;
            try {
                var command = item.contains("Command") ? MechanismCommand.read(item.getString("Command")) : MechanismCommand.LEGACY_TOGGLE;
                result.pending.put(item.getUUID("Target"), new Pending(item.getUUID("Activation"),
                    item.hasUUID("Player") ? item.getUUID("Player") : null, command, item.getString("Dimension")));
            } catch (IllegalArgumentException invalid) {
                // Invalid commands are consumed, never converted to a different action.
                continue;
            }
        }
        for (Tag raw : tag.getList("Receipts", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag)raw;
            if (!item.hasUUID("Target")) continue;
            for (Tag id : item.getList("Ids", Tag.TAG_COMPOUND)) {
                var receipt = (CompoundTag)id;
                if (receipt.hasUUID("Id")) result.remember(item.getUUID("Target"), receipt.getUUID("Id"));
            }
        }
        result.pending.forEach((target, activation) -> result.remember(target, activation.activationId()));
        result.setDirty(false); return result;
    }
}
