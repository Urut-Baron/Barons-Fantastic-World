package com.baronwu.fantasticworld;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import java.util.List;

/**
 * alpha.82 只在新山组补植、补矿时查询当前世界注册的地物和公共标签。
 * 不缓存某一套整合包的注册表，不依赖模组加载次序。缺少候选时保持原来的树和石材。
 */
final class AlpineFeatures {
    private AlpineFeatures() {}
    // 只选可直接在单个落点种植的小、中型树，避免再次运行群系整片森林的放置器。
    private static final List<ResourceLocation> COLD=trees("biomesoplenty:fir_tree_small",
            "regions_unexplored:tree/pine","regions_unexplored:tree/larch",
            "natures_spirit:small_larch_tree","natures_spirit:fir_tree");
    private static final List<ResourceLocation> MILD=trees("biomesoplenty:aspen_tree",
            "biomesoplenty:yellow_maple_tree","regions_unexplored:tree/maple",
            "natures_spirit:aspen_tree","natures_spirit:yellow_maple_tree");

    private static List<ResourceLocation> trees(String... names) {
        return java.util.Arrays.stream(names).map(ResourceLocation::parse).toList();
    }

    static ConfiguredFeature<?,?> tree(Registry<ConfiguredFeature<?,?>> trees,RandomSource rand,
                                       boolean cold,ConfiguredFeature<?,?> fallback) {
        // 保留约三分之一的原种和林内高树。随机起点后环查，未安装的模组不占落点。
        // 维护提示：这里决定已有落点是否尝试换树种。调林地疏密应查上游落点筛选，增加此概率不会增加树的数量。
        if(rand.nextDouble()>=.67)return fallback;
        var choices=cold?COLD:MILD;
        int start=rand.nextInt(choices.size());
        for(int i=0;i<choices.size();i++) {
            var feature=trees.get(choices.get((i+start)%choices.size()));
            if(feature!=null)return feature;
        }
        return fallback;
    }

    // alpha.84 植物的存活条件由注册它的模组决定。后处理同时保留植株和根部基质。
    static boolean foreign(BlockState state) {
        return !BuiltInRegistries.BLOCK.getKey(state.getBlock()).getNamespace().equals("minecraft");
    }

    private static TagKey<Block> tag(String name) {
        return TagKey.create(Registries.BLOCK,ResourceLocation.fromNamespaceAndPath("c",name));
    }
    private static final TagKey<Block> STONE=tag("ores_in_ground/stone"),DEEP=tag("ores_in_ground/deepslate");
    private static final List<TagKey<Block>> METALS=List.of(tag("ores/zinc"),tag("ores/tin"),
            tag("ores/lead"),tag("ores/silver"),tag("ores/nickel"),tag("ores/aluminum"));

    // 维护提示：这里只为露头选矿种。模组矿石还需匹配矿种和宿主岩标签，不能据此认定其地下矿脉也已生成。
    static Block metal(long seed,int x,int y,int z,boolean dark,Block fallback) {
        // 低频场对整簇选材，不另外造矿点。公共金属标签还需与主世界母岩标签相交。
        if(FaceNoise.field(seed^0x820bL,x,y,z,43,31)<.19)return fallback;
        int start=Math.floorMod((int)(FaceNoise.field(seed^0x820cL,x,y,z,61,42)*9),METALS.size());
        for(int i=0;i<METALS.size();i++) {
            var set=BuiltInRegistries.BLOCK.getTag(METALS.get((i+start)%METALS.size()));
            if(set.isEmpty())continue;
            for(var ore:set.get()) {
                if(ore.is(dark?DEEP:STONE) && !BuiltInRegistries.BLOCK.getKey(ore.value()).getNamespace().equals("minecraft"))
                    return ore.value();
            }
        }
        return fallback;
    }
}
