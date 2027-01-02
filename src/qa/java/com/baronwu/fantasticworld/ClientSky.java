package com.baronwu.fantasticworld;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public class ClientSky {
    static boolean sent;
    static int ticks,scene,ready,xx,zz;
    static volatile boolean moved;
    static long until;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc=Minecraft.getInstance();
        if(!sent && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            sent=true;
            var settings=new LevelSettings("BFW alpine",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.options.pauseOnLostFocus=false;
            mc.smartCull=false;
            mc.options.renderDistance().set(8);
            mc.options.simulationDistance().set(5);
            mc.createWorldOpenFlows().createFreshLevel("alpine114",settings,new WorldOptions(487361L,true,false),
                    WorldPresets::createNormalWorldDimensions,mc.screen);
        }
        if(mc.level==null || mc.player==null || ++ticks<90)return;
        if(ticks>90) {
            if(!moved || scene>=6)return;
            int chunks=0;
            for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++)
                if(mc.level.getChunkSource().getChunk((xx>>4)+i,(zz>>4)+j,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null)chunks++;
            if(ticks%180==0)System.out.println("READY scene="+scene+" loaded="+chunks+" pos="+mc.player.blockPosition()+" render="+mc.levelRenderer.getSectionStatistics());
            if(chunks>=81 && ready==1) {
                mc.levelRenderer.allChanged();
                until=System.nanoTime()+38_000_000_000L;
            }
            if(ready==110)mc.levelRenderer.needsUpdate();
            if(mc.screen!=null || Math.abs(mc.player.getX()-xx)>3 || Math.abs(mc.player.getZ()-zz)>3
                    || chunks<81 || ++ready<360 || System.nanoTime()<until)return;
            moved=false;
            try(var shot=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                shot.writeToFile(Path.of("view"+(scene+1)+".png"));
            }
            System.out.println("SAVED "+mc.levelRenderer.getSectionStatistics()+" scene="+scene+" loaded="+chunks+" pos="+mc.player.blockPosition());
            ready=0;
            if(++scene==6)mc.stop();else move(mc,scene);
            return;
        }
        var p=AtlasSettings.active.planet();
        if(p==null || p.seed()!=487361L || !p.options().valley().drifts())throw new AssertionError("world settings");
        BlockPos pos=new BlockPos(1824,550,2282);
        BlockAndTintGetter getter=(BlockAndTintGetter)java.lang.reflect.Proxy.newProxyInstance(
                ClientSky.class.getClassLoader(),new Class[]{BlockAndTintGetter.class},(o,m,a)->0x86b65d);
        int grass=BiomeColors.getAverageGrassColor(getter,pos);
        int outside=BiomeColors.getAverageGrassColor(getter,new BlockPos(1824,65,2282));
        int leaves=BiomeColors.getAverageFoliageColor(getter,pos);
        if(grass==outside || outside!=0x86b65d || leaves!=outside)throw new AssertionError("wrong tint "+Integer.toHexString(grass));
        var s=p.valleys().get(0);
        var group=s.relief().massif();
        var palette=new java.util.HashSet<Integer>();
        for(var key:PlateauBiome.LAKES) {
            var biome=mc.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getHolderOrThrow(key).value();
            palette.add(biome.getWaterColor());
        }
        if(palette.size()!=6 || palette.contains(0x3f76e4))throw new AssertionError("bad lake registry");
        int loEdge=ValleyWeather.grass(pos,0xb4b54d), hiEdge=ValleyWeather.grass(pos,0xb6b54d);
        System.out.printf("MEADOW test rgb %06x %06x%n",loEdge,hiEdge);
        for(int j=0;j<=16;j+=8)if(Math.abs(((loEdge>>j)&255)-((hiEdge>>j)&255))>2)throw new AssertionError("yellow seam");
        int hi=0,lo=0;
        for(var lake:java.util.List.of(group.tarn,group.lowLake)) {
            double k=s.divide().scale();
            int x=s.x(lake.a()*k,lake.b()*k);
            int z=s.z(lake.a()*k,lake.b()*k);
            int c=BiomeColors.getAverageWaterColor(getter,new BlockPos(x,lake.level(),z));
            if(c!=lake.color(0))throw new AssertionError("missing water tint "+Integer.toHexString(c));
            if(lake.high())hi=c;else lo=c;
        }
        int ordinary=BiomeColors.getAverageWaterColor(getter,pos);
        if(hi==lo || ordinary!=outside)throw new AssertionError("lake palette");
        String result="ALPINE CLIENT 487361 grass="+Integer.toHexString(grass)+" outside="+Integer.toHexString(outside)+" leaves="+Integer.toHexString(leaves)+" tarn="+Integer.toHexString(hi)+" valley="+Integer.toHexString(lo)+" water="+Integer.toHexString(ordinary)+" palette="+palette;
        System.out.println(result);
        Files.writeString(Path.of("alpine.txt"),result);
        move(mc,0);
    }

    static void move(Minecraft mc,int index) {
        var p=AtlasSettings.active.planet();
        var s=p.valleys().get(3);
        var m=s.relief().massif();
        var r=s.divide();
        double k=r.scale();
        int[][] cameras={{61796,714,5771,91,34},{61762,706,5753,15,15},{60836,733,5882,-34,34},{60892,763,6444,-53,-4},{60924,753,6468,-53,-20},{60948,1348,6662,9,28}};
        int[] c=cameras[index];
        int x=c[0],z=c[2],eye=c[1],pitch=c[4];
        float yaw=c[3];
        xx=x;
        zz=z;
        mc.options.hideGui=true;
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        server.execute(()->{
            var player=server.getPlayerList().getPlayer(id);
            server.overworld().setDayTime(3700);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(server.overworld(),x+.5,eye,z+.5,yaw,(float)pitch);
            moved=true;
            System.out.println("VIEW "+index+" x="+x+" y="+eye+" z="+z+" yaw="+yaw+" pitch="+pitch);
        });
    }
}
