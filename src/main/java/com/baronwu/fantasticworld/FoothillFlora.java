package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/**
 * alpha.71 植被前在冲积平地沉积表土，装饰后在林间空地补树和蕨类。
 * 使用服务器实际温湿度，不按群系名称或固定高度替换整片森林。
 */
final class FoothillFlora {
    private FoothillFlora() {}
    enum Tree { SPRUCE, BIRCH, OAK, JUNGLE }

    static double coverage(Site s,double u,double v) {
        if(s.divided()) {
            var r=s.divide();
            double valley=r.meadow(s,u,v);
            if(!s.massifs())return valley;
            // alpha.84 汇流后两翼离主河很远。林带按整片谷山选范围，干岸和林隙仍由局部坡度决定。
            double a=u/r.scale(),b=v/r.scale();
            double hills=fade(a,-745,-130)*(1-fade(a,2460,3290))*(1-fade(Math.abs(b),1750,2480));
            return Math.max(valley,hills);
        }
        double begin=s.relief()!=null?ValleyRelief.HEAD-80:-550;
        if(u<begin || u>1280 || v< -960 || v>1060)return 0;
        if(s.valley()) {
            double offset=Math.abs(v-MountainValley.axis(s,u));
            return fade(u,begin,begin+121)*(1-fade(u,970,1250))*(1-fade(offset,226,557));
        }
        double foot=MountainApron.damp(s,u,v);
        double slope=fade(u,-550,-387)*(1-fade(u,1040,1280))
                *fade(v,234,459)*(1-fade(v,826,1060));
        return Math.max(foot,slope);
    }

    // 用连续气候值混合树种。温度 .29 是暖坡起点，湿度 .42 排除偏干林地。
    // 两者都足够高后仍留少量阔叶树，使林缘混生。
    static Tree species(double t,double wet,double roll) {
        if(t>.29 && wet>.42 && roll<.88*fade(t,.29,.57)*fade(wet,.42,.70))return Tree.JUNGLE;
        if(roll<1-fade(t,-.45,.05))return Tree.SPRUCE;
        return roll<.27+.33*fade(wet,.21,.64)?Tree.BIRCH:Tree.OAK;
    }

    // alpha.75 保留本地群系的树，只在湿热低处偶尔混入小型丛林树。
    // 维护提示：山脚混交林的树种选择与落点密度分开。增加湿润树种比例时保留普通林木的空间。
    static Tree mixed(double t,double wet,double roll,boolean low) {
        if(low && roll<.065*fade(t,.26,.58)*fade(wet,.22,.56))return Tree.JUNGLE;
        double conifers=1-fade(t,-.82,.12);
        if(roll<conifers)return Tree.SPRUCE;
        return roll<conifers+(1-conifers)*(.29+.24*fade(wet,-.24,.51))?Tree.BIRCH:Tree.OAK;
    }

    private static double localAxis(Site s,double u,double v) {
        if(s.divided()) {
            var r=s.divide();
            return r.axis(s,u,r.arm(s,u/r.scale(),v/r.scale()));
        }
        return s.valley()?MountainValley.axis(s,u):MountainApron.axis(s,u);
    }

    private static double pathDistance(Site s,double u,double v) {
        return s.divided()?s.divide().trailDistance(s,u,v):Math.abs(v-MountainValley.track(s,u));
    }

    // 只补下行谷地的两翼。地面距谷底水道过近或逼近谷分水线时保留自然河滩与碎石坡。
    static double loam(Site s,double u,double v) {
        var r=s.divide();
        double a=u/r.scale(),b=v/r.scale();
        if(a<=-365 || a>=3250 || Math.abs(b)>2310)return 0;
        double d=Math.abs(b-r.center(s,a,r.arm(s,a,b)));
        double position=fade(a,-365,95)*(1-fade(a,2660,3250))*(1-fade(Math.abs(b),1780,2310));
        double band=fade(d,s.watersheds()?35:62,s.watersheds()?103:153)*(1-fade(d,566,920));
        double patch=s.noise(a/96,b/78,8710)+.28*s.noise(a/27,b/22,8711);
        return position*band*fade(patch,-.75,.18);
    }

    static boolean prepare(WorldGenLevel world,Site s,int x0,int z0) {
        var planet=AtlasSettings.active.planet();
        double along=s.along(x0+8,z0+8),across=s.across(x0+8,z0+8);
        if(!s.divided() && (along<(s.relief()!=null?ValleyRelief.HEAD-105:-575) || along>1305 || across< -985 || across>1090))return false;
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double u=s.along(x,z),v=s.across(x,z);
            if(!s.snowBelts() && coverage(s,u,v)<=0)continue;
            int y=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z)-1;
            if(y<88 || !world.isEmptyBlock(p.set(x,y+1,z)))continue;
            // alpha.85 植被装饰前先给寒带铺底，不能等野花生成了才发现其下方需要覆雪。
            // 只处理露天的天然地表，不改含水河床、矿石、建筑、模组基质和已有植株。
            if(s.snowBelts()) {
                if(AlpineClimate.above(planet,s,x,y,z)>=-AlpineClimate.FRINGE) {
                    var surface=world.getBlockState(p.setY(y));
                    if((AlpineSurface.mountainMaterial(surface) || surface.is(BlockTags.DIRT)
                            || surface.is(Blocks.SAND)) && !AlpineFeatures.foreign(surface)
                            && !surface.is(Blocks.BLUE_ICE) && !surface.is(Blocks.PACKED_ICE)
                            && !surface.is(Blocks.SNOW_BLOCK)) {
                        var column=CliffProfile.at(s,x,z);
                        if(column!=null && !column.waterBasin() && Math.abs(y-column.floor())<12)
                            changed|=world.setBlock(p,Blocks.SNOW_BLOCK.defaultBlockState(),2);
                    }
                    continue;
                }
                if(coverage(s,u,v)<=0)continue;
            }
            double loam=s.saddles()?loam(s,u,v):0;
            if(loam==0 && y>(s.massifs()?706:633))continue;
            var b=world.getBlockState(p.setY(y));
            if(s.massifs() && AlpineFeatures.foreign(b))continue;
            double patch=s.noise(u/16,v/19,1301)+.23*s.noise(u/5,v/6,1302);
            // 植被完成之前露出碎石，避免在观景口和缓坡中线种下整排树木。
            if(MountainApron.open(s,u,v)) {
                if(b.is(BlockTags.DIRT))changed|=world.setBlock(p,
                        (patch<-.31?Blocks.TUFF:patch>.3?Blocks.ANDESITE:Blocks.GRAVEL).defaultBlockState(),2);
                continue;
            }
            // 谷壁侵蚀沟的下端堆积碎石，沟间保留草坡。不给河岸、矿石或已覆雪的表面铺石。
            if(!s.divided() && s.relief()!=null && u> -535 && u<423 && y>155
                    && (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT) || sediment(b))) {
                double d=v-localAxis(s,u,v);
                double margin=Math.abs(d)-ValleyRelief.flat(s,u,v);
                if(margin>0 && margin<177 && ValleyRelief.gully(s,u,d)*fade(margin,0,51)
                        *(1-fade(margin,112,177))+.29*patch>.81) {
                    var rock=patch>.24?Blocks.ANDESITE:patch<-.07?Blocks.TUFF:Blocks.GRAVEL;
                    changed|=world.setBlock(p,rock.defaultBlockState(),2);
                    continue;
                }
            }
            boolean soil=loam>.05 && (b.is(Blocks.GRASS_BLOCK) || b.is(Blocks.DIRT)
                    || b.is(Blocks.COARSE_DIRT) || b.is(Blocks.DEEPSLATE) || b.is(Blocks.TUFF));
            if(!sediment(b) && !soil)continue;
            boolean alluvial=y<=173 && MountainApron.damp(s,u,v)>.27+.18*patch;
            // 在山肩的平缓地带保留几片可扎根的土壤，石壁、悬挑和湖岸不覆土。
            double offset=v-localAxis(s,u,v);
            boolean shoulder=s.valley()?Math.abs(offset)<(s.cascading()?(224+53*patch)*s.divide().scale():74) : y<590 && v>408 && Math.abs(offset)<142 && patch>-.32;
            // 在群系植被阶段之前为中低缓坡提供草皮。模组的野菜和树种仍按原群系与稀有度生成。
            if(s.massifs() && y>=179 && patch>-.72 && Math.abs(offset)>88*s.divide().scale())
                shoulder=true;
            if(!alluvial && !shoulder && loam<.15)continue;
            // 只在平缓河阶沉积土，只读当前区块内的相邻高度，避开瀑口。
            if(s.cascading() && (Math.abs(world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x^1,z)-1-y)>1
                    || Math.abs(world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z^1)-1-y)>1))continue;
            var cliff=CliffProfile.at(s,x,z);
            if(cliff==null || (cliff.wall()<14 && !shoulder) || cliff.shore()<1.17 || cliff.blend()<.95
                    || Math.abs(cliff.top(y)-y)>4)continue;
            // 在地物分布之前给缓岩台留出浅薄苔土。空位才能补花，已有植物及其根基不动。
            if(s.watersheds() && y>170 && patch>.23 && Math.abs(offset)>101*s.divide().scale()
                    && b.is(BlockTags.BASE_STONE_OVERWORLD)) {
                int dx=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x^3,z)-1-y;
                int dz=world.getHeight(Heightmap.Types.OCEAN_FLOOR_WG,x,z^3)-1-y;
                if(dx*dx+dz*dz<=5) {
                    changed|=world.setBlock(p,Blocks.MOSS_BLOCK.defaultBlockState(),2);
                    continue;
                }
            }
            if(!b.is(Blocks.GRASS_BLOCK))changed|=world.setBlock(p,Blocks.GRASS_BLOCK.defaultBlockState(),2);
            int depth=2+(int)Math.round(loam*3);
            for(int d=1;d<=depth;d++) {
                var below=world.getBlockState(p.setY(y-d));
                if(loam>0 && (below.is(Blocks.DIRT) || below.is(Blocks.COARSE_DIRT)))continue;
                if(!sediment(below) && !(loam>0 && (below.is(Blocks.DEEPSLATE) || below.is(Blocks.TUFF))))break;
                changed|=world.setBlock(p,Blocks.DIRT.defaultBlockState(),2);
            }
        }
        return changed;
    }

    // 水草所在的格仍是河水。区分可跨越的浅水和含水的实心结构。
    private static boolean creek(BlockState b) {
        return b.getFluidState().is(FluidTags.WATER) && !b.isSolid()
                && (b.is(Blocks.WATER) || b.is(Blocks.SEAGRASS) || b.is(Blocks.TALL_SEAGRASS));
    }

    private static boolean sediment(BlockState b) {
        return b.is(Blocks.STONE)||b.is(Blocks.GRAVEL)||b.is(Blocks.SAND)||b.is(Blocks.RED_SAND)
                ||b.is(Blocks.TERRACOTTA)||b.is(Blocks.ANDESITE)||b.is(Blocks.DIORITE)||b.is(Blocks.GRANITE);
    }

    static boolean grow(FeaturePlaceContext<?> ctx,Site s,int x0,int z0,RandomState state,int[] heights,int side) {
        var world=ctx.level();
        var random=ctx.random();
        var trees=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double u=s.along(x,z),v=s.across(x,z);
            double cover=coverage(s,u,v);
            if(cover==0)continue;
            boolean opening=MountainApron.open(s,u,v);
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y<87 || y>(s.massifs()?770:692) || !world.isEmptyBlock(p.set(x,y+1,z)))continue;
            // 风蚀露岩也属于寒带，不能因为没看到雪就把草皮和花补回去。
            if(s.snowBelts() && AlpineClimate.above(AtlasSettings.active.planet(),s,x,y,z)>=-AlpineClimate.FRINGE)continue;
            // alpha.101 已按雪线铺过的土雪小径，不能让下游的砂砾路径再次覆盖。
            if(s.crests() && u<485*s.divide().scale() && y>s.divide().head()-173
                    && pathDistance(s,u,v)<8)continue;
            var ground=world.getBlockState(p.setY(y));
            // 主水道已避开小径。若其他模组的浅溪穿过小径，只在水面上补窄木板，
            // 留住水源和河床，不跨区块追踪河道，也不在深水和主河汊上搭桥。
            if(s.valley() && opening && u>240 && pathDistance(s,u,v)<1.65
                    && y>=MountainApron.LAKE && creek(ground)) {
                var c=MountainValley.profile(s,u,v);
                if(c!=null && c.shore()>1.12 && Math.abs(c.floor()-y-1)<=3
                        && world.isEmptyBlock(p.setY(y+2)) && world.isEmptyBlock(p.setY(y+3))) {
                    int depth=1;
                    while(depth<=3 && creek(world.getBlockState(p.setY(y-depth))))depth++;
                    if(depth<=3 && world.getBlockState(p).isSolid()) {
                        changed|=world.setBlock(p.setY(y+1),Blocks.SPRUCE_PLANKS.defaultBlockState(),2);
                    }
                }
                continue;
            }
            // alpha.76 沿干岸留下宽窄不一的土径。林隙其余部分仍恢复为草坡。
            if(s.valley() && opening && y<=626 && AlpineSurface.mountainMaterial(ground)
                    && !ground.is(Blocks.SNOW_BLOCK) && !ground.is(Blocks.PACKED_ICE) && !ground.is(Blocks.BLUE_ICE)) {
                double edge=pathDistance(s,u,v);
                double patch=s.noise(u/7,v/8,7618)+.29*Planet.point(x,z,s.seed());
                if(edge<1.65+patch && patch>-.79) {
                    var block=patch<-.38?Blocks.GRAVEL:patch>.49?Blocks.ANDESITE:Blocks.COARSE_DIRT;
                    changed|=world.setBlock(p,block.defaultBlockState(),2);
                    continue;
                }
            }
            // 树木放置完毕后，林隙重新长草，只零散露出碎石，避免做成一条铺装路。
            if(opening && y<=633 && (ground.is(Blocks.GRAVEL) || ground.is(Blocks.TUFF) || ground.is(Blocks.ANDESITE))
                    && world.getBlockState(p.setY(y-1)).is(BlockTags.DIRT)
                    && s.noise(u/10,v/8,1306)+.23*s.noise(u/3,v/3,1307)>-.61) {
                ground=Blocks.GRASS_BLOCK.defaultBlockState();
                changed|=world.setBlock(p.setY(y),ground,2);
            }
            if(!ground.is(BlockTags.DIRT) && !ground.is(Blocks.MOSS_BLOCK))continue;
            if(s.massifs() && AlpineFeatures.foreign(ground))continue;
            var point=new DensityFunction.SinglePointContext(x,y,z);
            double temp=state.sampler().temperature().compute(point);
            double wet=state.sampler().humidity().compute(point);
            // alpha.84 雪块和已有植物在上面已排除。无雪坡面允许耐寒混交林随海拔逐渐稀疏。
            double growth;
            if(s.massifs())growth=cover*fade(temp,-1.65,-.88)*(1-fade(y,648,770));
            else if(s.cascading())growth=cover*fade(temp,-1.38,-.64)*(1-fade(y,589,694));
            else growth=cover*fade(temp,-.91,-.36);
            if(growth<=0)continue;
            double moisture=fade(wet,-.55,.71);
            double grove=s.noise(u/63,v/53,1303)+.37*s.noise(u/16,v/18,1304);
            double dense=fade(grove,-.74,.14);
            // 每个适合扎根的空位尝试一次，约从千分之七的疏林升至百分之五的湿林。
            double chance=(.007+.040*moisture)*(.23+.77*dense);
            if(s.natural()) {
                int r=(side-16)/2;
                double slope=SlopeCover.slope(heights,(z-z0+r)*side+x-x0+r,side);
                // 冲积地只补林隙，较高的有土缓坡稍密，陡崖不栽树。
                double hillside=fade(y,165,300);
                chance=(.0016+.0032*moisture+.022*hillside)*(.27+.73*dense)
                        *(1-fade(slope,.60,1.18));
                if(s.relief()!=null) {
                    // 谷心保留不规则的草地，坡脚迎湿的一侧间断成林；树种仍取本地温湿度。
                    double d=v-localAxis(s,u,v);
                    double fringe=fade(Math.abs(d)+28*grove,16,109);
                    // 不在河谷中央加密。林团内部的适生空位增加约三个百分点，坡度超过 1.18 不补树。
                    if(s.massifs())chance+=hillside*fringe*(.018+.024*moisture)*(.24+.76*dense)
                            *(1-fade(slope,.60,1.18));
                    chance*=.18+fringe*(.77+.29*moisture*fade(d,-73,71));
                }
            }
            double valley=s.saddles() && !opening ? loam(s,u,v) : 0;
            // 只在气候合适的林隙补栽。已有树、野菜、模组基质与小径保留。
            chance*=1+.53*valley;
            double pine=0,flowers=0;
            if(s.watersheds() && u>0) {
                var r=s.divide();
                double a=u/r.scale(), b=v/r.scale();
                double width=RiverPlain.meadow(s,r,a,b);
                double bank=Math.abs(b-r.center(s,a,r.arm(s,a,b)));
                if(s.front()) {
                    // alpha.100 林缘沿同一条谷壁起伏。坡脚背风处形成针叶林团，开阔河滩
                    // 只留散树和花丛。上游寒带、林线与可通行小径继续用原有检查。
                    double foot=fade(bank,.74*width,1.14*width+13);
                    double stand=fade(s.noise(a/247,b/184,9905)+.48*grove,-.42,.41);
                    double mountain=fade(y,149,328)*(1-fade(y,630,769));
                    pine=foot*mountain*(.39+.51*stand);
                    chance*=.025+foot*(.36+1.25*stand);
                    if(ground.is(Blocks.GRASS_BLOCK) && !opening && y>152 && bank>40)
                        flowers=(1-foot)*fade(s.noise(a/49,b/42,9906)+.46*grove,.17,.72);
                } else chance*=.04+.96*fade(bank,width*.52,width*1.16);
            }
            p.setY(y+1);
            // alpha.109 仅避让登山脊的树冠，山花和草本仍沿用林间空地规则。
            if(!opening && !AlpineTraverse.opening(s,u,v) && random.nextDouble()<growth*chance) {
                Tree type=s.natural() ? mixed(temp,wet,random.nextDouble(),y<175)
                        : species(temp,wet,random.nextDouble());
                if(pine>0 && random.nextDouble()<pine)type=Tree.SPRUCE;
                boolean giant=!s.natural() && type==Tree.JUNGLE && wet>.59 && dense>.61
                        && Math.abs((x&15)-7.5)<5 && Math.abs((z&15)-7.5)<5 && random.nextDouble()<.32;
                var key=switch(type) {
                    case SPRUCE -> TreeFeatures.SPRUCE;
                    case BIRCH -> TreeFeatures.BIRCH;
                    case OAK -> TreeFeatures.OAK;
                    case JUNGLE -> giant?TreeFeatures.MEGA_JUNGLE_TREE:TreeFeatures.JUNGLE_TREE;
                };
                var tree=trees.getOrThrow(key);
                if(s.cascading() && type!=Tree.JUNGLE)
                    tree=AlpineFeatures.tree(trees,random,type==Tree.SPRUCE,tree);
                if(tree.place(world,ctx.chunkGenerator(),random,p.immutable())) {
                    changed=true;
                    continue;
                }
            }
            double plants=s.natural() ? .11+.21*moisture : .15+.50*moisture;
            if(s.massifs())plants+=.16*fade(y,174,310)*(.44+.56*dense);
            if(random.nextDouble()>growth*(plants+.22*valley))continue;
            double patch=s.noise(u/9,v/12,1305);
            var plant=moisture>.71 && patch>.51?Blocks.MOSS_CARPET:
                    random.nextDouble()<.18+.54*moisture?Blocks.FERN:Blocks.SHORT_GRASS;
            // 花色在同一小片内聚集，尊重已有的群系植被和模组植物。
            if(flowers>0 && random.nextDouble()<.57*flowers) {
                double tint=s.noise(u/19,v/16,9907);
                plant=tint<-.31?Blocks.CORNFLOWER:tint>.39?Blocks.DANDELION:Blocks.OXEYE_DAISY;
            }
            if(world.isEmptyBlock(p) && plant.defaultBlockState().canSurvive(world,p))
                changed|=world.setBlock(p,plant.defaultBlockState(),2);
        }
        return changed;
    }
}
