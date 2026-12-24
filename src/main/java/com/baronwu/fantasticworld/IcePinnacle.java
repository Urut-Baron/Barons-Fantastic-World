package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;

import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 一座山组只选主冰槽对面的副峰。先找实际高点，再把峰尖的天然基岩和雪变成冰。 */
record IcePinnacle(int x,int y,int z,int radius,int depth,Shard[] shards) {
    record Shard(double dx,double dz,int up,double size) {}

    static IcePinnacle plan(Site s,AlpineMassif.Peak peak) {
        var r=s.divide();
        double k=r.scale();
        int x=s.x(peak.a()*k,peak.b()*k),z=s.z(peak.a()*k,peak.b()*k),y=Integer.MIN_VALUE;
        for(int step : new int[]{5,1}) {
            int range=step==5?5*(int)Math.ceil(54*k/5):5;
            int cx=x,cz=z;
            for(int i=-range;i<=range;i+=step)for(int j=-range;j<=range;j+=step) {
                var c=CliffProfile.at(s,cx+i,cz+j);
                if(c==null || c.waterBasin())continue;
                int h=(int)Math.ceil(c.floor())-1;
                if(h>y) {x=cx+i;z=cz+j;y=h;}
            }
        }
        int radius=(int)Math.round(27+14*k);
        int depth=(int)Math.round(49+13*r.rise());
        var shards=new Shard[Planet.point(x,z,s.seed()^8921)>0?4:3];
        double phase=r.phase();
        for(int i=0;i<shards.length;i++) {
            double angle=phase+i*2*Math.PI/shards.length+.28*Planet.point(i,1,s.seed()^8922);
            double reach=radius*(.61+.15*Planet.point(i,2,s.seed()^8922));
            // 保证相邻两层在方块网格上有重叠，末端不会浮在空中。
            int up=Math.max((int)Math.ceil(reach),19+(int)Math.round(7*Planet.point(i,3,s.seed()^8922)));
            shards[i]=new Shard(Math.cos(angle)*reach,Math.sin(angle)*reach,up,3.9+.8*Planet.point(i,4,s.seed()^8922));
        }
        return new IcePinnacle(x,y,z,radius,depth,shards);
    }

    boolean place(WorldGenLevel world,Site s,int x0,int z0) {
        if(x0>x+radius || z0>z+radius || x0+15<x-radius || z0+15<z-radius)return false;
        boolean changed=false;
        var p=new BlockPos.MutableBlockPos();
        for(int i=x0;i<x0+16;i++)for(int j=z0;j<z0+16;j++) {
            int u=i-x,v=j-z;
            double d=Math.sqrt(u*u+v*v)/radius;
            if(d>1)continue;
            double edge=s.noise(i/8.,j/8.,8923);
            int bottom=y-depth+(int)Math.round(depth*.80*d*d+edge*6);
            int top=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,i,j)-1;
            if(world.getBlockState(p.set(i,top+1,j)).is(Blocks.SNOW))top++;
            // 外缘渐薄，保留原高程。遇到矿物、空腔、树木或人工材料就停止。
            for(int h=top;h>=bottom;h--) {
                var old=world.getBlockState(p.set(i,h,j));
                if(!old.is(Blocks.SNOW) && !AlpineSurface.mountainMaterial(old))break;
                var ice=d<.56+.18*edge && (h<top-2 || edge>.23)?Blocks.BLUE_ICE:Blocks.PACKED_ICE;
                if(!old.is(ice))changed|=world.setBlock(p,ice.defaultBlockState(),2);
            }
        }
        // 每支从峰内出发。按绝对坐标逐层截取当前区块，生成顺序不影响跨区块的接缝。
        for(var shard:shards)for(int n=0;n<=shard.up;n++) {
            int h=y-11+n;
            if(h>=world.getMaxBuildHeight())break;
            double t=(double)n/shard.up;
            double cx=x+t*shard.dx,cz=z+t*shard.dz,w=shard.size*(1-t)+1.16;
            for(int i=Math.max(x0,(int)Math.ceil(cx-w));i<=Math.min(x0+15,cx+w);i++)
                for(int j=Math.max(z0,(int)Math.ceil(cz-w));j<=Math.min(z0+15,cz+w);j++) {
                    double q=(i-cx)*(i-cx)+(j-cz)*(j-cz);
                    if(q>w*w)continue;
                    var old=world.getBlockState(p.set(i,h,j));
                    if(!old.isAir() && !old.is(Blocks.SNOW))continue;
                    changed|=world.setBlock(p,(q<w*w*.52?Blocks.BLUE_ICE:Blocks.PACKED_ICE).defaultBlockState(),2);
                }
        }
        return changed;
    }
}
