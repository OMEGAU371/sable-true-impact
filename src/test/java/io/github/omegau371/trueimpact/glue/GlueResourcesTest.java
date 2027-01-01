package io.github.omegau371.trueimpact.glue;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class GlueResourcesTest {
    private static final String ASSETS = "/assets/true_impact/";

    @Test void tubesUseTheFourOriginalInventorySprites() throws IOException {
        for (var id : List.of("empty_glue_tube", "construction_glue", "advanced_construction_glue", "creative_construction_glue")) {
            var model = json(ASSETS + "models/item/" + id + ".json");
            assertEquals("true_impact:item/" + id, model.getAsJsonObject("textures").get("layer0").getAsString());
            var sprite = png("item/" + id);
            assertEquals(16, sprite.getWidth());
            assertEquals(16, sprite.getHeight());
            assertTrue(sprite.getColorModel().hasAlpha(), id);
            localized("item.true_impact." + id);
            localized("item.true_impact." + id + ".tooltip");
        }
        localized("tooltip.true_impact.glue.preview");
    }

    @Test void resinSurfacesAndFlowsAreInTheBlockAtlasAndAnimateInSync() throws IOException {
        var atlas = new HashSet<String>();
        for (var source : json("/assets/minecraft/atlases/blocks.json").getAsJsonArray("sources")) {
            var entry = source.getAsJsonObject();
            if (entry.has("resource")) atlas.add(entry.get("resource").getAsString());
        }
        for (var id : List.of("structural_resin", "toughened_resin")) {
            var variant = json(ASSETS + "blockstates/" + id + ".json").getAsJsonObject("variants").getAsJsonObject("");
            assertEquals("true_impact:block/" + id, variant.get("model").getAsString());
            var textures = json(ASSETS + "models/block/" + id + ".json").getAsJsonObject("textures");
            assertEquals("true_impact:fluid/" + id + "_still", textures.get("particle").getAsString());
            localized("fluid.true_impact." + id);
            localized("block.true_impact." + id);
            for (var suffix : List.of("_still", "_flow")) {
                String path = "fluid/" + id + suffix;
                assertTrue(atlas.contains("true_impact:" + path), path);
                var sprite = png(path);
                int size = suffix.equals("_flow") ? 32 : 16;
                assertEquals(size, sprite.getWidth(), path);
                assertEquals(96 * size, sprite.getHeight(), path);
                var animation = json(ASSETS + "textures/" + path + ".png.mcmeta").getAsJsonObject("animation");
                assertEquals(2, animation.get("frametime").getAsInt());
                for (int y = 0; y < sprite.getHeight(); y++) {
                    for (int x = 0; x < size; x++) {
                        int pixel = sprite.getRGB(x, y);
                        assertEquals(255, pixel >>> 24, path);
                        // A moving fluid samples a rotated 16x16 patch of each 32x32 frame.
                        if (size == 32) assertEquals(sprite.getRGB(x % 16, y - y % 32 + y % 16), pixel, path);
                    }
                }
            }
        }
    }

    private static void localized(String key) throws IOException {
        for (var lang : List.of("zh_cn", "en_us")) {
            var text = json(ASSETS + "lang/" + lang + ".json").get(key);
            assertNotNull(text, key);
            assertFalse(text.getAsString().isBlank(), key);
        }
    }

    private static BufferedImage png(String path) throws IOException {
        try (var in = GlueResourcesTest.class.getResourceAsStream(ASSETS + "textures/" + path + ".png")) {
            assertNotNull(in, path);
            return ImageIO.read(in);
        }
    }

    private static JsonObject json(String path) throws IOException {
        try (var in = GlueResourcesTest.class.getResourceAsStream(path)) {
            assertNotNull(in, path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
