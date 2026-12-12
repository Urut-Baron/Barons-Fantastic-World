package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ShipLinks;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.joml.Vector3dc;

@Pseudo
@Mixin(targets="dev.ryanhcode.sable.api.physics.object.rope.RopePhysicsObject", remap=false)
abstract class ShipRopeMixin implements ShipLinks.Rope {
    @Unique private Object bfw$start, bfw$end;
    @Inject(method="setAttachment",at=@At("RETURN"))
    private void bfw$attachedTo(@Coerce Object point, Vector3dc pos, @Coerce Object ship, CallbackInfo ci) {
        if ("START".equals(((Enum<?>)point).name())) bfw$start=ship;
        else bfw$end=ship;
    }
    public boolean bfw$attached(Set<Object> bodies) {
        return bodies.contains(bfw$start) || bodies.contains(bfw$end);
    }
}
