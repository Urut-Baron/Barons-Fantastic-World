package com.baronwu.fantasticworld;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.core.Holder;
import net.minecraft.world.level.levelgen.*;

/** 出生地图和服务端对照探针共用同一地表坐标，以免悬停与选点取到不同海拔的群系。 */
record AtlasSurface(int floor, int y, boolean wet, Holder<Biome> biome, double temperature) {
    static AtlasSurface sample(net.minecraft.world.level.chunk.ChunkGenerator generator, LevelHeightAccessor bounds,
                               RandomState state, AtlasBiomes lookup, int x, int z) {
        var blocks=generator.getBaseColumn(x,z,bounds,state);
        int bottom=bounds.getMinBuildHeight(), top=bounds.getMaxBuildHeight()-1;
        while(top>=bottom && blocks.getBlock(top).isAir()) top--;
        int floor=top;
        while(floor>=bottom && !blocks.getBlock(floor).getFluidState().isEmpty()) floor--;
        // 维护提示：地图需要最上层可见水面。河床高度应在覆盖这一步之前读取。
        top=CliffProfile.waterTop(x,z,top);
        int y=Math.min(bounds.getMaxBuildHeight()-1,top+1);
        double temperature=state.sampler().temperature().compute(new DensityFunction.SinglePointContext(x,y,z));
        return new AtlasSurface(floor,y,floor<top,lookup.sample(x,y,z),temperature);
    }
}
