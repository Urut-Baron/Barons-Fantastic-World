package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

final class AtlasSpawn {
    record Choice(String folder, long seed, int x, int z) {}
    static volatile Choice pending;
    private static Choice starting;

    static void onCreate(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        Choice choice = pending;
        pending = null;
        starting = null;
        // alpha.13: 只校验存档目录。以前还要求世界种子与预览种子完全相等，
        // 但种子框留空时创建世界会重新取随机种子，坐标其实仍然可用，比对只会让选择静默失效。
        if (choice != null && folder(level.getServer()).equals(choice.folder()))
            starting = choice;
    }

    private static String folder(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).normalize().getFileName().toString();
    }

    static void onStarted(ServerStartedEvent event) {
        Choice choice = starting;
        starting = null;
        if (choice == null) return;
        ServerLevel level = event.getServer().overworld();
        if (!folder(event.getServer()).equals(choice.folder())) return;
        // alpha.13: 以前只扫选中点所在的那一个区块，且把范围限制在该区块内；
        // 点在区块边界时几乎扫不到格子，结果就是"选了出生点却没有效果"。
        // 现在按区块取列，跨区块也照常检查。
        var wrap = AtlasWrap.read(event.getServer().getWorldData(), level.dimension());
        for (int radius=0; radius<=24; radius++)
            for (int dz=-radius; dz<=radius; dz++)
                for (int dx=-radius; dx<=radius; dx++) {
                    if (Math.max(Math.abs(dx),Math.abs(dz)) != radius) continue;
                    int x = wrap.x().canonical(choice.x()+dx), z = wrap.z().canonical(choice.z()+dz);
                    var chunk = level.getChunk(x >> 4, z >> 4);
                    int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z) + 1;
                    var feet = new BlockPos(x,y,z);
                    if (y <= level.getMinBuildHeight() || y+1 >= level.getMaxBuildHeight()) continue;
                    var floor = chunk.getBlockState(feet.below());
                    if (!floor.isFaceSturdy(level,feet.below(),Direction.UP) || floor.is(Blocks.MAGMA_BLOCK)
                            || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE)
                            || floor.is(Blocks.SOUL_CAMPFIRE)
                            || floor.is(Blocks.POWDER_SNOW) || floor.is(BlockTags.LEAVES)
                            || !chunk.getBlockState(feet).isAir() || !chunk.getBlockState(feet.above()).isAir()) continue;
                    level.setDefaultSpawnPos(feet,0);
                    return;
                }
    }

    static void clear() { pending = null; starting = null; }
}
