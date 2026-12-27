package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.RandomPatchConfiguration;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.SimpleStateProvider;
import net.minecraft.world.level.levelgen.placement.BlockPredicateFilter;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.neoforged.neoforge.common.Tags.Biomes;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * alpha.104 从当前世界的干热群系中识别单株草本。树和巨柱只由可选地物标签授权。
 * AeolianGarden 每个有候选点的区块建一次，离开本区块即释放，不能缓存其他世界的注册表。
 */
final class DunePlants {
    private static TagKey<ConfiguredFeature<?,?>> tag(String name) {
        return TagKey.create(Registries.CONFIGURED_FEATURE,ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,name));
    }
    private static final TagKey<ConfiguredFeature<?,?>> TREES=tag("aeolian_canopy"), CACTI=tag("aeolian_saguaro");
    private final Registry<ConfiguredFeature<?,?>> features;
    private List<PlacedFeature> herbs;

    DunePlants(WorldGenLevel world) {
        features=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
    }

    private boolean plant(TagKey<ConfiguredFeature<?,?>> type,FeaturePlaceContext<?> ctx,BlockPos pos,RandomSource rng) {
        var selected=features.getRandomElementOf(type,rng);
        return selected.isPresent() && selected.get().value().place(ctx.level(),ctx.chunkGenerator(),rng,pos);
    }

    boolean canopy(FeaturePlaceContext<?> ctx,BlockPos pos,RandomSource rng) {
        // 即使几个模组都在，也保留至少四分之一的原版伞冠候选。
        return rng.nextInt(4)!=0 && plant(TREES,ctx,pos,rng);
    }

    boolean saguaro(FeaturePlaceContext<?> ctx,BlockPos pos,RandomSource rng) {
        return plant(CACTI,ctx,pos,rng);
    }

    private static List<PlacedFeature> collect(WorldGenLevel world) {
        var candidates=new LinkedHashSet<PlacedFeature>();
        var biomes=world.registryAccess().registryOrThrow(Registries.BIOME);
        int stage=GenerationStep.Decoration.VEGETAL_DECORATION.ordinal();
        for(var group:List.of(Biomes.IS_DESERT,Biomes.IS_BADLANDS,Biomes.IS_SAVANNA)) {
            for(var ref:biomes.getTagOrEmpty(group)) {
                var b=ref.value();
                // 冷沙漠、地下群系以及湿润雨林不会成为沙地的供种区。
                if(b.getBaseTemperature()<.8 || ref.is(Biomes.IS_SNOWY) || ClimateHabitat.underground(ref)
                        || b.hasPrecipitation() && !ref.is(Biomes.IS_DRY_OVERWORLD))continue;
                var steps=b.getGenerationSettings().features();
                if(steps.size()<=stage)continue;
                for(var placed:steps.get(stage)) {
                    var outer=placed.value().feature().value();
                    if(!(outer.config() instanceof RandomPatchConfiguration patch))continue;
                    var inner=patch.feature().value();
                    // 只执行散布器内部的单株及其基质谓词。计数、移动、树、成片群落等均不套用。
                    var one=inner.feature().value();
                    if(one.feature()!=Feature.SIMPLE_BLOCK || !(one.config() instanceof SimpleBlockConfiguration simple)
                            || !(simple.toPlace() instanceof SimpleStateProvider provider)
                            || !inner.placement().stream().allMatch(BlockPredicateFilter.class::isInstance))continue;
                    var state=provider.getState(RandomSource.create(0),BlockPos.ZERO);
                    if(AlpineFeatures.foreign(state) && state.getBlock() instanceof BushBlock
                            && !(state.getBlock() instanceof CropBlock) && !(state.getBlock() instanceof SaplingBlock))
                        candidates.add(inner);
                }
            }
        }
        return new ArrayList<>(candidates);
    }

    boolean herb(FeaturePlaceContext<?> ctx,BlockPos pos,RandomSource rng) {
        if(rng.nextInt(4)==0)return false;
        if(herbs==null)herbs=collect(ctx.level());
        if(herbs.isEmpty())return false;
        int start=rng.nextInt(herbs.size());
        // 同一空位最多试四个本地物种，存活和双格净空由各自地物检查。
        for(int i=0;i<Math.min(4,herbs.size());i++)
            if(herbs.get((start+i)%herbs.size()).place(ctx.level(),ctx.chunkGenerator(),rng,pos))return true;
        return false;
    }
}
