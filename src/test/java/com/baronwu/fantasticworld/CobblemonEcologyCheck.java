package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * alpha.108 无需安装方块宝可梦的回归检查。核对形态优先级、环境边界、配置往返和旧白名单。
 * 实体、生成动作与图形界面另在隔离的 NeoForge 服务端和客户端验证。
 */
public final class CobblemonEcologyCheck {
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
    }

    public static void main(String[] args) {
        var ids = new HashSet<>(Set.of("vulpix", "tauros", "pikachu"));
        CobblemonForms.register(ids, "vulpix", List.of("alolan"));
        CobblemonForms.register(ids, "pikachu", List.of("region-bias-alola"));
        for (String breed : List.of("aqua", "blaze", "combat")) {
            var traits = List.of("paldean", breed + "-breed");
            CobblemonForms.register(ids, "tauros", traits);
            var id = CobblemonForms.variant("tauros", traits);
            check(id.equals("tauros@" + breed) && CobblemonForms.properties(id).endsWith("=" + breed), "breed");
        }
        check(ids.contains("vulpix@normal") && !ids.contains("pikachu@alola"), "ordinary versus evolution");
        var fox = CobblemonRule.parse("Vulpix@Alola mode=land weight=4.5 rate=80 level=5..30 y=-20..1431 "
                + "weather=snow time=night shiny=0.125 alpha=1", ids);
        check(fox.equals(CobblemonRule.parse(fox.encode(), ids)), "rule round trip");
        check(fox.matches(-20, 12000, CobblemonRule.Weather.SNOW, false)
                && fox.matches(1431, -1, CobblemonRule.Weather.SNOW, true)
                && !fox.matches(1432, 17000, CobblemonRule.Weather.SNOW, true)
                && !fox.matches(900, 11999, CobblemonRule.Weather.SNOW, false)
                && !fox.matches(900, 12000, CobblemonRule.Weather.RAIN, false), "weather and boundaries");
        check(CobblemonRule.Time.DAWN.matches(23999) && CobblemonRule.Time.DAWN.matches(0)
                && !CobblemonRule.Time.DAY.matches(13000) && CobblemonRule.Time.DUSK.matches(12000), "day wrap");
        check(!CobblemonRule.roll(0) && CobblemonRule.roll(100), "special trait boundaries");
        var warnings = new ArrayList<String>();
        var invalid = List.of("vulpix@galar", "vulpix rate=101", "vulpix alpha=NaN", "vulpix level=1..0",
                "vulpix shiny=-1", "vulpix time=aaaa", "vulpix weight=0", "vulpix y=20..10",
                "vulpix mode=water mode=land", "vulpix misspelled=true");
        check(CobblemonSpeciesRules.rules(invalid, ids, warnings::add).isEmpty() && warnings.size() == invalid.size(), "invalid rules");

        var regional = Map.of(fox.id(), fox);
        var legacy = CobblemonSpeciesRules.of(100, Map.of("vulpix",100), Map.of(), Map.of());
        var defaults = legacy.advanced(regional, Map.of());
        check(defaults.percent("vulpix@alola") == 80 && defaults.percent("vulpix@normal") == 100, "legacy defaults");
        var blocked = CobblemonSpeciesRules.of(100, Map.of("vulpix",0), Map.of(), Map.of());
        check(blocked.advanced(regional, Map.of()).percent("vulpix@alola") == 0, "legacy veto");
        var only = CobblemonSpeciesRules.of(0, Map.of(), Map.of("pikachu",100), Map.of());
        check(only.advanced(regional, Map.of()).custom().isEmpty(), "no automatic extras on whitelist");
        var manual = only.advanced(Map.of(), regional);
        check(manual.percent("vulpix@normal") == 0 && manual.percent("vulpix@alola") == 80, "explicit whitelist");
        check(manual.threshold(100, 50, 25, fox.id()) == 10000000, "stacked rates");
        int count = 0;
        for (var habitat : CobblemonHabitat.values()) {
            var seen = new HashSet<String>();
            for (String row : habitat.regional()) {
                String id = row.split(" ")[0];
                check(!CobblemonForms.label(id).isEmpty() && seen.add(id), "regional preset");
                var rule = CobblemonRule.parse(row, Set.of(id));
                check(rule.shiny() < 0 && rule.alpha() < 0 && rule.weight() > 0, "preserve special traits");
                count++;
            }
        }
        check(count == 20, "six biomes and twenty additions");
        System.out.println("Cobblemon ecology rules passed, regional presets=" + count);
    }
}
