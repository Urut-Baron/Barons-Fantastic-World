package com.baronwu.fantasticworld;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;

/**
 * alpha.108 标题画面还没有服务器注册表。打开配置时从已安装的模组读取 ID、中文名与地区形态。
 * 上次进世界时记录的扩展物种可供搜索，实际规则仍用本次服务端注册表校验。
 */
record CobblemonCatalog(Map<String, String> labels) {
    Set<String> names() { return labels.keySet(); }

    static CobblemonCatalog load() {
        var file = ModList.get().getModFileById("cobblemon").getFile();
        var ids = new TreeSet<String>();
        try (var stream = Files.walk(file.findResource("data", "cobblemon", "species"))) {
            for (var path : stream.filter(p -> p.toString().endsWith(".json")).toList()) {
                var definition = json(path);
                if (!definition.has("implemented") || !definition.get("implemented").getAsBoolean()) continue;
                String name = CobblemonSpeciesRules.key(path.getFileName().toString().replace(".json", ""));
                ids.add(name);
                if (!definition.has("forms")) continue;
                for (var item : definition.getAsJsonArray("forms")) {
                    var form = item.getAsJsonObject();
                    if (!form.has("aspects") || (form.has("battleOnly") && form.get("battleOnly").getAsBoolean())) continue;
                    var aspects = new ArrayList<String>();
                    form.getAsJsonArray("aspects").forEach(a -> aspects.add(a.getAsString()));
                    CobblemonForms.register(ids, name, aspects);
                }
            }
        } catch (RuntimeException | IOException e) {
            LogUtils.getLogger().warn("无法读取方块宝可梦物种，将使用上次进入世界时的索引", e);
        }
        var index = FMLPaths.CONFIGDIR.get().resolve("bfw-cobblemon-names.txt");
        if (Files.isRegularFile(index)) {
            try {
                for (String line : Files.readAllLines(index)) {
                    String key = line.split(" ", 2)[0];
                    if (key.startsWith("[") && !key.equals("[forms]")) break;
                    if (key.matches("[a-z0-9]+(@[a-z]+)?") && (!key.contains("@") || !CobblemonForms.label(key).isEmpty()))
                        ids.add(key);
                }
            } catch (IOException e) { LogUtils.getLogger().warn("无法读取 BFW 物种索引", e); }
        }
        var labels = new HashMap<String, String>();
        var zh = json(file.findResource("assets", "cobblemon", "lang", "zh_cn.json"));
        for (String id : ids) {
            String base = CobblemonForms.base(id);
            var value = zh.get("cobblemon.species." + base + ".name");
            String name = value == null ? base : value.getAsString();
            String suffix = id.contains("@") ? CobblemonForms.label(id) : ids.contains(id + "@normal") ? "全形态" : "";
            labels.put(id, name + (suffix.isEmpty() ? "" : " · " + suffix));
        }
        return new CobblemonCatalog(Map.copyOf(labels));
    }

    private static JsonObject json(Path path) {
        try (var input = Files.newBufferedReader(path)) {
            return JsonParser.parseReader(input).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            LogUtils.getLogger().warn("跳过无法读取的物种或译名文件 {}", path);
            return new JsonObject();
        }
    }
}
