package com.baronwu.fantasticworld;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.*;

record WorldAtlasSource(ChunkGenerator generator, LevelHeightAccessor bounds, RandomState state,
                        AtlasBiomes biomes, int pole, boolean fixedPoles, IcecrownRift rift, AtlasWrap wrap) {
    static WorldAtlasSource open(ServerLevel level) {
        var chunks = level.getChunkSource();
        var generator = chunks.getGenerator();
        var state = chunks.randomState();
        AtlasBiomes.Lookup lookup = (x,y,z) -> generator.getBiomeSource().getNoiseBiome(x,y,z,state.sampler());
        var biomes = new AtlasBiomes(lookup, false, "世界", new BiomeManager(lookup::sample, BiomeManager.obfuscateSeed(level.getSeed())));
        var settings = AtlasSettings.active;
        var rift = level.dimension() == Level.OVERWORLD && generator instanceof NoiseBasedChunkGenerator noise
                && noise.stable(NoiseGeneratorSettings.OVERWORLD) ? settings.rift() : null;
        var wrap=AtlasWrap.read(level.getServer().getWorldData(),level.dimension());
        return new WorldAtlasSource(generator,LevelHeightAccessor.create(level.getMinBuildHeight(),level.getHeight()),
                state,biomes,rift == null ? 0 : settings.poleDistance(),rift != null && settings.fixedPoles(),rift,
                rift==null ? wrap : wrap.forAtlas());
    }
    AtlasSurface sample(int x,int z) { return AtlasSurface.sample(generator,bounds,state,biomes,wrap.x().canonical(x),wrap.z().canonical(z)); }
    AtlasProtocol.Result result(long id, int[] columns,byte[] overview) {
        return new AtlasProtocol.Result(id, AtlasProtocol.OK, generator.getSeaLevel(), pole, fixedPoles,
                rift == null || rift.strength()==0 ? AtlasProtocol.NO_RIFT : rift.x(), rift == null ? 0 : rift.z(), wrap, columns,overview);
    }
}
