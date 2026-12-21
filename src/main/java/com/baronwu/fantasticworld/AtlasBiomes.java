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
                var regions=Regions.create(params, climate, registries, seed);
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

    // alpha.77 区域模组独立使用四格坐标选区。只缩放其区域索引，气候仍在真实位置求值。
    static Holder<Biome> scaledRegion(MultiNoiseBiomeSource source,Climate.Sampler sampler,int x,int y,int z) {
        var settings=AtlasSettings.active;
        if(!settings.enabled() || !settings.terrain().scaled() || settings.biomeSize()==1
                || !ModList.get().isLoaded("terrablender"))return null;
        return Regions.lookup(source.parameters(),sampler,x,y,z,settings.biomeSize());
    }

    // 在可选依赖存在时才加载涉及 TerraBlender 的类型。
    private static final class Regions {
        @SuppressWarnings("unchecked")
        static Holder<Biome> lookup(Climate.ParameterList<Holder<Biome>> params,Climate.Sampler sampler,
                                    int x,int y,int z,double scale) {
            if(!((Object)params instanceof terrablender.worldgen.IExtendedParameterList<?> ext)
                    || !ext.isInitialized())return null;
            return sample((terrablender.worldgen.IExtendedParameterList<Holder<Biome>>)ext,sampler,x,y,z,scale);
        }

        static Holder<Biome> sample(terrablender.worldgen.IExtendedParameterList<Holder<Biome>> regions,
                                    Climate.Sampler climate,int x,int y,int z,double scale) {
            // 维护提示：气候采样已由 AtlasField 缩放。这里只对区域选择的位置做对应变换，避免气候频率被重复缩放。
            return regions.findValuePositional(climate.sample(x,y,z),
                    (int)Math.floor(x/scale),y,(int)Math.floor(z/scale));
        }

        @SuppressWarnings("unchecked")
        static Lookup create(Climate.ParameterList<Holder<Biome>> params, Climate.Sampler climate,
                             RegistryAccess registries, long seed) {
            var copy = new Climate.ParameterList<>(params.values());
            var regions = (terrablender.worldgen.IExtendedParameterList<Holder<Biome>>) (Object) copy;
            regions.initializeForTerraBlender(registries,terrablender.api.RegionType.OVERWORLD,seed);
            var settings=AtlasSettings.active;
            double scale=settings.enabled() && settings.terrain().scaled()?settings.biomeSize():1;
            return (x,y,z)->sample(regions,climate,x,y,z,scale);
        }
    }

    Holder<Biome> sample(int x, int y, int z) {
        return manager.getBiome(new BlockPos(x,y,z));
    }
}
