package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.*;
import net.neoforged.fml.ModList;

record AtlasBiomes(Lookup lookup, boolean estimated, String path) {
    interface Lookup { Holder<Biome> sample(int qx, int qy, int qz); }

    static AtlasBiomes preview(BiomeSource source, Climate.Sampler climate, RegistryAccess registries, long seed) {
        String path = "普通";
        if (source instanceof MultiNoiseBiomeSource multi) {
            boolean biolith = ModList.get().isLoaded("biolith");
            // alpha.27: 预览角落会显示实际走的是哪条链路，便于定位“预览与实际不符”。
            path = ModList.get().isLoaded("terrablender")
                    ? (multi.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD) ? "TB" : "普通-参数表非原版")
                    : "无TB";
            if (multi.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD) && ModList.get().isLoaded("terrablender")) {
                var params = registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                        .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD).value().parameters();
                return new AtlasBiomes(RegionsPreview.create(params,climate,registries,seed),biolith,path);
            }
            // Coordinate-dependent Biolith replacements need a running world.
            if (biolith) return new AtlasBiomes((x,y,z)->multi.getNoiseBiome(climate.sample(x,y,z)),true,path+"+biolith");
        }
        return new AtlasBiomes((x,y,z)->source.getNoiseBiome(x,y,z,climate),false,path);
    }

    private static final class RegionsPreview {
        @SuppressWarnings("unchecked")
        static Lookup create(Climate.ParameterList<Holder<Biome>> params, Climate.Sampler climate,
                             RegistryAccess registries, long seed) {
            var copy = new Climate.ParameterList<>(params.values());
            var regions = (terrablender.worldgen.IExtendedParameterList<Holder<Biome>>) (Object) copy;
            regions.initializeForTerraBlender(registries,terrablender.api.RegionType.OVERWORLD,seed);
            return (x,y,z)->regions.findValuePositional(climate.sample(x,y,z),x,y,z);
        }
    }

    Holder<Biome> sample(int x, int y, int z) {
        return lookup.sample(QuartPos.fromBlock(x),QuartPos.fromBlock(y),QuartPos.fromBlock(z));
    }
}
