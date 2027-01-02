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
            mc.createWorldOpenFlows().createFreshLevel("alpine112",settings,new WorldOptions(487361L,false,false),
                    WorldPresets::createNormalWorldDimensions,mc.screen);
        }
        if(mc.level==null || mc.player==null || ++ticks<90)return;
        if(ticks>90) {
            if(!moved || scene>=5)return;
            int chunks=0;
            for(int i=-4;i<=4;i++)for(int j=-4;j<=4;j++)
                if(mc.level.getChunkSource().getChunk((xx>>4)+i,(zz>>4)+j,net.minecraft.world.level.chunk.status.ChunkStatus.FULL,false)!=null)chunks++;
            if(ticks%180==0)System.out.println("READY scene="+scene+" loaded="+chunks+" pos="+mc.player.blockPosition()+" render="+mc.levelRenderer.getSectionStatistics());
            if(chunks>=81 && ready==1) {
                mc.levelRenderer.allChanged();
                until=System.nanoTime()+35_000_000_000L;
            }
            if(ready==110)mc.levelRenderer.needsUpdate();
            if(mc.screen!=null || Math.abs(mc.player.getX()-xx)>3 || Math.abs(mc.player.getZ()-zz)>3
                    || chunks<81 || ++ready<320 || System.nanoTime()<until)return;
            moved=false;
            try(var shot=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                shot.writeToFile(Path.of("view"+(scene+1)+".png"));
            }
            System.out.println("SAVED "+mc.levelRenderer.getSectionStatistics()+" scene="+scene+" loaded="+chunks+" pos="+mc.player.blockPosition());
            ready=0;
            if(++scene==5)mc.stop();else move(mc,scene);
            return;
        }
        var p=AtlasSettings.active.planet();
        if(p==null || p.seed()!=487361L || !p.options().valley().buttresses())throw new AssertionError("world settings");
        BlockPos pos=new BlockPos(1824,550,2282);
        BlockAndTintGetter getter=(BlockAndTintGetter)java.lang.reflect.Proxy.newProxyInstance(
                ClientSky.class.getClassLoader(),new Class[]{BlockAndTintGetter.class},(o,m,a)->0x86b65d);
        int grass=BiomeColors.getAverageGrassColor(getter,pos);
        int outside=BiomeColors.getAverageGrassColor(getter,new BlockPos(1824,65,2282));
        int leaves=BiomeColors.getAverageFoliageColor(getter,pos);
        if(grass!=0xafe2bf || outside!=0x86b65d || leaves!=outside)throw new AssertionError("wrong tint "+Integer.toHexString(grass));
        var s=p.valleys().get(0);
        var group=s.relief().massif();
        var palette=new java.util.HashSet<Integer>();
        for(var key:PlateauBiome.LAKES) {
            var biome=mc.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getHolderOrThrow(key).value();
            palette.add(biome.getWaterColor());
        }
        if(palette.size()!=6 || palette.contains(0x3f76e4))throw new AssertionError("bad lake registry");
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
        double a,b,u,v,eye,pitch;
        switch(index) {
            case 0 -> {
                var bridge=m.landmarks(s).ice();
                a=bridge.a()+83;b=r.center(s,a,0);u=bridge.a();v=bridge.b();
                eye=bridge.deck()+4;pitch=8;
            }
            case 1 -> {
                a=-256;b=1813;u=-207;v=1719;
                eye=r.profile(s,a*k,b*k).floor()+32;pitch=31;
            }
            case 2 -> {
                a=-196;b=1780;u=-310;v=1720;
                eye=r.profile(s,a*k,b*k).floor()+16;pitch=2;
            }
            case 4 -> {
                var rock=m.landmarks(s).arch();
                a=rock.a()+98/k;b=r.center(s,a,-m.traverse.side());
                u=rock.a()+13;v=rock.b();eye=rock.y()-1;pitch=6;
            }
            default -> {
                var bridge=m.landmarks(s).ice();
                a=bridge.a()+55;b=r.center(s,a,0);u=bridge.a();v=bridge.b();
                eye=bridge.deck()-15;pitch=-13;
            }
        }
        int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
        float yaw=(float)Math.toDegrees(Math.atan2(x-s.x(u*k,v*k),s.z(u*k,v*k)-z));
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
