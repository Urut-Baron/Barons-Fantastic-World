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

    // alpha.108 普通池预设权重以常见幼体 3~5、进化型低于 1 为起点。传说、头目及异色保持原样。
    List<String> regional() {
        return switch (this) {
            case ICE -> List.of(
                    "vulpix@alola mode=land weight=4 level=5..30",
                    "ninetales@alola mode=land weight=0.45 level=25..51",
                    "sandshrew@alola mode=land weight=5 level=5..30",
                    "sandslash@alola mode=land weight=0.6 level=22..48",
                    "darumaka@galar mode=land weight=2 level=10..32");
            case PLATEAU -> List.of(
                    "ponyta@galar mode=land weight=3 level=8..35 time=day",
                    "tauros@combat mode=land weight=2 level=15..40",
                    "farfetchd@galar mode=land weight=2 level=10..32");
            case RIVER -> List.of(
                    "wooper@paldea mode=both weight=4 level=5..20",
                    "slowpoke@galar mode=both weight=2 level=6..30",
                    "tauros@aqua mode=land weight=1 level=15..40");
            case FOREST -> List.of(
                    "zorua@hisui mode=land weight=1 level=8..30 time=night",
                    "zigzagoon@galar mode=land weight=4 level=5..20",
                    "voltorb@hisui mode=land weight=2 level=8..28");
            case CLIFF -> List.of(
                    "geodude@alola mode=land weight=5 level=5..24",
                    "growlithe@hisui mode=land weight=3 level=8..32",
                    "sneasel@hisui mode=land weight=1 level=12..36");
            case DESERT -> List.of(
                    "diglett@alola mode=land weight=4 level=5..25",
                    "meowth@alola mode=land weight=2 level=6..28 time=night",
                    "tauros@blaze mode=land weight=1 level=15..40");
        };
    }

    static CobblemonHabitat find(ResourceLocation id) {
        // alpha.111 深浅湖水沿用原有河流设置，避免给同一个湖建三份生成池。
        if(id.getNamespace().equals(BaronsFantasticWorld.ID)) {
            switch(id.getPath()) {
                case "tarn_deep","tarn","tarn_shore","glacial_lake_deep","glacial_lake","glacial_lake_shore": return RIVER;
            }
        }
        return BY_ID.get(id);
    }
}
