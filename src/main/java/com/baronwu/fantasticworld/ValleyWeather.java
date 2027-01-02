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
        double a=s.along(x,z)/r.scale(),b=s.across(x,z)/r.scale();
        return warmAtLake(s,a,b,y) || sheltered(a,b,r.head(),r.rise(),y);
    }

    static boolean warmAtLake(HangingValleys.Site s,double a,double b,int y) {
        if(!s.valleyScale().cirques() || a<=-390 || a>=1100)return false;
        var group=s.relief().massif();
        return open(a<80?group.tarn:group.lowLake,a,b,y);
    }

    public static boolean warm(LevelReader view,BlockPos p) {
        Level level=view instanceof Level l?l:view instanceof WorldGenLevel w?w.getLevel():null;
        if(level==null || level.dimension()!=Level.OVERWORLD)return false;
        if(!level.isClientSide())return warm(AtlasSettings.active.planet(),p.getX(),p.getY(),p.getZ());
        for(var area:client)if(area.contains(p))return true;
        for(var basin:lakes)if(basin.sample(p,true)>=0)return true;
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

    // alpha.110 只在两座冰川湖面附近阻止原版整湖结冰。冰缘由上湖岸形单独生成。
    private static boolean open(AlpineLake lake,double a,double b,int y) {
        return y>=lake.level()-2 && y<=lake.level()+1 && lake.distance(a,b)<1.12;
    }

    // 客户端使用实际山组投影。普通河流、海面、旧的高原冰湖仍走原来的水色。
    private record Basin(Area area,AlpineLake high,AlpineLake low) {
        int sample(BlockPos pos,boolean weather) {
            int y=pos.getY();
            if(y>high.level()+1 || y<low.level()-34)return -1;
            double u=pos.getX()-area.x,v=pos.getZ()-area.z,k=area.fan.scale();
            if(Math.abs(u)>2300*k || Math.abs(v)>2300*k)return -1;
            double p=u*area.dx+v*area.dz,q=v*area.dx-u*area.dz;
            double a=area.fan.along(p,q)/k,b=area.fan.across(p,q)/k;
            var lake=a<80?high:low;
            if(weather)return open(lake,a,b,y)?1:-1;
            if(y>lake.level()+1 || y<lake.level()-34 || Math.abs(a-lake.a())>lake.length()*1.14)return -1;
            double distance=lake.distance(a,b);
            return distance<1.12?lake.color(distance):-1;
        }
        void write(net.minecraft.network.FriendlyByteBuf buf) {
            area.write(buf);
            high.write(buf);
            low.write(buf);
        }
        static Basin read(net.minecraft.network.FriendlyByteBuf buf) {
            return new Basin(Area.read(buf),AlpineLake.read(buf),AlpineLake.read(buf));
        }
    }
    private static volatile List<Basin> lakes=List.of();
    public static int water(BlockPos pos,int rgb) {
        for(var basin:lakes) {
            int color=basin.sample(pos,false);
            if(color>=0)return (rgb&0xff000000)|color;
        }
        return rgb;
    }

    // alpha.114 混色只依赖已经同步的谷地参数与世界坐标。草皮、草丛和蕨类沿用同一组着色输入。
    public static int grass(BlockPos pos,int rgb) {
        if(client.isEmpty() || pos.getY()<=95)return rgb;
        double amount=0,weight=0,lift=0;
        for(var area:client) {
            double k=area.fan.scale(),u=pos.getX()-area.x,v=pos.getZ()-area.z;
            // 覆盖扇形投影的最远角，避免先被方形粗筛裁出一条直缝。
            if(Math.abs(u)>6200*k || Math.abs(v)>6200*k)continue;
            double p=u*area.dx+v*area.dz,q=v*area.dx-u*area.dz;
            double a=area.fan.along(p,q)/k,b=area.fan.across(p,q)/k;
            double w=meadow(a,b,pos.getY(),area.head,area.rise);
            if(w<=0)continue;
            amount=Math.max(amount,w);
            // 两条山带交叠时按贡献混合，不能因为最近的山组切换而换色。
            lift+=w*coolness(a,pos.getY(),area.head,area.rise);
            weight+=w;
        }
        return weight==0?rgb:palette(rgb,amount,lift/weight,pos.getX(),pos.getZ());
    }

    static double meadow(double a,double b,int y,double head,double rise) {
        double valley=fade(a,-3070,-1040)*(1-fade(a,2480,3280))*(1-fade(Math.abs(b),1840,2600));
        return valley*fade(y,95,185)*(1-fade(y,head+395*rise,head+542*rise));
    }

    // 谷底偏黄绿，接近林线变为浅薄荷绿。向下游逐渐退暖，不在固定 Y 切换色板。
    static double coolness(double a,int y,double head,double rise) {
        return fade((y-head)/Math.max(.25,rise)-126*fade(a,410,2640),-236,146);
    }

    static int palette(int rgb,double amount,double cool,int x,int z) {
        if(amount<=0)return rgb;
        // 两个尺度的缓变色斑跨越群系和区块边缘，独立于世界种子。
        double patch=.17*Planet.noise(x/113.,z/139.,11401)+.058*Planet.noise(x/38.,z/29.,11402);
        return blend(rgb,amount,Math.clamp(.11+.89*cool+patch,0,1));
    }

    static int tint(int rgb,double amount) {
        return blend(rgb,amount,1);
    }

    private static int blend(int rgb,double amount,double cool) {
        int r=rgb>>16&255,g=rgb>>8&255,b=rgb&255;
        // 黄绿色常在 r=g 的两侧波动。让整段草色共享混色权重，在接近红、蓝等特殊色时才逐渐退出。
        double natural=fade(g-r,-86,-28)*fade(g-b,-62,-10);
        if(amount<=0 || natural==0)return rgb;
        double t=.94*amount*natural;
        // 低草甸 #A6CE80 至雪线 #B2E5C5，保留原始 alpha 与少量原群系明暗。
        return (rgb&0xff000000) | ((int)Math.round(r+(166+12*cool-r)*t)<<16)
                | ((int)Math.round(g+(206+23*cool-g)*t)<<8) | (int)Math.round(b+(128+69*cool-b)*t);
    }
    private record Sync(List<Area> areas) implements CustomPacketPayload {
        static final Type<Sync> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"valley_weather"));
        static final StreamCodec<RegistryFriendlyByteBuf,Sync> CODEC=StreamCodec.of(
                (b,s)->b.writeCollection(s.areas,(buf,a)->a.write(buf)),b->new Sync(b.readList(Area::read)));
        public Type<Sync> type(){return TYPE;}
    }
    // 新岸形走可选包，旧天气包的格式保持不变。
    private record Lakes(List<Basin> basins) implements CustomPacketPayload {
        static final Type<Lakes> TYPE=new Type<>(ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"alpine_lakes"));
        static final StreamCodec<RegistryFriendlyByteBuf,Lakes> CODEC=StreamCodec.of(
                (b,s)->b.writeCollection(s.basins,(buf,a)->a.write(buf)),b->new Lakes(b.readList(Basin::read)));
        public Type<Lakes> type(){return TYPE;}
    }
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Sync.TYPE,Sync.CODEC,(data,ctx)->client=List.copyOf(data.areas));
        event.registrar("1").optional().playToClient(Lakes.TYPE,Lakes.CODEC,(data,ctx)->lakes=List.copyOf(data.basins));
    }
    static void clear(){client=List.of();lakes=List.of();}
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
        if(p.options().valley().cirques() && player.connection.hasChannel(Lakes.TYPE)) {
            var basins=p.valleys().stream().filter(s->s.watersheds() && s.valleyScale().cirques())
                    .flatMap(s->java.util.stream.IntStream.of(0,s.relief().wrap()).distinct()
                            .mapToObj(offset->new Basin(new Area(s.x()+offset,s.z(),s.dx(),s.dz(),
                                    s.divide().head(),s.divide().rise(),s.divide().fan()),
                                    s.relief().massif().tarn,s.relief().massif().lowLake))).toList();
            PacketDistributor.sendToPlayer(player,new Lakes(basins));
        }
    }
}
