package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** alpha.89 雪线附近成小丛的云杉、裸岩台上的薄苔和山花。仅填补常规群系装饰留下的空位。 */
final class AlpineGardens {
    private AlpineGardens() {}

    // alpha.96 林窗保留疏松边缘，在背风成片区增加约四分之一的候选点。
    // 顶部仍在雪线上 211 格退林，陡壁不因提高密度而长树。
    static double spruceChance(boolean rim,double stand,double excess,double slope) {
        double grove=fade(stand,-.36,.63);
        double chance=(.002+.024*grove)*(1-fade(excess,64,211))*(1-fade(slope,.36,.63));
        return rim?chance*(1.16+.17*grove):chance;
    }

    static boolean place(FeaturePlaceContext<?> ctx,Planet planet,Site s,int x0,int z0,int[] heights,int side) {
        var r=s.divide();
        double k=r.scale(),a0=s.along(x0+8,z0+8)/k;
        if(a0< -2120 || a0>2960 || Math.abs(s.across(x0+8,z0+8))>2110*k)return false;
        var world=ctx.level();
        var p=new BlockPos.MutableBlockPos();
        var trees=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        int pad=(side-16)/2;
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            int idx=(z-z0+pad)*side+x-x0+pad;
            double slope=SlopeCover.slope(heights,idx,side);
            if(slope>1.02)continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(s.rim() && world.getBlockState(p.set(x,y,z)).is(Blocks.SNOW))y--;
            if(y<122 || y>r.head()+r.rise()*344)continue;
            double u=s.along(x,z),v=s.across(x,z),a=u/k,b=v/k;
            if(a< -2060 || a>2890 || Math.abs(b)>2010 || r.clearing(s,u,v))continue;
            if(s.crests() && a> -530 && a<485 && r.trailDistance(s,u,v)<8)continue;
            var soil=world.getBlockState(p.set(x,y,z));
            var above=world.getBlockState(p.setY(y+1));
            if(!above.isAir() && !above.is(Blocks.SNOW))continue;
            double excess=AlpineClimate.above(planet,s,x,y,z);
            double stand=s.noise(x/48.,z/57.,8930);
            double roll=.5+.5*Planet.point(x,z,s.seed()^8931);
            // 保留鞍部、冰面和最高处。雪下只替换一格树根，树形仍交给原版配置。
            boolean snow=soil.is(Blocks.SNOW_BLOCK) || above.is(Blocks.SNOW) && soil.is(Blocks.GRASS_BLOCK);
            boolean bench=soil.is(Blocks.GRASS_BLOCK) && excess>=-134 && excess< -AlpineClimate.FRINGE;
            if((snow || bench) && excess>=-134 && excess<=211 && slope<=.62 && a<=680) {
                double chance=spruceChance(s.rim(),stand,excess,slope);
                if(roll<chance && Math.abs(heights[idx]-y)<=2) {
                    changed|=spruce(ctx,planet,p.immutable(),soil,above,trees.getOrThrow(TreeFeatures.SPRUCE));
                    continue;
                }
            }
            boolean moss=soil.is(Blocks.MOSS_BLOCK);
            if(snow || excess>=-AlpineClimate.FRINGE || !above.isAir() || !(moss || AlpineSurface.mountainMaterial(soil))
                    || soil.is(Blocks.PACKED_ICE) || soil.is(Blocks.BLUE_ICE) || soil.is(Blocks.GRAVEL))continue;
            double d=Math.abs(b-r.center(s,a,r.arm(s,a,b)));
            if(d<(a>0?49:60))continue;
            boolean grass=soil.is(Blocks.GRASS_BLOCK);
            if(!grass && (soil.is(Blocks.DIRT) || soil.is(Blocks.COARSE_DIRT)))continue;
            double patch=s.noise(x/13.,z/11.,8933)+.42*stand+.21*s.noise(x/4.,z/5.,8934);
            // 缓坡在植被生成前已铺一层薄土。石台外缘也能蓄苔，避开深土草甸和有植株的表面。
            boolean ledge=grass && slope>.24 && d>95 && patch>.12
                    && world.getBlockState(p.below(3)).is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD);
            if(s.crests() && !grass && !moss && excess> -153)continue;
            if(grass && !ledge) {
                // 草甸花丛有空隙，面向河流的一带仍可耕作和建造。
                if(slope>.66 || roll>.18*fade(patch,.09,.74))continue;
            } else {
                if(!moss) {
                    if(roll>.77*fade(patch,-.22,.62)*(1-fade(slope,.61,1.02)))continue;
                    changed|=world.setBlock(p.setY(y),Blocks.MOSS_BLOCK.defaultBlockState(),2);
                }
                p.setY(y+1);
                if(Planet.point(x,z,s.seed()^8935)<.10)continue;
            }
            double species=s.noise(x/17.,z/18.,8936)+.24*Planet.point(x,z,s.seed()^8937);
            var plant=(!grass || ledge) && species<.22?Blocks.MOSS_CARPET:species<-.35?Blocks.DANDELION:
                    species<0?Blocks.AZURE_BLUET:species<.42?Blocks.OXEYE_DAISY:Blocks.ALLIUM;
            if(plant.defaultBlockState().canSurvive(world,p))changed|=world.setBlock(p,plant.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean spruce(FeaturePlaceContext<?> ctx,Planet planet,BlockPos origin,BlockState soil,
                                  BlockState above,ConfiguredFeature<?,?> tree) {
        var world=ctx.level();
        var root=origin.below();
        if(!above.isAir())world.setBlock(origin,Blocks.AIR.defaultBlockState(),2);
        world.setBlock(root,Blocks.DIRT.defaultBlockState(),2);
        var random=RandomSource.create(planet.seed()^origin.asLong()^8932L);
        // alpha.101 只在原定的背风林窗换成冷杉、落叶松等耐寒树种。保留原树回退和失败回滚。
        if(planet.options().valley().crests()) {
            var trees=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
            var candidate=AlpineFeatures.tree(trees,random,true,tree);
            if(candidate!=tree && candidate.place(world,ctx.chunkGenerator(),random,origin))return true;
        }
        if(tree.place(world,ctx.chunkGenerator(),random,origin))return true;
        world.setBlock(root,soil,2);
        if(!above.isAir())world.setBlock(origin,above,2);
        return false;
    }
}
