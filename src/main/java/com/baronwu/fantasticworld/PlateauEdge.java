package com.baronwu.fantasticworld;

import java.util.Arrays;
import static com.baronwu.fantasticworld.ReliefZones.*;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 先规划台面，再按距边缘的实际格数安排外坡、草地、山麓与主脊。 */
// alpha.69: 读取 plateauTransition，把台面到平原的坡面水平长度按倍率拉长；1× 时与旧版逐格一致。
final class PlateauEdge {
    private final EarthLayout earth;
    private final int pole;
    private final boolean chains, asymmetric, rim, frontRange;
    private final double cell, scale, width, transition;
    private final float[] inset=new float[N], style=new float[N], setback=new float[N];
    private final boolean[] mainland=new boolean[N];

    PlateauEdge(EarthLayout earth,int pole,TerrainOptions options,boolean chains,boolean asymmetric) {
        this.asymmetric=asymmetric;
        this.chains=chains;
        rim=options.valley().rim();
        frontRange=options.valley().front();
        this.earth=earth;
        this.pole=pole;
        cell=4.*pole/W;
        // 小世界同比缩小；大世界不把草原放大到几万格。
        scale=Math.min(1,cell/1000);
        width=(chains?1810:1350)*Math.pow(options.mountain().size(),.31);
        transition=options.transition();
        Arrays.fill(inset,(float)(-12*transition));
    }

    void continent(int[] cells,int count,int center,long seed) {
        double variant=Planet.point(center%W,center/W,seed^0x41abL);
        double roll=.5+.5*Planet.point(center%W,center/W,seed^0xd276L);
        // 多数先穿过草原，少量主脊更靠近台面入口。
        float gap=(float)(roll<.26 ? 1120+roll*1050 : 1620+705*(roll-.26)/.74);
        for(int k=0;k<count;k++) {
            int i=cells[k];
            mainland[i]=true;
            setback[i]=gap;
            style[i]=(float)variant;
        }
    }

    // 在成本等值线穿过网格边时记录交点。局部求最近距离，跨换日线取模。
    // 建图后每列只插值，避免把大陆面积、海岸阻力误当作平地距离。
    void finish(float[] cost,boolean[] land) {
        // alpha.69: 搜索半径与距离上限随过渡倍率扩张，拉长后的坡尾仍能平滑收束到零。
        int reach=(int)Math.ceil(10*transition);
        double cap=12*transition;
        double[] squared=new double[N];
        Arrays.fill(squared,cap*cap);
        for(int i=0;i<N;i++) for(int k=0;k<=2;k+=2) {
            int j=neighbor(i,k);
            if(j<0 || (cost[i]<=1)==(cost[j]<=1))continue;
            double t=(1.-cost[i])/(cost[j]-cost[i]);
            double x=i%W+(k==0?t:0), z=i/W+(k==2?t:0);
            for(int b=Math.max(0,i/W-reach);b<=Math.min(H-1,i/W+reach+1);b++)
                for(int a=i%W-reach;a<=i%W+reach+1;a++) {
                    int p=b*W+Math.floorMod(a,W);
                    squared[p]=Math.min(squared[p],(x-a)*(x-a)+(z-b)*(z-b));
                }
        }
        for(int i=0;i<N;i++) {
            double d=Math.sqrt(squared[i]);
            if(land[i] && !mainland[i]) continue;
            inset[i]=(float)(cost[i]<=1?d:-d);
        }
    }

    private double noise(int x,int z,int f,long salt) {
        return earth.noise((double)x/pole,(double)z/pole,f,salt);
    }

    double inside(int x,int z) {
        double d=grid(inset,x,z,pole)*cell/scale;
        if (d < -8000*transition || d>11000) return d;
        return d+182*noise(x,z,64,220)+61*noise(x,z,160,221);
    }

    private double gap(int x,int z) {
        return Math.clamp(grid(setback,x,z,pole)+235*noise(x,z,46,222),1080,2390);
    }

    // alpha.96 主脊沿真实台缘向内错开约一个地形格。两翼选址也要用同一条曲线。
    double crestOffset(int x,int z) {
        return inside(x,z)-axis(x,z);
    }

    private double axis(int x,int z) {
        return 970+276*noise(x,z,58,8153)+95*noise(x,z,147,9600);
    }

    // alpha.100 只沿高原面向赤道的半侧接峰。side 来自整片高原的中心，不随局部
    // 山脚法线转向，因而凹湾不会把山脊绕回背坡。背坡只走下面原有的长缓坡。
    private Zone front(int x,int z,double side,double d,double table,double fjord) {
        if(side<=0 || table<=.56 || fjord>=.16 || d>7200)return new Zone(table,0,fjord);
        double reach=fade(side,.085+.074*noise(x,z,41,9900),.44);
        if(reach==0)return new Zone(table,0,fjord);
        double offset=d-axis(x,z);
        double fold=noise(x,z,64,9601);
        // 较窄的内坡把台面留给草原。横向收窄山肩，不用降低整条脊线来缩小占地。
        double half=width*(offset>0?.62:.78)*(1+.16*fold);
        double distance=Math.abs(offset)*Math.pow(scale,.26);
        if(distance>=half)return new Zone(table,0,fjord);
        double inland=fade(earth.cachedMargin(x,z),.009,.056)*(1-fade(fjord,.04,.16));
        double pass=fade(noise(x,z,106,8154)+.38*fold+.25*noise(x,z,232,9602),-.62,.55);
        // 主轴上的低鞍仍能承雪，两翼在端部自行降回台面，海岸和峡湾保持开口。
        double chain=(.77+.20*pass)*(1-fade(distance/half,0,1));
        return new Zone(table,reach*chain*inland*fade(table,.56,.95),fjord);
    }

    private Zone ring(int x,int z,double d,double table,double fjord) {
        if(fjord>=.16 || table<=.43 || d>10500)return new Zone(table,0,fjord);
        // 在台缘法线方向量宽，小世界沿用旧缩放。山肩有宽窄变化，内坡更短，给高原腹地留出草甸。
        double offset=d-axis(x,z);
        double fold=noise(x,z,64,9601);
        double half=width*(offset>0?1.02:1.19)*(1+.16*fold);
        double distance=Math.abs(offset)*Math.pow(scale,.43);
        if(distance>=half)return new Zone(table,0,fjord);
        double inland=fade(earth.cachedMargin(x,z),.009,.056)*(1-fade(fjord,.04,.16));
        // 长波区分峰群，短波形成不同深度的山口。最低处仍有约七成山脊，不能把背坡乘到零。
        double pass=fade(noise(x,z,106,8154)+.38*fold+.25*noise(x,z,232,9602),-.62,.55);
        double shoulder=1-fade(distance/half,0,1);
        double chain=(.72+.26*pass)*shoulder*inland*fade(table,.43,.95);
        return new Zone(table,chain,fjord);
    }

    Zone zone(int x,int z,double side,double fjord,boolean planned,boolean divides) {
        double d=inside(x,z);
        if (d<=-6900*transition) return new Zone(0,0,fjord);
        if(asymmetric) {
            // 朝赤道的一侧是近山前缘，背侧留给台面和长缓坡。坡脚、山麓、峰脊共用同一法线。
            double front=fade(side+.13*noise(x,z,37,233),-.14,.55);
            // alpha.69: 坡面水平长度乘过渡倍率，同样的高差摊到更长的距离上。
            double ramp=(6800-5310*front)*transition;
            double table=fade(d,-ramp,0);
            // 维护提示：此处控制高原边缘的区域权重。扇形两翼的弯曲由 ValleyFan 处理，避免在两处重复弯折。
            if(divides) {
                if(frontRange)return front(x,z,side,d,table,fjord);
                if(rim)return ring(x,z,d,table,fjord);
                // alpha.81 大陆中部的长脊顺着台缘等高线转弯，连接相距很远的三谷山组。
                // 保留高原背面开口。小世界以实际格数限制坡度，海岸和峡湾不延伸山带。
                double arc=fade(side+.09*noise(x,z,53,8152),-.28,.44);
                if(arc==0 || d< -ramp || d>7000 || fjord>.16)return new Zone(table,0,fjord);
                double axis=975+220*noise(x,z,58,8153);
                double distance=(d-axis)*Math.pow(scale,.52);
                double chain=1-fade(Math.abs(distance),0,width);
                double inland=fade(earth.cachedMargin(x,z),.009,.056)*(1-fade(fjord,.04,.16));
                double saddle=.66+.16*noise(x,z,117,8154);
                return new Zone(table,chain*saddle*arc*inland*fade(table,.58,.97),fjord);
            }
            if(planned || front<=0 || d< -ramp*.56 || d>6800)return new Zone(table,0,fjord);
            double tilt=noise(x,z,82,234);
            double crest=(.61+.15*tilt+.11*noise(x,z,37,235))*width;
            double main=fade(d,-ramp*.56,crest)*(1-fade(d,crest,crest+1.45*width));
            double saddle=.68+.32*fade(noise(x,z,97,236),-.55,.29);
            double spur=fade(d,crest+.18*width,crest+1.07*width)
                    *(1-fade(d,crest+1.07*width,crest+2.23*width));
            double branches=.56*fade(noise(x,z,56,237)+.28*tilt,-.40,.40);
            return new Zone(table,front*Math.max(main*saddle,spur*branches)*(1-fade(d,5200,6800)),fjord);
        }
        // 低地自然起伏至约 Y200，余下五千格缓升到台面。两端保留小坡度。
        // alpha.69: 旧式宽高原的缓升段同样按过渡倍率拉长。
        double plateau=1;
        double rise=5000*transition, skirt=1900*transition;
        if (d< -rise) {
            double t=(d+rise+skirt)/skirt;
            plateau=.30*t*t*(2.42-1.42*t);
        } else if(d<0) {
            double t=(d+rise)/rise;
            plateau=.30+.70*t*(.65+t*(1.70-1.35*t));
        }
        if(d<1000 || d>10600) return new Zone(plateau,0,fjord);
        double start=gap(x,z);
        double inland=d-start;
        if(inland<=0)return new Zone(plateau,0,fjord);

        // 赤道侧主脊可沿高原延伸，或由低鞍部分成数段。内侧支脊始终留在山脚之后。
        double mode=grid(style,x,z,pole);
        double along=noise(x,z,28,223);
        double reach=fade(side+.27*along+.22*mode,-.16,.43);
        double bend=noise(x,z,90,224);
        double span=width*(1+.19*bend+.1*noise(x,z,213,225));
        double axis=inland/span;
        if (chains) {
            // 主脊向台面内侧分出起伏的副脊。两条脊线不共享宽度、鞍部或相位。
            reach=fade(side+.42*along+.22*mode,-.63,.30);
            double offset=.32*noise(x,z,71,236)+.14*noise(x,z,146,237);
            double crest=1.02+offset;
            double outer=fade(axis,0,crest)*(1-fade(axis,crest,crest+1.19));
            double saddle=.52+.48*fade(noise(x,z,103,238)+.27*along,-.57,.21);
            double innerAxis=2.17-.56*bend+.24*noise(x,z,57,239);
            double inner=fade(axis,innerAxis-.95,innerAxis)*(1-fade(axis,innerAxis,innerAxis+1.12));
            double branches=fade(along+.79*noise(x,z,81,240)-.24*mode,-.51,.40);
            double height=Math.max(outer*saddle,inner*(.67+.27*branches)*branches);
            return new Zone(plateau,reach*height*(1-fade(d,8800,10600)),fjord);
        }
        double main=fade(axis,0,1)*(1-fade(axis,1,2.12));
        double saddle=fade(noise(x,z,53,226)+.21*bend,-.59,.37);
        double pass=1-(1-saddle)*(.21+.70*fade(mode,.08,.74));
        double fork=fade(axis,1,1.83)*(1-fade(axis,1.83,2.96))*fade(along+.4*bend,-.25,.58);
        return new Zone(plateau,reach*Math.max(main*pass,.60*fork),fjord);
    }
}
