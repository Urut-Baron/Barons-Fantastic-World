package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 沿冰槽两侧量真实水平距离上的坡度。用多个山组防止只修复一张截图。 */
public final class AlpineSaddlesCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static TerrainOptions previous() {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().saddles(),"lost saved saddles");
        props.remove("alpineSaddles");
        var old=TerrainOptions.read(props,true);
        check(old.valley().faces() && !old.valley().saddles(),"old world migrated");
        check(TerrainOptions.read(props,false).valley().saddles(),"new world");
        props.setProperty("alpineSaddles","false");
        check(old.equals(TerrainOptions.read(props,false)),"rollback");
        props.setProperty("alpineSaddles","true");
        props.setProperty("alpineFaces","false");
        check(!TerrainOptions.read(props,false).valley().saddles(),"missing parent");
        return old;
    }

    private static double y(Site s,double a,double b) {
        double k=s.divide().scale();
        return s.divide().profile(s,a*k,b*k).floor();
    }

    private static final class Slopes {
        int count,steep,downhill,cliffs;
        double total;
        void sample(Site s) {
            var r=s.divide();
            double k=r.scale();
            // 再沿纵向量一遍，避免只是把横向的陡壁移到谷头。
            for(int b=-1550;b<=1550;b+=43) {
                int x=0,z=0;
                double last=0;
                for(int a=-965;a<=-310;a+=24) {
                    int xx=s.x(a*k,b*k),zz=s.z(a*k,b*k);
                    double h=y(s,a,b);
                    if(a> -965) {
                        double angle=Math.toDegrees(Math.atan2(Math.abs(h-last),Math.hypot(xx-x,zz-z)));
                        if(angle>70)cliffs++;
                        downhill++;
                    }
                    last=h;x=xx;z=zz;
                }
            }
            for(int arm=-1;arm<=1;arm++)for(int side:new int[]{-1,1})
                for(int a=-825;a<=-390;a+=43) {
                    double axis=r.center(s,a,arm);
                    int x=0,z=0;
                    double last=0;
                    for(int d=49;d<=530;d+=24) {
                        double b=axis+side*d;
                        int xx=s.x(a*k,b*k),zz=s.z(a*k,b*k);
                        double h=y(s,a,b);
                        if(d>49) {
                            double angle=Math.toDegrees(Math.atan2(Math.abs(h-last),Math.hypot(xx-x,zz-z)));
                            if(angle>70)steep++;
                            total+=angle;
                            count++;
                        }
                        last=h;x=xx;z=zz;
                    }
                }
        }
    }

    public static void main(String[] args) {
        var old=previous();
        int groups=0,passes=0,snow=0,shortest=999,longest=0,groupsWithSnow=0;
        Slopes before=new Slopes(),after=new Slopes();
        for(int pole:new int[]{16000,32000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var p=Planet.create(seed,geo,AlpineWatershedCheck.previous());
            var baseline=Planet.create(seed,geo,old);
            check(p.valleys().size()==baseline.valleys().size(),"layout");
            for(int i=0;i<p.valleys().size();i++) {
                Site s=p.valleys().get(i),o=baseline.valleys().get(i);
                var r=s.divide();
                var f=r.fan();
                double k=r.scale();
                var massif=s.relief().massif();
                var m=massif.main();
                check(y(s,m.a(),m.b())==y(o,m.a(),m.b()),"moved summit");
                for(int b=-1600;b<=1600;b+=32) {
                    double a=r.spine(s,b);
                    check(Math.abs(y(s,a,b)-y(o,a,b))<.01,"changed walkable divide");
                }
                for(int arm=-1;arm<=1;arm++)for(int a=-500;a<3200;a+=40) {
                    double b=r.center(s,a,arm);
                    check(y(s,a,b)==y(o,a,b),"shifted riverbed");
                    if(a>0)check(y(s,a,b+163)==y(o,a,b+163),"reshaped valley");
                }
                var table=massif.saddles(s);
                check(table==massif.saddles(s),"rebuilt saddle list");
                check(TerrainLocator.snowPass(o)==null,"old pass marker");
                var target=TerrainLocator.snowPass(s);
                if(target!=null) {
                    groupsWithSnow++;
                    var at=CliffProfile.at(s,target.x(),target.z());
                    check(!at.waterBasin() && table.cover(s,at.u()/k,at.v()/k)>.80,"marker off pass");
                    check(at.floor()>CliffProfile.at(s,target.lookX(),target.lookZ()).floor(),"uphill marker");
                }
                for(var pass:table.passes) {
                    double u=f.along(pass.p(),pass.q()),v=f.across(pass.p(),pass.q());
                    double along=pass.front()+pass.back(),across=pass.left()+pass.right();
                    check(along<=.40*pass.span()+.001 && across<=.30*pass.span()+.001,"oversized pass");
                    shortest=Math.min(shortest,(int)Math.round(along));longest=Math.max(longest,(int)Math.round(along));
                    double h=r.profile(s,u,v,false).floor(),actual=r.profile(s,u,v).floor();
                    check(actual>=h && actual-h<=Math.min(2.5,.25*pass.rise())+.001,"levelled pass");
                    if(table.cover(s,u/k,v/k)>.9) {
                        int x=s.x(u,v),z=s.z(u,v);
                        var drift=AlpineClimate.surface(s,x,(int)actual,z,220,.18,.10,.08,.0,.0,1).snow();
                        if(drift.depth()>=12 && drift.iceStart()>0 && drift.iceStart()<drift.depth())snow++;
                    }
                    passes++;
                }
                groups++;
                before.sample(o);after.sample(s);
            }
        }
        System.out.printf("groups %d with passes %d passes %d snow on ice %d length %d..%d%n",groups,groupsWithSnow,passes,snow,shortest,longest);
        System.out.printf("cross sections %d mean %.2f -> %.2f above 70 deg %d -> %d%n",
                after.count,before.total/before.count,after.total/after.count,before.steep,after.steep);
        System.out.printf("longitudinal %d above 70 deg %d -> %d%n",after.downhill,before.cliffs,after.cliffs);
        check(groupsWithSnow>.85*groups && snow>.6*passes && longest>2*shortest,"uniform or dry saddles");
        check(before.count==after.count && after.steep<.85*before.steep && after.total<before.total,"steeper slopes");
        check(before.downhill==after.downhill && after.cliffs<.90*before.cliffs,"moved wall");
    }
}
