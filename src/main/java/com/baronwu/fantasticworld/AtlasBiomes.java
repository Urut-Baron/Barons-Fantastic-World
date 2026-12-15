package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.biome.*;
import net.neoforged.fml.ModList;

record AtlasBiomes(Lookup lookup, boolean estimated, String path, BiomeManager manager) {
    private AtlasBiomes(Lookup lookup, boolean estimated, String path, long seed) {
        this(lookup, estimated, path, new BiomeManager(lookup::sample, BiomeManager.obfuscateSeed(seed)));
    }
    interface Lookup { Holder<Biome> sample(int qx, int qy, int qz); }

    static AtlasBiomes preview(BiomeSource source, Climate.Sampler climate, RegistryAccess registries, long seed) {
        boolean biolith = ModList.get().isLoaded("biolith");
        // alpha.27: 不再用 stable(...) 当门槛。装了 TerraBlender 时，BOP 等模组的区域群系
        // 只在“初始化过的参数表”里才存在，而创建世界界面的 source 往往还没被初始化，
        // 于是旧逻辑会退回普通路径、丢掉整片区域群系。
        if (source instanceof MultiNoiseBiomeSource multi && ModList.get().isLoaded("terrablender")) {
            try {
                var params = multi.parameters();
                var regions=RegionsPreview.create(params, climate, registries, seed);
                Lookup lookup=multi.stable(MultiNoiseBiomeSourceParameterLists.OVERWORLD)
                        ? (x,y,z)->PlateauBiome.choose(x,y,z,regions.sample(x,y,z)) : regions;
                return new AtlasBiomes(lookup, biolith, "TB", seed);
            } catch (Throwable t) {
                com.mojang.logging.LogUtils.getLogger().warn("BFW atlas: TerraBlender region preview failed", t);
                return new AtlasBiomes((x, y, z) -> multi.getNoiseBiome(x,y,z,climate), true, "TB失败", seed);
            }
        }
        if (source instanceof MultiNoiseBiomeSource multi && biolith)
            return new AtlasBiomes((x, y, z) -> multi.getNoiseBiome(x,y,z,climate), true, "普通+biolith", seed);
        return new AtlasBiomes((x, y, z) -> source.getNoiseBiome(x, y, z, climate), biolith,
                ModList.get().isLoaded("terrablender") ? "普通" : "无TB", seed);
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
        return manager.getBiome(new BlockPos(x,y,z));
    }
}
