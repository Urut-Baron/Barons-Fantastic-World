package com.baronwu.cobbleconfig;

import com.google.gson.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 1.0.0 从 spawn-rules.json 构建只读表，配置页与生成事件共用解析。
 * 优先选当前群系，再查全局。同一范围内形态覆盖整种，不将两条概率重复相乘。
 */
record SpawnRules(Map<String, Map<String, Double>> table) {
    static final SpawnRules EMPTY = new SpawnRules(Map.of());
    private static final Pattern BIOME = Pattern.compile("[a-z0-9_.-]+:[a-z0-9_./-]+");
    private static final Pattern SIMPLE = Pattern.compile("[a-z0-9]+");
    private static final Pattern MARKS = Pattern.compile("[\\p{M} ._’'\\-]");
    static final Map<String, String> FORMS = Map.of(
            "normal", "普通", "alola", "阿罗拉", "galar", "伽勒尔", "hisui", "洗翠",
            "paldea", "帕底亚", "combat", "帕底亚·斗战种", "blaze", "帕底亚·火炽种", "aqua", "帕底亚·水澜种");

    static String species(String id) {
        if (SIMPLE.matcher(id).matches()) return id;
        String name = id.strip().toLowerCase(Locale.ROOT).replaceFirst("^cobblemon:", "");
        return MARKS.matcher(Normalizer.normalize(name.replace("♀", "f").replace("♂", "m"),
                Normalizer.Form.NFD)).replaceAll("");
    }

    static String form(String id, Collection<String> aspects) {
        if (aspects.contains("alolan")) return "alola";
        if (aspects.contains("galarian")) return "galar";
        if (aspects.contains("hisuian")) return "hisui";
        if (!aspects.contains("paldean")) return "normal";
        if (!id.equals("tauros")) return "paldea";
        if (aspects.contains("aqua-breed")) return "aqua";
        if (aspects.contains("blaze-breed")) return "blaze";
        return "combat";
    }

    static boolean scope(String biome) {
        return biome.equals("*") || BIOME.matcher(biome).matches();
    }

    static SpawnRules compile(JsonObject json) {
        var table = new HashMap<String, Map<String, Double>>();
        var raw = json.getAsJsonObject("rules");
        for (var group : raw.entrySet()) {
            if (!scope(group.getKey()) || !group.getValue().isJsonObject())
                throw new IllegalArgumentException("请填写完整群系 ID 或 *");
            var entries = new HashMap<String, Double>();
            for (var row : group.getValue().getAsJsonObject().entrySet()) {
                String id = row.getKey();
                int at = id.indexOf('@');
                if (!SIMPLE.matcher(at < 0 ? id : id.substring(0, at)).matches()
                        || (at >= 0 && !FORMS.containsKey(id.substring(at + 1))))
                    throw new IllegalArgumentException("请检查英文物种 ID 和地区后缀");
                var rate = row.getValue();
                if (!rate.isJsonPrimitive() || !rate.getAsJsonPrimitive().isNumber()
                        || !(rate.getAsDouble() >= 0 && rate.getAsDouble() <= 100))
                    throw new IllegalArgumentException("放行率应在 0 到 100 之间");
                entries.put(id, rate.getAsDouble());
            }
            if (!entries.isEmpty()) table.put(group.getKey(), Map.copyOf(entries));
        }
        return new SpawnRules(Map.copyOf(table));
    }

    double rate(String biome, String species, String form) {
        String specific = species + "@" + form;
        var here = table.get(biome);
        if (here != null) {
            Double rate = here.getOrDefault(specific, here.get(species));
            if (rate != null) return rate;
        }
        var world = table.get("*");
        return world == null ? 100 : world.getOrDefault(specific, world.getOrDefault(species, 100.0));
    }
}
