package io.github.omegau371.trueimpact.glue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueRecipesTest {
    private static JsonObject gatedData(String path) throws IOException {
        String resource = "/data/true_impact/" + path + ".json";
        try (var stream = GlueRecipesTest.class.getResourceAsStream(resource)) {
            assertNotNull(stream, resource);
            JsonObject data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var conditions = data.getAsJsonArray("neoforge:conditions");
            assertEquals(1, conditions.size(), path);
            var condition = conditions.get(0).getAsJsonObject();
            assertEquals("neoforge:mod_loaded", condition.get("type").getAsString(), path);
            assertEquals("create", condition.get("modid").getAsString(), path);
            return data;
        }
    }

    @Test void emptyTubesUnlockWithIronPlateAndCraftFourAtATime() throws IOException {
        String id = "crafting/empty_glue_tube";
        var recipe = gatedData("recipe/" + id);
        assertEquals("minecraft:crafting_shaped", recipe.get("type").getAsString());
        assertEquals("PIP", recipe.getAsJsonArray("pattern").getAsString());
        var key = recipe.getAsJsonObject("key");
        assertEquals("minecraft:paper", key.getAsJsonObject("P").get("item").getAsString());
        assertEquals("c:plates/iron", key.getAsJsonObject("I").get("tag").getAsString());
        assertEquals("true_impact:empty_glue_tube", recipe.getAsJsonObject("result").get("id").getAsString());
        assertEquals(4, recipe.getAsJsonObject("result").get("count").getAsInt());
        var book = gatedData("advancement/recipes/misc/" + id);
        assertEquals("true_impact:" + id, book.getAsJsonObject("rewards").getAsJsonArray("recipes").getAsString());
        var unlockedBy = book.getAsJsonObject("criteria").getAsJsonObject("has_plate").getAsJsonObject("conditions");
        assertEquals("#c:plates/iron", unlockedBy.getAsJsonArray("items").get(0).getAsJsonObject().get("items").getAsString());
    }

    // Create represents repeated items as separate ingredients, but fluids as sized ingredients.
    private static JsonObject processing(String operation, String output, Map<String, Integer> expected) throws IOException {
        var recipe = gatedData("recipe/" + operation + "/" + output);
        assertEquals("create:" + operation, recipe.get("type").getAsString());
        if (operation.equals("mixing")) assertEquals("heated", recipe.get("heat_requirement").getAsString());
        var amounts = new HashMap<String, Integer>();
        for (var entry : recipe.getAsJsonArray("ingredients")) {
            var ingredient = entry.getAsJsonObject();
            boolean fluid = ingredient.has("amount");
            boolean tag = ingredient.has("tag");
            if (fluid) assertEquals(tag ? "neoforge:tag" : "neoforge:single", ingredient.get("type").getAsString());
            String id = tag ? "#" + ingredient.get("tag").getAsString() : ingredient.get(fluid ? "fluid" : "item").getAsString();
            amounts.merge(id, fluid ? ingredient.get("amount").getAsInt() : 1, Integer::sum);
        }
        assertEquals(expected, amounts, output);
        var results = recipe.getAsJsonArray("results");
        assertEquals(1, results.size());
        var result = results.get(0).getAsJsonObject();
        assertEquals("true_impact:" + output, result.get("id").getAsString());
        assertFalse(result.has("chance"));
        return result;
    }

    @Test void heatedMixingPreservesVolumeAcrossBothSteps() throws IOException {
        var base = processing("mixing", "structural_resin", Map.of(
            "minecraft:water", 750, "#c:honey", 250, "minecraft:slime_ball", 2,
            "minecraft:bone_meal", 1, "minecraft:blue_dye", 1));
        assertEquals(1000, base.get("amount").getAsInt());
        var toughened = processing("mixing", "toughened_resin", Map.of(
            "true_impact:structural_resin", 500, "#c:plates/copper", 1, "minecraft:string", 2));
        assertEquals(500, toughened.get("amount").getAsInt());
    }

    @Test void spoutUsesOneEmptyTubeAndTheMatchingResin() throws IOException {
        var ordinary = processing("filling", "construction_glue", Map.of(
            "true_impact:empty_glue_tube", 1, "true_impact:structural_resin", 250));
        var toughened = processing("filling", "advanced_construction_glue", Map.of(
            "true_impact:empty_glue_tube", 1, "true_impact:toughened_resin", 500));
        for (var result : new JsonObject[]{ordinary, toughened}) {
            assertFalse(result.has("amount"));
            assertEquals(1, result.has("count") ? result.get("count").getAsInt() : 1);
        }
    }
}
