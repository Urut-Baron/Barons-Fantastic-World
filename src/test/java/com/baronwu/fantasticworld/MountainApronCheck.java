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
        check(zones.humidity(s.x(310,0),113,s.z(310,0),-.25,1)>.65,"wet lowland");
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
        double previous=0;
        for(int v=80;v<=855;v++) {
            double y=profile(s,229,v).top(590);
            check(v==80 || Math.abs(y-previous)<5,"hard cut");
            previous=y;
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        Geography.DEFAULT.write(props);
        check(Geography.read(props,true,Geography.LEGACY).curvedFoothills(),"save");
        props.remove("curvedFoothills");
        check(!Geography.read(props,true,Geography.DEFAULT).curvedFoothills(),"legacy");
        check(Geography.read(props,false,Geography.DEFAULT).curvedFoothills(),"global");
        check(FoothillFlora.species(-.6,.85,.15)==SPRUCE,"cold");
        check(FoothillFlora.species(.6,.8,.51)==JUNGLE,"warm and humid");
        for(double r=0;r<1;r+=.01) {
            check(FoothillFlora.species(.6,.41,r)!=JUNGLE,"dry");
            check(FoothillFlora.species(.18,.86,r)!=JUNGLE,"cool");
        }
        var random=new SplittableRandom(391723);
        for(int pole:new int[]{16000,32000,64000}) {
            int groups=0;
            for(int i=0;i<32;i++) {
                var geo=new Geography(true,pole,1,1,1,1,1,1);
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
