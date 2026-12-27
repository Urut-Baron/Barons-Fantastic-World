package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * alpha.91 风蚀沙漠地表装饰：沙地走廊、红沙丘顶、装饰雪斑、绿洲水池与植被。
 * 读 AtlasSettings.active.planet().zones().aeolian()；经 biome_modifier 挂在 TOP_LAYER_MODIFICATION（原版薄雪之后）。
 * alpha.104 林地版先铺岩层、沙面、苔斑，再交给 AeolianGarden 填入植物。
 */
final class AeolianSurface extends Feature<NoneFeatureConfiguration> {
    private static final int RADIUS=6, SIDE=16+2*RADIUS;
    // 雪斑噪声阈值 .45：参考图低沙地约两成覆雪；雪层只惧方块光（阳光不融化），可稳定保留。
    private static final double SNOW_PATCH=.45;
    // 绿洲网格间距 radius*.5：每片沙漠约 4–8 处绿洲，都落在中央走廊内。
    private static final double OASIS_DIV=.5;

    AeolianSurface() {super(NoneFeatureConfiguration.CODEC);}

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WorldGenLevel world=ctx.level();
        if(world.getLevel().dimension()!=Level.OVERWORLD)return false;
        if(!(ctx.chunkGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.stable(NoiseGeneratorSettings.OVERWORLD))return false;
        var planet=AtlasSettings.active.planet();
        if(planet==null || planet.zones()==null)return false;
        var deserts=planet.zones().aeolian();
        if(deserts.isEmpty())return false;
        int x0=ctx.origin().getX(), z0=ctx.origin().getZ();
        boolean anyNear=false;
        for(var d:deserts)if(d.near(x0+8,z0+8,RADIUS+16)){anyNear=true;break;}
        if(!anyNear)return false;

        // 与 AlpineSurface 相同：取雕刻前岩面高度算坡度，避免树冠与薄雪干扰。
        int[] heights=new int[SIDE*SIDE];
        for(int z=0;z<SIDE;z++)for(int x=0;x<SIDE;x++) {
            int wx=x0+x-RADIUS, wz=z0+z-RADIUS;
            var near=world.getChunk(wx>>4,wz>>4);
            var type=near.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)
                    ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
            heights[z*SIDE+x]=near.getHeight(type,wx&15,wz&15);
        }
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        var garden=planet.options().useGardens()?new AeolianGarden():null;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            // alpha.93 多斑块：每列只由主导沙漠装饰，重叠区不双重叠加。
            var desert=planet.zones().dominant(x,z);
            if(desert==null)continue;
            double w=desert.weight(x,z);
            if(w<.05)continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y<58)continue;
            int idx=(z-z0+RADIUS)*SIDE+(x-x0+RADIUS);
            if(desert.mesas()) {
                // alpha.102 只处理自有沙漠群系。原版和第三方群系保留自己的表层与植被。
                if(world.getBiome(p.set(x,y,z)).is(PlateauBiome.DESERT)) {
                    int step=Math.max(Math.max(Math.abs(y-heights[idx-1]),Math.abs(y-heights[idx+1])),
                            Math.max(Math.abs(y-heights[idx-SIDE]),Math.abs(y-heights[idx+SIDE])));
                    changed|=mesa(ctx,world,planet,desert,p,x,y,z,step,garden);
                }
                continue;
            }
            double slope=Math.hypot(heights[idx+1]-heights[idx-1],heights[idx+SIDE]-heights[idx-SIDE])/(2*RADIUS);
            double corridor=desert.corridor(x,z);
            double crest=desert.crest(x,z);
            var soil=world.getBlockState(p.set(x,y,z));
            var above=world.getBlockState(p.setY(y+1));
            if(!above.isAir() && !above.is(Blocks.SNOW))continue;
            boolean paintable=soil.is(BlockTags.TERRACOTTA) || soil.is(BlockTags.SAND)
                    || AlpineSurface.natural(soil);
            if(!paintable)continue;
            double roll=Planet.point(x,z,desert.seed()^0xAE30L);
            // 1) 走廊沙地：参考图中央平坦沙走廊，铺 2–4 格沙掩盖陶瓦。
            if(corridor<.30 && slope<.45 && w>.3) {
                int depth=2+(int)Math.floor(2*(roll*.5+.5));
                changed|=paintDown(world,p,x,y,z,depth,Blocks.SAND.defaultBlockState());
            // 2) 丘顶覆沙：参考图台地顶铺薄沙。平顶与缓肩戴 1–2 格沙帽，陡壁（坡度>1.2）露陶瓦色带。
            } else if(crest>desert.relief()*.55 && slope<1.2) {
                var cap=roll>.55 ? Blocks.RED_SAND : Blocks.SAND;
                changed|=paintDown(world,p,x,y,z,1+(roll>0?1:0),cap.defaultBlockState());
                // alpha.97 平顶稀疏金合欢（参考图1 台地顶伞状树）：只在缓平顶、极低密度。
                if(slope<.35 && roll>.995)changed|=acacia(world,ctx,p,x,y,z,desert.seed());
            // 3) 丘间沟底铺薄沙，红沙零星混入（参考图红沙约占低地三成）。
            } else if(crest<desert.relief()*.12) {
                var floor=Planet.noise(x/41.,z/37.,desert.seed()^0xAE31L)>.55 ? Blocks.RED_SAND : Blocks.SAND;
                changed|=paintDown(world,p,x,y,z,1+(roll>0?1:0),floor.defaultBlockState());
            }
            // alpha.97 坡脚倒石堆（参考图1/3）：陡坡脚低列积 1–3 格沙楔，偶见半掩埋岩块。
            if(slope>1.0 && crest<desert.relief()*.25 && corridor>.3) {
                double roll2=Planet.point(x,z,desert.seed()^0xAE34L);
                int depth=1+(int)Math.floor(2*(roll2*.5+.5));
                changed|=paintDown(world,p,x,y,z,depth,(roll2>.3 ? Blocks.SAND : Blocks.RED_SAND).defaultBlockState());
                if(roll2>.93)changed|=world.setBlock(p.set(x,y+1,z),Blocks.BROWN_TERRACOTTA.defaultBlockState(),2);
            }
            // 4) 装饰雪斑：alpha.94 收紧到平坦走廊低地沙面，不再铺在坡面规则台阶上（消除「方块拼立方体」观感）。
            var top=world.getBlockState(p.set(x,y,z));
            if(top.is(BlockTags.SAND) && corridor<.30 && slope<.15
                    && Planet.noise(x/23.,z/19.,desert.seed()^0xAE32L)>SNOW_PATCH) {
                int layers=1+(int)Math.floor(2*(roll*.5+.5));
                changed|=world.setBlock(p.set(x,y+1,z),Blocks.SNOW.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS,layers),2);
            }
            // 5) 旱地植被：仙人掌与枯灌木稀疏散布，避开走廊水面。
            if(top.is(Blocks.SAND) && corridor>.35 && above.isAir()) {
                if(roll<-.985)changed|=cactus(world,p,x,y,z,desert.seed());
                else if(roll>.99)changed|=world.setBlock(p.set(x,y+1,z),Blocks.DEAD_BUSH.defaultBlockState(),2);
            }
        }
        if(!planet.options().useMesas()) {
            changed|=weather(world,planet.zones(),x0,z0,p,heights);
            changed|=ledges(world,planet.zones(),x0,z0,p);
        }
        changed|=oases(ctx,world,planet.zones(),deserts,x0,z0,p);
        if(garden!=null)changed|=garden.finish(ctx);
        return changed;
    }

    // alpha.102 层色跟随同一沉积面，保留厚红层、棕色软层和薄浅色标志层。
    private static BlockState sediment(int y,int shift) {
        int b=AeolianMesa.bed(y,shift);
        var block=switch(b) {
            case 0,1,16,33,34,50 -> Blocks.WHITE_TERRACOTTA;
            case 2,3,14,15,27,35,36,48,49 -> Blocks.ORANGE_TERRACOTTA;
            case 9,10,11,12,13,25,26,44,45,46,47 -> Blocks.BROWN_TERRACOTTA;
            case 17,18,19,20,21,22,28,29,30,31,32,51,52 -> Blocks.RED_TERRACOTTA;
            case 37,38 -> Blocks.YELLOW_TERRACOTTA;
            default -> Blocks.TERRACOTTA;
        };
        return block.defaultBlockState();
    }

    private static boolean substrate(BlockState s) {
        return s.is(BlockTags.TERRACOTTA) || s.is(BlockTags.SAND) || s.is(Blocks.SANDSTONE)
                || s.is(Blocks.RED_SANDSTONE) || AlpineSurface.natural(s);
    }

    // alpha.104 洞穴有时把檐口切成两三格的悬空薄片。只沿六面相接的天然岩土找支撑，
    // 最多探八格，接到大块岩体、植物、矿石或其他模组方块立即保留。只读邻列，不越区块写。
    private static final Direction[] FACES=Direction.values();
    private static boolean loose(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z) {
        long[] seen=new long[8];
        seen[0]=BlockPos.asLong(x,y,z);
        int size=1;
        for(int i=0;i<size;i++)for(var face:FACES) {
            p.set(seen[i]).move(face);
            var block=world.getBlockState(p);
            if(block.isAir())continue;
            if(!substrate(block) || AlpineFeatures.foreign(block))return false;
            long next=p.asLong();
            int j=0;
            while(j<size && seen[j]!=next)j++;
            if(j<size)continue;
            if(size==seen.length)return false;
            seen[size++]=next;
        }
        return true;
    }

    // 用实际暴露面而非剖面内部着色，避开矿石、树干和结构砖。只扫描谷底之上的风蚀段。
    private static boolean mesa(FeaturePlaceContext<?> ctx,WorldGenLevel world,Planet planet,AeolianDesert d,
                                BlockPos.MutableBlockPos p,int x,int top,int z,int step,AeolianGarden garden) {
        long seed=d.seed();
        var section=AeolianMesa.section(d,planet,x,z);
        if(section==null)return false;
        int floor=(int)Math.floor(section.floor());
        int lo=Math.max(66,Math.min(floor,top)-2);
        boolean changed=false;
        double distance=Math.abs(AeolianMesa.offset(d,x,z));
        // 主沙路和开阔沙斑共用浅沙。用相干色块代替逐列抽签，红土只占台面一部分。
        double patch=.72*Planet.noise(x/15.,z/15.,seed^0xAE31L)+.28*Planet.noise(x/6.,z/6.,seed^0xAE32L);
        // alpha.105 侧路和矿道内都不栽树，地表先铺好再放支架。
        boolean road=d.galleries() && (Math.abs(AeolianMesa.exit(d,x,z))<5 || section.mine()!=null)
                || distance<4+1.5*Planet.noise(x/21.,z/21.,seed^0xAE36L);
        for(int y=top;y>=lo;y--) {
            var old=world.getBlockState(p.set(x,y,z));
            if(!substrate(old) || garden!=null && AlpineFeatures.foreign(old))continue;
            var above=world.getBlockState(p.setY(y+1));
            // alpha.104 保留其他模组已种下的植物和根部方块，不让陶瓦封住根系。
            if(garden!=null && !above.isAir() && (above.is(BlockTags.LOGS)
                    || above.getBlock() instanceof net.minecraft.world.level.block.BushBlock
                    || above.is(Blocks.CACTUS) || AlpineFeatures.foreign(above)))continue;
            boolean sky=above.isAir();
            // 旧版只判孤立单块。新版仅对下方两格内见空气的薄檐继续检查连通性。
            if(sky && (garden!=null
                    ? (world.isEmptyBlock(p.set(x,y-1,z)) || world.isEmptyBlock(p.set(x,y-2,z)))
                        && loose(world,p,x,y,z)
                    : world.isEmptyBlock(p.set(x,y-1,z))
                        && world.isEmptyBlock(p.set(x-1,y,z)) && world.isEmptyBlock(p.set(x+1,y,z))
                        && world.isEmptyBlock(p.set(x,y,z-1)) && world.isEmptyBlock(p.set(x,y,z+1)))) {
                changed|=world.setBlock(p.set(x,y,z),Blocks.AIR.defaultBlockState(),2);
                continue;
            }
            boolean shelf=sky && (y==top ? step<=1 : Math.abs(y-floor)<=2);
            if(shelf && world.getBlockState(p.set(x,y-1,z)).isSolid()) {
                if(garden!=null) {
                    changed|=garden.surface(world,d,section,x,y,z,y<top,road);
                    continue;
                }
                boolean low=y<=floor+3;
                boolean grass=low && !road && patch<-.21;
                var cap=grass ? Blocks.GRASS_BLOCK : !road && patch>(low?.44:.24) ? Blocks.RED_SAND : Blocks.SAND;
                if(!old.is(cap))changed|=world.setBlock(p.set(x,y,z),cap.defaultBlockState(),2);
                if(road || y!=top)continue;
                double roll=Planet.point(x,z,seed^0xAE30L);
                // 平顶约每三百格一棵，谷底只在草斑种树。金合欢树冠交给原版配置。
                if((!low && roll>.994) || (grass && roll>.986))
                    changed|=acacia(world,ctx,p,x,y,z,seed);
                else if(grass && roll<-.66)
                    changed|=world.setBlock(p.set(x,y+1,z),Blocks.SHORT_GRASS.defaultBlockState(),2);
                else if(!grass && roll< (low ? -.992 : -.974))
                    changed|=mesaCactus(world,p,x,y,z,seed);
                else if(!grass && roll>.962)
                    changed|=world.setBlock(p.set(x,y+1,z),Blocks.DEAD_BUSH.defaultBlockState(),2);
            } else if(sky || world.isEmptyBlock(p.set(x,y-1,z)) || world.isEmptyBlock(p.set(x-1,y,z))
                    || world.isEmptyBlock(p.set(x+1,y,z)) || world.isEmptyBlock(p.set(x,y,z-1))
                    || world.isEmptyBlock(p.set(x,y,z+1))) {
                var layer=sediment(y,section.shift());
                // alpha.104 残台顶面下的两层硬壳随沙面弯折。陡缘用砂岩承托，
                // 让浅色帽檐下露出连续的红边，也不会在悬空位置撒下会坠落的沙。
                if(garden!=null && section.table()>section.top() && y>floor+3) {
                    double depth=section.floor()+section.table()-y;
                    if(depth>=0 && depth<1.7)
                        layer=(patch>.22?Blocks.RED_SANDSTONE:Blocks.SANDSTONE).defaultBlockState();
                    else if(depth>=1.7 && depth<3.5)layer=Blocks.RED_TERRACOTTA.defaultBlockState();
                }
                if(!old.equals(layer))changed|=world.setBlock(p.set(x,y,z),layer,2);
            }
        }
        if(section.mine()!=null && section.blend()==1)
            changed|=AeolianMine.decorate(world,d,section.mine(),x,floor,z);
        return changed;
    }

    private static boolean mesaCactus(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z,long seed) {
        // 谷缘和崖壁旁逐节检查侧向空间，避免生成后立即掉落。
        var cactus=Blocks.CACTUS.defaultBlockState();
        int height=2+(int)(1.5*(1+Planet.point(x,z,seed^0xAE33L)));
        for(int k=1;k<=height;k++) {
            p.set(x,y+k,z);
            if(!world.isEmptyBlock(p) || !cactus.canSurvive(world,p))return k>1;
            world.setBlock(p,cactus,2);
        }
        return true;
    }

    /**
     * alpha.97 水平台阶积沙：自地表向下逐格扫描，找「上方空气 + 下方天然岩」的台阶面
     * （软岩凹槽底、蘑菇帽顶、拱桥面、圆丘顶），约 55% 覆 1–2 格沙——参考图「沙堆满所有水平台阶」。
     * 只在结构性地貌开启时运行；旧存档保持 alpha.96 行为。雪/水/植被覆盖的面跳过。
     */
    private static boolean ledges(WorldGenLevel world,ReliefZones zones,int x0,int z0,BlockPos.MutableBlockPos p) {
        var terrain=AtlasSettings.active.terrain();
        if(!terrain.aeolianErosion3d() || !terrain.aeolianStructures())return false;
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            var desert=zones.dominant(x,z);
            if(desert==null || desert.weight(x,z)<.25)continue;
            int top=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            int lo=Math.max(66,top-52);
            long seed=desert.seed();
            for(int y=top;y>=lo;y--) {
                if(!world.getBlockState(p.set(x,y+1,z)).isAir())continue;
                var st=world.getBlockState(p.set(x,y,z));
                if(!st.is(BlockTags.TERRACOTTA) && !AlpineSurface.natural(st))continue;
                double roll=hash01(x,y,z,seed^0xAE54L);
                if(roll>=.55)continue;
                var sand=roll>.4 ? Blocks.RED_SAND : Blocks.SAND;
                changed|=paintDown(world,p,x,y,z,roll<.18?2:1,sand.defaultBlockState());
            }
        }
        return changed;
    }

    /** alpha.97 台顶金合欢：根换泥土，树形交给原版配置；失败恢复原方块（与绿洲树同逻辑）。 */
    private static boolean acacia(WorldGenLevel world,FeaturePlaceContext<?> ctx,BlockPos.MutableBlockPos p,int x,int y,int z,long seed) {
        if(!world.getBlockState(p.set(x,y+1,z)).isAir())return false;
        var root=world.getBlockState(p.set(x,y,z));
        var trees=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        world.setBlock(p.set(x,y,z),Blocks.DIRT.defaultBlockState(),2);
        var random=RandomSource.create(seed^p.asLong()^0xAE35L);
        if(!trees.getOrThrow(TreeFeatures.ACACIA).place(world,ctx.chunkGenerator(),random,p.set(x,y+1,z))) {
            world.setBlock(p.set(x,y,z),root,2);
            return false;
        }
        return true;
    }

    /**
     * alpha.94 陡壁逐方块随机风化：沿暴露崖面向下扫描，按 3D 哈希 + 低频噪声概率抠掉天然方块，
     * 制造坑洼、棱角、悬空台阶与破碎色带（参考图5 近景）；抠出的坑约三成积沙，模拟沙堆满台阶。
     * 只动陡坡（slope>0.55）且非走廊的暴露面，平坦顶面与走廊不受影响。
     * alpha.96 开启真 3D 侵蚀时结构性悬空交给 AeolianCarve，本层减弱为浅表坑洼（扫描 10 格、
     * 概率降低、不再深掏软岩），避免两层重复掏蚀把崖面挖碎；旧存档缺键时保持 alpha.95 行为。
     * alpha.99 结构性地貌开启时**完全跳过**随机抠块：崖面起伏只由 3D 连续层理凹槽塑造。
     * 随机逐块抠块在不规则崖面/群系边缘会退化成「随机单块凸凹 + 抠掉支撑产生悬浮碎块」
     * （用户实测截图），与连续层理的自然差异风化观感相悖，故结构模式下移除该破坏层。
     */
    private static boolean weather(WorldGenLevel world,ReliefZones zones,int x0,int z0,BlockPos.MutableBlockPos p,int[] heights) {
        boolean changed=false;
        boolean erosion3d=AtlasSettings.active.terrain().aeolianErosion3d();
        boolean structures=erosion3d && AtlasSettings.active.terrain().aeolianStructures();
        if(structures)return false;
        int scan=erosion3d?10:20;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            var desert=zones.dominant(x,z);
            if(desert==null || desert.weight(x,z)<.25)continue;
            if(desert.corridor(x,z)<.35)continue;
            int idx=(z-z0+RADIUS)*SIDE+(x-x0+RADIUS);
            double slope=Math.hypot(heights[idx+1]-heights[idx-1],heights[idx+SIDE]-heights[idx-SIDE])/(2*RADIUS);
            if(slope<.55)continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y<60)continue;
            long seed=desert.seed();
            double erosion=Planet.noise(x/19.,z/19.,seed^0xAE50L)*.5+.5;
            for(int d=0;d<scan;d++) {
                int yy=y-d;
                var st=world.getBlockState(p.set(x,yy,z));
                if(!st.is(BlockTags.TERRACOTTA) && !AlpineSurface.natural(st))continue;
                // alpha.95 差异风化：硬岩层保留基础风化，软岩层（随世界 Y）额外加深掏蚀，
                // 形成水平凹槽与蘑菇头悬空（参考图4）。soft 只随 Y 变化 → 水平地层一致。
                double soft=Planet.noise(yy/13.,0,seed^0xAE53L)*.5+.5;
                if(!erosion3d && d>=12 && soft<.62)continue;
                boolean exposed=world.getBlockState(p.set(x+1,yy,z)).isAir()
                        || world.getBlockState(p.set(x-1,yy,z)).isAir()
                        || world.getBlockState(p.set(x,yy,z+1)).isAir()
                        || world.getBlockState(p.set(x,yy,z-1)).isAir();
                if(!exposed)continue;
                double prob=erosion3d ? (.08+.14*erosion)+.18*soft*soft : (.12+.20*erosion)+.28*soft*soft;
                if(hash01(x,yy,z,seed^0xAE51L)>=prob)continue;
                // 抠出坑洼；下方实心时约三成积沙，其余留空气形成破碎悬空感。
                if(hash01(x,yy,z,seed^0xAE52L)<.30 && !world.getBlockState(p.set(x,yy-1,z)).isAir())
                    changed|=world.setBlock(p.set(x,yy,z),Blocks.SAND.defaultBlockState(),2);
                else
                    changed|=world.setBlock(p.set(x,yy,z),Blocks.AIR.defaultBlockState(),2);
            }
        }
        return changed;
    }

    /** alpha.94 三维位置哈希 → [0,1)，用于逐方块风化的确定性随机。 */
    private static double hash01(int x,int y,int z,long seed) {
        long h=seed+x*0x9E3779B97F4A7C15L+y*0xD1B54A32D192ED03L+z*0xC2B2AE3D27D4EB4FL;
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        h=(h^(h>>>27))*0x94D049BB133111EBL;
        h=h^(h>>>31);
        return (h>>>11)*(1.0/9007199254740992.0);
    }

    /** 自顶向下替换 depth 格天然方块为沙；遇到非天然材料（矿脉、已有植被根）即停。 */
    private static boolean paintDown(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z,int depth,BlockState sand) {
        boolean changed=false;
        for(int k=0;k<depth;k++) {
            var old=world.getBlockState(p.set(x,y-k,z));
            if(!old.is(BlockTags.TERRACOTTA) && !old.is(BlockTags.SAND) && !AlpineSurface.natural(old))break;
            if(old.equals(sand))continue;
            changed|=world.setBlock(p,sand,2);
        }
        return changed;
    }

    private static boolean cactus(WorldGenLevel world,BlockPos.MutableBlockPos p,int x,int y,int z,long seed) {
        int h=1+(int)Math.floor(2*(Planet.point(x,z,seed^0xAE33L)*.5+.5));
        boolean changed=false;
        for(int k=1;k<=h;k++) {
            if(!world.getBlockState(p.set(x,y+k,z)).isAir())break;
            changed|=world.setBlock(p,Blocks.CACTUS.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean oasisFloor(AeolianDesert d,int cx,int cz) {
        // 半径至多 9 格，加岸缘后检查整个包围盒。
        for(int z=cz-11;z<=cz+11;z++)for(int x=cx-11;x<=cx+11;x++) {
            var shape=AeolianMesa.sample(d,x,z);
            if(shape.wall()>0 || shape.table()>0 || Math.abs(AeolianMesa.offset(d,x,z))<6)return false;
        }
        return true;
    }

    /** 绿洲：走廊低洼处挖碗形水池，岸缘种丛林/金合欢、苔藓与蕨类。只处理中心落在本区块且由本沙漠主导的绿洲，避免重复。 */
    private static boolean oases(FeaturePlaceContext<?> ctx,WorldGenLevel world,ReliefZones zones,
                                 java.util.List<AeolianDesert> deserts,int x0,int z0,BlockPos.MutableBlockPos p) {
        boolean changed=false;
        var trees=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE);
        for(var desert:deserts) {
        double cell=Math.max(220,desert.radius()*OASIS_DIV);
        // 绿洲间距远大于区块，直接用世界网格枚举再反查足迹；中心落在本区块才处理，避免跨区块重复。
        int gx0=(int)Math.floor((x0-cell)/cell), gx1=(int)Math.floor((x0+16+cell)/cell);
        int gz0=(int)Math.floor((z0-cell)/cell), gz1=(int)Math.floor((z0+16+cell)/cell);
        for(int gx=gx0;gx<=gx1;gx++)for(int gz=gz0;gz<=gz1;gz++) {
            double jx=Planet.point(gx,gz,desert.seed()^0xAE40L), jz=Planet.point(gx,gz,desert.seed()^0xAE41L);
            int cx=(int)Math.floor((gx+.5+.3*jx)*cell), cz=(int)Math.floor((gz+.5+.3*jz)*cell);
            if((cx>>4)!=(x0>>4) || (cz>>4)!=(z0>>4))continue;
            if(zones.dominant(cx,cz)!=desert)continue;
            if(desert.weight(cx,cz)<.55)continue;
            if(desert.mesas()) {
                // 绿洲沿旧走廊宽度分布，绕开路面、崖脚和残台，防止从岩颈下方开挖。
                double offset=Math.abs(AeolianMesa.offset(desert,cx,cz));
                if(offset<17 || offset>desert.radius()*.16 || !oasisFloor(desert,cx,cz))continue;
            } else if(desert.corridor(cx,cz)>.25)continue;
            int yc=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,cx,cz)-1;
            if(yc<60)continue;
            if(desert.mesas() && !world.getBiome(p.set(cx,yc,cz)).is(PlateauBiome.DESERT))continue;
            int r=5+(int)Math.floor(4*(Planet.point(gx,gz,desert.seed()^0xAE42L)*.5+.5));
            int water=yc-1;
            // 碗形开挖：中心挖深 3 格、水深 2 格，边缘渐浅；水面低于岸缘一格，不会外溢。
            for(int dz=-r-2;dz<=r+2;dz++)for(int dx=-r-2;dx<=r+2;dx++) {
                double d=Math.hypot(dx,dz);
                int x=cx+dx, z=cz+dz;
                if(d<r) {
                    int bottom=yc-1-(int)Math.round(2.2*(1-(d/r)*(d/r)));
                    for(int y=bottom+1;y<=yc+2;y++)changed|=world.setBlock(p.set(x,y,z),Blocks.AIR.defaultBlockState(),2);
                    for(int y=bottom+1;y<=water;y++)changed|=world.setBlock(p.set(x,y,z),Blocks.WATER.defaultBlockState(),2);
                    changed|=world.setBlock(p.set(x,bottom,z),Blocks.SAND.defaultBlockState(),2);
                } else if(d<r+2.5) {
                    var soil=world.getBlockState(p.set(x,yc,z));
                    if(soil.is(BlockTags.TERRACOTTA) || soil.is(BlockTags.SAND) || AlpineSurface.natural(soil)) {
                        var rim=Planet.point(x,z,desert.seed()^0xAE43L)<0 ? Blocks.MOSS_BLOCK : Blocks.DIRT;
                        changed|=world.setBlock(p,rim.defaultBlockState(),2);
                        var above=world.getBlockState(p.set(x,yc+1,z));
                        if(above.isAir()) {
                            double roll=Planet.point(x,z,desert.seed()^0xAE44L);
                            if(roll>.62)changed|=world.setBlock(p,Blocks.FERN.defaultBlockState(),2);
                            else if(roll>.4)changed|=world.setBlock(p,Blocks.SHORT_GRASS.defaultBlockState(),2);
                        }
                    }
                }
            }
            // 岸缘树木与甘蔗。树根换泥土，树形交给原版配置；失败恢复原方块。
            int count=3+(int)Math.floor(3*(Planet.point(gx,gz,desert.seed()^0xAE45L)*.5+.5));
            for(int t=0;t<count;t++) {
                double ang=Math.TAU*Planet.point(gx*7+t,gz*13-t,desert.seed()^0xAE46L);
                int tx=cx+(int)Math.round(Math.cos(ang)*(r+1.5)), tz=cz+(int)Math.round(Math.sin(ang)*(r+1.5));
                int ty=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,tx,tz);
                var root=world.getBlockState(p.set(tx,ty-1,tz));
                if(!root.is(BlockTags.SAND) && !root.is(Blocks.DIRT) && !root.is(Blocks.MOSS_BLOCK))continue;
                if(!world.getBlockState(p.set(tx,ty,tz)).isAir())continue;
                var tree=trees.getOrThrow(Planet.point(tx,tz,desert.seed()^0xAE47L)>0
                        ? TreeFeatures.JUNGLE_TREE : TreeFeatures.ACACIA);
                world.setBlock(p.set(tx,ty-1,tz),Blocks.DIRT.defaultBlockState(),2);
                var random=RandomSource.create(desert.seed()^p.asLong()^0xAE48L);
                if(!tree.place(world,ctx.chunkGenerator(),random,p.set(tx,ty,tz)))
                    world.setBlock(p.set(tx,ty-1,tz),root,2);
                else changed=true;
            }
            for(int t=0;t<2;t++) {
                double ang=Math.TAU*Planet.point(gx*3+t,gz*5+t,desert.seed()^0xAE49L);
                int sx=cx+(int)Math.round(Math.cos(ang)*(r+.5)), sz=cz+(int)Math.round(Math.sin(ang)*(r+.5));
                int sy=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,sx,sz);
                var base=world.getBlockState(p.set(sx,sy-1,sz));
                if((base.is(Blocks.SAND) || base.is(Blocks.DIRT))
                        && Blocks.SUGAR_CANE.defaultBlockState().canSurvive(world,p.set(sx,sy,sz)))
                    changed|=world.setBlock(p,Blocks.SUGAR_CANE.defaultBlockState(),2);
            }
        }
        }
        return changed;
    }
}
