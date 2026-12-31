package com.baronwu.fantasticworld;

import java.util.Properties;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.110 对照缺键的 alpha.109。用世界格测坡和横向岩核，以实际投影复查两湖的水位和封岸。
 * 旧登山检查继续对新版本执行，约束峰位、河床和到达雪鞍的四邻连通性。
 */
public final class AlpineCirqueCheck {
    private static void check(boolean ok,String reason) {
        if(!ok)throw new AssertionError(reason);
    }
    private int groups,leads,stones,lakes,beaches,fringe,samples,oldSnow,newSnow,oldCliffs,newCliffs;
    private double before,after;

    private void basin(Site s,AlpineLake lake) {
        var r=s.divide();
        double k=r.scale();
        int area=0;
        for(int i=0;i<48;i++) {
            double theta=Math.TAU*i/48;
            boolean wet=false,shore=false;
            for(int j=0;j<=150;j++) {
                double t=j*.01;
                double a=lake.a()+lake.length()*t*Math.cos(theta);
                double b=lake.axis(a)+lake.width()*t*Math.sin(theta);
                int x=s.x(a*k,b*k),z=s.z(a*k,b*k);
                double u=s.along(x,z)/k,v=s.across(x,z)/k;
                var w=Meltwater.at(r,s,u,v);
                if(w==null || w.lake()!=lake)continue;
                check(w.level()==lake.level(),"inclined lake");
                var c=CliffProfile.at(s,x,z);
                if(w.bank()<.79) {
                    check(c.waterBasin() && c.waterline()==lake.level() && c.floor()<lake.level(),"shallow centre");
                    check(ValleyWeather.warmAtLake(s,u,v,lake.level()),"frozen centre");
                    area++;
                    wet=true;
                }
                if(w.sheet(s,u,v)!=Meltwater.Sheet.OPEN) {
                    check(lake.high() && w.bank()>.7,"ice in open water");
                    fringe++;
                }
                if(w.bank()>1.05 && w.bank()<1.28) {
                    check(c.floor()>lake.level()+1,"leaking bank "+w.bank()+" y "+c.floor()+" level "+w.level()+" at "+u+" "+v+" s="+s.x());
                    shore=true;
                }
            }
            if(wet && shore)beaches++;
        }
        check(area>1900,"small lake "+area);
        lakes++;
    }

    private static double height(Site s,int x,int z) {
        return CliffProfile.at(s,x,z).floor();
    }

    // 固定同一组世界坐标，对比四格跨度上的坡度和扣除风蚀后的表面覆盖。
    private void relief(Site s,boolean old) {
        var r=s.divide();
        double k=r.scale();
        for(int a=-1350;a< -355;a+=41)for(int b=-1630;b<=1630;b+=44) {
            int x=s.x(k*a,k*b),z=s.z(k*a,k*b);
            double y=height(s,x,z);
            double high=(y-r.head())/r.rise();
            if(high<253)continue;
            double rise=Math.hypot(height(s,x+2,z)-height(s,x-2,z),height(s,x,z+2)-height(s,x,z-2))/4;
            var snow=AlpineClimate.surface(s,x,(int)y,z,y-AlpineClimate.line(s,32000,x,z),
                    rise,0,0,0,0,(int)rise).snow();
            if(old) {
                before+=rise;
                if(rise>2.2)oldCliffs++;
                if(snow.depth()>0)oldSnow++;
            } else {
                after+=rise;
                if(rise>2.2)newCliffs++;
                if(snow.depth()>0)newSnow++;
                samples++;
            }
        }
    }

    private void rock(Site s) {
        double k=s.divide().scale();
        // 每个错位岩簇在自己的中心截面量厚度。检查实际越入草脊的数量以及另一侧绕行余量。
        for(int cell=-12;cell<=12;cell++) {
            double a=(83*(cell+.5)+9*Planet.point(cell,0,s.seed()^11010))/k;
            if(a< -425 || a>743)continue;
            int width=0,span=0;
            for(int i=-42;i<=42;i++) {
                if(AlpineTraverse.outcrop(s,a,i)>2)width=Math.max(width,++span);
                else span=0;
            }
            check(width>=4 && width<=44,"rock width "+width);
            if(AlpineTraverse.outcrop(s,a,0)>1.2)leads++;
            check(Math.min(AlpineTraverse.outcrop(s,a,-7),AlpineTraverse.outcrop(s,a,7))==0,"closed trail");
            stones++;
        }
        var beds=MountainBeds.folded(s,-735,317);
        int changes=0;
        for(int y=375;y<1320;y++)if(beds.formation(y)!=beds.formation(y+1))changes++;
        check(changes>=3 && changes<=5,"repeated dark seams");
    }

    private void run() {
        Properties props=new Properties();
        TerrainOptions.DEFAULT.write(props);
        props.remove("alpineCirques");
        var legacy=TerrainOptions.read(props,true);
        check(legacy.valley().traverse() && !legacy.valley().cirques(),"old save");
        check(TerrainOptions.read(props,false).valley().cirques(),"new save");
        // alpha.111 此项校验的是 .110 的旧档外观。新版本分坡度检查，不使用全山白色下限。
        TerrainOptions.DEFAULT.write(props);
        props.remove("alpineExpedition");
        var cirques=TerrainOptions.read(props,true);
        for(long seed:new long[]{487361,0,20261230,12029}) {
            var previous=Planet.create(seed,Geography.DEFAULT,legacy);
            var current=Planet.create(seed,Geography.DEFAULT,cirques);
            for(int i=0;i<current.valleys().size();i++) {
                var s=current.valleys().get(i);
                var old=previous.valleys().get(i);
                var m=s.relief().massif();
                check(old.relief().massif().tarn==null && old.relief().massif().lowLake==null,"retrofit");
                check(m.tarn.level()>m.lowLake.level() && m.tarn.width()<m.lowLake.width(),"lake hierarchy");
                check(m.tarn.color(0)!=m.lowLake.color(0) && m.tarn.color(.92)!=m.tarn.color(0),"lake palette");
                basin(s,m.tarn);
                basin(s,m.lowLake);
                rock(s);
                relief(old,true);
                relief(s,false);
                groups++;
            }
        }
        System.out.printf("cirques groups=%d lakes=%d dryBanks=%d/%d iceEdge=%d stone=%d bends=%d slopeSum=%.0f..%.0f cliffs=%d..%d snow=%d..%d samples=%d%n",
                groups,lakes,beaches,48*lakes,fringe,stones,leads,before,after,oldCliffs,newCliffs,oldSnow,newSnow,samples);
        check(groups>=20 && lakes==2*groups && beaches==48*lakes && fringe>0,"missing shores");
        check(stones>100 && leads>.15*stones,"missing detours");
        check(after<before && newCliffs<oldCliffs*.85,"steep faces");
        check(newSnow>oldSnow*1.26 && newSnow>.70*samples && newSnow<samples,"snow pattern");
    }

    public static void main(String[] args) {new AlpineCirqueCheck().run();}
}
