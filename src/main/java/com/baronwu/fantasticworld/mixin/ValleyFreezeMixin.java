package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ValleyWeather;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Biome.class)
abstract class ValleyFreezeMixin {
    // 装饰阶段和后续天气刻都走这里。只否决原本会下雪或结冰的列，不改写群系全局温度缓存。
    @Inject(method="shouldFreeze(Lnet/minecraft/world/level/LevelReader;Lnet/minecraft/core/BlockPos;Z)Z",
            at=@At("RETURN"),cancellable=true)
    private void bfw$water(LevelReader level,BlockPos pos,boolean edge,CallbackInfoReturnable<Boolean> ci) {
        if(ci.getReturnValueZ() && ValleyWeather.warm(level,pos))ci.setReturnValue(false);
    }

    @Inject(method="shouldSnow",at=@At("RETURN"),cancellable=true)
    private void bfw$snow(LevelReader level,BlockPos pos,CallbackInfoReturnable<Boolean> ci) {
        if(ci.getReturnValueZ() && ValleyWeather.warm(level,pos))ci.setReturnValue(false);
    }
}
