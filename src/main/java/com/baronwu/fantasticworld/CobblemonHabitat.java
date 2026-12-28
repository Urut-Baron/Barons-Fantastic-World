package com.baronwu.fantasticworld;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

/**
 * alpha.107 BFW 群系对应的原版参考环境，供生成池筛选和配置文件共同读取。
 * 使用具体原版群系的身份和实际标签，避免把所有寒冷环境或所有山地误当成雪山。
 */
enum CobblemonHabitat {
    ICE("ice_crown", "冰冠峰脊", "snover abomasnow snorunt glalie sneasel snom frosmoth delibird cryogonal bergmite avalugg vanillite",
            "snowy_slopes", "frozen_peaks", "jagged_peaks"),
    PLATEAU("plateau", "高原草甸", "wooloo mareep tauros deerling eevee skiddo gogoat",
            "meadow", "plains"),
    RIVER("greenwater", "绿水河甸", "magikarp goldeen psyduck buizel deerling wooloo",
            "river", "plains"),
    FOREST("fir_gallery", "冷杉廊谷", "teddiursa ursaring deerling sneasel snover rockruff",
            "taiga", "old_growth_spruce_taiga"),
    CLIFF("rift_schist", "裂谷岩壁", "geodude onix roggenrola machop rockruff axew",
            "windswept_hills", "stony_peaks"),
    DESERT("aeolian_desert", "风蚀沙漠", "sandshrew sandile cacnea trapinch geodude onix",
            "desert", "badlands");

    final ResourceLocation id;
    final String label;
    final List<String> examples;
    final List<ResourceLocation> references;
    private static final Map<ResourceLocation, CobblemonHabitat> BY_ID = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(h -> h.id, Function.identity()));

    CobblemonHabitat(String path, String label, String examples, String... biomes) {
        this.id = ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID, path);
        this.label = label;
        this.examples = Arrays.stream(examples.split(" ")).map(s -> s + "=100").toList();
        this.references = Arrays.stream(biomes).map(ResourceLocation::withDefaultNamespace).toList();
    }

    static CobblemonHabitat find(ResourceLocation id) { return BY_ID.get(id); }
}
