package com.baronwu.fantasticworld;

import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** alpha.88 谷头以下的错落支脊。每个山组只做一次选址，不在方块循环中搜索邻峰。 */
final class ValleyShoulders {
    private final Ridge[] ridges=new Ridge[8];
    private final ValleyFan fan;
    private final double from,across,drift;

    ValleyShoulders(Site s,AlpineDivide r,AlpineMassif.Peak main,int lead) {
        // 从汇流段朝主峰看。反算到扇形坐标之前，视线在实际地图上是一条直线。
        fan=r.fan();
        double k=r.scale();
        across=fan.acrossDistance(main.a()*k,main.b()*k)/k;
        from=fan.alongDistance(main.a()*k,across*k)/k;
        double mouth=2180;
        double q=fan.acrossDistance(mouth*k,r.center(s,mouth,0)*k)/k;
        drift=(q-across)/(fan.alongDistance(mouth*k,q*k)/k-from);

        long seed=s.seed()^8801;
        for(int i=0;i<ridges.length;i++) {
            int tier=i/2;
            int side=i%2==0?lead:-lead;
            // 主峰这一岸的第一座小峰更靠后。对岸向下游前伸，接下来的两岸交替向谷心探入。
            double a=640+573*tier+(i%2)*287+(71+14*tier)*Planet.point(i,0,seed);
            double mid=r.center(s,a,0),outer=r.center(s,a,side);
            double gap=Math.abs(outer-mid);
            // 上游落在相邻水道之间，汇合处沿支流外岸延续，不能把山脊捏进两河之间。
            double b=tier==0 && gap>730 ? mid+side*gap*(.47+.05*Planet.point(i,1,seed))
                    : outer+side*(463+98*Planet.point(i,1,seed));
            double height=(240-45*tier-(i%2)*27)*(1+.095*Planet.point(i,2,seed));
            ridges[i]=new Ridge(a,b,height,side*(.39+.23*Planet.point(i,3,seed)),
                    507+92*Planet.point(i,4,seed),399+77*Planet.point(i,5,seed));
        }
    }

    private record Ridge(double a,double b,double height,double lean,double length,double width) {
        double relief(double x,double z,double warp) {
            double run=(x-a)/length;
            if(run<-.84 || run>1.5)return 0;
            // 峰后短，前坡延长并弯向河道，近岸再分出低一层的岩肩。
            double cross=(z-b+lean*(x-a)+warp*fade(Math.abs(run),0,.57))/width;
            double fall=run<0?-1.27*run:.84*run;
            double flank=Math.abs(cross);
            double crown=1-Math.max(fall+.47*flank,flank+.32*fall);
            double spur=.69-.76*Math.abs(run-.52)-.88*Math.abs(cross+.51*lean);
            return height*Math.max(crown,spur);
        }
    }

    double relief(Site s,double a,double b,double old,double mix,double warp,double stone) {
        double high=0;
        for(var ridge:ridges)high=Math.max(high,ridge.relief(a,b,69*warp));
        // 原有小山保留下层起伏。用较高一侧接坡，避免重叠处叠出一堵墙。
        double low=old*(.94-.10*fade(a,530,1330)*(1-fade(a,1950,2600)));
        double hill=Math.max(low,high+.40*old+stone);
        // 冲沟横切长肩，同侧的小峰共用坡脚。沟距和方向随着所在山体改变，谷口逐渐减弱。
        double run=a+.47*Math.abs(b)+71*warp;
        double rib=s.noise(run/133,b/226,8813)+.27*s.noise(run/57,b/105,8814);
        hill+=fade(hill,28,190)*(54*(.32-Math.abs(rib))+.62*stone);
        // 在主峰前留出窄缺口，向两侧逐渐恢复。a、b 尚未乘山组缩放，视线用展开后的横距。
        double k=fan.scale(),q=fan.acrossDistance(a*k,b*k);
        double distance=Math.abs(q/k-(across+drift*(fan.alongDistance(a*k,q)/k-from)));
        double window=fade(distance,112,423);
        hill*=.57+.43*window;
        return old+mix*(hill-old);
    }
}
