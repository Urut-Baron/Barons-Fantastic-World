package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.neoforged.fml.ModList;

/** Menu-only sampling. Biolith's coordinate replacements acquire their seed at server startup. */
record AtlasBiomes(BiomeSource source, Climate.Sampler sampler, Climate.ParameterList<Holder<Biome>> baseline) {
    static AtlasBiomes preview(BiomeSource source, Climate.Sampler sampler, RegistryAccess registries) {
        var useBaseline = source instanceof MultiNoiseBiomeSource && ModList.get().isLoaded("biolith");
        var baseline = useBaseline ? registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD).value().parameters() : null;
        return new AtlasBiomes(source, sampler, baseline);
    }

    Holder<Biome> sample(int x, int y, int z) {
        int qx = QuartPos.fromBlock(x), qy = QuartPos.fromBlock(y), qz = QuartPos.fromBlock(z);
        if (baseline != null) return baseline.findValue(sampler.sample(qx, qy, qz));
        return source.getNoiseBiome(qx, qy, qz, sampler);
    }
}
