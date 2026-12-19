package com.baronwu.fantasticworld;

import java.util.*;
import static com.baronwu.fantasticworld.ReliefZones.*;

/** 按大陆面积和坡向复测高原，不依赖某条固定的旧版谷线。 */
public final class PlateauEdgeCheck {
    private static void require(boolean ok,String label) {
        if(!ok)throw new AssertionError(label);
    }

    public static void main(String[] args) {
        var saved=new Properties();
        Geography.DEFAULT.write(saved);
        require(Geography.read(saved,true,Geography.LEGACY).peaks(),"new plateau peaks");
        require(Geography.read(saved,true,Geography.LEGACY).chainsEnabled(),"new chains");
        require(Geography.read(saved,true,Geography.LEGACY).flanksEnabled(),"new flanks");
        saved.remove("alpineFlanks");
        require(!Geography.read(saved,true,Geography.DEFAULT).flanksEnabled(),"alpha.63 migration");
        saved.remove("alpineChains");
        require(!Geography.read(saved,true,Geography.DEFAULT).chainsEnabled(),"alpha.62 migration");
        saved.remove("plateauPeaks");
        require(!Geography.read(saved,true,Geography.DEFAULT).peaks(),"alpha.61 migration");
        require(Geography.read(saved,true,Geography.LEGACY).broad(),"new world");
        saved.remove("broadPlateaus");
        require(!Geography.read(saved,true,Geography.DEFAULT).broad(),"alpha.60 migration");
        require(Geography.read(saved,false,Geography.DEFAULT).broad(),"existing global config");
        // alpha.67 旧存档保留环形退距。新布局由 RavineCheck 独立检验。
        var legacy=new Properties();
        Geography.DEFAULT.write(legacy);
        legacy.remove("deepRavines");
        var before=Geography.read(legacy,true,Geography.DEFAULT);
        var rng=new SplittableRandom(539753L);
        int mainland=0,area=0,open=0,slopes=0,continents=0,miss=0;
        List<Integer> gaps=new ArrayList<>();
        for(int n=0;n<64;n++) {
            long seed=n==0?0:n==1?667:n==2?1162177667426015554L:rng.nextLong();
            var planet=Planet.create(seed,before,TerrainOptions.DEFAULT);
            var zones=planet.zones();
            var edge=zones.edge();
            for(var c:zones.centers()) {
                continents++;
                double fraction=(double)c.target()/c.cells();
                require(fraction>.21 && fraction<.26,"target "+seed);
                mainland+=c.cells();
                require(zones.highland(c.x(),200,c.z())==0,"plain climate");
            }
            int pole=planet.pole();
            for(int i=0;i<N;i++) {
                int x=(2*(i%W)+1-W)*2*pole/W,z=(2*(i/W)+1-H)*pole/H;
                if(planet.earth().margin(x,z)<0)continue;
                var q=zones.zone(x,z);
                if(i%31==0) {
                    double y=planet.lift(x,z,900);
                    require(y>=0 && y<=900 && Math.abs(y-planet.lift(x+4*pole,z,900))<1e-6,"seam");
                }
                if(q.range()>0) {
                    require(q.plateau()==1 && edge.inside(x,z)>1000,"mountains outside table");
                    if(q.range()>.65 && q.fjord()<.01 && planet.earth().margin(x,z)>.05) {
                        int gap=measure(zones,x,z);
                        if(gap<0)miss++; else gaps.add(gap);
                    }
                }
                if(q.plateau()!=1) continue;
                area++;
                if(q.range()>.03)slopes++;
                else if(q.fjord()<.01 && zones.section(x,z).weight()<.05)open++;
            }
        }
        Collections.sort(gaps);
        long ok=gaps.stream().filter(v->v>=1000 && v<=3000).count();
        System.out.printf(Locale.ROOT,"plates=%d grid=%d/%d %.3f%% open=%.2f%% mountains=%.2f%% distances=%d/%d incomplete=%d p10/50/90=%d/%d/%d%n",
                continents,area,mainland,100.*area/mainland,100.*open/area,100.*slopes/area,
                ok,gaps.size(),miss,gaps.get(gaps.size()/10),gaps.get(gaps.size()/2),gaps.get(9*gaps.size()/10));
        require(area>.22*mainland && area<.25*mainland && open>.48*area,"plateau area");
        require(slopes>.32*area && slopes<.38*area,"mountain share");
        require(gaps.size()>500 && ok>.90*gaps.size() && miss<gaps.size()*.15,"setback");
        var off=new TerrainOptions.Band(0,1);
        var normal=TerrainOptions.DEFAULT;
        var none=new TerrainOptions(off,normal.grassland(),normal.mountain(),normal.ocean(),normal.rift());
        var disabled=Planet.create(0,Geography.DEFAULT,none).zones();
        require(disabled.centers().isEmpty() && disabled.zone(17520,10400).plateau()==0,"disabled");
    }

    // 在主脊上沿台缘法线向外，每 40 格取样。弯折处找不到外缘的单列统计。
    private static int measure(ReliefZones zones,int x,int z) {
        var edge=zones.edge();
        double dx=edge.inside(x+80,z)-edge.inside(x-80,z);
        double dz=edge.inside(x,z+80)-edge.inside(x,z-80);
        double length=Math.hypot(dx,dz);
        if(length<1)return -1;
        int last=0;
        for(int r=0;r<=7600;r+=40) {
            var q=zones.zone(x-(int)Math.round(dx*r/length),z-(int)Math.round(dz*r/length));
            if(q.range()>.005)last=r;
            if(q.plateau()<1)return r-last;
        }
        return -1;
    }
}
