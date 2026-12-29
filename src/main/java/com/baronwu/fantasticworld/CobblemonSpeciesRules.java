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
record CobblemonSpeciesRules(int other, Map<String, Integer> rates, Set<String> land, Set<String> water,
                              Map<String, CobblemonRule> custom) {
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
        return new CobblemonSpeciesRules(other, Map.copyOf(rates), Set.copyOf(land.keySet()), Set.copyOf(water.keySet()), Map.of());
    }

    // alpha.108 白名单和已有禁用项不被新默认值覆盖。旧版预填的 100 仍允许补充地区形态。
    CobblemonSpeciesRules advanced(Map<String, CobblemonRule> regional, Map<String, CobblemonRule> manual) {
        var result = new HashMap<String, CobblemonRule>();
        if (other > 0) regional.forEach((id, rule) -> {
            String base = CobblemonForms.base(id);
            if (!rates.containsKey(id) && rates.getOrDefault(base, FULL) == FULL
                    && !land.contains(base) && !water.contains(base) && !manual.containsKey(base)) result.put(id, rule);
        });
        result.putAll(manual);
        return new CobblemonSpeciesRules(other, rates, land, water, Map.copyOf(result));
    }

    CobblemonRule rule(String species) {
        var exact = custom.get(species);
        if (exact != null || rates.containsKey(species)) return exact;
        return custom.get(CobblemonForms.base(species));
    }

    int percent(String species) {
        var selected = rule(species);
        if (selected != null) return selected.percent();
        Integer exact = rates.get(species);
        return exact != null ? exact : rates.getOrDefault(CobblemonForms.base(species), other);
    }

    static Map<String, CobblemonRule> rules(List<? extends String> entries, Set<String> registry, Consumer<String> warn) {
        var result = new HashMap<String, CobblemonRule>();
        for (String row : entries) {
            try {
                var rule = CobblemonRule.parse(row, registry);
                if (result.put(rule.id(), rule) != null) warn.accept("重复设置，保留最后一项 " + row);
            } catch (IllegalArgumentException error) {
                warn.accept(error.getMessage() + "，跳过 " + row);
            }
        }
        return Map.copyOf(result);
    }

    boolean listed(String id) {
        return custom.containsKey(id) || rates.containsKey(id);
    }

    CobblemonRule editorRule(String id) {
        if (custom.containsKey(id)) return custom.get(id);
        var mode = land.contains(id) ? (water.contains(id) ? CobblemonRule.Mode.BOTH : CobblemonRule.Mode.LAND)
                : water.contains(id) ? CobblemonRule.Mode.WATER : CobblemonRule.Mode.KEEP;
        return CobblemonRule.simple(id, mode, listed(id) ? percent(id) : FULL);
    }

    int threshold(int global, int biome, int allBiomesSpecies, String species) {
        return global * biome * allBiomesSpecies * percent(species);
    }
}
