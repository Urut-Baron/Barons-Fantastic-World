package com.baronwu.fantasticworld;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;

/**
 * alpha.107 把可编辑的英文名列表编译为每个群系的只读表。仅在生成池加载时解析。
 * 显式新增的物种自带概率，未列出的原生物种使用 otherPercent。解析不依赖 Cobblemon 类。
 */
record CobblemonSpeciesRules(int other, Map<String, Integer> rates, Set<String> land, Set<String> water) {
    static final int FULL = 100;
    // 总体、群系、全局物种、群系内物种各一次百分比，保留最小的非零组合。
    static final int SCALE = FULL * FULL * FULL * FULL;

    static String key(String raw) {
        if (raw == null) return "";
        String name = raw.strip().toLowerCase(Locale.ROOT);
        if (name.startsWith("cobblemon:")) name = name.substring("cobblemon:".length());
        return Normalizer.normalize(name.replace("♀", "f").replace("♂", "m"), Normalizer.Form.NFD)
                .replaceAll("[\\p{M} ._’'\\-]", "");
    }

    static Map<String, Integer> parse(List<? extends String> list, Set<String> available, Consumer<String> warn) {
        Map<String, Integer> result = new HashMap<>();
        for (String row : list) {
            int split = row.indexOf('=');
            String id = key(split == -1 ? row : row.substring(0, split));
            if (id.isEmpty() || !available.contains(id)) {
                warn.accept("没有已实现的物种，已忽略 " + row);
                continue;
            }
            int value;
            try {
                value = split == -1 ? FULL : Integer.parseInt(row.substring(split + 1).strip());
            } catch (NumberFormatException invalid) {
                warn.accept("概率须为整数，已忽略 " + row);
                continue;
            }
            if (value < 0 || value > FULL) {
                warn.accept("概率范围为 0 到 100，已忽略 " + row);
                continue;
            }
            if (result.put(id, value) != null) warn.accept("同一物种重复，采用最后一项 " + row);
        }
        return Map.copyOf(result);
    }

    static CobblemonSpeciesRules of(int other, Map<String, Integer> nativeRates,
                                    Map<String, Integer> land, Map<String, Integer> water) {
        var rates = new HashMap<>(nativeRates);
        // 同一种有一个最终放行率。新增项覆盖 rates，同名水中设置最后生效。
        rates.putAll(land);
        rates.putAll(water);
        return new CobblemonSpeciesRules(other, Map.copyOf(rates), Set.copyOf(land.keySet()), Set.copyOf(water.keySet()));
    }

    int percent(String species) {
        return rates.getOrDefault(species, other);
    }

    int threshold(int global, int biome, int allBiomesSpecies, String species) {
        return global * biome * allBiomesSpecies * percent(species);
    }
}
