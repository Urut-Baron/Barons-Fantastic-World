package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;

/**
 * alpha.96 供 RiverFlowMixin 识别仍符合地形规划的河面。原版在两个相邻水源旁会补满流水，
 * 这里只保留上层原有水量，不创建新水、不接管扩散，也不读取横向邻区块。
 */
public final class RiverFlow {
    private RiverFlow() {}

    public static boolean retain(Level level,BlockPos pos,BlockState state) {
        if(level.isClientSide() || level.dimension()!=Level.OVERWORLD || pos.getY()<75 || !state.is(Blocks.WATER))
            return false;
        int liquid=state.getValue(LiquidBlock.LEVEL);
        if(liquid==0 || liquid>=8)return false;
        var planet=AtlasSettings.active.planet();
        if(planet==null || !planet.options().valley().rim())return false;
        int x=pos.getX(),z=pos.getZ();
        var site=HangingValleys.at(planet.valleys(),x,z);
        if(site==null || !site.rim())return false;
        var r=site.divide();
        double a=site.along(x,z)/r.scale();
        if(a<=-104 || a>3320 || pos.getY()>r.head()+12)return false;
        var water=CascadeValley.water(r,site,a,site.across(x,z)/r.scale());
        if(water==null || water.bank()>1.12 || water.level()!=pos.getY() || water.liquid()!=liquid)return false;
        // 挖空下层、从上方倒水或玩家改变水量后交还原版，浅滩没有水源支撑时也照常流动。
        return level.getFluidState(pos.below()).is(Fluids.WATER) && level.getFluidState(pos.above()).isEmpty();
    }
}
