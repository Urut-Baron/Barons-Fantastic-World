package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.util.valueproviders.UniformInt;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration;
import net.minecraft.world.level.levelgen.feature.featuresize.TwoLayersFeatureSize;
import net.minecraft.world.level.levelgen.feature.foliageplacers.SpruceFoliagePlacer;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.levelgen.feature.trunkplacers.StraightTrunkPlacer;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.72 AlpineSurface 完成岩层与积雪后，在高原、山肩和寒冷林地补植。
 * 读取实际气候与地面，只在高原缓坡补土，林线以上、冰川和弧坡观景口留空。
 */
final class ConiferBelt {
    private ConiferBelt() {}

    // 林内树冠高而窄，间杂原版矮云杉和高干松。沿用原版树木生成器的碰撞、树叶距离和根部检查。
    private static final class Trees {
        static final ConfiguredFeature<TreeConfiguration,?> SPIRE=new ConfiguredFeature<>(Feature.TREE,
                new TreeConfiguration.TreeConfigurationBuilder(BlockStateProvider.simple(Blocks.SPRUCE_LOG),
                        new StraightTrunkPlacer(12,6,4),BlockStateProvider.simple(Blocks.SPRUCE_LEAVES),
                        new SpruceFoliagePlacer(UniformInt.of(2,3),UniformInt.of(0,1),UniformInt.of(3,6)),
                        new TwoLayersFeatureSize(3,0,1)).ignoreVines().build());
    }

    // 温度直接使用气候采样器的结果，其中已有海拔降温。寒带林线较低，过冷与过暖两端均淡出。
    static double suitability(int y,double temperature,double wet,double slope) {
        double cold=fade(temperature,-1.42,-.88)*(1-fade(temperature,-.19,.11));
        double moisture=.41+.59*fade(wet,-.76,.18);
        return cold*moisture*(1-fade(y,665,795))*(1-fade(slope,.48,1.14));
    }

    static double stand(long seed,int x,int z) {
        // 百格级林团中穿插十几格的草地，降低整片高原被林冠封死的概率。
        double bands=Planet.noise(x/136.,z/111.,seed^0x72f1L);
        double edge=Planet.noise((.8*x+.6*z)/33,(.8*z-.6*x)/27,seed^0x72f2L);
        return fade(bands+.46*edge,-.58,.37);
    }

    static double opening(double u,double v) {
        // 高原定位点正对山脊。近景留出林间草甸，较远处再合拢成林带。
        return 1-fade(Math.hypot((u+1035)/88,v/47),.57,1.18);
    }

    private static boolean coldBiome(WorldGenLevel world,BlockPos pos) {
        var biome=world.getBiome(pos);
        return biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.GROVE) || biome.is(Biomes.SNOWY_PLAINS)
                || biome.is(Tags.Biomes.IS_CONIFEROUS_TREE)
                || biome.is(Tags.Biomes.IS_COLD_OVERWORLD) && biome.is(BiomeTags.IS_FOREST);
    }

    // 每个四格气候单元取一列候选，真正种树时再逐列检查土壤、温度和群系。
    static boolean lowland(WorldGenLevel world,int x0,int z0) {
        var p=new BlockPos.MutableBlockPos();
        for(int z=z0+2;z<z0+16;z+=4)for(int x=x0+2;x<x0+16;x+=4) {
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y>=63 && coldBiome(world,p.set(x,y,z)))return true;
        }
        return false;
    }

    private static boolean rock(BlockState b) {
        return b.is(Blocks.STONE)||b.is(Blocks.ANDESITE)||b.is(Blocks.DIORITE)||b.is(Blocks.GRANITE)
                ||b.is(Blocks.BLACKSTONE)||b.is(Blocks.DEEPSLATE)||b.is(Blocks.TUFF)||b.is(Blocks.GRAVEL);
    }

    static boolean grow(FeaturePlaceContext<?> ctx,Planet planet,int x0,int z0,RandomState state,
                        int[] heights,int side) {
        var world=ctx.level();
        var rand=ctx.random();
        var configured=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var site=HangingValleys.at(planet.valleys(),x0+8,z0+8);
        var pos=new BlockPos.MutableBlockPos();
        int margin=(side-16)/2;
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            int k=(z-z0+margin)*side+x-x0+margin;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y<63 || y>=795)continue;
            var base=world.getBlockState(pos.set(x,y,z));
            if(base.is(Blocks.SNOW))base=world.getBlockState(pos.setY(--y));
            boolean soil=base.is(BlockTags.DIRT) || base.is(Blocks.MOSS_BLOCK);
            if(!soil && (y<455 || !rock(base)))continue;
            boolean high=y>=455 && planet.zones().highland(x,y,z)>.70 && planet.zones().fjord(x,z)<.10;
            if(!high && (!soil || !coldBiome(world,pos)))continue;
            var above=world.getBlockState(pos.setY(y+1));
            boolean snow=above.is(Blocks.SNOW) && above.getValue(SnowLayerBlock.LAYERS)==1;
            if(!above.isAir() && !snow && !above.is(Blocks.SHORT_GRASS) && !above.is(Blocks.FERN))continue;
            double slope=SlopeCover.slope(heights,k,side);
            if(slope>=1.14 || Math.abs(heights[k]-y)>2)continue;
            double gap=0;
            if(site!=null) {
                double u=site.along(x,z),v=site.across(x,z);
                if(MountainApron.open(site,u,v))continue;
                gap=opening(u,v);
            }
            var point=new DensityFunction.SinglePointContext(x,y,z);
            double t=state.sampler().temperature().compute(point);
            if(t>=.11 || t<=-1.42)continue;
            double wet=state.sampler().humidity().compute(point);
            double vitality=suitability(y,t,wet,slope);
            double patch=stand(planet.seed(),x,z)*(1-gap);
            double grain=Planet.noise(x/9.,z/11.,planet.seed()^0x72f3L);
            if(!soil) {
                if(vitality<.14 || slope>.82 || grain<-.77 || !rock(world.getBlockState(pos.setY(y-1))))continue;
                changed|=world.setBlock(pos,Blocks.DIRT.defaultBlockState(),2);
                var turf=patch>.60 && grain>.01?Blocks.PODZOL:Blocks.GRASS_BLOCK;
                changed|=world.setBlock(pos.setY(y),turf.defaultBlockState(),2);
            }
            pos.setY(y+1);
            // 空地边缘逐步变疏。让原版树木生成器检查枝叶空间，失败时还原地表。
            double density=high?.060:.028;
            if(rand.nextDouble()<density*vitality*(.055+.945*patch)*(1-gap)) {
                double choice=rand.nextDouble();
                var tree=choice<.53*fade(vitality,.14,.65)?Trees.SPIRE:
                        configured.getOrThrow(choice<.72?TreeFeatures.SPRUCE:TreeFeatures.PINE);
                if(!above.isAir())world.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                if(tree.place(world,ctx.chunkGenerator(),rand,pos.immutable())) {
                    changed=true;
                    continue;
                }
                if(!above.isAir())world.setBlock(pos,above,2);
            }
            if(!above.isAir() || rand.nextDouble()>.37*vitality)continue;
            var plant=grain>.51 && patch>.45 && rand.nextDouble()<.22
                    ?Blocks.SWEET_BERRY_BUSH.defaultBlockState().setValue(SweetBerryBushBlock.AGE,2)
                    :(patch>.41?Blocks.FERN:Blocks.SHORT_GRASS).defaultBlockState();
            if(plant.canSurvive(world,pos))changed|=world.setBlock(pos,plant,2);
        }
        return changed;
    }
}
