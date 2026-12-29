package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.CobblemonSpawns;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/**
 * alpha.108 在当前落点调整原生单体权重。只读共享条目，避免影响其他群系或其他模组的生成器。
 * 未安装方块宝可梦时跳过此目标。
 */
@Pseudo
@Mixin(targets="com.cobblemon.mod.common.api.spawning.position.SpawnablePosition", remap=false)
abstract class CobblemonWeightMixin {
    @ModifyReturnValue(method="getWeight", at=@At("RETURN"), require=0)
    private float bfw$weight(float value, SpawnDetail detail) {
        return CobblemonSpawns.weight(value, (SpawnablePosition)(Object)this, detail);
    }
}
