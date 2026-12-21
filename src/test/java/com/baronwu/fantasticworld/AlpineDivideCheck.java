package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.AlpineDivide.*;

/** alpha.81 以实际山组为单位检查三谷、雪鞍、湖泊和跌水。
 * 使用局部地形高度，不借助游戏实例，也不把某个世界的固定坐标当作保证。 */
public final class AlpineDivideCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static void valley(Site s,int arm) {
        var r=s.divide();
        double k=r.scale(),min=Double.MAX_VALUE,max=-min;
        int middle=0;
        double previous=r.head();
        for(int a=0;a<=PLAIN;a+=8) {
            double u=a*k,v=r.trail(s,u,arm);
            var c=MountainValley.profile(s,u,v);
            double h=c.top(930);
            check(c.blend()==1 && c.weight()==0 && !c.waterBasin(),"blocked walk");
            check(MountainValley.clearing(s,u,v),"lost trail");
            check(r.arm(s,a,v/k)==arm,"merged routes");
            check(Math.abs(h-previous)<6*k+1,"abrupt grade "+a+" "+previous+" to "+h);
            if(a==0)check(Math.abs(h-r.head())<3,"valley head");
            if(a==PLAIN)check(h<113,"unresolved apron");
            if(h>200 && h<r.head()-80)middle++;
            min=Math.min(min,v/k);max=Math.max(max,v/k);
            previous=h;
        }
        check(max-min>162,"straight route");
        check(middle>146,"short mid-elevation valley");
    }

    private static void ridge(Site s) {
        var r=s.divide();
        double k=r.scale(),prev=0,lo=2000,hi=0;
        for(int b=-1780;b<=1780;b+=8) {
            double a=r.spine(s,b);
            double h=r.profile(s,a*k,b*k).top(0);
            if(prev>0)check(Math.abs(h-prev)<8*k+1,"ridge step "+b+" "+prev+" to "+h+" k "+r+" seed "+s.seed()+" a "+a+" at "+r.profile(s,a*k,b*k).shore());
            lo=Math.min(lo,h);hi=Math.max(hi,h);prev=h;
        }
        check(lo>r.head()+240 && hi>lo+80,"lost high saddle "+lo+".."+hi);
    }

    private static void edge(Site s) {
        var r=s.divide();
        // 逐格跨过台面后缘和山脚两处加速区的边界，检查混合权重没有突然跳变。
        for(int side:new int[]{-1,1})for(int v=640;v<=1840;v+=96) {
            for(int start:new int[]{-3100,3180}) {
                double prev=-1;
                for(int u=start;u<start+410;u++) {
                    double w=r.profile(s,u*r.scale(),v*side*r.scale()).blend();
                    check(prev<0 || Math.abs(w-prev)<.012,"edge seam");
                    prev=w;
                }
            }
        }
    }

    private static void water(Site s) {
        var r=s.divide();
        for(int side:new int[]{-1,1}) {
            double previous=2000;
            for(int a=-1430;a>=LAKE;a-=5) {
                double b=Meltwater.inlet(s,a,side);
                var c=r.profile(s,a*r.scale(),b*r.scale());
                check(c.waterBasin() && c.floor()<c.waterline() && c.waterline()<=previous,"uphill inlet");
                previous=c.waterline();
            }
            check(previous==Math.floor(r.table()-15),"missed lake");
        }
        // 瀑布正中有落差，水帘之外的两岸不应随之被齐齐切掉。
        for(int side:new int[]{-1,1}) {
            double a=FALL,b=Meltwater.channel(r,s,a)+side*29;
            var lip=r.profile(s,(a-1)*r.scale(),b*r.scale());
            var foot=r.profile(s,(a+1)*r.scale(),b*r.scale());
            check(!lip.waterBasin() && !foot.waterBasin() && Math.abs(lip.floor()-foot.floor())<5,"cut bank");
        }
        int level=2000;
        for(int a=-740;a<=3110;a+=4) {
            var w=Meltwater.at(r,s,a,Meltwater.channel(r,s,a));
            check(w!=null && w.level()<=level && w.bed(0)<w.level(),"river gap");
            if(a==FALL)check(level-w.level()==Meltwater.drop(r) && w.fall()==level,"missing falls");
            level=w.level();
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        props.remove("alpineDivides");
        var old=TerrainOptions.read(props,true);
        check(!old.valley().divides() && old.valley().ranges(),"old save");
        check(TerrainOptions.read(props,false).valley().divides(),"global defaults");
        props.setProperty("alpineDivides","false");
        check(TerrainOptions.read(props,false).equals(old),"rollback");
        props.setProperty("alpineDivides","true");
        props.remove("cascadeValleys");
        var previous=TerrainOptions.read(props,true);
        var random=new SplittableRandom(8192);
        for(int pole:new int[]{16000,32000,64000}) {
            int groups=0;
            for(int i=0;i<12;i++) {
                var p=Planet.create(random.nextLong(),new Geography(true,pole,1,1,1,1,1,1),previous);
                for(var site:p.valleys()) {
                    check(site.divided() && !site.escarpment() && !site.arched(),"old cliffs");
                    for(int arm=-1;arm<=1;arm++)valley(site,arm);
                    ridge(site);water(site);if(groups==0)edge(site);groups++;
                }
            }
            check(groups>=12,"too few ranges");
            System.out.printf("pole %d groups %d valleys %d%n",pole,groups,groups*3);
        }
    }
}
