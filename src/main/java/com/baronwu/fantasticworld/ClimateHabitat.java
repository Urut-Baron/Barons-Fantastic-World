package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.Tags.Biomes;

/**
 * alpha.103 在 PlateauBiome 覆盖前保留区域模组实际选中的陆地群系。
 * 使用本世界的标签和气候，不搬运其他群系的地物、刷怪表，也不跨世界缓存 Holder。
 */
public final class ClimateHabitat {
    private ClimateHabitat() {}

    static boolean underground(Holder<Biome> biome) {
        return biome.is(Biomes.IS_CAVE) || biome.is(Biomes.IS_UNDERGROUND)
                || biome.is(net.minecraft.world.level.biome.Biomes.LUSH_CAVES)
                || biome.is(net.minecraft.world.level.biome.Biomes.DRIPSTONE_CAVES)
                || biome.is(net.minecraft.world.level.biome.Biomes.DEEP_DARK);
    }

    // 基础温度是群系属性，不能把气候噪声直接当温度。保留有降水的温凉台地，
    // 冰冠则要求原生雪区，避免把高海拔才临时降雪的温带森林带到山顶。
    static boolean matches(boolean ice,float temperature,boolean precipitation,boolean snowy,boolean hot) {
        if(!precipitation || hot || !Float.isFinite(temperature))return false;
        return ice ? temperature<.15f || snowy && temperature<=.3f
                : !snowy && temperature>=.25f && temperature<=1.05f;
    }

    static boolean keep(Holder<Biome> biome,boolean ice) {
        if(!AtlasSettings.active.climateHabitats() || biome.getKey()==null)return false;
        String id=biome.getKey().location().getNamespace();
        if(id.equals("minecraft") || id.equals(BaronsFantasticWorld.ID))return false;
        if(biome.is(BiomeTags.IS_OCEAN) || biome.is(BiomeTags.IS_RIVER) || biome.is(BiomeTags.IS_BEACH)
                || biome.is(Biomes.IS_OCEAN) || biome.is(Biomes.IS_RIVER) || biome.is(Biomes.IS_BEACH)
                || biome.is(Biomes.IS_SWAMP) || biome.is(Biomes.IS_DESERT) || biome.is(Biomes.IS_BADLANDS)
                || biome.is(Biomes.IS_VOID) || underground(biome))return false;
        var climate=biome.value();
        return matches(ice,climate.getBaseTemperature(),climate.hasPrecipitation(),
                biome.is(Biomes.IS_SNOWY),biome.is(Biomes.IS_HOT));
    }

    // 1.21.1 在区块西北角的世界顶端取初始动物群系。垂直分带后该点可能在高原上空。
    // 只在本区块中心读已完成的高度图，原版仍决定抽取概率、落点、亮度与实体许可。
    public static BlockPos spawnSample(WorldGenRegion region,BlockPos original) {
        var settings=AtlasSettings.active;
        if(!settings.climateHabitats() || settings.planet()==null || region.getLevel().dimension()!=Level.OVERWORLD
                || original.getY()!=region.getMaxBuildHeight()-1)return original;
        var chunk=region.getCenter();
        int x=chunk.getMiddleBlockX(),z=chunk.getMiddleBlockZ();
        int y=region.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z);
        return y<=region.getMinBuildHeight() || y>=region.getMaxBuildHeight()?original:new BlockPos(x,y,z);
    }
}
