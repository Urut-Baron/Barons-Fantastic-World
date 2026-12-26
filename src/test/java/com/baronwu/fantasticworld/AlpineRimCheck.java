package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.96 两个极距、四个可复现的新世界。背坡取相同台缘样点，局部山体比较同一个山组。
 * 这里检查的是高度函数和水量，装饰和运行时的流体更新另在服务端校验。
 */
public final class AlpineRimCheck {
    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason);
    }

    static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"lost saved rim");
        p.remove("alpineRim");
        var old=TerrainOptions.read(p,true);
        check(!old.valley().rim() && old.valley().watersheds(),"migrated old world");
        check(TerrainOptions.read(p,false).valley().rim(),"missing global default");
        p.setProperty("alpineRim","false");
        check(TerrainOptions.read(p,false).equals(old),"rollback");
        p.setProperty("alpineRim","true");
        p.setProperty("alpineWatersheds","false");
        check(!TerrainOptions.read(p,false).valley().rim(),"ignored parent");
        return old;
    }

    // 仅用于重放 alpha.96 环形山带，避免把历史地形指标强加到新世界。
    static TerrainOptions ring() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        p.remove("alpineFront");
        var opt=TerrainOptions.read(p,true);
        check(opt.valley().rim() && !opt.valley().front(),"changed saved ring");
        return opt;
    }

    private static double height(Site s,double a,double b) {
        var r=s.divide();
        return r.profile(s,a*r.scale(),b*r.scale()).floor();
    }

    private static final class Sample {
        long back,ridges,high,thin,total;
        int groups;

        void add(Planet p) {
            var z=p.zones();
            int pole=p.pole();
            // 比较同一条台缘的背坡，不将峡湾、水域和预留海岸当成断口。
            for(int x=-2*pole;x<2*pole;x+=101)for(int v=-pole;v<pole;v+=101) {
                if(Math.abs(z.edge().inside(x,v)-970)>300 || p.earth().cachedMargin(x,v)<.06
                        || z.fjord(x,v)>.04 || z.aspect(x,v)>=-.28)continue;
                back++;
                if(z.zone(x,v).range()>.48)ridges++;
            }
            for(var s:p.valleys()) {
                groups++;
                var r=s.divide();
                // 以台面加相对高差计量，防止高原整体上移被误判为雪山变大。
                for(int a=-1970;a<=-150;a+=16)for(int b=-2250;b<=2250;b+=16) {
                    double h=height(s,a,b);
                    if(h>r.head()+495*r.rise())high++;
                    if(h<r.head()+120*r.rise() || Math.abs(b)>1800)continue;
                    total++;
                    // 同一剖面两侧退两格都低至少三格，记为一次薄脊。连续陡坡不计入。
                    double d=2/r.scale();
                    double across=Math.max(height(s,a,b-d),height(s,a,b+d));
                    double along=Math.max(height(s,a-d,b),height(s,a+d,b));
                    if(h-Math.min(across,along)>3)thin++;
                }
            }
        }
    }

    private static void river(Site s,Site old) {
        var r=s.divide();
        for(int arm=-1;arm<=1;arm++) {
            int last=Integer.MAX_VALUE,levels=0;
            for(int a=0;a<=3100;a++) {
                double b=r.center(s,a,arm);
                var water=CascadeValley.water(r,s,a,b);
                var prior=CascadeValley.water(old.divide(),old,a,b);
                check(water!=null && prior!=null && water.level()==prior.level(),"changed centerline");
                check(water.liquid()>=0 && water.liquid()<=7 && prior.liquid()==0,"invalid liquid level");
                if(water.fall()!=0)check(water.liquid()==0,"changed waterfall");
                // 瀑唇两侧的落水另由 CascadeValleyCheck 检查。
                int surface=8*water.level()+8-water.liquid();
                if(a>0 && Math.abs(a-CascadeValley.upper(arm))*r.scale()>27
                        && Math.abs(a-CascadeValley.FINAL)>85)check(surface<=last,"uphill flow at "+a);
                levels|=1<<water.liquid();
                last=surface;
            }
            check(levels==255,"missing water levels");
        }
    }

    public static void main(String[] args) {
        var old=previous();
        var before=new Sample();
        var after=new Sample();
        var random=new SplittableRandom(961226);
        for(int i=0;i<4;i++) {
            long seed=random.nextLong();
            int pole=i%2==0?32000:16000;
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var original=Planet.create(seed,geo,old);
            var revised=Planet.create(seed,geo,ring());
            check(revised.valleys().size()==original.valleys().size(),"valley count");
            before.add(original);
            after.add(revised);
            for(int j=0;j<revised.valleys().size();j++) {
                var s=revised.valleys().get(j);
                var prior=original.valleys().get(j);
                check(s.x()==prior.x() && s.z()==prior.z(),"moved valleys");
                river(s,prior);
                var r=s.divide();
                double low=Double.POSITIVE_INFINITY,high=0;
                for(int b=-1650;b<=1650;b+=16) {
                    double h=height(s,r.spine(s,b),b);
                    low=Math.min(low,h);
                    high=Math.max(high,h);
                }
                check(low>r.head()+200*r.rise() && high-low>25*r.rise(),"broken or flat saddle");
            }
        }
        System.out.printf("rim groups %d rear %d -> %d of %d high %d -> %d thin %d/%d -> %d/%d%n",
                after.groups,before.ridges,after.ridges,after.back,before.high,after.high,
                before.thin,before.total,after.thin,after.total);
        check(after.groups>8 && after.back==before.back && after.ridges>.80*after.back,"back slope");
        check(after.high>1.50*before.high && after.thin<.6*before.thin,"narrow or thin peaks");
        check(AlpineGardens.spruceChance(true,.5,50,.3)>AlpineGardens.spruceChance(false,.5,50,.3)
                && AlpineGardens.spruceChance(true,1,212,.1)==0,"tree line");
    }
}
