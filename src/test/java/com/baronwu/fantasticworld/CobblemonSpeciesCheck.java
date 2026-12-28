package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * alpha.107 检查手写英文名、边界概率、白名单和旧配置默认语义。
 * 不需要安装 Cobblemon。实际物种注册、群系候选与实体生成另用 NeoForge GameTest 验证。
 */
public final class CobblemonSpeciesCheck {
    private static void check(boolean test, String message) {
        if (!test) throw new AssertionError(message);
    }

    public static void main(String[] args) {
        var known = Set.of("mrmime", "nidoranf", "hooh", "farfetchd", "pikachu", "snover", "magikarp");
        var warnings = new ArrayList<String>();
        var nativeRates = CobblemonSpeciesRules.parse(List.of("Mr. Mime = 5", "Nidoran♀=10", "Ho-Oh",
                "Farfetch’d=90", "cobblemon:Snover=25", "PIKACHU=10", "Pikachu=0"), known, warnings::add);
        check(nativeRates.equals(Map.of("mrmime", 5, "nidoranf", 10, "hooh", 100, "farfetchd", 90,
                "snover", 25, "pikachu", 0)) && warnings.size() == 1, "name normalization and last value");
        warnings.clear();
        var invalid = CobblemonSpeciesRules.parse(List.of("snover=-1", "pikachu=101", "snover=1.5",
                "snover=2=5", "unregistered", "", "pikachu="), known, warnings::add);
        check(invalid.isEmpty() && warnings.size() == 7, "ignore malformed items");
        var inherited = CobblemonSpeciesRules.of(100, nativeRates, Map.of(), Map.of());
        check(inherited.threshold(100,100,100,"other") == CobblemonSpeciesRules.SCALE, "defaults");
        check(inherited.threshold(100,100,100,"pikachu") == 0, "disabled");
        check(inherited.threshold(50,40,80,"snover") == 4_000_000, "four percentages");
        check(inherited.threshold(0,100,100,"snover") == 0 && inherited.threshold(100,0,100,"snover") == 0
                && inherited.threshold(100,100,0,"snover") == 0, "global and biome vetoes");
        var only = CobblemonSpeciesRules.of(0, Map.of("snover", 1), Map.of("pikachu", 70), Map.of("magikarp", 45));
        check(only.percent("hooh")==0 && only.percent("snover")==1 && only.percent("pikachu")==70
                && only.percent("magikarp")==45 && only.threshold(1,1,1,"snover")==1, "whitelist and precision");
        check(inherited.percent("pikachu")==0 && inherited.percent("magikarp")==100, "independent biomes");
        for (var h : CobblemonHabitat.values()) {
            var seen = new java.util.HashSet<String>();
            for (String row : h.examples)
                check(row.endsWith("=100") && seen.add(row), "duplicate or non-neutral default in " + h);
            check(!seen.isEmpty(), "no examples " + h);
        }
        System.out.println("Species rates, names, independent lists and 6 biome defaults passed");
    }
}
