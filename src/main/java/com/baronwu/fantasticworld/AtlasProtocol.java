package com.baronwu.fantasticworld;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import java.util.*;
import java.util.concurrent.*;

final class AtlasProtocol {
    static final int LIMIT = 48;
    static final int OK = 0, BUSY = 1, FAILED = 2, NO_RIFT = Integer.MIN_VALUE;
    static final ConcurrentMap<Long,CompletableFuture<Result>> replies = new ConcurrentHashMap<>();
    private static final Set<UUID> inFlight = new HashSet<>();
    private static volatile ExecutorService worker;

    private static AtlasBatch columns;
    private static byte[] globe;

    record Query(long id, ResourceLocation dimension, int[] points,boolean overview) implements CustomPacketPayload {
        static final Type<Query> TYPE = new Type<>(AtlasProtocol.id("atlas_query"));
        static final StreamCodec<RegistryFriendlyByteBuf,Query> CODEC = StreamCodec.of(
            (b,q) -> { b.writeLong(q.id); b.writeResourceLocation(q.dimension); b.writeVarIntArray(q.points); b.writeBoolean(q.overview); },
            b -> new Query(b.readLong(),b.readResourceLocation(),b.readVarIntArray(LIMIT*2),b.readBoolean()));
        public Type<Query> type() { return TYPE; }
    }
    // 地图传送独立可选。普通地图查询不会触发区块加载，客户端无权指定落点高度。
    record Jump(ResourceLocation dimension, int x, int z) implements CustomPacketPayload {
        static final Type<Jump> TYPE = new Type<>(AtlasProtocol.id("atlas_teleport"));
        static final StreamCodec<RegistryFriendlyByteBuf,Jump> CODEC = StreamCodec.of(
                (b,q) -> { b.writeResourceLocation(q.dimension); b.writeInt(q.x); b.writeInt(q.z); },
                b -> new Jump(b.readResourceLocation(),b.readInt(),b.readInt()));
        public Type<Jump> type() { return TYPE; }
    }
    record Result(long id,int status,int sea,int pole,boolean fixedPoles,int riftX,int riftZ,AtlasWrap wrap,int[] columns,byte[] overview) implements CustomPacketPayload {
        static final Type<Result> TYPE = new Type<>(AtlasProtocol.id("atlas_result"));
        static final StreamCodec<RegistryFriendlyByteBuf,Result> CODEC = StreamCodec.of(
            (b,r) -> { b.writeLong(r.id); b.writeByte(r.status); b.writeInt(r.sea); b.writeInt(r.pole); b.writeBoolean(r.fixedPoles);
                b.writeInt(r.riftX); b.writeInt(r.riftZ);
                b.writeInt(r.wrap.x().min()); b.writeInt(r.wrap.x().period());
                b.writeInt(r.wrap.z().min()); b.writeInt(r.wrap.z().period()); b.writeVarIntArray(r.columns); b.writeByteArray(r.overview); },
            b -> new Result(b.readLong(),b.readByte(),b.readInt(),b.readInt(),b.readBoolean(),b.readInt(),b.readInt(),new AtlasWrap(new AtlasWrap.Axis(b.readInt(),b.readInt()),new AtlasWrap.Axis(b.readInt(),b.readInt())),b.readVarIntArray(LIMIT*5),b.readByteArray(GlobeRaster.LENGTH)));
        public Type<Result> type() { return TYPE; }
        static Result status(long id,int value) { return new Result(id,value,0,0,false,NO_RIFT,0,AtlasWrap.OPEN,new int[0],GlobeRaster.EMPTY); }
    }
    private static ResourceLocation id(String name) { return ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,name); }
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar("5").optional();
        registrar.playToServer(Jump.TYPE,Jump.CODEC,(q,ctx) -> {
            if (ctx.player() instanceof ServerPlayer player) AtlasTeleport.request(player,q);
        });
        registrar.playToServer(Query.TYPE,Query.CODEC,AtlasProtocol::serve);
        registrar.playToClient(Result.TYPE,Result.CODEC,(result,ctx) -> {
            var reply = replies.get(result.id);
            if (reply != null) reply.complete(result);
        });
    }
    static void start() {
        columns = new AtlasBatch();
        worker = Executors.newSingleThreadExecutor(job -> {
            var thread = new Thread(job,"BFW world atlas");
            thread.setDaemon(true);
            return thread;
        });
    }
    static void stop() {
        if (worker != null) worker.shutdownNow();
        worker = null;
        if(columns!=null)columns.close();
        columns=null;
        globe = null;
        inFlight.clear();
        AtlasTeleport.clear();
    }
    private static void serve(Query q,IPayloadContext context) {
        var player = (ServerPlayer)context.player();
        var level = player.serverLevel();
        if (!q.dimension.equals(level.dimension().location()) || (q.points.length & 1) != 0) {
            context.reply(Result.status(q.id,FAILED));
            return;
        }
        // 玩家查看远处只需生成器样本；不给地图请求加载区块，也不下发种子。
        for (int coordinate : q.points) if (Math.abs((long)coordinate) > 31000000) {
            context.reply(Result.status(q.id,FAILED));
            return;
        }
        var service = worker;
        var batch = columns;
        if (service == null || inFlight.size() >= 8 || !inFlight.add(player.getUUID())) {
            context.reply(Result.status(q.id,BUSY));
            return;
        }
        var source = WorldAtlasSource.open(level);
        boolean tile=q.overview && q.points.length!=0;
        if(q.overview && (!source.fixedPoles() || tile && !GlobeTile.valid(q.points))) {
            inFlight.remove(player.getUUID());
            context.reply(Result.status(q.id,FAILED));
            return;
        }
        var registry = level.registryAccess().registryOrThrow(Registries.BIOME);
        service.execute(() -> {
            Result result;
            try {
                int[] data = new int[tile?0:q.points.length/2*5];
                // 精确点选和第三方生成器沿用单次查询。批量查询按原顺序组包。
                int count=data.length/5;
                AtlasSurface[] samples=new AtlasSurface[count];
                if (count>1 && source.fixedPoles() &&
                        source.generator().getClass()==net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator.class) {
                    batch.run(count,i->samples[i]=source.sample(q.points[2*i],q.points[2*i+1]));
                } else {
                    for(int i=0;i<count;i++) {
                        if(Thread.currentThread().isInterrupted())return;
                        samples[i]=source.sample(q.points[2*i],q.points[2*i+1]);
                    }
                }
                int j=0;
                for(var sample:samples) {
                    data[j++] = sample.floor();
                    data[j++] = sample.y();
                    data[j++] = sample.wet() ? 1 : 0;
                    data[j++] = registry.getId(sample.biome().value());
                    data[j++] = Float.floatToIntBits((float)sample.temperature());
                }
                if (q.overview && !tile && globe==null) {
                    var bytes=GlobeRaster.sample(source.state(),source.pole(),source.wrap(),source.generator().getSeaLevel(),source.generator().getGenDepth());
                    if (worker!=service) return;
                    globe=bytes;
                }
                result = source.result(q.id,data,tile?GlobeTile.remote(source,q.points):q.overview?globe:GlobeRaster.EMPTY);
            } catch (RuntimeException e) {
                com.mojang.logging.LogUtils.getLogger().warn("World atlas sampling failed",e);
                result = Result.status(q.id,FAILED);
            }
            var reply = result;
            var server = level.getServer();
            server.execute(() -> {
                if (worker != service) return;
                inFlight.remove(player.getUUID());
                if (server.getPlayerList().getPlayer(player.getUUID()) == player) context.reply(reply);
            });
        });
    }
}
