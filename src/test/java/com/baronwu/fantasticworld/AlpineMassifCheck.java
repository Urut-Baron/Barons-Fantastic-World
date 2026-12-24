package com.baronwu.fantasticworld;

import java.util.EnumSet;
import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.84 在同一山组上比较新旧峰形，给小峰适度加密，保留台面、汇流、干岸和水位。
 * Gradle check 以独立进程运行。这里统计地形剖面，实际树木、雪面和作物另用服务端验证。
 */
public final class AlpineMassifCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static double height(Site s,double a,double b) {
        double k=s.divide().scale();
        return s.divide().profile(s,a*k,b*k).floor();
    }

    // 只数完整的上升和下降。25 格的门槛足以排除表层碎石和大部分短波纹理。
    private static int hills(Site s,int b) {
        int count=0;
        double low=Double.POSITIVE_INFINITY,high=0;
        for(int a=-100;a<2800;a+=10) {
            double y=height(s,a,b);
            low=Math.min(low,y);
            if(high==0) {
                if(y>low+25)high=y;
            } else if(y>high)high=y;
            else if(y+25<high){count++;low=y;high=0;}
        }
        return count;
    }

    static void skyline(Site s) {
        var r=s.divide();
        var m=s.relief().massif().main();
        double summit=height(s,m.a(),m.b());
        double distance=Math.abs(m.b()-r.center(s,m.a(),0));
        check(distance<635 && m.a()< -605,"peak outside valley head");
        check(summit>r.head()+590*r.rise(),"buried summit "+summit);
        double other=0;
        // 检查周围独立峰的最高处，主峰的两侧各留 320 格山肩。
        for(int b=-1890;b<=1890;b+=15)if(Math.abs(b-m.b())>320)
            for(int d=20;d<530;d+=16)other=Math.max(other,height(s,r.spine(s,b)+d,b));
        check(summit>other+42,"secondary summit masks primary");
        check(summit>height(s,m.a(),m.b()-105)+38 && summit>height(s,m.a(),m.b()+105)+38,
                "flat summit");
        double saddle=height(s,r.spine(s,m.b()),m.b());
        check(saddle>r.head()+260*r.rise() && saddle<summit-70,"lost saddle");
    }

    // 定位器选点后再独立逐格检查。忽略峰顶最后 10 格的台阶，允许至多 3 格的取整与小突起。
    static void view(Site s,boolean close) {
        view(s,close,TerrainLocator.lookout(s,close));
    }

    static void view(Site s,boolean close,TerrainLocator.Target t) {
        check(t!=null,"no viewpoint");
        int dx=t.lookX()-t.x(),dz=t.lookZ()-t.z();
        double len=Math.hypot(dx,dz);
        check(!close || len<248,"peak beyond normal view distance");
        var c=CliffProfile.at(s,t.x(),t.z());
        check(!c.waterBasin(),"viewpoint in water");
        double eye=c.floor()+2;
        double top=CliffProfile.at(s,t.lookX(),t.lookZ()).floor();
        for(int step=3;step<len-10;step++) {
            double f=step/len;
            int x=(int)Math.round(t.x()+f*dx),z=(int)Math.round(t.z()+f*dz);
            check(CliffProfile.at(s,x,z).floor()<eye+(top-eye)*f+3,"obstructed "+t.name());
        }
    }

    private static void runoff(Site s,Site old) {
        var r=s.divide();
        for(int arm=-1;arm<=1;arm++) {
            int last=Integer.MAX_VALUE;
            for(int a=-500;a<3120;a+=10) {
                double b=r.center(s,a,arm);
                check(b==old.divide().center(old,a,arm),"moved channel");
                var w=Meltwater.at(r,s,a,b);
                check(w!=null && w.equals(Meltwater.at(old.divide(),old,a,b)),"changed water");
                check(w.level()<=last && w.sheet(s,a,b)==Meltwater.Sheet.OPEN,"uphill or frozen outlet");
                last=w.level();
                check(height(s,a,b)==height(old,a,b),"changed bed");
                if(a>=0) {
                    double v=r.trail(s,a*r.scale(),arm)/r.scale();
                    check(Math.abs(height(s,a,v)-height(old,a,v))<1e-6,"changed path "+arm+" "+a);
                }
            }
            check(last<96,"high exit");
        }
    }

    private static void lake(Site s,Site old,EnumSet<Meltwater.Sheet> types) {
        var r=s.divide();
        for(int a=-2850;a<=-2280;a+=23)for(int b=-355;b<=355;b+=23) {
            var w=Meltwater.at(r,s,a,b);
            if(w==null)continue;
            check(w.sheet(old,a,b)==Meltwater.Sheet.OPEN,"ice sheet leaked into old save");
            var sheet=w.sheet(s,a,b);
            if(sheet==Meltwater.Sheet.OPEN)continue;
            check(w.fall()==0 && w.level()==(int)Math.floor(r.table()-15),"sloping lake");
            types.add(sheet);
        }
    }

    public static void main(String[] args) {
        var props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        check(TerrainOptions.read(props,true).valley().massifs(),"lost saved layout");
        props.remove("alpineMassifs");
        var old=TerrainOptions.read(props,true);
        check(old.valley().fan() && !old.valley().massifs(),"changed old world");
        check(TerrainOptions.read(props,false).valley().massifs(),"new world not enabled");
        props.setProperty("alpineMassifs","false");
        check(TerrainOptions.read(props,false).equals(old),"rollback");
        props.setProperty("alpineMassifs","true");
        props.setProperty("valleyFan","false");
        check(!TerrainOptions.read(props,false).valley().massifs(),"missing parent");
        var ice=EnumSet.noneOf(Meltwater.Sheet.class);
        int groups=0,before=0,after=0;
        for(int pole:new int[]{16000,32000,64000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var prior=Planet.create(seed,geo,old).valleys();
            var current=Planet.create(seed,geo,AlpineWatershedCheck.previous()).valleys();
            check(prior.size()==current.size(),"moved ranges");
            for(int j=0;j<current.size();j++) {
                var s=current.get(j);
                var o=prior.get(j);
                check(s.x()==o.x() && s.z()==o.z() && s.divide().equals(o.divide()),"changed fan");
                skyline(s);
                view(s,true);
                view(s,false);
                runoff(s,o);
                lake(s,o,ice);
                for(int b=-1850;b<=1850;b+=120) {
                    before+=hills(o,b);
                    after+=hills(s,b);
                }
                groups++;
            }
        }
        System.out.printf("mountains %d profile peaks %d -> %d ice %s%n",groups,before,after,ice);
        check(groups>20 && after>1.02*before && after<1.14*before,"density outside small adjustment");
        check(ice.size()==4,"missing ice materials");
    }
}
