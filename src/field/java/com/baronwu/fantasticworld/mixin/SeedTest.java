package com.baronwu.fantasticworld.mixin;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(GameTestServer.class)
abstract class SeedTest {
    @Shadow @Final @Mutable private static WorldOptions WORLD_OPTIONS;
    @Inject(method="<clinit>",at=@At("RETURN"))
    private static void seed(CallbackInfo ci) {WORLD_OPTIONS=new WorldOptions(487361L,false,false);}
}
