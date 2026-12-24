package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ValleyWeather;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// 雨水作用于方块时也应与画面一致。只包裹持有维度上下文的调用点。
@Mixin(Level.class)
abstract class LevelRainMixin {
    @WrapOperation(method="isRainingAt",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation bfw$rain(Biome biome,BlockPos pos,Operation<Biome.Precipitation> original) {
        return ValleyWeather.precipitation((Level)(Object)this,pos,original.call(biome,pos));
    }
}
