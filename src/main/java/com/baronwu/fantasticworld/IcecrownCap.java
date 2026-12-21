package com.baronwu.fantasticworld;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.*;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import net.neoforged.neoforge.common.world.BiomeModifier;
import net.neoforged.neoforge.common.world.ModifiableBiomeInfo;

public final class IcecrownCap extends Feature<NoneFeatureConfiguration> {
    private static ResourceKey<NormalNoise.NoiseParameters> noise(String name) {
        return ResourceKey.create(Registries.NOISE,ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,name));
    }
    private static final ResourceKey<NormalNoise.NoiseParameters> FOLDS = noise("rock_folds");
    private static final ResourceKey<NormalNoise.NoiseParameters> SCREE = noise("scree");

    IcecrownCap() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var rift = AtlasSettings.active.rift();
        var world = context.level();
        if (rift == null || world.getLevel().dimension() != Level.OVERWORLD
                || !(context.chunkGenerator() instanceof NoiseBasedChunkGenerator noise) || !noise.stable(NoiseGeneratorSettings.OVERWORLD)) return false;
        int startX = context.origin().getX() & ~15, startZ = context.origin().getZ() & ~15;
        // 与冰冠同在植被前铺水，避免先长出树木、再给树冠留出竖直气穴。
        var planet=AtlasSettings.active.planet();
        // 维护提示：检查低地池塘时同时看地表处理的提前返回条件，避免只在积雪区域执行水体逻辑。
        boolean pond=planet!=null && CliffGarden.prepare(world,planet,startX,startZ);
        double reach = 1450*rift.size()+16;
        if (Math.abs(startX-(double)rift.x())>reach || Math.abs(startZ-(double)rift.z())>reach) return pond;
        var state = world.getLevel().getChunkSource().randomState();
        var folds = state.getOrCreateNoise(FOLDS);
        var scree = state.getOrCreateNoise(SCREE);
        var pos = new BlockPos.MutableBlockPos();
        boolean changed = pond;
        for (int z=startZ; z<startZ+16; z++) for (int x=startX; x<startX+16; x++) {
            double influence = rift.weight(x,z);
            if (influence <= 0) continue;
            int y = world.getHeight(Heightmap.Types.WORLD_SURFACE_WG,x,z)-1;
            if (y < 315+150*(1-influence)) continue;
            // 地表阶段完成后才铺冰盖，避免第三方群系在冰盖上又盖一层草皮。
            // 沿用旧冰冠的五格下伏冰、碎石噪声阈值与裸露冰面；保留矿物等不属于地表的方块。
            boolean bare = folds.getValue(x,0,z)<-.45;
            var ice = scree.getValue(x,0,z)>.38 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            for (int depth=0; depth<=5; depth++) {
                pos.set(x,y-depth,z);
                var block = world.getBlockState(pos);
                if (!(block.is(BlockTags.DIRT) || block.is(BlockTags.BASE_STONE_OVERWORLD) || block.is(Blocks.GRAVEL)
                        || block.is(Blocks.BLACKSTONE) || block.is(Blocks.SNOW_BLOCK) || block.is(Blocks.PACKED_ICE)
                        || block.is(Blocks.BLUE_ICE))) break;
                var desired = depth==0 && !bare ? Blocks.SNOW_BLOCK : ice;
                if (!block.is(desired)) changed |= world.setBlock(pos,desired.defaultBlockState(),2);
            }
        }
        return changed;
    }

    // 未给自身群系标上原版主世界标签的模组也能得到同一片冰冠；范围由地形本身决定。
    public record Modifier(Holder<PlacedFeature> feature, boolean afterSnow) implements BiomeModifier {
        static final MapCodec<Modifier> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                PlacedFeature.CODEC.fieldOf("feature").forGetter(Modifier::feature),
                Codec.BOOL.optionalFieldOf("after_snow", false).forGetter(Modifier::afterSnow)
        ).apply(i, Modifier::new));
        public void modify(Holder<Biome> biome, Phase phase, ModifiableBiomeInfo.BiomeInfo.Builder builder) {
            // 冰冠在植被前铺底，山坡在原版薄雪之后再区分风蚀裸岩和积雪。
            if (phase == Phase.ADD) builder.getGenerationSettings().addFeature(afterSnow
                    ? GenerationStep.Decoration.TOP_LAYER_MODIFICATION : GenerationStep.Decoration.LOCAL_MODIFICATIONS, feature);
        }
        public MapCodec<Modifier> codec() { return CODEC; }
    }
}
