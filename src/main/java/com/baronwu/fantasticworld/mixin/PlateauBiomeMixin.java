package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.PlateauBiome;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
abstract class PlateauBiomeMixin {
    // 先让区域模组完成选择，再判断返回的原版群系是否位于台面。
    @WrapMethod(method="getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;")
    private Holder<Biome> bfw$plateau(int x,int y,int z,Climate.Sampler sampler,Operation<Holder<Biome>> original) {
        return PlateauBiome.choose((MultiNoiseBiomeSource)(Object)this,x,y,z,original.call(x,y,z,sampler));
    }

    @Inject(method="collectPossibleBiomes",at=@At("RETURN"),cancellable=true)
    private void bfw$possible(CallbackInfoReturnable<Stream<Holder<Biome>>> ci) {
        var source=(MultiNoiseBiomeSource)(Object)this;
        if (!source.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD)) return;
        var lookup=source.parameters().values().getFirst().getSecond().unwrapLookup();
        if (lookup!=null) lookup.get(PlateauBiome.KEY).ifPresent(b->
                ci.setReturnValue(Stream.concat(ci.getReturnValue(),Stream.of(b))));
    }
}
