package com.baronwu.fantasticworld;

import java.util.List;
import static com.baronwu.fantasticworld.ReliefZones.*;

/**
 * alpha.57 从高原汇水图生成可通行的谷底和向低地展开的谷口。
 * ReliefZones 与 MountainSurface 共用同一横断面。只塑造地形，不放水或替换群系。
 */
final class ValleyNetwork {
    // rise 是谷底相对低地基准的高度。floor 表示宽谷底的覆盖程度，weight 包含两侧谷坡。
    // 维护提示：普通谷段的 ravine 可以为空。只在有裂谷剖面时附加三维侵蚀，避免把普通谷底也凿穿。
    record Section(double rise, double floor, double weight, Ravine ravine) {
        Section(double rise,double floor,double weight) {this(rise,floor,weight,null);}
    }
    static final Section NONE = new Section(0,0,0);
    private record Point(double rise,double flow,double strength) {}
    private record Segment(double x,double z,double dx,double dz,double length2,
                           Point from,Point to,Segment next) {}
    private final Segment[] grid = new Segment[N];
    private final EarthLayout earth;
    private final int pole;
    private final boolean canyons;

    ValleyNetwork(int pole, EarthLayout earth, List<Center> centers, boolean[] land,
                  double[] surface, double[] spill, int[] order, int[] outlet, double[] bendX, double[] bendZ, boolean canyons,boolean broad) {
        this.canyons=canyons;
        this.pole=pole;
        this.earth=earth;
        double[] water=new double[N];
        int[] tail=new int[N];
        // 让每座高原至少有一条可通行的干谷，较小的支沟依靠实际上游面积形成。
        for(Center c:centers) {
            int col=(int)Math.floor((c.x()+2.*pole)*W/(4*pole));
            int row=(int)Math.floor((c.z()+(double)pole)*H/(2*pole));
            water[row*W+col]=broad ? 42 : 18;
        }
        for(int n=N-1;n>=0;n--) {
            int i=order[n],j=outlet[i];
            if(j<0)continue;
            water[i]+=smooth((surface[i]-45)/125);
            water[j]+=water[i];
            // 展开谷口后再让水路淡出，避免在坡脚提前交回起伏较大的低地噪声。
            if(spill[i]>45)tail[i]=5;
            tail[j]=Math.max(tail[j],tail[i]-1);
        }
        Point[] points=new Point[N];
        double cell=4.*pole/W;
        // 下游先定高。同一节点只有一个高程，支流不会各自生成不同高度的出口。
        for(int i:order) {
            int j=outlet[i];
            if(j<0) { points[i]=new Point(0,1,1); continue; }
            double length=cell*Math.hypot(Math.IEEEremainder(j%W-i%W,W)+bendX[j]-bendX[i],
                    j/W-i/W+bendZ[j]-bendZ[i]);
            // 默认尺度下每千格上升 1 至 85 格。大世界按网格长度缩放最小坡降，防止长河倒推过高。
            double below=points[j].rise;
            double target=Math.min(222,.74*spill[i])*smooth((spill[i]-14)/100);
            double rise=Math.clamp(target,below+length/Math.max(1000,cell),below+length*.085);
            double flow=Math.min(1,Math.log1p(water[i]/5)/Math.log(16));
            // 放宽高原后用更大的汇水量筛选支谷，避免台面切成一串窄脊。
            double strength=(broad ? smooth((water[i]-15)/27) : smooth((water[i]-4)/14))*smooth(tail[i]/2.);
            points[i]=new Point(rise,flow,strength);
        }
        for(int i=0;i<N;i++) {
            int j=outlet[i];
            if(j<0 || !land[i] || points[i].strength==0)continue;
            double x=i%W+bendX[i],z=i/W+bendZ[i];
            double dx=Math.IEEEremainder(j%W-i%W,W)+bendX[j]-bendX[i],dz=j/W-i/W+bendZ[j]-bendZ[i];
            double len2=dx*dx+dz*dz;
            if(len2<1e-12)continue;
            // 半格用于就近取索引，另留一格容纳最宽的外坡，跨经线时保留相对坐标。
            for(int row=Math.max(0,(int)Math.ceil(Math.min(z,z+dz)-1.5));row<=Math.min(H-1,Math.max(z,z+dz)+1.5);row++)
                for(int col=(int)Math.ceil(Math.min(x,x+dx)-1.5);col<=Math.max(x,x+dx)+1.5;col++) {
                    int index=row*W+Math.floorMod(col,W);
                    grid[index]=new Segment(x-col,z-row,dx,dz,len2,points[i],points[j],grid[index]);
                }
        }
    }

    private static double smooth(double t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }

    Section sample(int x,int z) {
        double a=(double)x/pole,b=(double)z/pole;
        double u=(a+2)*W/4-.5,v=(b+1)*H/2-.5;
        // 共享坐标扰动保持汇流口相接。控制短波幅度，避免谷底回折或被挤成窄缝。
        u+=.23*earth.noise(a,b,153,181)+.055*earth.noise(a,b,511,182)+.085*earth.noise(a,b,261,198);
        v+=.23*earth.noise(a,b,153,183)+.055*earth.noise(a,b,511,184)+.085*earth.noise(a,b,261,199);
        int col=(int)Math.floor(u+.5),row=(int)Math.floor(v+.5);
        if(row<0 || row>=H)return NONE;
        Segment first=grid[row*W+Math.floorMod(col,W)];
        if(first==null)return NONE;
        double rock=earth.noise(a,b,319,186);
        double openness=1+.51*rock+.22*earth.noise(a,b,754,187);
        double lean=earth.noise(a,b,178,188);
        double floor=0,weight=0,sum=0,height=0;
        for(Segment s=first;s!=null;s=s.next) {
            double dx=u-col-s.x,dz=v-row-s.z;
            double t=Math.clamp((dx*s.dx+dz*s.dz)/s.length2,0,1);
            dx-=t*s.dx;dz-=t*s.dz;
            double d2=dx*dx+dz*dz;
            if(d2>=1)continue;
            Point l=s.from,r=s.to;
            double rise=l.rise+(r.rise-l.rise)*t;
            double flow=l.flow+(r.flow-l.flow)*t;
            double power=l.strength+(r.strength-l.strength)*smooth(t);
            // 台面较宽，穿过山肩时收窄，坡脚向外展开。汇流量控制宽度但不决定纵坡。
            double mouth=smooth((146-rise)/108);
            double upland=smooth((rise-132)/86);

            double side=(dx*s.dz-dz*s.dx)/Math.sqrt(s.length2);
            // 岸线偏向随岩性变化，避免一条流域的所有转弯都朝同侧展开。
            double asymmetry=lean*Math.tanh(12*side);
            double core=Math.clamp((.05+.065*upland+.32*mouth)*(.74+.58*flow)*openness*(1+.42*asymmetry),.042,.55);
            double bank=(.26+.14*flow+.11*rock)*(1+.46*asymmetry);
            double d=Math.sqrt(d2);
            double span=Math.min(1-core,bank);
            double cross=(d-core)/span;
            double cut=1-smooth(cross);
            if(canyons) {
                // 先按原河道高程决定出口，再压低整条谷底。映射单调，汇流节点仍然同高。
                double head=smooth((rise-15)/122);
                rise-=.32*Math.max(0,rise-24);
                // 保留原谷肩外界。谷底向下游展开，岩壁随之退让并在平原消失。
                double foot=.04+.20*(1-head)+.04*asymmetry;
                double reach=.51+.19*(1-head)+.09*rock;
                double wall=RiftProfile.wall((cross-foot)/reach);
                cut+=head*.94*(1-wall-cut);
            }
            double w=power*cut;
            if(w<=0)continue;
            double flat=power*(1-smooth((d/core-.29)/1.08));
            // 汇合处按距谷线的距离混合高程，避免两条谷底争用同一列时形成陡坎。
            double influence=w*w/(.0001+d2);
            double shelf=smooth((d/core-.08)/1.2);
            height+=influence*(rise+(7+4*rock+2*asymmetry)*shelf);
            sum+=influence;
            weight=Math.max(weight,w);
            floor=Math.max(floor,flat);
        }
        return sum==0 ? NONE : new Section(height/sum,floor,weight);
    }
}
