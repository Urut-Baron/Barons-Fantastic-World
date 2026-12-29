package com.baronwu.fantasticworld;

import com.mojang.logging.LogUtils;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * alpha.108 沿用旧 TOML，新增地区预设与手动规则。菜单和手动编辑使用同一份文件。
 * 生成池加载时解析物种列表，实体事件只看已解析的配置，单机与服务器共用同一格式。
 */
final class CobblemonConfig {
    private static final int FULL = CobblemonSpeciesRules.FULL;
    private final ModConfigSpec.IntValue global;
    private final ModConfigSpec.ConfigValue<List<? extends String>> speciesPercent;
    private final EnumMap<CobblemonHabitat, ModConfigSpec.IntValue> local = new EnumMap<>(CobblemonHabitat.class);
    private final EnumMap<CobblemonHabitat, Section> sections = new EnumMap<>(CobblemonHabitat.class);

    private final ModConfigSpec spec;

    private record Section(ModConfigSpec.IntValue other,
                           ModConfigSpec.ConfigValue<List<? extends String>> rates,
                           ModConfigSpec.ConfigValue<List<? extends String>> land,
                           ModConfigSpec.ConfigValue<List<? extends String>> water,
                           ModConfigSpec.ConfigValue<List<? extends String>> regional,
                           ModConfigSpec.ConfigValue<List<? extends String>> rules) {}

    CobblemonConfig(ModContainer container) {
        var builder = new ModConfigSpec.Builder();
        global = builder.comment("只影响六个 BFW 群系里玩家附近的野生个体。单人改本机，联机改服务端，修改后重启。",
                "百分比 0 到 100，0 禁止，100 全部放行。总值、群系值、全局物种值、群系内物种值相乘。")
                .defineInRange("globalPercent", FULL, 0, FULL);
        speciesPercent = rows(builder.comment("全 BFW 物种设置。例如 [\"pikachu=50\", \"eevee=0\"]，没有写的按 100。"),
                "speciesPercent", List.of());
        builder.push("biomePercent");
        for (var h : CobblemonHabitat.values())
            local.put(h, builder.comment(h.label).defineInRange(h.id.getPath(), FULL, 0, FULL));
        builder.pop();
        builder.comment("英文名见同目录 bfw-cobblemon-names.txt。写法为英文名=整数，只写名字相当于 100。",
                "新增项优先于 rates。相同物种不要重复填写。").push("species");
        for (var h : CobblemonHabitat.values()) {
            builder.comment(h.label + "，参考 " + String.join("、", h.references.stream()
                    .map(id -> id.getPath()).toList())).push(h.id.getPath());
            sections.put(h, new Section(
                    builder.comment("未列出的物种。设为 0 只允许本节列出的物种。")
                            .defineInRange("otherPercent", FULL, 0, FULL),
                    rows(builder.comment("调整原有种类，沿用时段、地面和稀有度。禁用写 0。"), "rates", h.examples),
                    rows(builder.comment("新增地面生成，例如 [\"pikachu=50\", \"eevee\"]。"), "add", List.of()),
                    rows(builder.comment("新增水中生成，例如 [\"magikarp=80\"]。"), "addWater", List.of()),
                    rows(builder.comment("地区补充。otherPercent 为 0 时暂停。清空此列表只保留原生和手动设置。"),
                            "regional", h.regional()),
                    rows(builder.comment("手动规则优先。@normal 只改普通形态，@alola 等改指定形态。裸名沿用全种范围。",
                            "示例 vulpix@alola mode=land rate=80 weight=4 level=5..30 y=500..1600 time=night weather=snow shiny=0.02 alpha=1",
                            "模式 keep/land/water/both/off，时间 any/day/night/dawn/dusk，天气 any/clear/rain/snow/thunder。",
                            "省略 shiny 和 alpha 沿用原判定。保存后重新进入世界，联机以服务器为准。"), "rules", List.of())));
            builder.pop();
        }
        builder.pop();
        spec = builder.build();
        container.registerConfig(ModConfig.Type.COMMON, spec, "bfw-cobblemon.toml");
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> rows(ModConfigSpec.Builder builder,
                                                                          String key, List<String> defaults) {
        return builder.defineListAllowEmpty(key, defaults, () -> "pikachu=100", v -> v instanceof String);
    }

    record Settings(Map<String, Integer> all, Map<CobblemonHabitat, CobblemonSpeciesRules> biomes,
                    int global, Map<CobblemonHabitat, Integer> local) {
        int perSpecies(String key) {
            Integer exact = all.get(key);
            return exact != null ? exact : all.getOrDefault(CobblemonForms.base(key), FULL);
        }
        int threshold(CobblemonHabitat h, String key) {
            return biomes.get(h).threshold(global, local.get(h), perSpecies(key), key);
        }
    }

    Settings read(Set<String> registry) {
        var parsed = new EnumMap<CobblemonHabitat, CobblemonSpeciesRules>(CobblemonHabitat.class);
        var percentages = new EnumMap<CobblemonHabitat, Integer>(CobblemonHabitat.class);
        sections.forEach((h, section) -> {
            Consumer<String> warn = msg -> LogUtils.getLogger().warn("bfw-cobblemon.toml [{}] {}", h.id.getPath(), msg);
            percentages.put(h, local.get(h).getAsInt());
            parsed.put(h, CobblemonSpeciesRules.of(section.other.getAsInt(),
                    CobblemonSpeciesRules.parse(section.rates.get(), registry, warn),
                    CobblemonSpeciesRules.parse(section.land.get(), registry, warn),
                    CobblemonSpeciesRules.parse(section.water.get(), registry, warn)).advanced(
                    CobblemonSpeciesRules.rules(section.regional.get(), registry, warn),
                    CobblemonSpeciesRules.rules(section.rules.get(), registry, warn)));
        });
        return new Settings(CobblemonSpeciesRules.parse(speciesPercent.get(), registry,
                msg -> LogUtils.getLogger().warn("bfw-cobblemon.toml [speciesPercent] {}", msg)), Map.copyOf(parsed),
                global.getAsInt(), Map.copyOf(percentages));
    }

    boolean ready() { return spec.isLoaded(); }

    // 菜单只替换选中 ID 的行，其他群系、未知扩展物种以及旧格式均保留。
    void saveRule(CobblemonHabitat h, String id, CobblemonRule rule, Integer allBiomes) {
        var s = sections.get(h);
        replace(s.rules, id, rule == null ? null : rule.encode(), true);
        if (rule == null) {
            replace(s.rates, id, h.examples.contains(id + "=100") ? id + "=100" : null, false);
            replace(s.land, id, null, false);
            replace(s.water, id, null, false);
        }
        replace(speciesPercent, id, allBiomes == null ? null : id + "=" + allBiomes, false);
        spec.save();
    }

    private static void replace(ModConfigSpec.ConfigValue<List<? extends String>> target, String id,
                                String replacement, boolean advanced) {
        var rows = new java.util.ArrayList<String>(target.get());
        rows.removeIf(row -> CobblemonSpeciesRules.key(row.strip().split(advanced ? "\\s+" : "=", 2)[0]).equals(id));
        if (replacement != null) rows.add(replacement);
        target.set(List.copyOf(rows));
    }

    void saveGroup(CobblemonHabitat h, int overall, int biome, int other) {
        global.set(overall);
        local.get(h).set(biome);
        sections.get(h).other.set(other);
        spec.save();
    }

    void restoreGroup(CobblemonHabitat h) {
        var s = sections.get(h);
        local.get(h).set(FULL);
        s.other.set(FULL);
        s.rates.set(h.examples);
        s.land.set(List.of());
        s.water.set(List.of());
        s.regional.set(h.regional());
        s.rules.set(List.of());
        spec.save();
    }
}
