package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.ISeedReader;
import net.minecraft.world.gen.ChunkGenerator;
import net.minecraft.world.gen.Heightmap;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.NoFeatureConfig;

import java.util.Random;

public final class RiftValleyFeature extends Feature<NoFeatureConfig> {
    private static final BlockState AIR = Blocks.AIR.defaultBlockState();
    private static final BlockState STONE = Blocks.STONE.defaultBlockState();
    private static final BlockState ANDESITE = Blocks.ANDESITE.defaultBlockState();
    private static final BlockState GRANITE = Blocks.GRANITE.defaultBlockState();
    private static final BlockState GRAVEL = Blocks.GRAVEL.defaultBlockState();
    private static final BlockState DIRT = Blocks.DIRT.defaultBlockState();
    private static final BlockState GRASS_BLOCK = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final BlockState SNOW_BLOCK = Blocks.SNOW_BLOCK.defaultBlockState();
    private static final BlockState PACKED_ICE = Blocks.PACKED_ICE.defaultBlockState();
    private static final BlockState WATER = Blocks.WATER.defaultBlockState();

    public RiftValleyFeature(final Codec<NoFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean place(final ISeedReader world,
                         final ChunkGenerator generator,
                         final Random random,
                         final BlockPos origin,
                         final NoFeatureConfig config) {
        int chunkMinX = origin.getX() & ~15;
        int chunkMinZ = origin.getZ() & ~15;
        long seed = world.getSeed();
        boolean changed = false;
        BlockPos.Mutable mutable = new BlockPos.Mutable();

        for (int localX = 0; localX < 16; localX++) {
            int x = chunkMinX + localX;
            for (int localZ = 0; localZ < 16; localZ++) {
                int z = chunkMinZ + localZ;
                int naturalSurface = world.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
                RiftTerrainMath.ColumnProfile profile = RiftTerrainMath.sample(seed, x, z, naturalSurface);
                if (!profile.isAffected()) {
                    continue;
                }

                shapeColumn(world, mutable, x, z, naturalSurface, profile);
                addValleyDetail(world, mutable, seed, x, z, profile);
                changed = true;
            }
        }
        return changed;
    }

    private static void shapeColumn(final ISeedReader world,
                                    final BlockPos.Mutable pos,
                                    final int x,
                                    final int z,
                                    final int naturalSurface,
                                    final RiftTerrainMath.ColumnProfile profile) {
        int target = profile.getTargetSurface();

        if (naturalSurface > target) {
            for (int y = naturalSurface; y > target; y--) {
                set(world, pos, x, y, z, AIR);
            }
        } else if (naturalSurface < target) {
            for (int y = Math.max(1, naturalSurface + 1); y <= target; y++) {
                set(world, pos, x, y, z, cliffBlock(seedBand(x, y, z)));
            }
        }

        if (profile.isRiver()) {
            set(world, pos, x, target, z, GRAVEL);
            set(world, pos, x, target + 1, z, WATER);
            return;
        }

        if (profile.getDistance() <= RiftTerrainMath.FLOOR_RADIUS) {
            set(world, pos, x, target, z, GRASS_BLOCK);
            for (int depth = 1; depth <= 3; depth++) {
                set(world, pos, x, target - depth, z, DIRT);
            }
        } else if (target >= 174) {
            set(world, pos, x, target, z, SNOW_BLOCK);
            set(world, pos, x, target - 1, z, PACKED_ICE);
            set(world, pos, x, target - 2, z, PACKED_ICE);
        } else {
            set(world, pos, x, target, z, cliffBlock(seedBand(x, target, z)));
        }
    }

    private static void addValleyDetail(final ISeedReader world,
                                        final BlockPos.Mutable pos,
                                        final long seed,
                                        final int x,
                                        final int z,
                                        final RiftTerrainMath.ColumnProfile profile) {
        if (profile.isRiver() || profile.getDistance() > RiftTerrainMath.FLOOR_RADIUS) {
            return;
        }

        int hash = seedBand(x + (int) seed, profile.getTargetSurface(), z - (int) (seed >>> 32));
        if (Math.floorMod(hash, 23) == 0) {
            BlockState plant = Math.floorMod(hash, 3) == 0
                    ? Blocks.FERN.defaultBlockState()
                    : Blocks.GRASS.defaultBlockState();
            int plantY = profile.getTargetSurface() + 1;
            pos.set(x, plantY, z);
            if (world.isEmptyBlock(pos)) {
                world.setBlock(pos, plant, 2);
            }
        }
    }

    private static BlockState cliffBlock(final int band) {
        int stripe = Math.floorMod(band, 17);
        if (stripe == 0 || stripe == 1) {
            return ANDESITE;
        }
        if (stripe == 8) {
            return GRANITE;
        }
        return STONE;
    }

    private static int seedBand(final int x, final int y, final int z) {
        int value = x * 73428767 ^ z * 912931 ^ y * 42349;
        value ^= value >>> 13;
        return value;
    }

    private static void set(final ISeedReader world,
                            final BlockPos.Mutable pos,
                            final int x,
                            final int y,
                            final int z,
                            final BlockState state) {
        if (y > 0 && y < 256) {
            pos.set(x, y, z);
            world.setBlock(pos, state, 2);
        }
    }
}
