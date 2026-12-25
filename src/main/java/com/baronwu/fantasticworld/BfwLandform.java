package com.baronwu.fantasticworld;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;

/**
 * 供其他模组按主世界方块 X、Z 查询 BFW 规划的地表地形，不加载区块。
 * 与实际群系、是否覆雪及地下洞穴分别判断。未启用或不在各地形区内时返回 NONE。
 */
public enum BfwLandform {
    NONE, PLATEAU, VALLEY, SNOW_MOUNTAIN, AEOLIAN_DESERT;

    public static BfwLandform surfaceAt(ServerLevel level,int x,int z) {
        var settings=AtlasSettings.active;
        if(level.dimension()!=Level.OVERWORLD || !settings.enabled() || settings.planet()==null
                || level.getSeed()!=settings.planet().seed()
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator noise)
                || !noise.stable(NoiseGeneratorSettings.OVERWORLD))return NONE;
        return surfaceAt(settings.planet(),x,z);
    }

    static BfwLandform surfaceAt(Planet planet,int x,int z) {
        var zones=planet.zones();
        if(zones==null || !zones.plateauPeaks())return NONE;
        var s=HangingValleys.at(planet.valleys(),x,z);
        if(s!=null && s.divided()) {
            var c=CliffProfile.at(s,x,z);
            if(c!=null && c.blend()>=.90) {
                if(!c.waterBasin() && zones.snowy() && c.floor()>=AlpineClimate.line(s,planet.pole(),x,z)
                        -AlpineClimate.FRINGE)return SNOW_MOUNTAIN;
                // 谷肩与谷底可共用同一片原版或第三方森林，绝不能把整片森林注册成山谷。
                double u=s.along(x,z),v=s.across(x,z);
                if(u<=AlpineDivide.PLAIN*s.divide().scale() && FoothillFlora.coverage(s,u,v)>.12)
                    return VALLEY;
            }
        }
        // alpha.91 风蚀沙漠独立于高原门控，足迹中心权重过半即认定。alpha.93 多斑块取主导沙漠。
        var aeolian=zones.dominant(x,z);
        if(aeolian!=null && aeolian.weight(x,z)>=.5)return AEOLIAN_DESERT;
        return PlateauBiome.tableAt(planet,x,z)?PLATEAU:NONE;
    }
}
