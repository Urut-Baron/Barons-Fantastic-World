package com.baronwu.cobbleconfig;

import com.google.gson.*;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biomes;
import net.neoforged.fml.ModList;

/**
 * 1.0.0 主页没有世界注册表，首次打开时在后台读取已安装模组的物种与地区形态。
 * 进入单机后合并本次世界实际加载的扩展物种和群系。不会复制模组的美术资源。
 */
final class Catalog {
    private static CompletableFuture<Set<String>> pending;
    static void begin() {
        if (pending == null && CobbleConfig.enabled()) pending = CompletableFuture.supplyAsync(Catalog::bundled);
    }

    static boolean ready() { return pending != null && pending.isDone(); }

    static Set<String> names() {
        var result = new TreeSet<>(CobbleConfig.species);
        if (ready()) result.addAll(pending.getNow(Set.of()));
        return result;
    }

    private static Set<String> bundled() {
        var ids = new HashSet<String>();
        try {
            var file = ModList.get().getModFileById("cobblemon").getFile();
            try (var stream = Files.walk(file.findResource("data", "cobblemon", "species"))) {
                for (var path : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                    try (var reader = Files.newBufferedReader(path)) {
                        var def = JsonParser.parseReader(reader).getAsJsonObject();
                        if (!def.has("implemented") || !def.get("implemented").getAsBoolean()) continue;
                        String id = SpawnRules.species(path.getFileName().toString().replace(".json", ""));
                        ids.add(id);
                        if (!def.has("forms")) continue;
                        for (var entry : def.getAsJsonArray("forms")) {
                            var form = entry.getAsJsonObject();
                            if (!form.has("aspects") || (form.has("battleOnly") && form.get("battleOnly").getAsBoolean())) continue;
                            var aspects = new ArrayList<String>();
                            form.getAsJsonArray("aspects").forEach(a -> aspects.add(a.getAsString()));
                            WildHook.add(ids, id, aspects);
                        }
                    } catch (IOException | RuntimeException ignored) {
                        // 单条扩展格式不兼容时仍可从进入世界后的索引读取。
                    }
                }
            }
        } catch (IOException | RuntimeException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("请进入单机世界以加载完整物种列表", ex);
        }
        return Set.copyOf(ids);
    }

    static String label(String id) {
        int at = id.indexOf('@');
        String base = at < 0 ? id : id.substring(0, at);
        String key = "cobblemon.species." + base + ".name";
        String name = I18n.exists(key) ? I18n.get(key) : base;
        return at < 0 ? name : name + " · " + SpawnRules.FORMS.getOrDefault(id.substring(at + 1), "");
    }

    static Set<String> biomes() {
        var result = new TreeSet<>(CobbleConfig.biomes);
        for (var f : Biomes.class.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != ResourceKey.class) continue;
            try { result.add(((ResourceKey<?>) f.get(null)).location().toString()); }
            catch (IllegalAccessException ignored) { }
        }
        if (ModList.get().isLoaded(DeskScreen.BFW)) {
            for (String id : List.of("ice_crown", "plateau", "greenwater", "fir_gallery", "rift_schist", "aeolian_desert"))
                result.add(DeskScreen.BFW + ":" + id);
        }
        return result;
    }

    static String biomeLabel(String biome) {
        if (biome.equals("*")) return "全部群系";
        String key = "biome." + biome.replace(':', '.');
        if (I18n.exists(key)) return I18n.get(key);
        return switch (biome) {
            case "barons_fantastic_world:ice_crown" -> "冰冠峰脊";
            case "barons_fantastic_world:plateau" -> "高原草甸";
            case "barons_fantastic_world:greenwater" -> "绿水河甸";
            case "barons_fantastic_world:fir_gallery" -> "冷杉廊谷";
            case "barons_fantastic_world:rift_schist" -> "裂谷岩壁";
            case "barons_fantastic_world:aeolian_desert" -> "风蚀沙漠";
            default -> biome;
        };
    }
}
