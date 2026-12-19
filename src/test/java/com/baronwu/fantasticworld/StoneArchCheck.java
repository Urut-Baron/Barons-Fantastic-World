package com.baronwu.fantasticworld;

import java.util.Properties;
import java.util.SplittableRandom;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** 从存档标记、台缘选址一直检查到方块列。沿弯曲轴线走四邻接步，不允许斜跳过缺口。 */
public final class StoneArchCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }
    private static void verify(Planet p,Site s) {
        var zones=p.zones();
        var meadow=zones.zone(s.x(-1060,0),s.z(-1060,0));
        var peak=zones.zone(s.x(-268,0),s.z(-268,0));
        var plain=zones.zone(s.x(1360,0),s.z(1360,0));
        check(meadow.plateau()>.97 && meadow.range()<.2,"table");
        check(peak.plateau()>.97 && peak.range()>.57,"summit");
        check(plain.plateau()<.01 && plain.range()==0,"plain");
        for(double cold:new double[]{-.9,.9}) {
            var blades=FrostSpire.plan(s,cold);
            check(blades.size()==(cold<0?4:6),"crystal density");
            for(var f:blades) {
                check(!f.melt() && f.bend()==0 && f.fall()==0 && f.radius()<46,"icicle");
                var c=CliffProfile.at(s,f.lampX(),f.lampZ());
                check(c!=null && f.slice(c)!=null && c.wall()>0,"lamp buried");
            }
        }
        int last=-1,x=s.x(StoneArch.START,StoneArch.axis(s,StoneArch.START)),
                z=s.z(StoneArch.START,StoneArch.axis(s,StoneArch.START));
        for(int u=StoneArch.START;u<=StoneArch.END;u++) {
            double v=StoneArch.axis(s,u);
            int endX=s.x(u,v),endZ=s.z(u,v);
            do {
                if(x!=endX)x+=Integer.signum(endX-x);
                else z+=Integer.signum(endZ-z);
                var col=StoneArch.column(s,s.along(x,z),s.across(x,z));
                int y=(int)Math.floor(col.surface());
                check(col.weight()>.999 && (y>col.ceiling()+30 || col.ceiling()==col.ground()),"roof");
                if(last>=0 && Math.abs(last-y)>1)throw new AssertionError("step "+u+" "+last+" -> "+y+" "+s);
                last=y;
            }while(x!=endX || z!=endZ);
        }
        for(int u=StoneArch.BEND-66;u<=StoneArch.BEND+66;u+=33) {
            double center=StoneArch.axis(s,u);
            int foot=0;
            for(int k=-231;k<=231;k++) {
                x=s.x(u,center+k);z=s.z(u,center+k);
                var c=CliffProfile.at(s,x,z);
                var col=c.arch();
                int y=(int)Math.floor(col.ground());
                double h=c.top(580);
                check(c.gallery()==null && c.bridge()==0 && c.blend()==1,"legacy cut");
                check(foot==0 || Math.abs(foot-y)<=1,"floor");
                check(c.density(x,y,z,h,.45)>0 && c.density(x,y+90,z,h,.45)<0,"air");
                if(k==0)check(h-col.ceiling()>30 && c.density(x,(int)h-2,z,h,.45)>0,"opening");
                if(Math.abs(k)==231)check(h<y+2,"daylight");
                foot=y;
            }
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        check(!Geography.read(props,true,Geography.DEFAULT).archedCliffs(),"legacy save");
        check(Geography.read(props,false,Geography.DEFAULT).curvedFoothills(),"global migration");
        check(TerrainOptions.read(props,true).equals(TerrainOptions.LEGACY),"old defaults");
        check(TerrainOptions.read(props,false).equals(TerrainOptions.DEFAULT),"new defaults");
        var random=new SplittableRandom(482107);
        for(int pole:new int[]{16000,32000,64000}) {
            int groups=0,worlds=0;
            for(int i=0;i<32;i++) {
                var geo=new Geography(true,pole,1,1,1,1,1,1);
                geo.write(props);
                props.remove("curvedFoothills");
                props.setProperty("archedCliffs","true");
                geo=Geography.read(props,true,Geography.LEGACY);
                var p=Planet.create(random.nextLong(),geo,TerrainOptions.DEFAULT);
                check(p.zones().routes().isEmpty(),"ravine");
                if(!p.valleys().isEmpty())worlds++;
                for(var s:p.valleys()) {
                    verify(p,s);
                    groups++;
                }
            }
            System.out.printf("pole %d, %d/32 worlds, %d groups%n",pole,worlds,groups);
            check(worlds==32,"no arched mountains");
        }
    }
}
