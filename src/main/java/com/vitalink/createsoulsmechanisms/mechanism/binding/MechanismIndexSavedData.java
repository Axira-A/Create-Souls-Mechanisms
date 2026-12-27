package com.vitalink.createsoulsmechanisms.mechanism.binding;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.saveddata.SavedData;
import com.vitalink.createsoulsmechanisms.mechanism.api.SoulMechanismTarget;
import org.jetbrains.annotations.Nullable;

public final class MechanismIndexSavedData extends SavedData {
    public record Entry(String dimension, BlockPos position, @Nullable UUID entityId) {}
    private final Map<UUID, Entry> entries = new HashMap<>();

    public static MechanismIndexSavedData get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(
            new Factory<>(MechanismIndexSavedData::new, MechanismIndexSavedData::load), "csm_mechanisms");
    }

    public void registerStatic(ServerLevel level, UUID id, BlockPos pos) {
        put(id, new Entry(level.dimension().location().toString(), pos.immutable(), null));
    }

    public void registerDynamic(ServerLevel level, UUID id, Entity entity) {
        put(id, new Entry(level.dimension().location().toString(), entity.blockPosition(), entity.getUUID()));
    }

    private void put(UUID id, Entry entry) {
        if (!entry.equals(entries.put(id, entry))) setDirty();
    }

    public void invalidate(UUID id) { if (entries.remove(id) != null) setDirty(); }
    public boolean contains(UUID id) { return entries.containsKey(id); }
    public @Nullable Entry entry(UUID id) { return entries.get(id); }

    public @Nullable SoulMechanismTarget resolve(ServerLevel source, UUID id) {
        Entry entry = entries.get(id);
        if (entry == null) return null;
        ResourceLocation location = ResourceLocation.tryParse(entry.dimension());
        if (location == null) { invalidate(id); return null; }
        ServerLevel level = source.getServer().getLevel(ResourceKey.create(Registries.DIMENSION, location));
        if (level == null) return null;
        Object candidate;
        if (entry.entityId() != null) {
            candidate = level.getEntity(entry.entityId());
            if (candidate == null) return null;
        } else {
            if (!level.hasChunkAt(entry.position())) return null;
            candidate = level.getBlockEntity(entry.position());
        }
        if (candidate instanceof SoulMechanismTarget target && target.mechanismId().equals(id)) return target;
        invalidate(id);
        PendingActivationSavedData.get(source).remove(id);
        return null;
    }

    @Override public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag list = new ListTag();
        entries.entrySet().stream().sorted(Map.Entry.comparingByKey()).forEach(e -> {
            CompoundTag item = new CompoundTag();
            item.putUUID("Id", e.getKey()); item.putString("Dimension", e.getValue().dimension());
            item.putLong("Pos", e.getValue().position().asLong());
            if (e.getValue().entityId() != null) item.putUUID("Entity", e.getValue().entityId());
            list.add(item);
        });
        tag.put("Entries", list); return tag;
    }

    public static MechanismIndexSavedData load(CompoundTag tag, HolderLookup.Provider registries) {
        var result = new MechanismIndexSavedData();
        for (Tag raw : tag.getList("Entries", Tag.TAG_COMPOUND)) {
            CompoundTag item = (CompoundTag) raw;
            if (item.hasUUID("Id")) result.entries.put(item.getUUID("Id"), new Entry(item.getString("Dimension"),
                BlockPos.of(item.getLong("Pos")), item.hasUUID("Entity") ? item.getUUID("Entity") : null));
        }
        return result;
    }
}
