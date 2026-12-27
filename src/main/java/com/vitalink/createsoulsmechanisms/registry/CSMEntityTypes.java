package com.vitalink.createsoulsmechanisms.registry;

import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.content.elevator.SoulElevatorContraptionEntity;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class CSMEntityTypes {
    private static final DeferredRegister<EntityType<?>> REGISTRY = DeferredRegister.create(Registries.ENTITY_TYPE, CreateSoulsMechanisms.MOD_ID);
    public static final DeferredHolder<EntityType<?>, EntityType<SoulElevatorContraptionEntity>> SOUL_ELEVATOR = REGISTRY.register("soul_elevator", () -> {
        EntityType.Builder<SoulElevatorContraptionEntity> builder = EntityType.Builder.of(SoulElevatorContraptionEntity::new, MobCategory.MISC);
        AbstractContraptionEntity.build(builder);
        return builder.fireImmune().clientTrackingRange(10).updateInterval(3).setShouldReceiveVelocityUpdates(false).build(CreateSoulsMechanisms.MOD_ID + ":soul_elevator");
    });
    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
