package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;
import static com.baronwu.fantasticworld.MountainApron.*;
import static com.baronwu.fantasticworld.FoothillFlora.Tree.*;

/** 新世界山前的空间关系、实心缓坡、林线和湿谷。独立于特定客户端或玩家存档。 */
public final class MountainApronCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static void verify(Planet p,Site s) {
        var zones=p.zones();
        check(s.curved() && !s.arched() && zones.routes().isEmpty(),"unexpected layout");
        check(zones.zone(s.x(-1060,0),s.z(-1060,0)).plateau()>.97,"plateau");
        check(zones.zone(s.x(-268,0),s.z(-268,0)).range()>.57,"summit");
        check(profile(s,-2,0).weight()==1 && profile(s,-2,540).weight()==0,"partial cliff");
        check(profile(s,420,0).top(590)<135,"cliff foot");
        double wet=zones.humidity(s.x(310,0),113,s.z(310,0),-.25,1);
        check(s.natural() ? wet>.18 && wet<.30 : wet>.65,"wet lowland");
        check(zones.humidity(s.x(310,0),113,s.z(310,0),-.25,0)==-.25,"polar attenuation");
        check(axis(s,VIEW)>axis(s,START)+60 && axis(s,END)<axis(s,START)-180,"curved descent");
        double eyeV=axis(s,VIEW)-LOOK_IN;
        check(open(s,VIEW,eyeV),"overlook");
        double eye=profile(s,VIEW,eyeV).top(590)+2;
        double canopy=profile(s,LOOK_U,LOOK_V).top(590)+25;
        for(int k=1;k<100;k++) {
            double t=k*.01;
            double ground=profile(s,VIEW+t*(LOOK_U-VIEW),eyeV+t*(LOOK_V-eyeV)).top(590);
            check(ground<eye+t*(canopy-eye),"blocked outlook");
        }
        // 取正交步，不能对角跳过悬空列。岩坡横向连续，不能在弯道两侧再落回拱底。
        int x=s.x(START,axis(s,START)),z=s.z(START,axis(s,START)),last=-1;
        for(int u=START;u<=END;u++) {
            double v=axis(s,u);
            int a=s.x(u,v),b=s.z(u,v);
            do {
                if(x!=a)x+=Integer.signum(a-x);
                else z+=Integer.signum(b-z);
                var c=CliffProfile.at(s,x,z);
                int y=(int)Math.floor(c.top(590));
                check(c.arch()==null && c.bridge()==0 && c.weight()==0 && c.blend()>.99,"overlap");
                check(c.density(x,y-67,z,y,.48)>0,"hollow slope");
                if(last>=0 && Math.abs(last-y)>1)throw new AssertionError("step at "+u+" "+last+" -> "+y+" "+s);
                last=y;
            }while(x!=a || z!=b);
        }
        check(last>=96 && last<130,"plain");
        if(s.natural()) {
            // alpha.75 正 v 侧从冰晶旁走入弧坡，沿坡和跨坡均不应出现竖直台阶。
            var trail=CliffTrail.plan(s);
            for(int v=185;v<=330;v+=14) {
                double front=CliffProfile.front(s,v);
                for(int u=-110;u<110;u+=7) {
                    double at=front+u;
                    var c=profile(s,at,v);
                    double h=c.top(928);
                    for(int layer=0;layer<3;layer++)check(trail.attached(c,layer)==null,"shelf above slope");
                    check(Math.abs(h-profile(s,at+1,v).top(928))<13,"cliff shoulder");
                    check(Math.abs(h-profile(s,at,v+1).top(928))<22,"transverse seam");
                    check(c.density(s.x(at,v),341,s.z(at,v),h,.45)>0,"hollow seam");
                }
            }
            var pond=profile(s,465+13*Planet.point(1,1,s.seed()),-138+17*Planet.point(1,2,s.seed()));
            check(pond.top(590)<LAKE-2 && pond.weight()>.85 && pond.shore()<1,"pond");
            check(pond.floor()<pond.waterline(),"pond floor");
            // 在各方向寻找高于水面的岸，避免把谷口整个灌满。
            for(int i=0;i<12;i++) {
                double angle=i*Math.PI/6;
                boolean bank=false;
                for(int d=8;d<=80;d+=2) {
                    var edge=profile(s,pond.u()+d*Math.cos(angle),pond.v()+d*Math.sin(angle));
                    if(edge.top(590)>LAKE+2) {bank=true;break;}
                }
                check(bank,"open pond");
            }
        }
        double previous=0;
        for(int v=80;v<=855;v++) {
            double y=profile(s,229,v).top(590);
            check(v==80 || Math.abs(y-previous)<5,"hard cut");
            previous=y;
        }
    }

    // 旧存档仍走 alpha.75 的冰崖路径，继续检查历史地形。
    private static Geography previous(int pole) {
        var saved=new Properties();
        new Geography(true,pole,1,1,1,1,1,1).write(saved);
        saved.remove("mountainValleys");
        return Geography.read(saved,true,Geography.LEGACY);
    }

    public static void main(String[] args) {
        var props=new Properties();
        Geography.DEFAULT.write(props);
        check(Geography.read(props,true,Geography.LEGACY).curvedFoothills(),"save");
        check(Geography.read(props,true,Geography.LEGACY).naturalFoothills(),"foothills save");
        props.remove("naturalFoothills");
        var old=Geography.read(props,true,Geography.DEFAULT);
        check(!old.naturalFoothills() && old.alpineBands(),"alpha.74");
        check(Geography.read(props,false,Geography.DEFAULT).naturalFoothills(),"foothills default");
        var legacy=Planet.create(0,old,TerrainOptions.DEFAULT);
        verify(legacy,legacy.valleys().getFirst());
        props.remove("curvedFoothills");
        check(!Geography.read(props,true,Geography.DEFAULT).curvedFoothills(),"legacy");
        check(Geography.read(props,false,Geography.DEFAULT).curvedFoothills(),"global");
        check(FoothillFlora.species(-.6,.85,.15)==SPRUCE,"cold");
        check(FoothillFlora.species(.6,.8,.51)==JUNGLE,"warm and humid");
        for(double r=0;r<1;r+=.01) {
            check(FoothillFlora.species(.6,.41,r)!=JUNGLE,"dry");
            check(FoothillFlora.species(.18,.86,r)!=JUNGLE,"cool");
        }
        int jungle=0;
        for(int i=0;i<1000;i++) {
            double roll=i/1000.;
            if(FoothillFlora.mixed(.72,.83,roll,true)==JUNGLE)jungle++;
            check(FoothillFlora.mixed(.72,.83,roll,false)!=JUNGLE,"high jungle");
            check(FoothillFlora.mixed(.23,.83,roll,true)!=JUNGLE,"cold jungle");
        }
        check(jungle>0 && jungle<=70,"jungle accents");
        var dry=new AlpineSoil(0,.25,new SnowDrift(-1,0,0,false));
        check(dry.weathered(580,.78,0,0,1).depth()>=3,"foothill soil");
        check(dry.weathered(580,3,0,0,6).depth()==0 && dry.weathered(910,.7,0,0,1).depth()==0,"bare wall");
        // 读取旧世界保存的过渡档位，并比较同一处崖肩的实际落差。
        double last=Double.POSITIVE_INFINITY;
        for(double scale:new double[]{.5,1.5,4}) {
            var settings=new Properties();
            settings.setProperty("plateauSize","0.6");
            settings.setProperty("plateauTransition",Double.toString(scale));
            var options=TerrainOptions.read(settings,true);
            var planet=Planet.create(0,previous(16000),options);
            var site=planet.valleys().getFirst();
            check(site.transition()==scale,"transition lost");
            double step=0;
            for(int u=-150;u<=177;u++)step=Math.max(step,Math.abs(profile(site,u,221).top(912)-profile(site,u+1,221).top(912)));
            check(step<last && step<10,"transition ineffective");
            last=step;
            System.out.printf("transition %.2f max slope %.3f%n",scale,step);
        }
        var random=new SplittableRandom(391723);
        for(int pole:new int[]{16000,32000,64000}) {
            int groups=0;
            for(int i=0;i<32;i++) {
                var geo=previous(pole);
                var p=Planet.create(random.nextLong(),geo,TerrainOptions.DEFAULT);
                check(!p.valleys().isEmpty(),"no sites");
                for(var s:p.valleys()) {
                    verify(p,s);
                    groups++;
                }
            }
            System.out.printf("pole %d, 32 worlds, %d curved slopes%n",pole,groups);
        }
    }
}
