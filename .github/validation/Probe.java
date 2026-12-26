package com.baronwu.fantasticworld;

import java.util.*;
import java.nio.file.*;
import java.awt.image.BufferedImage;
import javax.imageio.ImageIO;
import net.minecraft.core.*;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder(BaronsFantasticWorld.ID)
@PrefixGameTestTemplate(false)
public class Probe {
    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason);
    }

    @GameTest(template="probe",timeoutTicks=500)
    public static void verify(GameTestHelper helper) throws Exception {
        ServerLevel level=helper.getLevel();
        var gen=level.getChunkSource().getGenerator();
        var planet=AtlasSettings.active.planet();
        check(gen instanceof NoiseBasedChunkGenerator && planet!=null && !planet.valleys().isEmpty(),"no valleys or wrong generator");
        var s=planet.valleys().getFirst();
        var r=s.divide();
        double k=r.scale();
        boolean rim=s.rim();
        System.out.println("PROBE start rim="+rim+" groups="+planet.valleys().size());
        double a=350,b=r.center(s,a,0);
        int cx=s.x(a*k,b*k),cz=s.z(a*k,b*k);
        int x0=(cx>>4)*16-32,z0=(cz>>4)*16-32;
        for(int x=x0;x<x0+64;x+=16)for(int z=z0;z<z0+64;z+=16) {
            level.setChunkForced(x>>4,z>>4,true);
            level.getChunk(x>>4,z>>4);
        }
        var surface=new HashMap<BlockPos,Integer>();
        var below=new HashMap<BlockPos,Integer>();
        BlockPos shore=null,inlet=null;
        int possible=0,wet=0;
        for(int x=x0+3;x<x0+61;x++)for(int z=z0+3;z<z0+61;z++){
            double u=s.along(x,z)/k,v=s.across(x,z)/k;
            var w=CascadeValley.water(r,s,u,v);
            if(w==null || w.bank()>.98)continue;
            var p=new BlockPos(x,w.level(),z);
            var state=level.getBlockState(p);
            if(w.bank()<.50) {
                possible++;
                if(state.is(Blocks.WATER)) {
                    wet++;
                    surface.put(p,w.liquid());
                    below.put(p,state.getValue(LiquidBlock.LEVEL));
                    level.scheduleTick(p,state.getFluidState().getType(),1);
                }
            }
            if(shore==null && w.bank()>.62 && state.is(Blocks.WATER)) {
                var q=p.below();
                if(!level.getFluidState(q).is(Fluids.WATER))continue;
                for(var dir:Direction.Plane.HORIZONTAL) {
                    var dst=q.relative(dir);
                    if(AlpineSurface.mountainMaterial(level.getBlockState(dst)) && level.getBlockState(dst.below()).isSolid() && level.getFluidState(dst).isEmpty()) {
                        inlet=q;
                        shore=dst;
                        level.setBlockAndUpdate(dst,Blocks.AIR.defaultBlockState());
                        level.scheduleTick(q,Fluids.WATER,1);
                        break;
                    }
                }
            }
        }
        System.out.println("PROBE river center="+cx+","+cz+" wet="+wet+"/"+possible+" sample="+surface.size()+" shore="+shore);
        if(possible<100 || wet<.9*possible) {helper.fail("missing channel");return;}
        var cut=shore;
        var feed=inlet;
        // 远处强加载区不一定进入 GameTest 服务器的自然水刻队列。显式走同一个原版水刻方法，
        // 以免在水面和岸边从未更新过的情况下得到虚假的“全稳定”。
        if(feed!=null) {
            System.out.println("PROBE feed="+feed+" "+level.getBlockState(feed)+" cut="+level.getBlockState(cut));
            level.getFluidState(feed).tick(level,feed);
            System.out.println("PROBE immediate bank="+level.getBlockState(cut));
        }
        int calls=0;
        for(int t=0;t<8;t++) {
            for(var p:surface.keySet()) {
                var fluid=level.getFluidState(p);
                if(!fluid.isEmpty()){fluid.tick(level,p);calls++;}
            }
        }
        System.out.println("PROBE explicit fluid ticks="+calls);
        helper.runAfterDelay(100,()->{
            int matched=0,running=0,before=0,planned=0,overflow=0,changed=0,missing=0;
            var levels=new TreeSet<Integer>();
            for(var e:surface.entrySet()) {
                var p=e.getKey();
                var state=level.getBlockState(p);
                if(e.getValue()!=0)planned++;
                if(below.get(p)!=0)before++;
                if(!state.is(Blocks.WATER)){missing++;continue;}
                int n=state.getValue(LiquidBlock.LEVEL);
                if(!level.getFluidState(p.above()).isEmpty())overflow++;
                if(n==e.getValue())matched++;
                if(n!=below.get(p))changed++;
                if(n>0 && n<8)running++;
                levels.add(n);
            }
            boolean entered=cut!=null && !level.getFluidState(cut).isEmpty();
            System.out.printf("PROBE tick100 n=%d matched=%d plannedFlow=%d beforeFlow=%d afterFlow=%d stages=%s changed=%d missing=%d overflow=%d dugShoreWet=%b%n",
                    surface.size(),matched,planned,before,running,levels,changed,missing,overflow,entered);
            if(rim && (levels.size()<7 || matched<.94*surface.size() || overflow>.05*surface.size() || !entered)) {
                helper.fail("water stability or bank flow");return;
            }
            try {
                var peak=s.relief().massif().main();
                int px=s.x(peak.a()*k,peak.b()*k),pz=s.z(peak.a()*k,peak.b()*k);
                var random=level.getChunkSource().randomState();
                int[] height=new int[4096];
                long start=System.nanoTime();
                var bounds=LevelHeightAccessor.create(level.getMinBuildHeight(),level.getHeight());
                try(var batch=new AtlasBatch()) {
                    batch.run(64,j->{for(int i=0;i<64;i++){
                        height[j*64+i]=gen.getBaseHeight(px+(i-32)*12,pz+(j-32)*12,Heightmap.Types.OCEAN_FLOOR_WG,bounds,random);
                    }});
                }
                long ms=(System.nanoTime()-start)/1000000;
                Arrays.sort(height);
                System.out.printf("PROBE 64x64 step12 peak=%d,%d min=%d median=%d max=%d timeMs=%d%n",px,pz,height[0],height[2048],height[4095],ms);
                int x1=s.x(-305*k,(r.center(s,-305,0)+132)*k);
                int z1=s.z(-305*k,(r.center(s,-305,0)+132)*k);
                int spruce=0,snow=0,rock=0;
                var depths=new TreeSet<Integer>();
                for(int x=x1-32;x<x1+32;x++)for(int z=z1-32;z<z1+32;z++){
                    var p=new BlockPos(x,level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1,z);
                    var ground=level.getBlockState(p);
                    if(ground.is(Blocks.SPRUCE_LOG))spruce++;
                    if(ground.is(Blocks.SNOW_BLOCK))snow++;
                    if(ground.is(Blocks.STONE) || ground.is(Blocks.ANDESITE))rock++;
                    var dust=ground.is(Blocks.SNOW)?ground:level.getBlockState(p.above());
                    if(dust.is(Blocks.SNOW))depths.add(dust.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS));
                }
                System.out.printf("PROBE flank=%d,%d spruceColumns=%d snow=%d rock=%d layers=%s%n",x1,z1,spruce,snow,rock,depths);
                if(ms>60000 || height[4095]<r.head()+420*r.rise())helper.fail("slow or lost summit");
                else helper.succeed();
            } catch(Throwable t) {t.printStackTrace();helper.fail(t.toString());}
        });
    }
}
