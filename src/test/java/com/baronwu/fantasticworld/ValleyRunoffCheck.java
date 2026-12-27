package com.baronwu.fantasticworld;

import java.util.Arrays;
import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.103 在不同朝向、缩放的实际山组检查主河、干谷、分级水帘和观景点。
 * 用相同种子的旧配置检查旧三河布局和版本缺键行为。
 */
public final class ValleyRunoffCheck {
    private static void check(boolean ok,String reason) {if(!ok)throw new AssertionError(reason);}

    private static void verify(Site s,int arm) {
        var r=s.divide();
        var f=r.runoff();
        double k=r.scale();
        int previous=Integer.MAX_VALUE,steps=0;
        boolean curtain=false;
        for(int a=-480;a<=3120;a++) {
            double b=r.center(s,a,arm);
            var w=Meltwater.at(r,s,a,b);
            if(!f.wet(arm)) {
                if(a<1100)check(w==null,"unexpected branch "+arm+" "+a);
                continue;
            }
            check(w!=null && w.bank()<.52 && w.level()<=previous,"broken channel "+arm+" "+a+" "+w);
            previous=w.level();
            if(w.fall()>0 && !curtain) {
                check(w.fall()-w.level()>=4,"tiny falls");
                steps++;
            }
            curtain=w.fall()>0;
            if(a%13==0) {
                var profile=r.profile(s,a*k,b*k);
                check(profile.waterBasin() && profile.floor()<w.level() && profile.waterline()==w.level(),"bed mismatch");
                if(arm!=0 && a>0)
                    check(!r.profile(s,a*k,r.trail(s,a*k,arm)).waterBasin(),"wet outer trail "+a);
            }
        }
        if(f.wet(arm))check(steps==3 && previous>=115 && previous<145,"wrong steps or outlet "+steps+"/"+previous);
    }

    // alpha.105 将原版对比固定在补谷之前，新版选址另做跨版本验证。
    private static TerrainOptions priorLayout() {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        props.remove("alpinePasses");
        return TerrainOptions.read(props,true);
    }

    public static void main(String[] args) {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).equals(TerrainOptions.DEFAULT),"lost runoff");
        p.remove("valleyRunoff");
        var old=TerrainOptions.read(p,true);
        check(!old.valley().runoff() && old.valley().crests(),"migrated existing river");
        check(TerrainOptions.read(p,false).valley().runoff(),"lost new world");
        p.setProperty("alpineCrests","false");
        check(!TerrainOptions.read(p,false).valley().runoff(),"ignored parent");
        var rng=new SplittableRandom(10315);
        int[] counts=new int[4];
        for(int i=0;i<12;i++) {
            var geo=new Geography(true,i%2==0?32000:16000,1,1,1,1,1,1);
            long seed=rng.nextLong();
            var planet=Planet.create(seed,geo,priorLayout());
            var prior=Planet.create(seed,geo,old);
            check(planet.valleys().size()==prior.valleys().size(),"moved valleys");
            for(int j=0;j<planet.valleys().size();j++) {
                var s=planet.valleys().get(j);
                var o=prior.valleys().get(j);
                var r=s.divide();
                check(o.x()==s.x() && o.z()==s.z() && o.divide().runoff()==null,"old layout");
                counts[r.runoff().count()]++;
                for(int arm=-1;arm<=1;arm++)verify(s,arm);
                var t=TerrainLocator.fallsView(s);
                var c=CliffProfile.at(s,t.x(),t.z());
                check(c!=null && !c.waterBasin(),"wet lookout "+s.seed()+" "+t);
                check(Math.hypot(t.x()-t.lookX(),t.z()-t.lookZ())<=144,"distant bank "+s.seed()+" "+t);
                double b=r.center(s,CascadeValley.FINAL,0);
                double lip=CascadeValley.lip(r,s,b);
                var top=Meltwater.at(r,s,lip,b);
                var foot=Meltwater.at(r,s,lip+r.runoff().bench(s,b)+.01,b);
                check(top.fall()>top.level() && foot.fall()>foot.level() && top.level()>=foot.fall(),"missing shelf");
                check(Math.abs(foot.level()-Meltwater.at(o.divide(),o,lip+r.runoff().bench(s,b)+.01,b).level())<=1,
                        "changed total drop");
            }
        }
        System.out.println("runoff groups by wet channels="+Arrays.toString(counts));
        check(counts[1]>0 && counts[2]>0 && counts[3]>0,"fixed river count");
    }
}
