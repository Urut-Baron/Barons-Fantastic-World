package com.baronwu.fantasticworld;

import java.util.Arrays;
import java.util.PriorityQueue;
import static com.baronwu.fantasticworld.ReliefZones.*;

/**
 * alpha.54 只在建图时计算一次。由海岸反向淹没低洼地，记录每个网格通向低处的出口。
 * 连续谷槽按汇水面积加宽，最终只削减高原抬升，不改变海陆和原版含水层。
 */
final class HighlandDrainage {
    private record Node(int cell,double level) implements Comparable<Node> {
        public int compareTo(Node other) {
            int c=Double.compare(level,other.level);
            return c!=0?c:Integer.compare(cell,other.cell);
        }
    }
    private record Reach(double x,double z,double dx,double dz,double length2,
                         double start,double end,Reach next) {}

    private final Reach[] nearby;
    private final ValleyNetwork network;
    private final int pole;
    private final EarthLayout earth;

    HighlandDrainage(int pole,EarthLayout earth,boolean[] land,double[] surface,java.util.List<Center> centers,boolean canyonValleys,boolean broad,boolean chains) {
        this.pole=pole;
        this.earth=earth;
        int[] outlet=new int[N],order=new int[N],area=new int[N];
        Arrays.fill(outlet,-1);
        var open=new PriorityQueue<Node>();
        double[] spill=new double[N];
        Arrays.fill(spill,Double.POSITIVE_INFINITY);
        // 平缓盆地中加入局部岩性差异，避免等高格按行号依次出队形成平行沟。
        double[] friction=new double[N];
        for(int i=0;i<N;i++)friction[i]=Math.exp(1.45*earth.noise(4.*(i%W)/W,4.*(i/W)/W,211,185));
        for(int i=0;i<N;i++) {
            if(!land[i]){
                open.add(new Node(i,0));
                spill[i]=0;
            } else area[i]=1;
        }
        // 优先跨过最低的鞍部。极小的正坡降让盆地中的水路向最近的溢口汇合。
        int count=0;
        while(!open.isEmpty()) {
            var here=open.remove();
            int i=here.cell;
            if(here.level!=spill[i])continue;
            order[count++]=i;
            for(int k=0;k<8;k++) {
                int j=neighbor(i,k);
                if(j<0 || !land[j])continue;
                double travel=(k<4?1:Math.sqrt(2))*(friction[i]+friction[j]);
                double level=Math.max(surface[j],here.level)+travel*.16;
                if(level>=spill[j])continue;
                spill[j]=level;
                outlet[j]=i;
                open.add(new Node(j,level));
            }
        }
        int[] upstream=new int[N];
        Arrays.fill(upstream,-1);
        for(int n=count-1;n>=0;n--) {
            int i=order[n],j=outlet[i];
            if(j>=0) {
                area[j]+=area[i];
                if(upstream[j]<0 || area[i]>area[upstream[j]])upstream[j]=i;
            }
        }
        // 向主支流相邻两点的中点移动拐角，支流与干流仍共用同一汇合点。
        double[] bendX=new double[N],bendZ=new double[N];
        for(int i=0;i<N;i++) {
            int a=upstream[i],b=outlet[i];
            if(a<0 || b<0)continue;
            bendX[i]=.26*(Math.IEEEremainder(a%W-i%W,W)+Math.IEEEremainder(b%W-i%W,W));
            bendZ[i]=.26*(a/W+b/W-2*(i/W));
        }
        if (chains) {
            // 将主支流折角分摊给相邻节点。所有汇入同一河口的支谷使用同一个偏移。
            for (int pass=0;pass<3;pass++) {
                double[] bx=bendX.clone(),bz=bendZ.clone();
                for (int i=0;i<N;i++) {
                    int a=upstream[i],b=outlet[i];
                    if(a<0 || b<0)continue;
                    double dx=Math.IEEEremainder(a%W-i%W,W)+Math.IEEEremainder(b%W-i%W,W);
                    double dz=a/W+b/W-2*(i/W);
                    bendX[i]=Math.clamp(.50*bx[i]+.25*(bx[a]+bx[b]+dx),-.62,.62);
                    bendZ[i]=Math.clamp(.50*bz[i]+.25*(bz[a]+bz[b]+dz),-.62,.62);
                }
            }
        }
        // 保持旧存档的谷槽算法与索引不变，新世界只保留新索引。
        if(centers!=null) {
            network=new ValleyNetwork(pole,earth,centers,land,surface,spill,order,outlet,bendX,bendZ,canyonValleys,broad);
            nearby=null;
            return;
        }
        network=null;
        nearby=new Reach[N];
        for(int i=0;i<N;i++) {
            int j=outlet[i];
            // 过滤过小的支沟。低地不额外切槽，保留走出高原的最后一段。
            if(j<0 || area[i]<6 || Math.max(surface[i],surface[j])<24)continue;
            double dx=Math.IEEEremainder(j%W-i%W,W),dz=j/W-i/W;
            double start=strength(area[i]),end=land[j]?strength(area[j]):start;
            double vx=dx+bendX[j]-bendX[i],vz=dz+bendZ[j]-bendZ[i];
            // 拐角最多偏移 0.52 格，加上河谷半宽后不超过一格。
            for(int row=Math.max(0,Math.min(i/W,j/W)-1);row<=Math.min(H-1,Math.max(i/W,j/W)+1);row++)
                for(int col=i%W+(int)Math.min(0,dx)-1;col<=i%W+(int)Math.max(0,dx)+1;col++) {
                    int index=row*W+Math.floorMod(col,W);
                    nearby[index]=new Reach(i%W-col+bendX[i],i/W-row+bendZ[i],vx,vz,vx*vx+vz*vz,start,end,nearby[index]);
                }
        }
    }
    // 对数压缩支流与干流的宽度差，避免大大陆中一条干流切开整个台面。
    private static double strength(int area) {
        return Math.min(1,Math.log(area/5.)/Math.log(14));
    }
    ValleyNetwork.Section section(int x,int z) {return network.sample(x,z);}
    double valley(int x,int z) {
        if(network!=null)return section(x,z).weight();
        double a=(double)x/pole,b=(double)z/pole;
        double u=(a+2)*W/4-.5,v=(b+1)*H/2-.5;
        // 扰动采样位置，所有相接的支流共享弯曲后的河口。
        u+=.34*earth.noise(a,b,153,181)+.12*earth.noise(a,b,511,182);
        v+=.34*earth.noise(a,b,153,183)+.12*earth.noise(a,b,511,184);
        int col=(int)Math.floor(u+.5),row=(int)Math.floor(v+.5);
        if(row<0 || row>=H)return 0;
        double cut=0;
        for(Reach r=nearby[row*W+Math.floorMod(col,W)];r!=null;r=r.next) {
            double dx=u-col-r.x,dz=v-row-r.z;
            double t=Math.clamp((dx*r.dx+dz*r.dz)/r.length2,0,1);
            double size=r.start+(r.end-r.start)*t;
            double width=.11+.34*size;
            dx-=t*r.dx;dz-=t*r.dz;
            double q=(dx*dx+dz*dz)/(width*width);
            if(q<1)cut=Math.max(cut,size*(1-q)*(1-q));
        }
        return cut;
    }
}
