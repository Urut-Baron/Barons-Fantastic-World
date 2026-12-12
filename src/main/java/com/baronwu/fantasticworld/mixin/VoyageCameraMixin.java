package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.VoyageScene;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
abstract class VoyageCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 pos);

    // 原版会在角度事件之后重置坐标，需等它算完后退距离再向右肩偏移。
    @Inject(method="setup",at=@At("RETURN"))
    private void bfw$frameVoyage(BlockGetter level, Entity subject, boolean detached,
                                  boolean mirrored, float partial, CallbackInfo ci) {
        if(!detached || !VoyageScene.active()) return;
        Camera camera=(Camera)(Object)this;
        if(camera==net.minecraft.client.Minecraft.getInstance().gameRenderer.getMainCamera())
            setPosition(VoyageScene.shoulder(camera,subject,partial));
    }
}
