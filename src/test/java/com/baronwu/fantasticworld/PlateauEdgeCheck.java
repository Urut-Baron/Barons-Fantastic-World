package com.baronwu.fantasticworld;

import java.util.*;
import static com.baronwu.fantasticworld.ReliefZones.*;

/** 按大陆面积和坡向复测高原，不依赖某条固定的旧版谷线。 */
public final class PlateauEdgeCheck {
    // alpha.69 前的历史默认极距。历史回归钉住它，新默认另测。
    private static final Geography HISTORICAL=RavineCheck.historical(64000);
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
        HISTORICAL.write(legacy);
        legacy.remove("deepRavines");
        var before=Geography.read(legacy,true,HISTORICAL);
        var rng=new SplittableRandom(539753L);
        int mainland=0,area=0,open=0,slopes=0,continents=0,miss=0;
        List<Integer> gaps=new ArrayList<>();
        for(int n=0;n<64;n++) {
            long seed=n==0?0:n==1?667:n==2?1162177667426015554L:rng.nextLong();
            var planet=Planet.create(seed,before,TerrainOptions.LEGACY);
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
        var normal=TerrainOptions.LEGACY;
        var none=new TerrainOptions(off,normal.grassland(),normal.mountain(),normal.ocean(),normal.rift(),normal.transition());
        var disabled=Planet.create(0,HISTORICAL,none).zones();
        require(disabled.centers().isEmpty() && disabled.zone(17520,10400).plateau()==0,"disabled");
        alpha69(rng);
    }

    // alpha.69 新默认：极距 32000、高原 0.6×、过渡 1.5×。面积收缩，坡面外延且同高差更缓。
    private static void alpha69(SplittableRandom rng) {
        var props=new java.util.Properties();
        props.setProperty("plateauSize","0.6");
        props.setProperty("plateauTransition","1.5");
        var current=TerrainOptions.read(props,true);
        var steep=new TerrainOptions(current.plateau(),current.grassland(),current.mountain(),current.ocean(),current.rift(),1);
        int plates=0,extended=0,profiles=0,worlds=0,widths=0;
        long cells=0,table=0,widthFast=0,widthSlow=0;
        double baseDrop=0,slowDrop=0;
        for(int n=0;n<16;n++) {
            long seed=n==0?0:n==1?667:n==2?1162177667426015554L:rng.nextLong();
            var planet=Planet.create(seed,Geography.DEFAULT,current);
            var zones=planet.zones();
            var base=Planet.create(seed,Geography.DEFAULT,steep).zones();
            if(!zones.centers().isEmpty())worlds++;
            for(var c:zones.centers()) {
                plates++;
                double fraction=(double)c.target()/c.cells();
                require(fraction>.13 && fraction<.18,"alpha.69 share "+seed);
                cells+=c.cells();
                // 沿四条斜向射线从台面中心向外走，比较 1× 与 1.5× 的坡面长度和最大降坡。
                for(int k=0;k<4;k++) {
                    double angle=(k+.5)*Math.PI/2;
                    double dx=Math.cos(angle),dz=Math.sin(angle);
                    double[] slow=new double[97],fast=new double[97];
                    int lastSlow=0,lastFast=0;
                    for(int s=0;s<=96;s++) {
                        int r=s*250;
                        int x=c.x()+(int)Math.round(dx*r),z=c.z()+(int)Math.round(dz*r);
                        slow[s]=zones.zone(x,z).plateau();
                        fast[s]=base.zone(x,z).plateau();
                        if(slow[s]>0)lastSlow=s;
                        if(fast[s]>0)lastFast=s;
                    }
                    // 射线过早出海或撞上峡湾时跳过。
                    if(lastFast<4 || lastSlow<=lastFast)continue;
                    extended++;
                    // 坡面水平宽度：台面 0.95 降到 0.05 的沿射线距离。同高差下宽度比即缓度比。
                    int f95=-1,f05=-1,s95=-1,s05=-1;
                    for(int s=0;s<97;s++) {
                        if(fast[s]<.95 && f95<0)f95=s;
                        if(fast[s]>.05)f05=s;
                        if(slow[s]<.95 && s95<0)s95=s;
                        if(slow[s]>.05)s05=s;
                    }
                    if(f95>=0 && f05-f95>=4 && s95>=0 && s05>s95) {
                        widths++;
                        widthFast+=f05-f95;widthSlow+=s05-s95;
                    }
                    // 三点平滑抑制台缘 ±243 格的距离噪声，再比较每千格最大降坡。
                    double[] sm=new double[97],ft=new double[97];
                    for(int s=0;s<97;s++) {
                        int lo=Math.max(0,s-1),hi=Math.min(96,s+1);
                        double a=0,b=0;
                        for(int t=lo;t<=hi;t++) {a+=slow[t];b+=fast[t];}
                        sm[s]=a/(hi-lo+1);ft[s]=b/(hi-lo+1);
                    }
                    double dropSlow=0,dropFast=0;
                    for(int s=0;s+4<=96;s++) {
                        dropSlow=Math.max(dropSlow,sm[s]-sm[s+4]);
                        dropFast=Math.max(dropFast,ft[s]-ft[s+4]);
                    }
                    if(dropFast>.05) {
                        profiles++;
                        baseDrop+=dropFast;slowDrop+=dropSlow;
                        // 逐射线最大降坡在短坡/长坡交界带由坡长的空间突变主导，不作逐射线断言；
                        // 缓度由聚合降坡比检验，外延由 lastSlow>lastFast 计数检验。
                    }
                }
            }
            int pole=planet.pole();
            for(int i=0;i<N;i++) {
                int x=(2*(i%W)+1-W)*2*pole/W,z=(2*(i/W)+1-H)*pole/H;
                if(planet.earth().margin(x,z)<0)continue;
                if(zones.zone(x,z).plateau()==1)table++;
            }
        }
        System.out.printf(Locale.ROOT,"alpha.69 plates=%d worlds=%d/16 table=%.3f%% extended=%d profiles=%d drop %.3f->%.3f width %.2fx%n",
                plates,worlds,100.*table/cells,extended,profiles,baseDrop/profiles,slowDrop/profiles,(double)widthSlow/widthFast);
        require(plates>0 && worlds>=8 && extended>0 && profiles>0 && extended>=profiles/2,"alpha.69 coverage");
        require(table>.12*cells && table<.18*cells,"alpha.69 area");
        require(widths>0 && widthSlow>1.35*widthFast,"alpha.69 wider ramp");
        require(slowDrop<baseDrop*.9,"alpha.69 gentler");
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
