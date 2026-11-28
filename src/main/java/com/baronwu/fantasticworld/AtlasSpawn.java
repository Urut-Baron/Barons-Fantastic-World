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
        if (choice != null && choice.seed() == level.getSeed() && folder(level.getServer()).equals(choice.folder()))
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
        if (choice.seed() != level.getSeed() || !folder(event.getServer()).equals(choice.folder())) return;
        // Spawn preparation has finished. Load at most the selected chunk to inspect its actual surface.
        var chunk = level.getChunk(choice.x() >> 4, choice.z() >> 4);
        for (int radius=0; radius<16; radius++)
            for (int dz=-radius; dz<=radius; dz++)
                for (int dx=-radius; dx<=radius; dx++) {
                    if (Math.max(Math.abs(dx),Math.abs(dz)) != radius) continue;
                    int x = choice.x()+dx, z = choice.z()+dz;
                    if ((x >> 4) != chunk.getPos().x || (z >> 4) != chunk.getPos().z) continue;
                    int y = chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z) + 1;
                    var feet = new BlockPos(x,y,z);
                    if (y <= level.getMinBuildHeight() || y+1 >= level.getMaxBuildHeight()) continue;
                    var floor = chunk.getBlockState(feet.below());
                    if (!floor.isFaceSturdy(level,feet.below(),Direction.UP) || floor.is(Blocks.MAGMA_BLOCK)
                            || floor.is(Blocks.CACTUS) || floor.is(Blocks.CAMPFIRE) || floor.is(Blocks.SOUL_CAMPFIRE)
                            || floor.is(Blocks.POWDER_SNOW) || floor.is(BlockTags.LEAVES)
                            || !chunk.getBlockState(feet).isAir() || !chunk.getBlockState(feet.above()).isAir()) continue;
                    level.setDefaultSpawnPos(feet,0);
                    return;
                }
    }

    static void clear() { pending = null; starting = null; }
}
