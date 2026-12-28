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
 * alpha.107 沿用 alpha.106 的总概率和群系键。NeoForge 为旧文件补上新表，保留用户已有的值。
 * 生成池加载时解析物种列表，实体事件只看已解析的配置，单机与服务器共用同一格式。
 */
final class CobblemonConfig {
    private static final int FULL = CobblemonSpeciesRules.FULL;
    private final ModConfigSpec.IntValue global;
    private final ModConfigSpec.ConfigValue<List<? extends String>> speciesPercent;
    private final EnumMap<CobblemonHabitat, ModConfigSpec.IntValue> local = new EnumMap<>(CobblemonHabitat.class);
    private final EnumMap<CobblemonHabitat, Section> sections = new EnumMap<>(CobblemonHabitat.class);

    private record Section(ModConfigSpec.IntValue other,
                           ModConfigSpec.ConfigValue<List<? extends String>> rates,
                           ModConfigSpec.ConfigValue<List<? extends String>> land,
                           ModConfigSpec.ConfigValue<List<? extends String>> water) {}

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
                    rows(builder.comment("新增水中生成，例如 [\"magikarp=80\"]。"), "addWater", List.of())));
            builder.pop();
        }
        builder.pop();
        container.registerConfig(ModConfig.Type.COMMON, builder.build(), "bfw-cobblemon.toml");
    }

    private static ModConfigSpec.ConfigValue<List<? extends String>> rows(ModConfigSpec.Builder builder,
                                                                          String key, List<String> defaults) {
        return builder.defineListAllowEmpty(key, defaults, () -> "pikachu=100", v -> v instanceof String);
    }

    record Settings(Map<String, Integer> all, Map<CobblemonHabitat, CobblemonSpeciesRules> biomes) {}

    Settings read(Set<String> registry) {
        var parsed = new EnumMap<CobblemonHabitat, CobblemonSpeciesRules>(CobblemonHabitat.class);
        sections.forEach((h, section) -> {
            Consumer<String> warn = msg -> LogUtils.getLogger().warn("bfw-cobblemon.toml [{}] {}", h.id.getPath(), msg);
            parsed.put(h, CobblemonSpeciesRules.of(section.other.getAsInt(),
                    CobblemonSpeciesRules.parse(section.rates.get(), registry, warn),
                    CobblemonSpeciesRules.parse(section.land.get(), registry, warn),
                    CobblemonSpeciesRules.parse(section.water.get(), registry, warn)));
        });
        return new Settings(CobblemonSpeciesRules.parse(speciesPercent.get(), registry,
                msg -> LogUtils.getLogger().warn("bfw-cobblemon.toml [speciesPercent] {}", msg)), Map.copyOf(parsed));
    }

    int threshold(Settings settings, CobblemonHabitat habitat, String species) {
        return settings.biomes().get(habitat).threshold(global.getAsInt(), local.get(habitat).getAsInt(),
                settings.all().getOrDefault(species, FULL), species);
    }
}
