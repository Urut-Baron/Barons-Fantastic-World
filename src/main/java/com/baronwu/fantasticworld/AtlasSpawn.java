package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.event.level.LevelEvent;

final class AtlasSpawn {
    record Choice(String folder, long seed, int x, int z) {}
    static volatile Choice pending;

    static void place(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension()!=Level.OVERWORLD) return;
        Choice c=pending;
        pending=null;
        if (c==null || level.getServer().isDedicatedServer() || c.seed()!=level.getSeed()
                || !level.getServer().getWorldPath(LevelResource.ROOT).normalize().getFileName().toString().equals(c.folder())) return;
        for (int radius=0;radius<=64;radius+=4) {
            for (int x=-radius;x<=radius;x+=4) for (int z=-radius;z<=radius;z+=4) {
                if (Math.max(Math.abs(x),Math.abs(z))!=radius) continue;
                BlockPos feet=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,new BlockPos(c.x()+x,0,c.z()+z));
                var floor=level.getBlockState(feet.below());
                if (!floor.isFaceSturdy(level,feet.below(),net.minecraft.core.Direction.UP) ||
                        floor.is(Blocks.MAGMA_BLOCK) || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE) ||
                        floor.is(Blocks.POWDER_SNOW) || floor.is(BlockTags.LEAVES) || !level.getBlockState(feet).isAir() ||
                        !level.getBlockState(feet.above()).isAir()) continue;
                level.setDefaultSpawnPos(feet,0);
                event.setCanceled(true);
                return;
            }
        }
    }
}
