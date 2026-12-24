package com.baronwu.fantasticworld;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** alpha.88 用地表剖面验证谷侧峰位，用实际世界坐标检查主峰视线。 */
public final class AlpineValleyCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    private static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).valley().shoulders(),"lost saved shoulders");
        p.remove("valleyShoulders");
        var old=TerrainOptions.read(p,true);
        check(!old.valley().shoulders() && old.valley().saddles(),"changed old saves");
        check(TerrainOptions.read(p,false).valley().shoulders(),"disabled in new worlds");
        p.setProperty("valleyShoulders","false");
        check(TerrainOptions.read(p,false).equals(old),"manual rollback");
        p.setProperty("valleyShoulders","true");
        p.setProperty("alpineSaddles","false");
        check(!TerrainOptions.read(p,false).valley().shoulders(),"missing parent");
        return old;
    }

    private static double y(Site s,double a,double b) {
        double k=s.divide().scale();
        return s.divide().profile(s,k*a,k*b).floor();
    }

    private static void preserved(Site s,Site old) {
        var r=s.divide();
        check(s.x()==old.x() && s.z()==old.z() && r.equals(old.divide()),"moved valley");
        var peak=s.relief().massif().main();
        check(peak.equals(old.relief().massif().main()),"moved summit");
        for(int a=-2360;a<=0;a+=59)for(int b=-1800;b<=1800;b+=60)
            check(y(s,a,b)==y(old,a,b),"changed high ground");
        for(int arm=-1;arm<=1;arm++)for(int a=0;a<3290;a+=31) {
            double b=r.center(s,a,arm);
            for(int offset=-200;offset<=200;offset+=100)
                check(y(s,a,b+offset)==y(old,a,b+offset),"changed bank");
            double trail=r.trail(s,a*r.scale(),arm)/r.scale();
            check(y(s,a,trail)==y(old,a,trail),"changed trail");
        }
    }

    // 取内侧两座新支峰相比原谷坡的最大抬升位置，避免把谷底自身的纵坡算成峰高。
    private static int shoulder(Site s,Site old,int side) {
        double best=0;
        int pos=0;
        for(int a=445;a<=1100;a+=15) {
            double mid=s.divide().center(s,a,0);
            for(int d=300;d<=1000;d+=25) {
                double b=mid+side*d;
                double lift=y(s,a,b)-y(old,a,b);
                if(lift>best){best=lift;pos=a;}
            }
        }
        check(best>24,"missing shoulder");
        return pos;
    }

    // 沿世界坐标直线投射，不能在弯曲的扇形剖面上沿河道转弯。只计地形遮挡。
    static boolean visible(Site s,int a) {
        var r=s.divide();
        var peak=s.relief().massif().main();
        double k=r.scale(),v=k*r.center(s,a,0);
        int x=s.x(a*k,v),z=s.z(a*k,v);
        int tx=s.x(peak.a()*k,peak.b()*k),tz=s.z(peak.a()*k,peak.b()*k);
        var start=CliffProfile.at(s,x,z);
        double eye=Math.max(start.floor(),start.waterline())+2;
        double top=CliffProfile.at(s,tx,tz).floor();
        double length=Math.hypot(tx-x,tz-z);
        for(int d=4;d<length-10;d+=3) {
            double t=d/length;
            int xx=x+(int)Math.round((tx-x)*t),zz=z+(int)Math.round((tz-z)*t);
            if(CliffProfile.at(s,xx,zz).floor()>eye+(top-eye)*t+2)return false;
        }
        return true;
    }

    private static void rocks() {
        var counts=new EnumMap<RockBody,Integer>(RockBody.class);
        var contacts=new HashSet<Integer>();
        int same=0,total=0;
        for(long seed:new long[]{17,8192,-8139})for(int x=-128;x<128;x++) {
            var beds=MountainBeds.column(seed,x,373,true);
            RockBody last=null;
            for(int y=735;y<1000;y++) {
                var rock=RockBody.exposed(seed,x,y,373,beds.outcrop(y));
                counts.merge(rock,1,Integer::sum);
                if(last!=null) {
                    total++;
                    if(rock==last)same++;
                    else contacts.add(10*Math.min(rock.ordinal(),last.ordinal())+Math.max(rock.ordinal(),last.ordinal()));
                }
                last=rock;
            }
        }
        System.out.printf("exposed %s contacts %d vertical continuity %.3f%n",counts,contacts.size(),(double)same/total);
        for(var rock:RockBody.values())check(counts.getOrDefault(rock,0)>total*.005,"scarce "+rock);
        check(contacts.size()>=20 && same>.80*total && same<.98*total,"nested bands or isolated speckles");
    }

    public static void main(String[] args) {
        var old=previous();
        int groups=0,staggered=0,views=0,clear=0;
        for(int pole:new int[]{16000,32000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            var before=Planet.create(seed,geo,old).valleys();
            var after=Planet.create(seed,geo,AlpineWatershedCheck.previous()).valleys();
            check(before.size()==after.size(),"changed placement");
            for(int i=0;i<after.size();i++) {
                var s=after.get(i);
                var prior=before.get(i);
                preserved(s,prior);
                int left=shoulder(s,prior,-1),right=shoulder(s,prior,1);
                if(Math.abs(left-right)>=120)staggered++;
                for(int a:new int[]{1640,1950,2180,2400}) {
                    views++;
                    if(visible(s,a))clear++;
                    else check(!visible(prior,a),"blocked summit view");
                }
                groups++;
            }
        }
        System.out.printf("groups %d staggered %d clear views %d/%d%n",groups,staggered,clear,views);
        check(groups>20 && staggered>=groups*.85 && clear>views*.85,"valley composition");
        rocks();
    }
}
