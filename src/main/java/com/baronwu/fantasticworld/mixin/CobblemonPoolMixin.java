package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.CobblemonAdditions;
import com.baronwu.fantasticworld.CobblemonSpawns;
import com.cobblemon.mod.common.api.spawning.detail.SpawnDetail;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import com.cobblemon.mod.common.api.spawning.position.SpawnablePosition;
import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * alpha.107 仅安装 Cobblemon 时生效。先扩展原版群系，再按该池的实际位置类型建立附加条目。
 * 原池缓存保持只读。按生成位置过滤玩家野外生成器的候选，返回结果只影响这次抽选。
 */
@Pseudo
@Mixin(targets="com.cobblemon.mod.common.api.spawning.detail.SpawnPool", remap=false)
abstract class CobblemonPoolMixin {
    @Unique private volatile CobblemonAdditions bfw$species;

    @Inject(method="onServerLoad", at=@At("HEAD"), require=0)
    private void bfw$habitats(MinecraftServer server, CallbackInfo ci) {
        bfw$species = null;
        CobblemonSpawns.prepare((SpawnPool)(Object)this, server);
    }

    @Inject(method="onServerLoad", at=@At("RETURN"), require=0)
    private void bfw$loaded(MinecraftServer server, CallbackInfo ci) {
        bfw$species = CobblemonSpawns.loaded((SpawnPool)(Object)this, server);
    }

    @ModifyReturnValue(method="retrieve", at=@At("RETURN"), require=0)
    private List<SpawnDetail> bfw$select(List<SpawnDetail> found, String bucket, SpawnablePosition position) {
        var current = bfw$species;
        return current == null ? found : current.candidates(found, bucket, position);
    }
}
