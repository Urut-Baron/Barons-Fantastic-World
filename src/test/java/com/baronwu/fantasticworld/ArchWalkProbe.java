package com.baronwu.fantasticworld;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * 在隔离的 NeoForge 测试服上从 ServerStartedEvent 调用 run。此检查会生成整条路径沿线的区块。
 * 只读装饰后的实体方块，检查树木、水体和台阶。不会随模组发布或在玩家进入存档时运行。
 */
public final class ArchWalkProbe {
    private ArchWalkProbe() {}

    public static void run(ServerLevel level) {
        var site=AtlasSettings.active.planet().zones().mountainSites().getFirst();
        route(level,site,true);
        if(site.arched())route(level,site,false);
    }

    private static long key(int x,int z) {return ((long)x<<32) ^ Integer.toUnsignedLong(z);}

    private static boolean canStand(ServerLevel level,LevelChunk chunk,BlockPos.MutableBlockPos pos,int x,int y,int z) {
        var base=chunk.getBlockState(pos.set(x,y,z));
        if(!base.getFluidState().isEmpty() || !base.isFaceSturdy(level,pos,Direction.UP))return false;
        // 多留一格跳跃时的头部空间。
        for(int h=1;h<=3;h++) {
            var state=chunk.getBlockState(pos.set(x,y+h,z));
            if(!state.getFluidState().isEmpty() || !state.getCollisionShape(level,pos).isEmpty())return false;
        }
        return true;
    }

    private static void route(ServerLevel level,HangingValleys.Site site,boolean top) {
        var ground=new HashMap<Long,Integer>();
        var start=new HashSet<Long>();
        var finish=new HashSet<Long>();
        var pos=new BlockPos.MutableBlockPos();
        int first=site.curved()?MountainApron.START:top?StoneArch.START:-155;
        int last=site.curved()?MountainApron.END:top?StoneArch.END:155;
        // 旋转后只按整格采样会漏掉部分对角列。上坡两侧各取 11 格，到平地后允许沿岸绕过湿地。
        for(int step=first*3;step<=last*3;step++) {
            double i=step/3.;
            double u=top?i:StoneArch.BEND, v=site.curved()?MountainApron.axis(site,u):StoneArch.axis(site,u)+(top?0:i);
            int radius=site.curved() && u>770?36:11;
            for(double j=-radius;j<=radius;j+=.5) {
                int x=site.x(u+(top?0:j),v+(top?j:0)), z=site.z(u+(top?0:j),v+(top?j:0));
                long k=key(x,z);
                if(i<first+3)start.add(k);
                if(i>last-3)finish.add(k);
                if(ground.containsKey(k))continue;
                var chunk=level.getChunk(x>>4,z>>4);
                var profile=CliffProfile.at(site,x,z);
                int guess=(int)Math.floor(top?profile.top(580):profile.arch().ground());
                for(int y=guess+2;y>=guess-2;y--)if(canStand(level,chunk,pos,x,y,z)) {
                    ground.put(k,y);
                    break;
                }
            }
        }
        var queue=new ArrayDeque<Long>();
        var steps=new HashMap<Long,Integer>();
        for(long k:start)if(ground.containsKey(k)) {queue.add(k);steps.put(k,0);}
        String name=site.curved()?"slope":top?"ridge":"arch";
        while(!queue.isEmpty()) {
            long k=queue.remove();
            if(finish.contains(k)) {
                System.out.printf("%s: %d steps, %d walkable columns%n",name,steps.get(k),ground.size());
                return;
            }
            int x=(int)(k>>32), z=(int)k;
            for(long n:new long[]{key(x+1,z),key(x-1,z),key(x,z+1),key(x,z-1)}) {
                if(steps.containsKey(n) || !ground.containsKey(n) || Math.abs(ground.get(n)-ground.get(k))>1)continue;
                steps.put(n,steps.get(k)+1);
                queue.add(n);
            }
        }
        throw new AssertionError("blocked "+name+" at "+site);
    }
}
