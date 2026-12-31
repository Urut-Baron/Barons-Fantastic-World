package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ValleyWeather;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * alpha.109 在原生群系混色后给山谷的草皮与草丛叠加浅薄荷绿。
 * alpha.110 两级湖泊分别取色，不替换群系、树叶、其他水体或其他维度。
 */
@Mixin(BiomeColors.class)
abstract class MeadowClientMixin {
    @ModifyReturnValue(method="getAverageWaterColor",at=@At("RETURN"))
    private static int bfw$water(int rgb,BlockAndTintGetter view,BlockPos pos) {
        var level=Minecraft.getInstance().level;
        return level!=null && level.dimension()==Level.OVERWORLD ? ValleyWeather.water(pos,rgb) : rgb;
    }

    @ModifyReturnValue(method="getAverageGrassColor",at=@At("RETURN"))
    private static int bfw$meadow(int rgb,BlockAndTintGetter view,BlockPos pos) {
        var level=Minecraft.getInstance().level;
        return level!=null && level.dimension()==Level.OVERWORLD ? ValleyWeather.grass(pos,rgb) : rgb;
    }
}
