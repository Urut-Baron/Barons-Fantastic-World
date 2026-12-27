package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ClimateHabitat;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * alpha.103 只修正主世界 spawnOriginalMobs 读取的群系高度。
 * 单次调用仍交给原方法，保留整合包的生成条件、事件与禁刷设置。
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class SurfaceSpawnMixin {
    @WrapOperation(method="spawnOriginalMobs",at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/WorldGenRegion;getBiome(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/core/Holder;"))
    private Holder<Biome> bfw$surface(WorldGenRegion region,BlockPos pos,Operation<Holder<Biome>> original) {
        if(((NoiseBasedChunkGenerator)(Object)this).stable(NoiseGeneratorSettings.OVERWORLD))
            pos=ClimateHabitat.spawnSample(region,pos);
        return original.call(region,pos);
    }
}
