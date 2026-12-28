package com.baronwu.fantasticworld;

import java.util.Arrays;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import net.minecraft.resources.ResourceLocation;

/**
 * alpha.106 六种 BFW 群系与 Cobblemon 生成条件的对应关系。只用于野外宝可梦的筛选。
 * 不写入公共群系标签，避免把果树、进化石矿和其他模组的地物也带进来。
 */
enum CobblemonHabitat {
    PLATEAU("plateau", "高原草甸", "plateau", "highlands", "grassland", "plains", "temperate"),
    RIVER("greenwater", "绿水河甸", "river", "freshwater", "grassland", "plains", "temperate"),
    FOREST("fir_gallery", "冷杉廊谷", "taiga", "forest", "cold"),
    CLIFF("rift_schist", "裂谷岩壁", "mountain", "hills"),
    ICE("ice_crown", "冰冠峰脊", "mountain", "peak", "glacial", "freezing", "snowy", "cold"),
    DESERT("aeolian_desert", "风蚀沙漠", "desert", "badlands", "arid", "sandy");

    final ResourceLocation id;
    final String label;
    private final Set<ResourceLocation> tags;
    private static final Map<ResourceLocation, CobblemonHabitat> BY_ID = Arrays.stream(values())
            .collect(Collectors.toUnmodifiableMap(h -> h.id, Function.identity()));

    CobblemonHabitat(String path, String label, String... habitats) {
        this.id = ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID, path);
        this.label = label;
        this.tags = Arrays.stream(habitats)
                .map(name -> ResourceLocation.fromNamespaceAndPath("cobblemon", "is_" + name))
                .collect(Collectors.toUnmodifiableSet());
    }

    static CobblemonHabitat find(ResourceLocation id) { return BY_ID.get(id); }
    boolean matches(ResourceLocation tag) { return tags.contains(tag); }
}
