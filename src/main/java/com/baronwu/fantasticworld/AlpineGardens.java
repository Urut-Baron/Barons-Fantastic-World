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
            // alpha.105 先处理两座瀑潭边的湿台，坡度大于一的石壁只允许垂挂。
            if(s.valleyScale().passes() && a0>410 && a0<2790)
                changed|=spray(ctx.level(),s,x,z,slope,heights,idx,side);
            if(slope>1.02)continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(s.rim() && world.getBlockState(p.set(x,y,z)).is(Blocks.SNOW))y--;
            // alpha.112 仅雪坡补植伸向高一层的坡肩，避让原有步行林窗和高位冰舌。
            boolean fields=s.valleyScale().snowfields();
            if(y<122 || y>r.head()+r.rise()*(fields?409:344))continue;
            double u=s.along(x,z),v=s.across(x,z),a=u/k,b=v/k;
            if(a< -2060 || a>2890 || Math.abs(b)>2010 || r.clearing(s,u,v))continue;
            if(s.crests() && a> -530 && a<485 && r.trailDistance(s,u,v)<8)continue;
            // alpha.109 登山脊最窄处留出视线和错步空间，两侧照常种树，不清除已有植物。
            if(AlpineTraverse.opening(s,u,v))continue;
            var soil=world.getBlockState(p.set(x,y,z));
            var above=world.getBlockState(p.setY(y+1));
            if(!above.isAir() && !above.is(Blocks.SNOW))continue;
            double excess=AlpineClimate.above(planet,s,x,y,z);
            double stand=s.noise(x/48.,z/57.,8930);
            double roll=.5+.5*Planet.point(x,z,s.seed()^8931);
            // 保留鞍部、冰面和最高处。雪下只替换一格树根，树形仍交给原版配置。
            boolean snow=soil.is(Blocks.SNOW_BLOCK) || above.is(Blocks.SNOW) && soil.is(Blocks.GRASS_BLOCK);
            boolean bench=soil.is(Blocks.GRASS_BLOCK) && excess>=-134 && excess< -AlpineClimate.FRINGE;
            boolean belt=fields && snow && excess>=-AlpineClimate.FRINGE;
            if(!belt && y>r.head()+r.rise()*344)continue;
            if(belt || (snow || bench) && excess>=-134 && excess<=211 && slope<=.62 && a<=680) {
                double chance=belt?SnowShoulder.chance(s,a,b,excess,slope):spruceChance(s.rim(),stand,excess,slope);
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

    // 水雾在岩壁两侧沉降。只触及已有天然表层，避开预定水槽、路面与已有植物。
    private static boolean spray(net.minecraft.world.level.WorldGenLevel world,Site s,int x,int z,
                                 double slope,int[] heights,int idx,int stride) {
        var r=s.divide();
        double k=r.scale(),a=s.along(x,z)/k,b=s.across(x,z)/k;
        // alpha.105 汇流之后统一按主槽算水雾范围，不能因旁边的干谷而使半侧岩壁断绿。
        boolean main=a>=2200;
        int arm=main?0:r.arm(s,a,b);
        if(!r.runoff().wet(arm) || r.clearing(s,a*k,b*k))return false;
        double run=main?a-CascadeValley.lip(r,s,b):a-CascadeValley.upper(arm);
        double d=Math.abs(b-r.center(s,a,arm));
        if(run< -55 || run>(main?182:114) || d>(main?171:94))return false;
        var w=CascadeValley.water(r,s,a,b);
        if(w!=null && w.bank()<1.08)return false;
        // 高差大时，先从岩壁自身寻找生根点。不要依赖崖顶有无草或树冠。
        boolean hanging=main && run<89 && d>18 && slope>.85
                && rockVines(world,s,x,z,heights,idx,stride);
        int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        var base=new BlockPos(x,y,z);
        var old=world.getBlockState(base);
        if(!world.isEmptyBlock(base.above()) || !(old.is(Blocks.STONE) || old.is(Blocks.GRASS_BLOCK)
                || old.is(Blocks.BLACKSTONE) || old.is(Blocks.DIORITE) || old.is(Blocks.GRANITE)
                || old.is(Blocks.CALCITE) || old.is(Blocks.DEEPSLATE) || old.is(Blocks.COBBLESTONE)
                || old.is(Blocks.DIRT) || old.is(Blocks.ANDESITE) || old.is(Blocks.TUFF)
                || old.is(Blocks.MOSSY_COBBLESTONE) || old.is(Blocks.GRAVEL)))return hanging;
        double patch=s.noise(x/12.,z/14.,10504)+.38*s.noise(x/4.,z/5.,10505);
        if(patch<-.48+.56*fade(Math.abs(run-24),42,151))return hanging;
        boolean changed=hanging | world.setBlock(base,Blocks.MOSS_BLOCK.defaultBlockState(),2);
        double roll=Planet.point(x,z,s.seed()^10506);
        if(roll>-.08) {
            var cap=roll>.94?Blocks.FLOWERING_AZALEA:roll>.79?Blocks.AZALEA:
                    roll>.37?Blocks.FERN:Blocks.MOSS_CARPET;
            if(cap.defaultBlockState().canSurvive(world,base.above()))
                changed|=world.setBlock(base.above(),cap.defaultBlockState(),2);
        }
        // 贴住陡壁下垂，整串限制在当前区块内，不能跨帘搭桥或悬空起藤。
        if(slope<1 || roll>-.29)return changed;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int dx=dir.getStepX(),dz=dir.getStepZ();
            if(heights[idx+dx+dz*stride]>y-4 || (x>>4)!=((x+dx)>>4) || (z>>4)!=((z+dz)>>4))continue;
            var vine=Blocks.VINE.defaultBlockState().setValue(
                    net.minecraft.world.level.block.VineBlock.getPropertyForFace(dir.getOpposite()),true);
            var anchor=base.relative(dir);
            int length=7+(int)Math.round(15*fade(patch,-.4,.8));
            for(int i=0;i<length;i++) {
                var at=anchor.below(i);
                if(!world.isEmptyBlock(at) || !vine.canSurvive(world,at))break;
                changed|=world.setBlock(at,vine,2);
            }
            break;
        }
        return changed;
    }

    // alpha.105 天然石壁的湿缝可以在台阶下方另起藤帘。顺壁检查支撑，只在本列空气里写入。
    private static boolean rockVines(net.minecraft.world.level.WorldGenLevel world,Site s,int x,int z,
                                     int[] heights,int i,int stride) {
        double patch=s.noise(x/10.,z/11.,10508)+.41*Planet.point(x,z,s.seed()^10509);
        if(patch<-.26)return false;
        for(var dir:net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int rim=heights[i+dir.getStepX()+dir.getStepZ()*stride];
            int drop=rim-heights[i];
            if(drop<6)continue;
            var vine=Blocks.VINE.defaultBlockState().setValue(
                    net.minecraft.world.level.block.VineBlock.getPropertyForFace(dir),true);
            // 错开着生高度，最长一串约三十格。排除建筑材料、原木和已有植被。
            var anchor=new BlockPos(x,rim-Math.min(drop/2,2+(int)(6*fade(patch,-.25,1))),z);
            var root=world.getBlockState(anchor.relative(dir));
            if(!root.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) && !root.is(Blocks.MOSS_BLOCK)
                    && !root.is(Blocks.CALCITE) && !root.is(Blocks.BLACKSTONE))continue;
            boolean placed=false;
            int length=10+(int)(21*fade(patch,-.26,.81));
            for(int y=0;y<length;y++) {
                var at=anchor.below(y);
                if(!world.isEmptyBlock(at) || !vine.canSurvive(world,at))break;
                placed|=world.setBlock(at,vine,2);
            }
            if(placed)return true;
        }
        return false;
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
