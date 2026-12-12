package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.ShipLinks;
import java.util.ArrayList;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets="dev.ryanhcode.sable.physics.impl.rapier.RapierPhysicsPipeline", remap=false)
abstract class ShipJointMixin implements ShipLinks {
    @Unique private final List<Joint> bfw$links=new ArrayList<>();
    public List<Joint> bfw$joints() { return bfw$links; }

    @Unique private int bfw$age;

    @Inject(method="tick",at=@At("RETURN"))
    private void bfw$cleanup(org.spongepowered.asm.mixin.injection.callback.CallbackInfo ci) {
        if(++bfw$age%200==0 && !bfw$links.isEmpty())
            com.baronwu.fantasticworld.ShipVoyage.prune(this);
    }

    @Inject(method="addConstraint",at=@At("RETURN"))
    private void bfw$created(@Coerce Object a, @Coerce Object b, @Coerce Object config,
                             CallbackInfoReturnable<Object> result) {
        if(result.getReturnValue()!=null) bfw$links.add(new Joint(a,b,result.getReturnValue()));
    }
}
