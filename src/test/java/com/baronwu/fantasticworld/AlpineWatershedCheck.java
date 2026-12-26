package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/** alpha.89 旧版之间的对比仍用当时的河道。新版单独复测主峰视线、实地投影、冰冠和低岸。 */
public final class AlpineWatershedCheck {
    private static void check(boolean ok,String why) {
        if(!ok)throw new AssertionError(why);
    }

    static TerrainOptions previous() {
        var p=new Properties();
        TerrainOptions.DEFAULT.write(p);
        check(TerrainOptions.read(p,true).valley().watersheds(),"lost saved watershed");
        p.remove("alpineWatersheds");
        var old=TerrainOptions.read(p,true);
        check(old.valley().shoulders() && !old.valley().watersheds(),"changed old world");
        check(TerrainOptions.read(p,false).valley().watersheds(),"new world disabled");
        p.setProperty("alpineWatersheds","false");
        check(TerrainOptions.read(p,false).equals(old),"rollback");
        p.setProperty("alpineWatersheds","true");
        p.setProperty("valleyShoulders","false");
        check(!TerrainOptions.read(p,false).valley().watersheds(),"missing parent");
        return old;
    }

    // 比较相同尺度山组的面积，不假定每个大陆的峰宽与高度相同。
    private static void sample(Site s,long[] counts) {
        var r=s.divide();
        double k=r.scale();
        for(int a=-3170;a<=3300;a+=31)for(int b=-2720;b<=2720;b+=31) {
            var c=r.profile(s,a*k,b*k);
            if(c==null)continue;
            if(a>0) {
                if(c.blend()>.5)counts[0]++;
            } else if(a< -1990) {
                var w=Meltwater.at(r,s,a,b);
                if(w!=null && w.sheet(s,a,b)!=Meltwater.Sheet.OPEN)counts[1]++;
            } else if(c.floor()>r.head()+495*r.rise())counts[2]++;
        }
    }

    private static void field(Planet p,Site s,long[] counts) {
        var r=s.divide();
        double k=r.scale();
        var peak=s.relief().massif();
        var ice=peak.pinnacle(s);
        check(ice==peak.pinnacle(s) && ice.shards().length>=3,"unstable ice peak");
        check(CliffProfile.at(s,ice.x(),ice.z()).floor()>r.head()+405*r.rise(),"ice below summit");
        check(!ValleyWeather.warm(p,ice.x(),ice.y(),ice.z()),"rain on ice cap");
        var main=peak.main();
        check(Math.hypot(s.x(main.a()*k,main.b()*k)-ice.x(),s.z(main.a()*k,main.b()*k)-ice.z())>ice.radius()*2,
                "ice spills onto main peak");
        AlpineMassifCheck.skyline(s);
        AlpineMassifCheck.view(s,true);
        AlpineMassifCheck.view(s,false);
        var lookout=TerrainLocator.crystalView(s);
        AlpineMassifCheck.view(s,true,lookout);
        check(lookout.lookX()==ice.x() && lookout.lookZ()==ice.z(),"wrong crystal target");
        double dx=lookout.x()-ice.x(),dz=lookout.z()-ice.z();
        for(var shard:ice.shards()) {
            double front=(dx*shard.dx()+dz*shard.dz())/Math.hypot(dx,dz);
            double side=Math.abs(dx*shard.dz()-dz*shard.dx())/Math.hypot(dx,dz);
            check(front<=0 || side>shard.size()+1,"ice shard hides crown");
        }
        for(int a:new int[]{1640,1950,2180,2400}) {
            counts[3]++;
            if(AlpineValleyCheck.visible(s,a))counts[4]++;
        }
        // 瀑口、汇流处另由 CascadeValleyCheck 测试。在普通河段从第一格干岸再往外走五格。
        for(int arm=-1;arm<=1;arm++)for(int a=90;a<3000;a+=43) {
            if(arm!=0 && a>1400 || Math.abs(a-CascadeValley.upper(arm))<180 || Math.abs(a-CascadeValley.FINAL)<270)continue;
            double b=r.center(s,a,arm);
            int water=Meltwater.at(r,s,a,b).level();
            check(ValleyWeather.warm(p,s.x(a*k,b*k),water+1,s.z(a*k,b*k)),"snow in river "+a);
            for(int sign:new int[]{-1,1}) {
                double v=b*k;
                for(int i=0;i<160 && r.profile(s,a*k,v).floor()<=water;i++)v+=sign;
                double h=r.profile(s,a*k,v+5*sign).floor()-water;
                counts[5]++;
                if(h>=0 && h<=3.5)counts[6]++;
                // 近水草滩至少有一段连续的可建造横坡，不能一路都是尖山。
                double near=r.profile(s,a*k,v+10*sign).floor();
                double far=r.profile(s,a*k,v+32*sign).floor();
                if(Math.abs(far-near)<4)counts[7]++;
            }
        }
    }

    public static void main(String[] args) {
        var old=previous();
        check(ValleyWeather.sheltered(530,450,588,.825,654),"snow below warm shoulder");
        check(!ValleyWeather.sheltered(0,450,588,.825,670),"warm snow belt");
        check(!ValleyWeather.sheltered(-2560,0,588,.825,579),"thawed lake");
        long[] before=new long[8],now=new long[8];
        int groups=0;
        for(int pole:new int[]{16000,32000})for(int seed=0;seed<4;seed++) {
            var geo=new Geography(true,pole,1,1,1,1,1,1);
            // 固定 alpha.88 → alpha.89 的历史面积边界。当前地形在 AlpineRimCheck 中独立对照。
            var p=Planet.create(seed,geo,AlpineRimCheck.previous());
            var prior=Planet.create(seed,geo,old).valleys();
            check(prior.size()==p.valleys().size(),"group count");
            for(int i=0;i<prior.size();i++) {
                var s=p.valleys().get(i);
                var o=prior.get(i);
                check(o.x()==s.x() && o.z()==s.z() && o.relief().massif().main().equals(s.relief().massif().main()),"moved peak");
                check(TerrainLocator.crystalView(o)==null,"crystal target in old world");
                sample(o,before);
                sample(s,now);
                field(p,s,now);
                groups++;
            }
        }
        System.out.printf("groups %d valley %.3f lake %.3f high %.3f views %d/%d banks %d/%d flats %d%n",groups,
                (double)now[0]/before[0],(double)now[1]/before[1],(double)now[2]/before[2],
                now[4],now[3],now[6],now[5],now[7]);
        check(groups>20 && now[4]>.85*now[3],"obscured peaks");
        check(now[0]>.78*before[0] && now[0]<.96*before[0],"valley footprint");
        check(now[1]>1.80*before[1] && now[1]<2.20*before[1],"lake area");
        check(now[2]>1.25*before[2] && now[2]<1.90*before[2],"mountain bulk");
        check(now[6]>.98*now[5] && now[7]>.83*now[5],"steep banks or lost floodplain");
    }
}
