package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.CobblemonSpawns;
import com.cobblemon.mod.common.api.spawning.detail.SpawnPool;
import net.minecraft.server.MinecraftServer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * alpha.106 仅安装 Cobblemon 时加载。世界池建群系索引之前补充条件，使预筛选和实际抽取一致。
 * 每次数据重载沿用同一入口，不给全局标签增加任何成员。
 */
@Pseudo
@Mixin(targets="com.cobblemon.mod.common.api.spawning.detail.SpawnPool", remap=false)
abstract class CobblemonPoolMixin {
    @Inject(method="onServerLoad(Lnet/minecraft/server/MinecraftServer;)V", at=@At("HEAD"), require=0)
    private void bfw$habitats(MinecraftServer server, CallbackInfo ci) {
        CobblemonSpawns.prepare((SpawnPool)(Object)this);
    }
}
