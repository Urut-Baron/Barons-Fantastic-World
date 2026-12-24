package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ValleyWeather;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelRenderer.class)
abstract class ValleyRainClientMixin {
    @WrapOperation(method={"renderSnowAndRain","tickRain"},at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/biome/Biome;getPrecipitationAt(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/biome/Biome$Precipitation;"))
    private Biome.Precipitation bfw$rain(Biome biome,BlockPos pos,Operation<Biome.Precipitation> original) {
        return ValleyWeather.precipitation(Minecraft.getInstance().level,pos,original.call(biome,pos));
    }
}
