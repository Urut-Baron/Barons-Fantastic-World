package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.PlateauBiome;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * alpha.104 可选的 Lithostitched 外层群系源。它在 MultiNoiseBiomeSource 返回后选区，
 * 预览和区块均要在这里复核本世界的沙漠权重。未安装或接口不一致时不强制注入。
 */
@Pseudo
@Mixin(targets="dev.worldgen.lithostitched.impl.worldgen.biomeinjector.internal.InjectorBiomeSource",remap=false)
abstract class DesertRegionMixin {
    @Unique private boolean bfw$desertOverworld;

    // 包装时记录原主世界预设。后续 TerraBlender 会换参数，浅拷贝保留这个标志。
    @Inject(method="<init>(Lnet/minecraft/world/level/biome/BiomeSource;)V",at=@At("RETURN"),require=0)
    private void bfw$source(BiomeSource base,CallbackInfo ci) {
        bfw$desertOverworld=base instanceof MultiNoiseBiomeSource multi
                && multi.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
    }

    @Inject(method="getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;",
            at=@At("RETURN"),cancellable=true,require=0)
    private void bfw$afterRegion(int x,int y,int z,Climate.Sampler sampler,CallbackInfoReturnable<Holder<Biome>> ci) {
        if(!bfw$desertOverworld)return;
        var original=ci.getReturnValue();
        var result=PlateauBiome.afterRegion(x,y,z,original);
        if(result!=original)ci.setReturnValue(result);
    }
}
