package com.baronwu.fantasticworld;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;

/**
 * alpha.106 在不装 Cobblemon 的检查进程中核对群系、译名和生态条件。
 * 只读 BFW 资源，验证不同命名空间不会因路径相同而共用生成概率。
 */
public final class CobblemonHabitatCheck {
    public static void main(String[] args) throws IOException {
        Map<String, String> primary = Map.of("plateau", "grassland", "greenwater", "river",
                "fir_gallery", "forest", "rift_schist", "mountain", "ice_crown", "snowy",
                "aeolian_desert", "desert");
        if (primary.size() != CobblemonHabitat.values().length) throw new AssertionError("coverage");
        for (var entry : primary.entrySet()) {
            String path = entry.getKey();
            String tag = "is_" + entry.getValue();
            var habitat = CobblemonHabitat.find(ResourceLocation.parse("barons_fantastic_world:" + path));
            if (habitat == null || !habitat.matches(ResourceLocation.parse("cobblemon:" + tag))
                    || habitat.matches(ResourceLocation.parse("other:" + tag))
                    || habitat.matches(ResourceLocation.parse("cobblemon:is_ocean"))
                    || CobblemonHabitat.find(ResourceLocation.parse("minecraft:" + path)) != null
                    || CobblemonHabitat.find(ResourceLocation.parse("other:" + path)) != null
                    || CobblemonHabitatCheck.class.getResource("/data/barons_fantastic_world/worldgen/biome/"
                            + path + ".json") == null) throw new AssertionError(path);
        }
        for (String lang : List.of("zh_cn", "en_us")) {
            String file = "/assets/barons_fantastic_world/lang/" + lang + ".json";
            try (var in = new InputStreamReader(CobblemonHabitatCheck.class.getResourceAsStream(file),
                    StandardCharsets.UTF_8)) {
                var labels = JsonParser.parseReader(in).getAsJsonObject();
                for (var habitat : CobblemonHabitat.values()) {
                    String key = "biome.barons_fantastic_world." + habitat.id.getPath();
                    String label = labels.get(key).getAsString();
                    if (label.isBlank() || ("zh_cn".equals(lang) && !habitat.label.equals(label)))
                        throw new AssertionError(key);
                }
            }
        }
        System.out.println("Cobblemon habitats and translations passed: " + primary.size());
    }
}
