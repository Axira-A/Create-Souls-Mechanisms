package com.vitalink.createsoulsmechanisms.datagen;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import com.google.gson.JsonParser;
import net.minecraft.data.CachedOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.PackOutput;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Generates recipes, drops, tags and the empty baked shells rendered by ModelPart renderers. */
public final class CSMDataGenerators implements DataProvider {
    private static final String ID = "create_souls_mechanisms";
    private final Path output;
    public CSMDataGenerators(PackOutput output) { this.output = output.getOutputFolder(); }
    public static void gather(GatherDataEvent event) {
        event.getGenerator().addProvider(true, new CSMDataGenerators(event.getGenerator().getPackOutput()));
    }
    @Override public String getName() { return "Souls Mechanisms recipes, drops, tags and render shells"; }
    private CompletableFuture<?> write(CachedOutput cache, String path, String json) {
        return DataProvider.saveStable(cache, JsonParser.parseString(json), output.resolve(path));
    }
    @Override public CompletableFuture<?> run(CachedOutput cache) {
        List<CompletableFuture<?>> jobs = new ArrayList<>();
        String assets = "assets/" + ID + "/";
        String data = "data/" + ID + "/";
        jobs.add(write(cache, assets + "models/block/mechanism.json", "{\"textures\":{\"particle\":\"minecraft:block/stone\"},\"elements\":[]}"));
        for (String block : List.of("soul_lever", "soul_lever_ground", "soul_gate_master", "soul_gate_part", "soul_elevator_plate",
                "church_wood_gate_small", "park_iron_gate_small", "soul_gate_small_part")) {
            jobs.add(write(cache, assets + "blockstates/" + block + ".json", "{\"variants\":{\"\":{\"model\":\"" + ID + ":block/mechanism\"}}}"));
        }
        for (String item : List.of("soul_lever", "soul_lever_ground", "church_wood_gate", "park_iron_gate", "soul_elevator_plate",
                "church_wood_gate_small", "park_iron_gate_small")) {
            jobs.add(write(cache, assets + "models/item/" + item + ".json", "{\"parent\":\"builtin/entity\",\"textures\":{\"particle\":\"minecraft:block/stone\"},\"gui_light\":\"front\"}"));
            String material = switch (item) { case "church_wood_gate", "church_wood_gate_small" -> "minecraft:oak_planks"; case "park_iron_gate", "park_iron_gate_small" -> "minecraft:iron_bars"; case "soul_lever_ground" -> "minecraft:deepslate_bricks"; default -> "minecraft:stone"; };
            String pattern = item.startsWith("soul_lever") ? "[\" S \",\" A \",\"MMM\"]"
                : item.endsWith("_small") ? "[\"MM\",\"MA\"]" : "[\"MMM\",\"MAM\",\"MMM\"]";
            String handle = item.startsWith("soul_lever") ? ",\"S\":{\"item\":\"minecraft:stick\"}" : "";
            jobs.add(write(cache, data + "recipe/" + item + ".json", """
                {"type":"minecraft:crafting_shaped","category":"redstone","pattern":%s,
                "key":{"M":{"item":"%s"},"A":{"item":"create:andesite_alloy"}%s},
                "result":{"id":"%s:%s","count":1}}
                """.formatted(pattern, material, handle, ID, item)));
            if (item.startsWith("soul_lever") || item.equals("soul_elevator_plate"))
                jobs.add(write(cache, data + "loot_table/blocks/" + item + ".json", """
                    {"type":"minecraft:block","pools":[{"rolls":1,"entries":[{"type":"minecraft:item","name":"%s:%s"}],"conditions":[{"condition":"minecraft:survives_explosion"}]}]}
                    """.formatted(ID, item)));
        }
        for (String gate : List.of("soul_gate_master", "soul_gate_part", "church_wood_gate_small", "park_iron_gate_small", "soul_gate_small_part"))
            jobs.add(write(cache, data + "loot_table/blocks/" + gate + ".json", "{\"type\":\"minecraft:block\",\"pools\":[]}"));
        jobs.add(write(cache, "data/minecraft/tags/block/mineable/pickaxe.json", "{\"replace\":false,\"values\":[\""+ID+":soul_lever\",\""+ID+":soul_lever_ground\",\""+ID+":soul_elevator_plate\"]}"));
        jobs.add(write(cache, "data/neoforge/tags/entity_type/teleporting_not_supported.json", "{\"replace\":false,\"values\":[\""+ID+":soul_elevator\"]}"));
        return CompletableFuture.allOf(jobs.toArray(CompletableFuture[]::new));
    }
}
