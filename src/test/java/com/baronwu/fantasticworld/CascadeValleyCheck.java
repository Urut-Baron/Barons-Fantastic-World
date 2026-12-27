package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.CascadeValley.*;

/**
 * alpha.82 逐段检查真实山组中的支流、汇合、跌水、干岸和峰间高度。
 * 不依赖一个固定大陆或存档，旧配置另由 AlpineDivideCheck 验证。
 */
public final class CascadeValleyCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static void stream(Site s,int arm) {
        var r=s.divide();
        double k=r.scale();
        int previous=Integer.MAX_VALUE,drops=0;
        for(int a=-500;a<=3120;a+=2) {
            double b=r.center(s,a,arm);
            var w=Meltwater.at(r,s,a,b);
            check(w!=null && w.bank()<.76 && w.level()<=previous,"broken or uphill channel "+a);
            if(previous!=Integer.MAX_VALUE && previous-w.level()>10)drops++;
            previous=w.level();
            if(a%16!=0)continue;
            var c=r.profile(s,a*k,b*k);
            check(c.waterBasin() && c.floor()<w.level() && c.waterline()==w.level(),"wet bed");
            if(a>=0 && arm!=0) {
                var walk=r.profile(s,a*k,r.trail(s,a*k,arm));
                check(!walk.waterBasin(),"outer trail flooded "+a);
            }
            // 冰槽两侧不能出现河床高于近岸的悬河。瀑口和汇合区另验。
            if(a<200 && a> -500)for(int sign:new int[]{-1,1}) {
                var bank=r.profile(s,a*k,(b+sign*54)*k);
                check(bank.floor()>=w.level()+1 && bank.floor()<w.level()+21,"raised bed "+a+" "+bank.floor()+" "+w.level());
            }
        }
        // alpha.101 内陆出口整体升高，仍须有两级跌水且河面按新纵坡降至谷口。
        check(drops==2 && (s.crests()?previous>=115 && previous<145:previous<97),"missing drop or high exit "+previous);
        int first=upper(arm);
        double b=r.center(s,first,arm);
        var top=water(r,s,first,b);
        check(top.fall()-top.level()>(s.watersheds()?.066*(r.head()-91)-1:.18*(r.head()-91)),"upper falls");
        double end=r.center(s,FINAL,0)+arm*67;
        double a=lip(r,s,end);
        var lower=water(r,s,a,end);
        check(lower!=null && lower.fall()-lower.level()>(s.watersheds()?.098*(r.head()-91)-1:.29*(r.head()-91)),"lower falls");
    }

    private static void terrain(Site s) {
        var r=s.divide();
        double k=r.scale();
        check(r.center(s,0,1)-r.center(s,0,-1)>1600,"merged headwaters");
        check(r.center(s,2230,1)==r.center(s,2230,-1),"separate rivers at exit");
        double lo=2000,hi=0;
        for(int b=-1650;b<=1650;b+=12) {
            double a=r.spine(s,b);
            double h=r.profile(s,a*k,b*k).floor();
            lo=Math.min(lo,h);
            for(int d=0;d<310;d+=40)hi=Math.max(hi,r.profile(s,(a+d)*k,b*k).floor());
        }
        check(lo>r.head()+180*r.rise() && hi>lo+108*r.rise(),"ridge disconnected or flat");
        double high=0,middle=0,foot=0;
        for(int a=0;a<3300;a+=30) {
            double b=r.center(s,a,0)-488;
            double h=r.profile(s,a*k,b*k).floor();
            if(a<700)high=Math.max(high,h);
            if(a>1400 && a<2150)middle=Math.max(middle,h);
            if(a>3000)foot=Math.max(foot,h);
        }
        check(hi>high && high>middle && middle>foot && foot<(s.crests()?198:150),"valley relief "+hi+" "+high+" "+middle+" "+foot);
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().cascades(),"persistence");
        props.remove("cascadeValleys");
        check(!TerrainOptions.read(props,true).valley().cascades(),"old save");
        check(TerrainOptions.read(props,false).valley().cascades(),"new world");
        props.setProperty("cascadeValleys","false");
        check(!TerrainOptions.read(props,false).valley().cascades(),"rollback");
        verify(AlpineWatershedCheck.previous());
        var last=new Properties();
        TerrainOptions.DEFAULT.write(last);
        last.remove("alpineCrests");
        verify(TerrainOptions.read(last,true));
        // alpha.103 老版三谷各有河、下瀑固定三帘，只有原版存档应继续满足这些精确断言。
        // 新水系的全程连通、支谷、两级水帘和定位点见 ValleyRunoffCheck。
        var saved=new Properties();
        TerrainOptions.DEFAULT.write(saved);
        saved.remove("valleyRunoff");
        verify(TerrainOptions.read(saved,true));
    }

    private static void verify(TerrainOptions options) {
        var rng=new SplittableRandom(8201);
        for(int pole:new int[]{16000,32000,64000}) {
            int groups=0;
            for(int i=0;i<5;i++) {
                var p=Planet.create(rng.nextLong(),new Geography(true,pole,1,1,1,1,1,1),options);
                for(var s:p.valleys()) {
                    for(int arm=-1;arm<=1;arm++)stream(s,arm);
                    terrain(s);
                    groups++;
                }
            }
            check(groups>=5,"too few groups");
            System.out.printf("pole %d groups %d streams %d%n",pole,groups,groups*3);
        }
    }
}
