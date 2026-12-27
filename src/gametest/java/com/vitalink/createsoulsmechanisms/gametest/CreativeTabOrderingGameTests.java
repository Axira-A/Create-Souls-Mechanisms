package com.vitalink.createsoulsmechanisms.gametest;

import com.simibubi.create.AllCreativeModeTabs;
import com.vitalink.createsoulsmechanisms.CreateSoulsMechanisms;
import com.vitalink.createsoulsmechanisms.registry.CSMCreativeTabs;
import java.util.HashSet;
import java.util.List;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.CreativeModeTabs;
import net.neoforged.neoforge.common.CreativeModeTabRegistry;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(CreateSoulsMechanisms.MOD_ID)
@PrefixGameTestTemplate(false)
public final class CreativeTabOrderingGameTests {
    @GameTest(template = "empty")
    public static void registeredCatalogueFollowsCreateWithoutDisplacingVanilla(GameTestHelper helper) {
        var tabs = CreativeModeTabRegistry.getSortedCreativeModeTabs();
        var vanilla = List.of(CreativeModeTabs.BUILDING_BLOCKS, CreativeModeTabs.COLORED_BLOCKS,
            CreativeModeTabs.NATURAL_BLOCKS, CreativeModeTabs.FUNCTIONAL_BLOCKS, CreativeModeTabs.REDSTONE_BLOCKS,
            CreativeModeTabs.TOOLS_AND_UTILITIES, CreativeModeTabs.COMBAT, CreativeModeTabs.FOOD_AND_DRINKS,
            CreativeModeTabs.INGREDIENTS, CreativeModeTabs.SPAWN_EGGS);
        helper.assertTrue(tabs.size() >= vanilla.size() + 3, "Registered tabs include vanilla, both Create tabs and our catalogue");
        for (int i = 0; i < vanilla.size(); i++)
            helper.assertTrue(tabs.get(i) == BuiltInRegistries.CREATIVE_MODE_TAB.get(vanilla.get(i)), "Vanilla order remains intact at index " + i);
        var expected = new HashSet<>(BuiltInRegistries.CREATIVE_MODE_TAB.stream()
            .filter(tab -> !CreativeModeTabRegistry.getDefaultTabs().contains(tab)).toList());
        helper.assertTrue(tabs.size() == expected.size() && new HashSet<>(tabs).equals(expected), "Native ordering retains every ordinary tab exactly once");
        int base = tabs.indexOf(AllCreativeModeTabs.BASE_CREATIVE_TAB.get());
        int palettes = tabs.indexOf(AllCreativeModeTabs.PALETTES_CREATIVE_TAB.get());
        int catalogue = tabs.indexOf(CSMCreativeTabs.MECHANISMS.get());
        helper.assertTrue(base >= 10 && palettes > base && catalogue > palettes, "The catalogue follows both real Create tabs");
        if (tabs.size() == 13)
            helper.assertTrue(base == 10 && palettes == 11 && catalogue == 12, "The minimal dependency set naturally occupies page two");
        helper.assertTrue(CSMCreativeTabs.orderedItems().size() == 7 && new HashSet<>(CSMCreativeTabs.orderedItems()).size() == 7,
            "All seven production items remain present exactly once");
        helper.succeed();
    }
}
