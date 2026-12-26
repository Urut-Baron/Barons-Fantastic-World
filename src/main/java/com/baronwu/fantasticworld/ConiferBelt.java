package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.neoforged.neoforge.common.Tags;
import net.minecraft.util.RandomSource;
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
        static final ConfiguredFeature<TreeConfiguration,?> SPIRE=spruce(12);
        // alpha.73 只有成片林子里出现少量更高的树冠，林缘保留矮树和原来的草甸。
        static final ConfiguredFeature<TreeConfiguration,?> EMERGENT=spruce(18);

        private static ConfiguredFeature<TreeConfiguration,?> spruce(int height) {
            return new ConfiguredFeature<>(Feature.TREE,
                new TreeConfiguration.TreeConfigurationBuilder(BlockStateProvider.simple(Blocks.SPRUCE_LOG),
                        new StraightTrunkPlacer(height,6,4),BlockStateProvider.simple(Blocks.SPRUCE_LEAVES),
                        new SpruceFoliagePlacer(UniformInt.of(2,3),UniformInt.of(0,1),UniformInt.of(3,6)),
                        new TwoLayersFeatureSize(3,0,1)).ignoreVines().build());
        }
    }

    // 温度直接使用气候采样器的结果，其中已有海拔降温。寒带林线较低，过冷与过暖两端均淡出。
    // 维护提示：这里描述针叶林适生程度。调整林线上限时同时核对雪线与低处混交林的交叠范围。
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

    // 在百格级林带内再留出约一至三个区块宽的林隙，林团中心相应加密。
    static double grove(long seed,int x,int z) {
        double pocket=Planet.noise((.8*x-.6*z)/49,(.6*x+.8*z)/34,seed^0x7303L);
        return fade(pocket,-.36,.30);
    }

    // alpha.74 林团内增加约一半的补植机会，疏林边缘仍明显比林内稀疏。
    static double densityFactor(double grove,boolean bands) {
        return bands ? .13+2.65*grove : .035+1.81*grove;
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
                // alpha.85 不在薄雪草坡或风蚀裸岩上二次铺土。
                if(site.snowBelts() && AlpineClimate.above(planet,site,x,y,z)>=-AlpineClimate.FRINGE)continue;
                double u=site.along(x,z),v=site.across(x,z);
                // alpha.75 弧坡和谷口由 FoothillFlora 负责，不再重复补种第二层云杉。
                if(MountainApron.open(site,u,v) || site.natural() && FoothillFlora.coverage(site,u,v)>0)continue;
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
                // 刚露出的岩裙不能在补植阶段再被铺满草皮。
                if(site!=null && site.crests() && AlpineClimate.above(planet,site,x,y,z)>-153)continue;
                if(site==null && high && planet.options().valley().crests() && y>=576 && planet.zones().zone(x,z).range()>.095)continue;
                if(vitality<.14 || slope>.82 || grain<-.77 || !rock(world.getBlockState(pos.setY(y-1))))continue;
                changed|=world.setBlock(pos,Blocks.DIRT.defaultBlockState(),2);
                var turf=patch>.60 && grain>.01?Blocks.PODZOL:Blocks.GRASS_BLOCK;
                changed|=world.setBlock(pos.setY(y),turf.defaultBlockState(),2);
            }
            pos.setY(y+1);
            // 空地边缘逐步变疏。让原版树木生成器检查枝叶空间，失败时还原地表。
            double density=high?.060:.028;
            boolean layered=high && planet.zones().snowcapDetail();
            double grove=layered ? grove(planet.seed(),x,z) : 0;
            boolean bands=layered && planet.zones().alpineBands();
            boolean mixed=planet.zones().naturalFoothills() && high;
            if(layered)density*=densityFactor(grove,bands);
            // 缩小大片纯林，保留寒冷林心和原有观景草地，暖坡混生桦树与橡树。
            if(mixed)density*=.55;
            // 每棵候选树独立取样，别处放树失败或其他地物消耗随机数时，林隙和高树的位置不随之平移。
            double roll=layered ? .5+.5*Planet.point(x,z,planet.seed()^0x7304L) : rand.nextDouble();
            if(roll<density*vitality*(.055+.945*patch)*(1-gap)) {
                var treeRandom=layered ? RandomSource.create(planet.seed()^pos.asLong()^0x7305L) : rand;
                double choice=treeRandom.nextDouble();
                double tall=fade(vitality,.14,.65);
                // 新混交林以普通树高为主，少数高出树冠的云杉留在林心。
                var tree=choice<(mixed ? .075 : .33)*grove*tall ? Trees.EMERGENT :
                        choice<(mixed ? .47 : bands ? .63 : .53)*tall?Trees.SPIRE:
                        configured.getOrThrow(choice<.72?TreeFeatures.SPRUCE:TreeFeatures.PINE);
                if(mixed) {
                    double deciduous=.53*fade(t,-1.07,-.22)*(1-fade(y,662,766));
                    double species=treeRandom.nextDouble();
                    if(species<deciduous)
                        tree=configured.getOrThrow(species<deciduous*.61?TreeFeatures.BIRCH:TreeFeatures.OAK);
                }
                // alpha.101 原版落点和气温筛选不变，山谷以外的台面林也接受第三方树种。
                if(site!=null && site.cascading() || high && planet.options().valley().crests()
                        && world.getBiome(pos).is(PlateauBiome.KEY))
                    tree=AlpineFeatures.tree(configured,treeRandom,t<-.33,tree);
                if(!above.isAir())world.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                if(tree.place(world,ctx.chunkGenerator(),treeRandom,pos.immutable())) {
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
