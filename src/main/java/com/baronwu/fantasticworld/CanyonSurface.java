package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/** 只给露天的峡谷岩壁和谷底上色，保留原有植被、积雪和群系。 */
final class CanyonSurface {
    private CanyonSurface() {}

    static boolean place(WorldGenLevel world, Planet planet, int x0, int z0) {
        var zones = planet.zones();
        if (zones == null || planet.options().plateau().weight() == 0) return false;
        var pos = new BlockPos.MutableBlockPos();
        long seed = planet.seed();
        boolean changed = false;
        for (int z=z0; z<z0+16; z++) for (int x=x0; x<x0+16; x++) {
            var valley = zones.section(x,z);
            if (valley.weight() < .08 || zones.fjord(x,z) > .1) continue;
            int y = world.getHeight(Heightmap.Types.WORLD_SURFACE,x,z)-1;
            if (y < 70 || y > 440) continue;
            var top = world.getBlockState(pos.set(x,y,z));
            boolean red = top.is(Blocks.TERRACOTTA) || top.is(Blocks.RED_SAND);
            if (!red && !soil(top)) continue;
            var biome = world.getBiome(pos).value();
            if (!biome.warmEnoughToRain(pos)) continue;
            double grain = Planet.noise(x/21.,z/21.,seed^0xe72bL);
            double patch = .62*grain + .38*Planet.noise(x/6.,z/6.,seed^0x9f24L);
            double roll = .5+.5*Planet.point(x,z,seed^0x42e4L);
            if (valley.weight() < .15+.24*roll) continue;
            // 横断面两侧的陡坡露出岩石，局部缓台仍可长草。不把石层铺到裸露矿脉上。
            int gradient = Math.max(Math.abs(ground(world,x-3,z)-ground(world,x+3,z)),
                    Math.abs(ground(world,x,z-3)-ground(world,x,z+3)));
            if (gradient >= 5 && valley.floor() < .45) {
                if (red) continue;
                for (int d=0; d<Math.min(gradient+1,14); d++) {
                    if (!soil(world.getBlockState(pos.set(x,y-d,z)))) break;
                    double rock = grain+.55*Planet.noise((x+.7*(y-d))/17.,z/18.,seed^0x11d7L);
                    Block face = rock>.32 ? Blocks.ANDESITE : rock<-.48 ? Blocks.GRANITE : Blocks.STONE;
                    changed |= world.setBlock(pos,face.defaultBlockState(),2);
                }
                continue;
            }
            if (valley.floor() < .42+.3*roll || gradient>3) continue;
            // 海拔带随岩层弯曲，冷凉的源头以碎石为主。干热谷口保留红土和陶瓦。
            double altitude = y+30*grain+12*patch;
            Block ground = null, plant = null;
            if (altitude > 199 && !red) {
                if (patch > .16) ground = Blocks.ANDESITE;
                else if (patch > -.34) ground = Blocks.GRAVEL;
                else if (roll < .09 && top.is(Blocks.GRASS_BLOCK)) plant = Blocks.SHORT_GRASS;
            } else if (!biome.hasPrecipitation() || red) {
                if (red && patch > .19) ground = Blocks.RED_SAND;
                else if (!red && patch > .1) ground = Blocks.COARSE_DIRT;
                if (roll < .023) plant = Blocks.DEAD_BUSH;
            } else if (altitude > 149) {
                if (patch > .28) ground = Blocks.COARSE_DIRT;
                else if (patch < -.34) ground = Blocks.GRAVEL;
                else if (roll < .15) plant = patch < 0 ? Blocks.FERN : Blocks.SHORT_GRASS;
            } else {
                if (patch > .09) ground = Blocks.MOSS_BLOCK;
                else if (patch > -.3) ground = Blocks.GRASS_BLOCK;
                if (roll < .025 && patch > .25) plant = Blocks.FLOWERING_AZALEA;
                else if (roll < .23) plant = patch > .09 ? Blocks.FERN : Blocks.SHORT_GRASS;
            }
            if (ground != null && !top.is(ground)) {
                if ((ground == Blocks.RED_SAND || ground == Blocks.GRAVEL)
                        && !world.getBlockState(pos.below()).isSolidRender(world,pos.below())) continue;
                changed |= world.setBlock(pos,ground.defaultBlockState(),2);
            }
            if (plant != null && world.isEmptyBlock(pos.set(x,y+1,z))
                    && plant.defaultBlockState().canSurvive(world,pos))
                changed |= world.setBlock(pos,plant.defaultBlockState(),2);
        }
        return changed;
    }

    private static int ground(WorldGenLevel world,int x,int z) {
        var chunk = world.getChunk(x>>4,z>>4);
        var type = chunk.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG)
                ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        return chunk.getHeight(type,x&15,z&15);
    }

    private static boolean soil(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.COARSE_DIRT)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.STONE) || s.is(Blocks.ANDESITE)
                || s.is(Blocks.GRANITE) || s.is(Blocks.DIORITE);
    }
}
