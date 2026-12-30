package com.baronwu.fantasticworld;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 谷地的等效气温。只影响本世界的降雪、结冰与雨雪类型，保留原群系、植物和其他维度的气候。 */
public final class ValleyWeather {
    private ValleyWeather() {}
    // 谷头暖区低于最冷雪线和它的过渡带，向出口逐步放宽。冰湖、冰源和高支峰均在暖区外。
    static boolean sheltered(double a,double b,double head,double rise,int y) {
        if(a< -48 || a>3270 || y<75)return false;
        double width=1580+173*fade(a,240,1150)-670*fade(a,1450,3000);
        if(Math.abs(b)>width)return false;
        // 采用当地雪线的下界。抬升速度跟随雪带的退缩，防止谷肩温度落后于坡面而积雪。
        double margin=Math.max(0,AlpineClimate.MIN_COLD*rise-AlpineClimate.FRINGE-2);
        double lift=Math.min(AlpineClimate.EDGE_RISE*AlpineClimate.valleyEdge(a),275-146*fade(a,1930,3240));
        return y<head+margin+lift;
    }

    static boolean warm(Planet planet,int x,int y,int z) {
        if(y<75 || planet==null || !planet.options().valley().watersheds())return false;
        var s=HangingValleys.at(planet.valleys(),x,z);
        if(s==null || !s.watersheds())return false;
        var r=s.divide();
        return sheltered(s.along(x,z)/r.scale(),s.across(x,z)/r.scale(),r.head(),r.rise(),y);
    }

    public static boolean warm(LevelReader view,BlockPos p) {
        Level level=view instanceof Level l?l:view instanceof WorldGenLevel w?w.getLevel():null;
        if(level==null || level.dimension()!=Level.OVERWORLD)return false;
        if(!level.isClientSide())return warm(AtlasSettings.active.planet(),p.getX(),p.getY(),p.getZ());
        for(var area:client)if(area.contains(p))return true;
        return false;
    }

    public static Biome.Precipitation precipitation(Level level,BlockPos pos,Biome.Precipitation type) {
        return type==Biome.Precipitation.SNOW && warm(level,pos)?Biome.Precipitation.RAIN:type;
    }

    // 客户端仅接收扇面轮廓。无需下发世界种子，也不靠读取邻区块判断天气。
    private record Area(int x,int z,double dx,double dz,double head,double rise,ValleyFan fan) {
        boolean contains(BlockPos pos) {
            double u=pos.getX()-x,v=pos.getZ()-z,k=fan.scale();
            if(Math.abs(u)>5400*k || Math.abs(v)>5400*k)return false;
            double p=u*dx+v*dz,q=v*dx-u*dz;
            return sheltered(fan.along(p,q)/k,fan.across(p,q)/k,head,rise,pos.getY());
        }
        void write(net.minecraft.network.FriendlyByteBuf b) {
            b.writeInt(x).writeInt(z).writeDouble(dx).writeDouble(dz).writeDouble(head).writeDouble(rise)
                    .writeDouble(fan.scale()).writeDouble(fan.growth()).writeDouble(fan.left()).writeDouble(fan.right());
        }
        static Area read(net.minecraft.network.FriendlyByteBuf b) {
            return new Area(b.readInt(),b.readInt(),b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble(),
                    new ValleyFan(b.readDouble(),b.readDouble(),b.readDouble(),b.readDouble()));
        }
    }
    private static volatile List<Area> client=List.of();

    // alpha.109 复用已同步的谷地轮廓。只读本地数据，不从渲染线程取地形、种子或额外区块。
    // BFW 草甸本身由群系资源定色，穿插的原生草坡在谷口渐变回各自的颜色。
    public static int grass(BlockPos pos,int rgb) {
        if(client.isEmpty() || pos.getY()<95)return rgb;
        double amount=0;
        for(var area:client) {
            double k=area.fan.scale(),u=pos.getX()-area.x,v=pos.getZ()-area.z;
            if(Math.abs(u)>4400*k || Math.abs(v)>4400*k)continue;
            double p=u*area.dx+v*area.dz,q=v*area.dx-u*area.dz;
            double a=area.fan.along(p,q)/k,b=area.fan.across(p,q)/k;
            amount=Math.max(amount,meadow(a,b,pos.getY(),area.head,area.rise));
        }
        return tint(rgb,amount);
    }

    static double meadow(double a,double b,int y,double head,double rise) {
        // 山腰以下保留冷暖层次，谷口逐渐降低薄荷色占比。上限留给碎石坡上零散的草。
        double valley=fade(a,-1150,-350)*(1-fade(a,2030,3230))*(1-fade(Math.abs(b),1380,2160));
        return valley*fade(y,95,265)*(1-fade(y,head+355*rise,head+507*rise));
    }

    static int tint(int rgb,double amount) {
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        // 非绿色的自定义草色交还原模组。其余留两成原色，林下和开阔地仍有差别。
        if(amount<=0 || g<r || g<b)return rgb;
        double t=.8*amount;
        return (rgb&0xff000000) | ((int)Math.round(r+(169-r)*t)<<16)
                | ((int)Math.round(g+(220-g)*t)<<8) | (int)Math.round(b+(170-b)*t);
    }
    private record Sync(List<Area> areas) implements CustomPacketPayload {
        static final Type<Sync> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"valley_weather"));
        static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of(
                (b,s)->b.writeCollection(s.areas,(buf,a)->a.write(buf)),b->new Sync(b.readList(Area::read)));
        public Type<Sync> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Sync.TYPE,Sync.CODEC,(data,ctx)->client=List.copyOf(data.areas));
    }
    static void clear(){client=List.of();}
    static void login(PlayerEvent.PlayerLoggedInEvent event) {
        if(!(event.getEntity() instanceof ServerPlayer player) || !player.connection.hasChannel(Sync.TYPE))return;
        var p=AtlasSettings.active.planet();
        if(p==null || !p.options().valley().watersheds())return;
        var areas=p.valleys().stream().filter(HangingValleys.Site::watersheds)
                // alpha.105 发送同一扇面的两个经向原点，沿用旧版天气包格式。
                .flatMap(s->java.util.stream.IntStream.of(0,s.relief().wrap()).distinct()
                        .mapToObj(offset->new Area(s.x()+offset,s.z(),s.dx(),s.dz(),
                                s.divide().head(),s.divide().rise(),s.divide().fan()))).toList();
        PacketDistributor.sendToPlayer(player,new Sync(areas));
    }
}
