package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.synth.NormalNoise;

/**
 * alpha.41 在主世界装饰末尾处理露天山坡。气温取自当前世界，积雪与冰舌看坡度和凹凸。
 * 只改天然表层，避免重写其他模组的矿脉、树木和洞穴地物。
 */
final class AlpineSurface extends Feature<NoneFeatureConfiguration> {
    private static final int MIN_Y = 240; // 给林地和河谷留出完整的原生地表。
    private static final int RADIUS = 6; // 跨十二格看坡向，忽略单个台阶。
    private static final int SIDE = 16 + 2 * RADIUS;
    private static final ResourceKey<NormalNoise.NoiseParameters> DRIFT = key("snowline");
    private static final ResourceKey<NormalNoise.NoiseParameters> FOLDS = key("rock_folds");
    private static final ResourceKey<NormalNoise.NoiseParameters> MASSIF = key("massif");
    private static final ResourceKey<NormalNoise.NoiseParameters> OUTCROP = key("outcrop");

    private static ResourceKey<NormalNoise.NoiseParameters> key(String name) {
        return ResourceKey.create(Registries.NOISE, ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID, name));
    }

    AlpineSurface() { super(NoneFeatureConfiguration.CODEC); }

    @Override public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var world = context.level();
        if (world.getLevel().dimension() != Level.OVERWORLD
                || !(context.chunkGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.stable(NoiseGeneratorSettings.OVERWORLD)) return false;
        var chunk = world.getChunk(context.origin());
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        var settings = AtlasSettings.active;
        var planet = settings.planet();
        boolean changed = false;
        if (planet != null && settings.geography().canyonValleys() && settings.geography().openValleys()) {
            changed = CanyonSurface.place(world,planet,x0,z0);
            changed |= ShelteredCaves.place(world,chunk,planet);
        }
        boolean detailed=planet!=null && settings.geography().alpine() && settings.geography().detailedSlopes();
        int minY=detailed ? 110 : MIN_Y;
        boolean conifers=detailed && planet.zones()!=null && planet.zones().snowy();
        // 低地只在有针叶林候选群系的区块计算周边坡度，避免给海洋多读一整圈高度。
        var site=planet!=null && planet.zones()!=null && planet.zones().curved()
                ? HangingValleys.at(planet.valleys(),x0+8,z0+8) : null;
        boolean low=(site==null || !site.cascading()) && chunk.getHighestFilledSectionIndex() < chunk.getSectionIndex(minY)
                && (!conifers || !ConiferBelt.lowland(world,x0,z0));
        boolean foldsEnabled=planet!=null && planet.options().valley().passes();
        if(low && (!foldsEnabled || !SnowFold.present(chunk)))return changed;
        int[] heights = new int[SIDE*SIDE];
        // 先取雕刻前的岩面，树冠和刚铺过的薄雪不能影响相邻列的坡度。
        for (int j = 0; j < SIDE; j++) for (int i = 0; i < SIDE; i++) {
            int x = x0 + i - RADIUS, z = z0 + j - RADIUS;
            var near = world.getChunk(x >> 4, z >> 4);
            var type = near.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)
                    ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
            heights[j*SIDE+i] = near.getHeight(type, x & 15, z & 15);
        }
        // alpha.105 通过调色板补到的低海拔雪地只铺层雪，不改变原群系的植被与岩层。
        if(low)return changed | SnowFold.place(world,planet,x0,z0,heights,SIDE);
        var state = world.getLevel().getChunkSource().randomState();
        var climate = state.sampler().temperature();
        var drift = state.getOrCreateNoise(DRIFT);
        var folds = state.getOrCreateNoise(FOLDS);
        var mass = state.getOrCreateNoise(MASSIF);
        var veins = state.getOrCreateNoise(OUTCROP);
        var rift = AtlasSettings.active.rift();
        var zones = planet==null?null:planet.zones();
        var flora=zones!=null && zones.alpineFlanks() && chunk.getHighestFilledSectionIndex()>=chunk.getSectionIndex(zones.naturalFoothills()?200:495)
                ? new AlpineFlora() : null;
        var mantle = planet!=null && settings.geography().alpine()
                ? new AlpineMantle(world,planet,climate,drift,folds,mass,veins,flora) : null;
        var pos = new BlockPos.MutableBlockPos();
        for (int z = z0; z < z0+16; z++) for (int x = x0; x < x0+16; x++) {
            // 林冠和枝叶能高出地面十余格。先找承重地面，树干、矿石、积水仍由白名单排除。
            var surface = mantle==null ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES;
            int y = world.getHeight(surface, x, z) - 1;
            if (y < minY) continue;
            var top = world.getBlockState(pos.set(x,y,z));
            boolean dust = top.is(Blocks.SNOW) && top.getValue(SnowLayerBlock.LAYERS) == 1;
            if (dust) top = world.getBlockState(pos.set(x,--y,z));
            if (y < minY || !natural(top) && !(zones!=null && zones.alpineFlanks() && mountainMaterial(top))) continue;
            // 已铺好的冰舌也属于天然材料，山体覆土不能再次把它涂成草皮或岩石。
            if(site!=null && site.cascading() && (top.is(Blocks.PACKED_ICE) || top.is(Blocks.BLUE_ICE)
                    || top.is(Blocks.SNOW_BLOCK))) {
                var c=CliffProfile.at(site,x,z);
                if(c!=null && c.waterBasin() && y<=c.waterline()+1)continue;
            }
            boolean planted=false;
            if (mantle!=null && !dust) {
                var above=world.getBlockState(pos.set(x,y+1,z));
                dust=above.is(Blocks.SNOW) && above.getValue(SnowLayerBlock.LAYERS)==1;
                planted=detailed && above.getBlock() instanceof net.minecraft.world.level.block.BushBlock;
                if(planted && site!=null && site.massifs() && AlpineFeatures.foreign(above))continue;
                if (!planted && !dust && !above.isAir() && !above.is(net.minecraft.tags.BlockTags.LEAVES)) continue;
            }
            int k = (z-z0+RADIUS)*SIDE + x-x0+RADIUS;
            int west = heights[k-RADIUS], east = heights[k+RADIUS];
            int north = heights[k-RADIUS*SIDE], south = heights[k+RADIUS*SIDE];
            double slope = detailed ? SlopeCover.slope(heights,k,SIDE)
                    : Math.hypot(east-west, south-north) / (2*RADIUS);
            // 凹沟蓄雪，凸脊易露岩。截断洞口或悬崖造成的极值，免得整圈出现亮边。
            double hollow = Math.clamp(((north+south+east+west)*0.25-heights[k])/RADIUS,-1,1);
            if (mantle!=null) {
                if (y<MIN_Y && slope<=.64 && (zones==null || !zones.naturalFoothills() || y<164
                        || HangingValleys.at(planet.valleys(),x,z)==null)) continue;
                double crown = rift==null ? 0 : rift.weight(x,z);
                changed |= mantle.paint(pos,x,y,z,heights,k,SIDE,slope,hollow,crown,dust,detailed,planted);
                continue;
            }
            double belt = drift.getValue(x,0,z);
            double grain = folds.getValue(x, y*0.26, z);
            double cold = -climate.compute(new DensityFunction.SinglePointContext(x,y,z));
            double crown = rift == null ? 0 : rift.weight(x,z);
            // 低处先让陡岩露出，缓坡和温暖地区保留土层。
            // alpha.54 高原的缓坡保留原有草皮，避开露岩带和顶部积雪。
            double turf = zones==null?0:zones.highland(x,y,z)
                    * Math.clamp(1-slope/0.65,0,1)*Math.clamp((.75-cold)/.45,0,1);
            if (y < 390 + 95*turf - 80*Math.min(1.5,slope) - 65*belt - 40*grain - 70*cold - 80*crown) continue;
            // 雪线以中纬山地为基准，迎风坡先消雪，背风沟中的冰舌可伸到雪线下方。
            double frost = (y-520)/370.0 + 0.55*cold + 0.75*belt + 0.34*grain
                    + 0.65*hollow - 0.66*slope + 0.85*crown + 0.10*(north-south)/(2*RADIUS);
            double flow = hollow + 0.75*belt - 0.55*grain + 0.35*crown;
            boolean frozen = frost > 0 && (cold > -0.1 || crown > 0.5);
            boolean ice = frozen && flow > 0.45;
            int cover = frozen ? Math.clamp(1 + (int)(3*frost + 2*Math.max(0,hollow)),1,7) : 0;
            // 岩层沿山体斜穿，厚度随坡度和局部褶皱变化，避免每个台阶重复同一截面。
            int depth = Math.clamp(8 + (int)(3*grain + 2*slope),5,16);
            double province = mass.getValue(x, y*0.5, z);
            for (int d = 0; d < depth; d++) {
                var old = world.getBlockState(pos.set(x,y-d,z));
                if (!natural(old)) break;
                Block next;
                if (d < cover) {
                    if (ice) next = flow > 0.92 && d <= 2 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
                    else next = d > 2 && flow > 0.1 ? Blocks.PACKED_ICE : Blocks.SNOW_BLOCK;
                } else {
                    double rock = province + 0.48*veins.getValue(x, (y-d)*0.85, z) + 0.16*grain;
                    next = rock > 0.48 ? Blocks.BLACKSTONE : rock > -0.12 ? Blocks.DEEPSLATE
                            : rock > -0.45 ? Blocks.ANDESITE : y < 520 ? Blocks.GRANITE : Blocks.STONE;
                }
                if (!old.is(next)) changed |= world.setBlock(pos,next.defaultBlockState(),2);
            }
            // 只移走本列覆盖岩面或冰面的单层浮雪，不挖空山体。
            if (dust && (!frozen || ice)) changed |= world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
        }
        if(site!=null)changed|=FoothillFlora.grow(context,site,x0,z0,state,heights,SIDE);
        if (flora!=null) changed|=flora.grow(world,context.chunkGenerator(),context.random(),planet.seed(),x0,z0);
        if(conifers)changed|=ConiferBelt.grow(context,planet,x0,z0,state,heights,SIDE);
        if (planet!=null && !planet.valleys().isEmpty()) changed|=CliffGarden.place(world,planet,x0,z0,climate);
        if(site!=null && site.watersheds()) {
            changed|=AlpineGardens.place(context,planet,site,x0,z0,heights,SIDE);
            changed|=site.relief().massif().pinnacle(site).place(world,site,x0,z0);
            // alpha.111 仅写本区块的露天景观。树木、融雪与薄雪层沿用原有顺序。
            if(site.valleyScale().expedition()) {
                changed|=site.relief().massif().landmarks(site).place(world,site,planet.pole(),x0,z0,heights,SIDE);
                changed|=AlpineLandmarks.prune(world,site,x0,z0);
            }
        }
        if(planet!=null && zones!=null && planet.options().valley().crests() && flora!=null)
            changed|=HighlandFlora.understory(world,planet,site,x0,z0,heights,SIDE);
        // alpha.105 最后才铺细雪，不参与树木选址。所有主世界露天雪坡都用相同的薄层过渡。
        if(foldsEnabled)
            changed|=SnowFold.place(world,planet,x0,z0,heights,SIDE);
        return changed;
    }

    // 维护提示：新增可覆盖岩石时要排除需保留的矿石和其他模组装饰，防止后处理把它们埋掉。
    static boolean mountainMaterial(BlockState s) {
        return natural(s) || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF);
    }

    static boolean natural(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.DIORITE) || s.is(Blocks.GRANITE)
                || s.is(Blocks.BLACKSTONE) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.GRAVEL)
                || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT)
                || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.PACKED_ICE) || s.is(Blocks.BLUE_ICE);
    }
}
