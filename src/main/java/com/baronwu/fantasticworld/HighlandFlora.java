package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.levelgen.Heightmap;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.101 在高原与冰冠自身的地物生成后补植。保留 BFW 的气候、矿物和群系标识。
 * 只看已注册的单格植物，按真实基质再问一次能否存活。未装对应模组时不写方块。
 */
final class HighlandFlora {
    private HighlandFlora() {}

    private static final ResourceLocation[] MEADOW=plants("biomesoplenty:violet","biomesoplenty:wildflower",
            "regions_unexplored:blue_lupine","regions_unexplored:grass_sprouts",
            "natures_spirit:anemone","natures_spirit:purple_heather","natures_spirit:bluebell");
    private static final ResourceLocation[] COLD=plants("regions_unexplored:frozen_grass",
            "regions_unexplored:white_snowbelle","regions_unexplored:grass_sprouts",
            "natures_spirit:white_heather","biomesoplenty:white_lavender");

    private static ResourceLocation[] plants(String... names) {
        return java.util.Arrays.stream(names).map(ResourceLocation::parse).toArray(ResourceLocation[]::new);
    }

    static boolean understory(WorldGenLevel world,Planet planet,Site site,int x0,int z0,int[] heights,int side) {
        boolean changed=false;
        int pad=(side-16)/2;
        var p=new BlockPos.MutableBlockPos();
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            // 按整片花丛选种，先筛稀疏候选再读地面。种植成败不消耗后续树木的随机数。
            double roll=.5+.5*Planet.point(x,z,planet.seed()^10130);
            if(roll>.15)continue;
            int index=x-x0+pad+(z-z0+pad)*side;
            if(heights[index]<370 || SlopeCover.slope(heights,index,side)>.63)continue;
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(Math.abs(y-heights[index])>2 || !world.isEmptyBlock(p.set(x,y+1,z)))continue;
            var ground=world.getBlockState(p.setY(y));
            boolean grass=ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.PODZOL);
            if(!grass && !ground.is(Blocks.SNOW_BLOCK))continue;
            var biome=world.getBiome(p);
            boolean cold=biome.is(PlateauBiome.ICE);
            if(!cold && (!grass || !biome.is(PlateauBiome.KEY)))continue;
            if(cold && (site==null || AlpineClimate.above(planet,site,x,y,z)>112 || roll>.058))continue;
            if(site!=null && site.crests() && site.divide().trailDistance(site,site.along(x,z),site.across(x,z))<9)continue;
            double patch=Planet.noise(x/31.,z/39.,planet.seed()^10131);
            if(patch<-.09 || roll>.05+.15*patch)continue;
            var choices=cold?COLD:MEADOW;
            int start=Math.floorMod((int)Math.floor(13*Planet.noise(x/59.,z/71.,planet.seed()^10132)),choices.length);
            p.setY(y+1);
            for(int j=0;j<choices.length;j++) {
                var block=BuiltInRegistries.BLOCK.getOptional(choices[(start+j)%choices.length]).orElse(null);
                if(block==null || block instanceof DoublePlantBlock)continue;
                var plant=block.defaultBlockState();
                if(!plant.canSurvive(world,p))continue;
                changed|=world.setBlock(p,plant,2);
                break;
            }
        }
        return changed;
    }
}
