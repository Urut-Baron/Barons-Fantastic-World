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
        if(s.relief()==null)check(prev>570 && prev<600,"pass elevation");
        else check(Math.abs(prev-s.relief().lip())<6,"valley disconnected from plateau");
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

    // 从选址时的真实台面坐标重算，不用固定的 Y586 代替高原。
    private static void plateauRoute(Site s,ReliefZones zones) {
        var r=s.relief();
        int head=ValleyRelief.HEAD;
        double start=r.start();
        check(start>head+180 && start<=ValleyRelief.BREAK,"lost upper valley");
        for(double u:new double[]{head,start}) {
            double v=axis(s,u);
            double table=zones.tableSurface(s.x(u,v),s.z(u,v));
            check(Math.abs(profile(s,u,v).top(1120)-table)<3,"local table height");
        }
        double prev=profile(s,head,track(s,head)).top(1120);
        for(int u=head+1;u<=ValleyRelief.PLAIN;u++) {
            double v=track(s,u);
            var c=profile(s,u,v);
            double h=c.top(1120);
            check(c.blend()>.999 && !c.waterBasin(),"obstruction at valley head");
            check(Math.abs(h-prev)<1.14,"step on valley floor");
            if(u<start)check(h<=Math.max(r.back(),r.lip())+3,"second summit");
            if(u>start+88 && u<ValleyRelief.PLAIN-88)check(h<prev,"uphill during descent");
            prev=h;
        }
        check(Math.abs(r.floor(s,ValleyRelief.PLAIN)-TerrainScale.FOOT)<3
                && Math.abs(prev-TerrainScale.FOOT)<11,"foothill");
        check(ValleyRelief.flat(s,head,axis(s,head))*2<ValleyRelief.flat(s,330,axis(s,330)),"fan too narrow");
        // 谷口边缘不得在外侧拼成直角。保留原台面作参照，检查内外两列的相对退让。
        var table=new ReliefZones.Zone(1,0,0);
        double middle=ValleyRelief.massif(s,1160,0,table,1).plateau();
        double corner=ValleyRelief.massif(s,1160,800,table,1).plateau();
        check(middle<.06 && corner>middle+.32,"square valley outlet");
        for(int u=-600;u<1200;u+=51)for(int d=-720;d<=720;d+=37) {
            var c=profile(s,u,axis(s,u)+d);
            if(c!=null)check(c.blend()>=0 && c.blend()<=1,"overshot valley surface");
        }
    }

    // 验证生成的山面。即使规划点足够多，连成一道等高墙也不能算作多峰。
    private static void spurs(Site s) {
        var range=s.relief().spurs();
        check(range!=null,"missing mountain spurs");
        for(int u=-980;u<=952;u+=9) {
            check(range.top(s,u,track(s,u))==0,"blocked trail");
            if(u>=350)for(int d=-149;d<=102;d+=12)
                check(range.top(s,u,axis(s,u)+d)==0,"blocked channel");
        }
        for(int sign:new int[]{-1,1}) {
            // 河岸向外取样。峰顶需在两个相隔至少 300 格的区段隆起，中间留出可辨认的鞍部。
            double high=0,dip=Double.POSITIVE_INFINITY;
            int at=0;
            boolean separated=false;
            for(int u=280;u<=1290;u+=16) {
                double v=axis(s,u),peak=0;
                for(int d=200;d<950;d+=16)peak=Math.max(peak,range.top(s,u,v+d*sign));
                if(u-at>=300 && high>260 && peak>185 && peak>dip+32 && high>dip+45)separated=true;
                if(peak>high) {
                    high=peak;
                    at=u;
                    dip=peak;
                }
                dip=Math.min(dip,peak);
            }
            check(separated,"merged foothill peaks on bank "+sign+" at "+s.x()+","+s.z());
        }
    }

    private static void options() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).valley().plateauFloor(),"reload new save");
        check(TerrainOptions.read(p,true).valley().spurs(),"reload spurs");
        p.remove("valleySpurs");
        var previousWorld=TerrainOptions.read(p,true);
        check(Planet.create(0,Geography.DEFAULT,previousWorld).valleys().getFirst().relief().spurs()==null,
                "alpha.78 changed");
        check(TerrainOptions.read(p,false).valley().spurs(),"new world with old global settings");
        p.setProperty("valleySpurs","false");
        check(TerrainOptions.read(p,false).equals(previousWorld),"spur rollback");
        p.remove("valleySpurs");
        p.remove("plateauValleys");
        check(TerrainOptions.read(p,false).valley().plateauFloor(),"global default");
        var old=TerrainOptions.read(p,true);
        check(Planet.create(0,Geography.DEFAULT,old).valleys().getFirst().relief()==null,"old world changed");
        p.setProperty("plateauValleys","false");
        check(TerrainOptions.read(p,false).equals(old),"rollback");
        p.setProperty("plateauValleys","true");
        double previous=0;
        for(double height:new double[]{.5,1,1.5}) {
            p.setProperty("plateauHeight",Double.toString(height));
            p.setProperty("valleySize",Double.toString(2-height));
            p.setProperty("valleyHeight",Double.toString(height));
            p.setProperty("grasslandHeight","1.25");
            p.setProperty("continentHeight","1.25");
            var world=Planet.create(0,Geography.DEFAULT,TerrainOptions.read(p,true));
            double head=world.valleys().getFirst().relief().back();
            check(head>previous+200,"plateau height ignored");
            previous=head;
            for(var s:world.valleys())plateauRoute(s,world.zones());
        }
    }

    public static void main(String[] args) {
        options();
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
                    if(s.relief()!=null) {
                        plateauRoute(s,p.zones());
                        spurs(s);
                    }
                    verify(s);count++;
                }
            }
            System.out.printf("valleys pole %d, 16 worlds, %d groups%n",pole,count);
        }
    }
}
