package com.baronwu.fantasticworld;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.network.PacketDistributor;
import java.util.Arrays;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;

final class LiveAtlas {
    private static final AtomicLong next = new AtomicLong();
    final ClientLevel level;
    private final Registry<Biome> biomes;
    final WorldAtlasSource local;
    volatile AtlasProtocol.Result info;

    LiveAtlas(ClientLevel level) {
        this.level = level;
        var integrated = Minecraft.getInstance().getSingleplayerServer();
        var dimension = integrated == null ? null : integrated.getLevel(level.dimension());
        local = dimension == null ? null : WorldAtlasSource.open(dimension);
        if (local != null) info = local.result(0,new int[0],GlobeRaster.EMPTY);
        biomes = level.registryAccess().registryOrThrow(Registries.BIOME);
    }
    void fetch(int[] points,int length,AtlasSampleCache<AtlasSurface> cache) throws InterruptedException {
        // 单人暂停时仍要能打开地图，所以直接在采样线程读当前世界的生成器。
        if (local != null) {
            for (int i=0; i<length; i+=2) {
                if (Thread.currentThread().isInterrupted()) throw new InterruptedException();
                cache.put(points[i],points[i+1],local.sample(points[i],points[i+1]));
            }
            return;
        }
        request(Arrays.copyOf(points,length),cache,false);
    }
    byte[] globe() throws InterruptedException {
        if (local!=null) return GlobeRaster.sample(local.state(),local.pole(),local.wrap(),local.generator().getSeaLevel(),local.generator().getGenDepth());
        return request(new int[0],null,true).overview();
    }
    byte[] tile(GlobeView view, AtlasRelief.Layer layer) throws InterruptedException {
        return request(GlobeTile.query(view,layer),null,true).overview();
    }
    private AtlasProtocol.Result request(int[] coordinates,AtlasSampleCache<AtlasSurface> cache,boolean overview) throws InterruptedException {
        int length=coordinates.length;
        var mc = Minecraft.getInstance();
        for (int attempt=0; attempt<30; attempt++) {
            long id = next.incrementAndGet();
            var pending = new CompletableFuture<AtlasProtocol.Result>();
            AtlasProtocol.replies.put(id,pending);
            AtlasProtocol.Result result;
            try {
                mc.execute(() -> {
                    if (AtlasProtocol.replies.get(id) != pending) return;
                    if (mc.level != level || mc.getConnection() == null) { pending.cancel(false); return; }
                    PacketDistributor.sendToServer(new AtlasProtocol.Query(id,level.dimension().location(),coordinates,overview));
                });
                result = pending.get(60,TimeUnit.SECONDS);
            } catch (ExecutionException | TimeoutException e) {
                throw new IllegalStateException("Atlas request failed",e);
            } finally { AtlasProtocol.replies.remove(id); }
            if (result.status() == AtlasProtocol.BUSY) { Thread.sleep(200); continue; }
            int[] data = result.columns();
            if (result.status() != AtlasProtocol.OK || data.length != (overview?0:length/2*5)) throw new IllegalStateException("Invalid atlas reply");
            for (int i=0,j=0; i<length; i+=2,j+=5) {
                var biome = biomes.getHolder(data[j+3]).orElseThrow();
                cache.put(coordinates[i],coordinates[i+1],new AtlasSurface(data[j],data[j+1],data[j+2]!=0,biome,Float.intBitsToFloat(data[j+4])));
            }
            if (overview && result.overview().length!=(length==0?GlobeRaster.LENGTH:3*GlobeTile.REMOTE*GlobeTile.REMOTE)) throw new IllegalStateException("Invalid globe");
            info = result;
            return result;
        }
        throw new IllegalStateException("Atlas server busy");
    }
}
