package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.RiverFlow;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * alpha.96 原版仍然计算邻格、执行流动并处理流体事件。
 * 仅修正现有河面在水刻重算后的水量，玩家挖开的空位继续交给原版。
 */
@Mixin(FlowingFluid.class)
abstract class RiverFlowMixin {
    @Inject(method="getNewLiquid",at=@At("RETURN"),cancellable=true)
    private void bfw$river(Level level,BlockPos pos,BlockState state,CallbackInfoReturnable<FluidState> result) {
        if((Object)this==Fluids.FLOWING_WATER && result.getReturnValue()!=state.getFluidState()
                && RiverFlow.retain(level,pos,state))result.setReturnValue(state.getFluidState());
    }
}
