package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.PlateauBiome;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.stream.Stream;
import net.minecraft.core.Holder;
import net.minecraft.world.level.biome.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MultiNoiseBiomeSource.class)
abstract class PlateauBiomeMixin {
    // TerraBlender 生成区块前会浅拷贝源，再以直接参数表替换预设。保留原预设的身份。
    @Unique private boolean bfw$overworld;

    @Inject(method="<init>",at=@At("RETURN"))
    private void bfw$preset(CallbackInfo ci) {
        bfw$overworld=((MultiNoiseBiomeSource)(Object)this).stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD);
    }

    // 先让区域模组完成选择，再判断返回的原版群系是否位于台面。
    @WrapMethod(method="getNoiseBiome(IIILnet/minecraft/world/level/biome/Climate$Sampler;)Lnet/minecraft/core/Holder;")
    private Holder<Biome> bfw$plateau(int x,int y,int z,Climate.Sampler sampler,Operation<Holder<Biome>> original) {
        // 维护提示：主世界才走区域缩放和高原群系替换，其他维度保留原始采样器和坐标。
        if(!bfw$overworld)return original.call(x,y,z,sampler);
        var biome=PlateauBiome.region((MultiNoiseBiomeSource)(Object)this,sampler,x,y,z);
        if(biome==null)biome=original.call(x,y,z,sampler);
        return PlateauBiome.choose(x,y,z,biome);
    }

    @Inject(method="collectPossibleBiomes",at=@At("RETURN"),cancellable=true)
    private void bfw$possible(CallbackInfoReturnable<Stream<Holder<Biome>>> ci) {
        var source=(MultiNoiseBiomeSource)(Object)this;
        if (!bfw$overworld) return;
        var lookup=source.parameters().values().getFirst().getSecond().unwrapLookup();
        if (lookup!=null) {
            // alpha.85 两个可返回的群系都要参加地物排序。注册查找跟随当前存档，不缓存 Holder。
            lookup.get(PlateauBiome.KEY).ifPresent(b->ci.setReturnValue(Stream.concat(ci.getReturnValue(),Stream.of(b))));
            lookup.get(PlateauBiome.ICE).ifPresent(b->ci.setReturnValue(Stream.concat(ci.getReturnValue(),Stream.of(b))));
            // alpha.111 让湖区的水草、矿物和外部地物进入同一排序。
            for(var lake:PlateauBiome.LAKES)
                lookup.get(lake).ifPresent(b->ci.setReturnValue(Stream.concat(ci.getReturnValue(),Stream.of(b))));
            // alpha.91 风蚀沙漠群系同样参加地物排序。
            lookup.get(PlateauBiome.DESERT).ifPresent(b->ci.setReturnValue(Stream.concat(ci.getReturnValue(),Stream.of(b))));
        }
    }
}
