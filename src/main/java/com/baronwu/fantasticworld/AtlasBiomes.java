package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.*;
import net.neoforged.fml.ModList;

record AtlasBiomes(Lookup lookup, boolean estimated) {
    interface Lookup { Holder<Biome> sample(int qx, int qy, int qz); }

    static AtlasBiomes preview(BiomeSource source, Climate.Sampler climate, RegistryAccess registries, long seed) {
        if (source instanceof MultiNoiseBiomeSource multi) {
            boolean biolith = ModList.get().isLoaded("biolith");
            if (multi.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD) && ModList.get().isLoaded("terrablender")) {
                var params = registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                        .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD).value().parameters();
                return new AtlasBiomes(RegionsPreview.create(params,climate,registries,seed),biolith);
            }
            // Coordinate-dependent Biolith replacements need a running world.
            if (biolith) return new AtlasBiomes((x,y,z)->multi.getNoiseBiome(climate.sample(x,y,z)),true);
        }
        return new AtlasBiomes((x,y,z)->source.getNoiseBiome(x,y,z,climate),false);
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
