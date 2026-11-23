package com.baronwu.fantasticworld;

import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(BaronsFantasticWorld.ID)
public final class BaronsFantasticWorld {
    public static final String ID = "barons_fantastic_world";

    public BaronsFantasticWorld(IEventBus modBus) {
        DeferredRegister<MapCodec<? extends DensityFunction>> types =
                DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, ID);
        types.register("rift_profile", () -> RiftProfileDensity.CODEC.codec());
        types.register("regional_rift", () -> RegionalRift.CODEC.codec());
        types.register(modBus);
    }
}
