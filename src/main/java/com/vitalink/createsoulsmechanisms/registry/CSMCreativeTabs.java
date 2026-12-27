package com.vitalink.createsoulsmechanisms.registry;

import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.simibubi.create.AllCreativeModeTabs;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.List;

/** Dedicated catalogue; only production items, in a stable player-facing order. */
public final class CSMCreativeTabs {
    private static final DeferredRegister<CreativeModeTab> REGISTRY =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB, CreateSoulsMechanisms.MOD_ID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> MECHANISMS =
        REGISTRY.register("mechanisms", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.create_souls_mechanisms"))
            // NeoForge places the named tabs before ours, then paginates naturally.
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS, AllCreativeModeTabs.PALETTES_CREATIVE_TAB.getKey())
            .icon(() -> CSMItems.SOUL_LEVER.get().getDefaultInstance())
            .displayItems((parameters, output) -> orderedItems().forEach(output::accept))
            .build());

    public static List<Item> orderedItems() {
        return List.of(CSMItems.SOUL_LEVER.get(), CSMItems.SOUL_LEVER_GROUND.get(), CSMItems.SOUL_ELEVATOR_PLATE.get(),
            CSMItems.CHURCH_WOOD_GATE.get(), CSMItems.PARK_IRON_GATE.get(),
            CSMItems.CHURCH_WOOD_GATE_SMALL.get(), CSMItems.PARK_IRON_GATE_SMALL.get());
    }

    public static void register(IEventBus bus) { REGISTRY.register(bus); }
}
