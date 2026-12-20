package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.MountainValley.*;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 山口到平原的纵坡、两岸高度和水路分离。保留关闭开关的旧档对照。 */
public final class MountainValleyCheck {
    private static void check(boolean ok,String message) {
        if(!ok)throw new AssertionError(message);
    }

    private static void verify(Site s) {
        check(s.valley() && !s.escarpment() && !s.arched(),"valley layout");
        check(FrostSpire.plan(s,.9).isEmpty(),"old crystals");
        var trail=CliffTrail.plan(s);
        check(trail.floating(trail.axis(trail.center()),trail.center())==null,"old floating trail");
        check(end(s)-START<840,"descent too long");
        double prev=profile(s,START,track(s,START)).top(920);
        check(prev>570 && prev<600,"pass elevation");
        for(int u=START+1;u<=864;u++) {
            double v=track(s,u);
            var c=profile(s,u,v);
            double h=c.top(920);
            check(c.blend()>.999 && c.weight()==0 && c.bridge()==0 && c.arch()==null,"legacy cliff");
            check(c.density(s.x(u,v),245,s.z(u,v),h,.4)==.4,"hollow terrain");
            check(!c.waterBasin() || h>c.waterline(),"inundated track");
            check(Math.abs(h-prev)<1.15,"abrupt descent");
            if(u>=end(s))check(h<135,"plain not reached");
            prev=h;
        }
        // 侧谷在低处打开，近口的两翼仍要高于中间草甸。
        double center=axis(s,125),floor=profile(s,125,center).top(590);
        for(int sign:new int[]{-1,1}) {
            double shoulder=profile(s,125,center+sign*320).top(590);
            check(shoulder>floor+65,"missing valley flank");
            check(profile(s,850,axis(s,850)+sign*320).top(590)<140,"blocked outlet");
        }
        // 顺谷及横切山肩取实际的一格差分，检测旧边界位置残留的直墙。
        for(int u=-380;u<436;u+=26)for(int v=-515;v<681;v+=19) {
            var c=profile(s,u,v);
            // 掩码以外走原地表，也要比较边界两侧的落差。
            var next=profile(s,u+1,v);
            var side=profile(s,u,v+1);
            double h=c==null?980:c.top(980);
            check(Math.abs(h-(next==null?980:next.top(980)))<13,"vertical wall");
            check(Math.abs(h-(side==null?980:side.top(980)))<13,"vertical seam");
        }
        int water=0;
        for(int d=-150;d<165;d+=2) {
            var c=profile(s,POOL,axis(s,POOL)+d);
            if(c.waterBasin() && c.floor()<c.waterline())water++;
        }
        check(water>1 && water<64,"shallow channel");
    }

    public static void main(String[] args) {
        var props=new Properties();
        Geography.DEFAULT.write(props);
        check(Geography.read(props,true,Geography.LEGACY).mountainValleys(),"save");
        props.remove("mountainValleys");
        check(!Geography.read(props,true,Geography.DEFAULT).mountainValleys(),"existing save");
        check(Geography.read(props,false,Geography.DEFAULT).mountainValleys(),"global default");
        props.setProperty("mountainValleys","false");
        var old=Planet.create(0,Geography.read(props,false,Geography.DEFAULT),TerrainOptions.DEFAULT);
        var site=old.valleys().getFirst();
        check(!site.valley() && site.natural() && !FrostSpire.plan(site,.9).isEmpty(),"rollback");
        var random=new SplittableRandom(76320);
        for(int pole:new int[]{16000,32000,64000}) {
            int count=0;
            for(int world=0;world<16;world++) {
                var geo=new Geography(true,pole,1,1,1,1,1,1);
                var settings=new Properties();
                double scale=switch(world%4){case 0->.5;case 1->4;default->1.5;};
                settings.setProperty("plateauTransition",Double.toString(scale));
                settings.setProperty("plateauSize","0.6");
                // 各半数检查旧档坡长和新版的中性倍率。
                var options=world%4<2?TerrainOptions.read(settings,true):TerrainOptions.DEFAULT;
                var p=Planet.create(random.nextLong(),geo,options);
                check(!p.valleys().isEmpty() && p.zones().routes().isEmpty(),"missing mountain valley");
                for(var s:p.valleys()) {
                    check(s.transition()==scale,"transition");
                    verify(s);count++;
                }
            }
            System.out.printf("valleys pole %d, 16 worlds, %d groups%n",pole,count);
        }
    }
}
