package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.101 同坐标比较上一版的上半山、薄岩片和谷口纵坡。
 * 使用山组的实际扇形与缩放。把相邻主峰共用的低鞍与河谷底部分开统计。
 */
public final class AlpineCrestCheck {
    private static void require(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        require(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"lost settings");
        p.remove("alpineCrests");
        var prior=TerrainOptions.read(p,true);
        require(!prior.valley().crests() && prior.valley().front(),"changed alpha.100");
        require(TerrainOptions.read(p,false).valley().crests(),"old global defaults");
        p.setProperty("alpineFront","false");
        p.setProperty("alpineCrests","true");
        require(!TerrainOptions.read(p,true).valley().crests(),"ignored parent");
        return prior;
    }

    private static double h(Site s,double a,double b) {
        var r=s.divide();
        return r.profile(s,a*r.scale(),b*r.scale()).floor();
    }

    private static int level(Site s,int a) {
        var r=s.divide();
        return CascadeValley.water(r,s,a,r.center(s,a,0)).level();
    }

    private static final class Sample {
        int body,upper,thin,n,high,heads,intervals;
        double spacing;
        void measure(Site s) {
            var r=s.divide();
            double k=r.scale(),d=2/k;
            // 固定间隔遍历整条主脊，检查高于当地台面 555 格的峰体占比。
            for(int a=-1680;a< -260;a+=22)for(int b=-1840;b<=1840;b+=22) {
                double y=h(s,a,b);
                if(y<r.head()+155*r.rise())continue;
                body++;
                if(y>r.head()+555*r.rise())upper++;
                double across=Math.max(h(s,a,b-d),h(s,a,b+d));
                double along=Math.max(h(s,a-d,b),h(s,a+d,b));
                if(y-Math.min(across,along)>3)thin++;
            }
            for(int side:new int[]{-1,1}) {
                double best=0;
                for(int a=0;a<=650;a+=20)for(int b=280;b<=800;b+=20) {
                    double y=h(s,a,r.center(s,a,0)+b*side);
                    best=Math.max(best,y);
                }
                heads+=Math.round(best-r.head());
            }
            // 以穿过每个峰的横剖面为准。离水道很近、被冰川削低的峰也计入分母。
            int peaks=0;
            double[] positions=new double[8];
            for(int i=0;i<8;i++){
                var p=s.relief().massif().peak(i);
                if(h(s,p.a(),p.b())>r.head()+585*r.rise())positions[peaks++]=r.fan().acrossDistance(p.a()*k,p.b()*k);
            }
            java.util.Arrays.sort(positions,0,peaks);
            for(int i=1;i<peaks;i++)spacing+=positions[i]-positions[i-1];
            high+=peaks;
            n++;
            intervals+=Math.max(0,peaks-1);
        }
    }

    // alpha.105 将原版对比固定在补谷之前，新版选址另做跨版本验证。
    private static TerrainOptions priorLayout() {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        props.remove("alpinePasses");
        return TerrainOptions.read(props,true);
    }

    public static void main(String[] args) {
        var random=new SplittableRandom(961226);
        var old=previous();
        var before=new Sample();
        var after=new Sample();
        int min=999,max=0;
        for(int i=0;i<4;i++) {
            long seed=random.nextLong();
            var geo=new Geography(true,i%2==0?32000:16000,1,1,1,1,1,1);
            var prior=Planet.create(seed,geo,old);
            var now=Planet.create(seed,geo,priorLayout());
            require(prior.valleys().size()==now.valleys().size(),"moved groups");
            for(int j=0;j<now.valleys().size();j++) {
                var s=now.valleys().get(j);
                var o=prior.valleys().get(j);
                require(s.x()==o.x() && s.z()==o.z(),"wrong site");
                // 谷头支峰不得沿旧草甸阈值被削成平直岩片。两侧相距不足一格，允许水位取整。
                for(int b=-1710;b<=1710;b+=11)
                    require(Math.abs(h(s,-180.04,b)-h(s,-179.96,b))<2,"headwall seam "+b);
                before.measure(o);
                after.measure(s);
                int cut=(level(o,1640)-level(o,3120))-(level(s,1640)-level(s,3120));
                min=Math.min(min,cut);max=Math.max(max,cut);
                require(level(s,0)==level(o,0),"moved headwater");
            }
        }
        System.out.printf("crests groups=%d upper=%d/%d -> %d/%d thin=%d -> %d summits=%d -> %d meanGap=%.0f -> %.0f headwalls=%.0f -> %.0f dropReduction=%d..%d%n",
                after.n,before.upper,before.body,after.upper,after.body,before.thin,after.thin,before.high,after.high,
                before.spacing/before.intervals,after.spacing/after.intervals,
                before.heads/(2.*before.n),after.heads/(2.*after.n),min,max);
        require(after.n>6 && min>=93 && max<=104,"unexpected valley grade");
        require(after.upper>before.upper*1.20 && (double)after.upper/after.body>1.2*before.upper/before.body,"narrow crown");
        require(after.high>before.high && after.heads>before.heads+after.n*100,"isolated peaks or low headwalls");
        require(after.spacing/after.intervals<before.spacing/before.intervals,"wide gaps between high peaks");
        require(after.thin<before.thin,"thin ribs");
    }
}
