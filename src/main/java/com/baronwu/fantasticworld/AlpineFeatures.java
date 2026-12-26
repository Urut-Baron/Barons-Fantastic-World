package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import java.util.ArrayList;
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

    // alpha.86 两种高山草的根基由 RU 数据标签决定。未安装、标签缺失或被整合包改写时保留原土。
    private static final ResourceLocation FROZEN_GRASS=ResourceLocation.parse("regions_unexplored:frozen_grass");
    private static final ResourceLocation SPROUTS=ResourceLocation.parse("regions_unexplored:grass_sprouts");
    private static final TagKey<Block> FROZEN_SOIL=TagKey.create(Registries.BLOCK,FROZEN_GRASS.withPrefix("supports/"));
    private static final TagKey<Block> SPROUT_SOIL=TagKey.create(Registries.BLOCK,SPROUTS.withPrefix("supports/"));

    // 邻区块的冰刺、岩斑会在本区块装饰结束后越界写入。只在新区块首次转为完整区块时收尾。
    // ChunkEvent.Load 仍处在 ChunkStatusTasks.full 的区块生成任务里，此时直接写方块会让
    // Sable 的 LevelChunk.setBlockState 物理钩子同步调用 Level.getChunk 读取邻域；而当前区块
    // 要等这个任务结束才算完成，服务端主线程就会等待尚未返回的自己，导致整个集成服务器死锁。
    // 因此事件里只读当前区块并登记改动，真正的写入必须排到当前区块任务返回之后再做。
    private record SnowPlantFix(BlockPos pos,BlockState plant,BlockState ground,BlockState support) {}

    static void finishSnowPlants(ChunkEvent.Load event) {
        if(!event.isNewChunk() || !(event.getLevel() instanceof ServerLevel level)
                || level.dimension()!=Level.OVERWORLD)return;
        var planet=AtlasSettings.active.planet();
        if(planet==null || !planet.options().valley().faces() || planet.zones()==null || !planet.zones().snowy()
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.stable(NoiseGeneratorSettings.OVERWORLD))return;
        var chunk=event.getChunk();
        if(chunk.getHighestFilledSectionIndex()<chunk.getSectionIndex(210))return;
        int x0=chunk.getPos().getMinBlockX(),z0=chunk.getPos().getMinBlockZ();
        var site=HangingValleys.at(planet.valleys(),x0+8,z0+8);
        if(site==null || !site.faces())return;
        var fixes=new ArrayList<SnowPlantFix>();
        var pos=new BlockPos.MutableBlockPos();
        for(int i=0;i<16;i++)for(int j=0;j<16;j++) {
            int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,i,j);
            if(y<210)continue;
            int x=x0+i,z=z0+j;
            var plant=chunk.getBlockState(pos.set(x,y+1,z));
            if(!(plant.getBlock() instanceof BushBlock) || AlpineClimate.above(planet,site,x,y,z)<0)continue;
            var old=chunk.getBlockState(pos.setY(y));
            var support=coldSupport(plant,old);
            if(support==old)continue;
            var c=CliffProfile.at(site,x,z);
            // 谷源陡坡被邻区块的装饰切去二十余格时，冻草脚下也需要真实雪块。
            // 仍只处理露天表层、已知植株和天然基质，不改矿石、模组作物或水面。
            int tolerance=site.saddles()?36:12;
            if(c!=null && !c.waterBasin() && c.blend()>=.90 && Math.abs(y-c.floor())<tolerance)
                fixes.add(new SnowPlantFix(new BlockPos(x,y,z),plant,old,support));
        }
        if(fixes.isEmpty())return;
        var server=level.getServer();
        // alpha.97: 改用 tell 而不是 execute。BlockableEventLoop.execute 在"同一线程且不在
        // 可重入 managedBlock 里"时会就地 run()（scheduleExecutables() 返回 false）；而
        // ChunkEvent.Load 正是在主线程的区块生成任务里触发，于是 execute 会立刻执行 setBlock，
        // 仍卡在本区块任务内 → Sable 读邻区块 → 等待尚未完成的自己，死锁依旧（alpha.90 的
        // execute 延后因此从未生效，活进程线程转储证实）。tell 无条件入队 pendingRunnables，
        // 任务要等当前区块任务返回、ChunkStatusTasks.full 的 future 完成后才由主循环取出执行，
        // 届时 Sable 再查询邻区块不会再等待自身。MinecraftServer 的队列元素是 TickTask，
        // 这里显式包一层（等价于 execute 决定排队时内部 wrapRunnable 的做法），而不是传 lambda。
        server.tell(new TickTask(server.getTickCount(), () -> {
            for(var fix:fixes) {
                // 延后执行期间区块可能卸载，植株或基质也可能被其他模组改写；上下文变了就跳过，
                // 避免把已经变化的地表覆盖回这次补植的结果。
                if(!level.isLoaded(fix.pos) || !level.getBlockState(fix.pos).equals(fix.ground)
                        || !level.getBlockState(fix.pos.above()).equals(fix.plant))continue;
                // 此时新区块可能已发给客户端，需要显式同步；这里只更新客户端，保持原先不触发
                // 邻方块更新的行为，高度图、光照等仍由 Level.setBlock 正常维护。
                level.setBlock(fix.pos,fix.support,Block.UPDATE_CLIENTS);
            }
        }));
    }

    static BlockState coldSupport(BlockState plant,BlockState ground) {
        boolean grass=ground.is(Blocks.GRASS_BLOCK);
        if(grass && (plant.is(Blocks.BROWN_MUSHROOM) || plant.is(Blocks.RED_MUSHROOM)))
            return Blocks.SNOW_BLOCK.defaultBlockState();
        var id=BuiltInRegistries.BLOCK.getKey(plant.getBlock());
        // 只允许天然覆土、山岩和冰雪，跳过矿石与模组基质。
        if(!AlpineSurface.mountainMaterial(ground))return ground;
        if(id.equals(FROZEN_GRASS) && (grass || !ground.is(FROZEN_SOIL))
                && Blocks.SNOW_BLOCK.defaultBlockState().is(FROZEN_SOIL))
            return Blocks.SNOW_BLOCK.defaultBlockState();
        if(id.equals(SPROUTS) && (grass || !ground.is(SPROUT_SOIL))
                && Blocks.ANDESITE.defaultBlockState().is(SPROUT_SOIL))
            return Blocks.ANDESITE.defaultBlockState();
        return ground;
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
