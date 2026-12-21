package com.baronwu.fantasticworld;

import java.util.SplittableRandom;

/**
 * alpha.49 按种子布置大陆骨架、极地和岛链。Planet 在预览和实际噪声路由中共用这一算法。
 * 坐标单位为赤道到极点的距离，东西周期为 4。只在创建布局时估算一次海岸阈值。
 */
final class EarthLayout {
    private final long seed;
    private final Geography geo;
    private final Core[] cores;
    private final double polarSign, shore, islandCut, chainCut;
    private final int islandBands, chainBands, bayBands;
    private static final double DEEP = -.86, COAST = -.19;

    // 狭长的陆核决定走向，扭曲和多级侵蚀沿同一骨架切出陆桥、半岛与内海。
    private record Core(double x,double z,double cos,double sin,double length,double radius) {
        double score(double u,double v) {
            double dx = u-x, dz = v-z;
            dx -= 4*Math.rint(dx/4);
            double along = Math.max(0,Math.abs(dx*cos+dz*sin)-length);
            double across = dz*cos-dx*sin;
            return radius-Math.sqrt(along*along+across*across);
        }
    }

    EarthLayout(long seed, Geography geo, double oceanWeight, double oceanSize) {
        this.seed=seed;
        this.geo=geo;
        var rng=new SplittableRandom(seed^0x73e953ce28f41a2bL);
        // 多数种子保留南极大陆，也允许北极成为完整的极地大陆。
        polarSign=rng.nextInt(4)==0 ? -1 : 1;
        islandBands=(int)Math.round(176/geo.islandSize());
        chainBands=(int)Math.round(16/geo.chainSize());
        bayBands=(int)Math.round(24/Math.sqrt(geo.size()));
        islandCut=1.015-.10*Math.log(geo.islands());
        chainCut=.69-.10*Math.log(geo.chains());
        int large=2+rng.nextInt(2);
        int count=Math.clamp((int)Math.round((large+3+rng.nextInt(3))*geo.continents()
                /Math.sqrt(geo.size())),2,24);
        cores=new Core[count];
        double scale=Math.sqrt(7.0/count);
        for(int i=0;i<count;i++) {
            double x=0,z=0,best=-10;
            // 从分散的候选位置中挑选。较大的海盆让部分陆核彼此靠近，留出连续大洋。
            for(int k=0;i>0 && k<32;k++) {
                double u=rng.nextDouble(-2,2),v=rng.nextDouble(-.66,.66);
                double gap=4;
                for(int j=0;j<i;j++) gap=Math.min(gap,-cores[j].score(u,v));
                double rank=Math.min(gap,.55*scale)-.29*Math.pow(oceanSize,.8)*Math.abs(u)/2
                        - .14*v + rng.nextDouble(.22);
                if(rank>best) { best=rank; x=u; z=v; }
            }
            double angle=rng.nextDouble(Math.PI);
            boolean big=i==0 || i<Math.round(large*count/7.0);
            double radius=scale*(big?rng.nextDouble(.26,.34):rng.nextDouble(.13,.23));
            cores[i]=new Core(x,z,Math.cos(angle),Math.sin(angle),radius*rng.nextDouble(.32,1.28),radius);
        }
        // 以球面等面积采样，避免在经纬图上高估两极。海洋权重控制海陆面积比。
        shore=calibrate(landShare(oceanWeight));
    }

    static double landShare(double oceanWeight) {
        return 1/(1+7.0/3*oceanWeight);
    }

    private double calibrate(double target) {
        final int rows=72, n=2*rows*rows;
        double[] body=new double[n], extra=new double[n];
        for(int i=0;i<n;i++) {
            double x=2*((i%(2*rows)+.5)/rows-1);
            double z=2/Math.PI*Math.asin(2*((i/(2*rows)+.5)/rows)-1);
            body[i]=mainland(x,z);
            extra[i]=extras(x,z);
        }
        double lo=-1,hi=1;
        for(int pass=0;pass<15;pass++) {
            double mid=(lo+hi)/2;
            int land=0;
            for(int i=0;i<n;i++) if(Math.max(body[i]-mid,extra[i])>=0) land++;
            if(land>target*n) lo=mid; else hi=mid;
        }
        return (lo+hi)/2;
    }

    private double mainland(double x,double z) {
        // 多个尺度分别控制大陆弯曲、海湾和近岸细节。不同频率均在换日线闭合。
        double u=x+.235*noise(x,z,6,11)+.089*noise(x,z,19,12);
        double v=z+.211*noise(x,z,7,13)+.076*noise(x,z,21,14);
        double f=-4;
        for(Core core:cores) f=Math.max(f,core.score(u,v));
        f+=.137*noise(u,v,10,21)+.094*noise(x,z,bayBands,22)
                +.053*noise(x,z,57,23)+.028*noise(x,z,129,24)
                +.011*noise(x,z,287,25)+.005*noise(x,z,661,26);
        // alpha.50 沿弯曲的狭长走向分出半岛和海湾，陆核深处衰减以保留腹地。
        if(geo.sculpted()) {
            double ribbon=noise(u+.052*noise(x,z,33,53),v,15,54);
            double valleys=Math.abs(ribbon+.24*noise(x,z,52,55));
            double inlet=ease(Math.clamp(1-valleys/.23,0,1));
            double region=noise(x,z,8,56);
            double cut=.168*inlet*Math.clamp(.6+region,0,1);
            double arms=.145*noise(u,v,7,57)+.061*noise(u,v,29,58);
            f+=(arms-cut)*ease(Math.clamp(1.45-Math.abs(f)*3,0,1));
        }
        // 极地大陆外留海峡。原点附近保留内陆，防止默认出生点、裂谷落进远洋。
        double edge=polarSign*z>0?.69:.81;
        f=Math.min(f,1.48*(edge-Math.abs(z))+.105*noise(x,z,9,27)+.052*noise(x,z,32,28)+.022*noise(x,z,97,29));
        if(geo.sculpted()) f=Math.min(f,1.4*(edge+.025-Math.abs(z))+
                .09*noise(u,v,15,61)+.038*noise(x,z,64,62)+.018*noise(x,z,131,63));
        return Math.max(f,.33-4*Math.sqrt(x*x+z*z));
    }

    private double cap(double x,double z) {
        // 海洋占比很高时，陆核的最高点可能偏离原点。将出生地保护区也纳入面积校准。
        double origin=-1;
        if(Math.abs(x)<.17 && Math.abs(z)<.17)
            origin=.114+.019*noise(x,z,65,35)+.007*noise(x,z,181,36)-1.24*Math.sqrt(x*x+z*z);
        double latitude=polarSign*z;
        double cap=origin;
        if(latitude>.66) {
            // 最后 6% 极区不再被海湾切开。
            double margin=latitude-.835+.058*noise(x,z,4,31)+.033*noise(x,z,13,32)
                    +.017*noise(x,z,37,33)+.008*noise(x,z,99,34);
            if(geo.sculpted()) {
                // 极地保留实心腹地。离极点越远，同一经差对应更长海岸。
                double bend=.076*noise(x,z,6,71)+.027*noise(x,z,31,72);
                margin+=.068*noise(x+2*bend,z+bend,7,73)+.030*noise(x,z+bend,24,74)
                        +.013*noise(x,z,90,75)+.005*noise(x,z,207,76);
                margin=Math.min(margin,latitude-.702+.017*noise(x,z,51,77));
            }
            cap=Math.max(margin,latitude-.94);
        }
        return cap;
    }

    private double belt(double x,double z) {
        return Math.abs(noise(x,z,chainBands,41)+.26*noise(x,z,chainBands*3,42));
    }

    // 用生成群岛时的同一条带状场区分岛链与散岛。沿陆桥平滑接回大陆。
    // 维护提示：这里选择当地陆地的起伏倍率。调整大陆轮廓大小时要区分水平范围和垂直起伏。
    double reliefScale(int bx,int bz,TerrainOptions.Land land) {
        if(geo.islands()==0 || (land.island()==land.continent() && land.chain()==land.continent()))
            return land.continent();
        double x=Math.floorMod((long)bx+2L*geo.pole(),4L*geo.pole())/(double)geo.pole()-2;
        double z=(double)bz/geo.pole();
        double main=Math.max(mainland(x,z)-shore,cap(x,z));
        double island=1-PeakHeight.fade(main,-.018,.014);
        if(island==0)return land.continent();
        double chain=geo.chains()==0?0:1-PeakHeight.fade(chainCut+1.9*belt(x,z),.96,1.07);
        double scale=land.island()+chain*(land.chain()-land.island());
        return land.continent()+island*(scale-land.continent());
    }

    private double extras(double x,double z) {
        double cap=cap(x,z);
        if(geo.islands()==0 || Math.abs(z)>.94) return cap;
        // 岛弧沿宽尺度场的等值线排列，散岛使用更高的露出阈值。
        double belt=belt(x,z);
        double cut=Math.min(islandCut,chainCut+1.9*belt+islandCut-1.015);
        double peaks=.82*noise(x,z,islandBands,43)+.28*noise(x,z,islandBands*2,44)
                +.14*noise(x,z,islandBands*5,45);
        return Math.max(cap,Math.min((peaks-cut)*.22,.885-Math.abs(z)));
    }

    // 只缓存水平边界，内陆的原版噪声仍由调用者取样。线程间不共享缓存值。
    private static final ThreadLocal<Cache> CACHE=ThreadLocal.withInitial(Cache::new);
    private static final class Cache {
        EarthLayout owner;
        final long[] keys=new long[1024];
        final double[] values=new double[1024];
        double get(EarthLayout layout,int x,int z) {
            if(owner!=layout) {
                owner=layout;
                java.util.Arrays.fill(values,Double.NaN);
            }
            int slot=(x&31)+32*(z&31);
            long key=((long)x<<32)|Integer.toUnsignedLong(z);
            if(keys[slot]!=key || Double.isNaN(values[slot])) {
                values[slot]=layout.margin(x,z);
                keys[slot]=key;
            }
            return values[slot];
        }
    }

    double margin(int bx,int bz) {
        double x=Math.floorMod((long)bx+2L*geo.pole(),4L*geo.pole())/(double)geo.pole()-2;
        double z=(double)bz/geo.pole();
        if(Math.abs(z)>1.3) return -1;
        return Math.max(mainland(x,z)-shore,extras(x,z));
    }

    double cachedMargin(int x,int z) {
        return CACHE.get().get(this,x,z);
    }

    double land(int x,int z,java.util.function.DoubleSupplier inland) {
        double d=cachedMargin(x,z);
        // 海岸阈值与原版海洋群系一致。内陆恢复原版大陆度变化，外海保留浅海带。
        if(d<=-.052) return DEEP;
        if(d<0) return COAST+(DEEP-COAST)*ease(-d/.052);
        double interior=.37+.48*Math.clamp(inland.getAsDouble(),-.95,1);
        return COAST+(interior-COAST)*ease(Math.min(1,d/.036));
    }

    private static double ease(double t) {return t*t*(3-2*t);}
    double noise(double x,double z,int period,long salt) {
        double a=x*period/4,b=z*period/4;
        int i=(int)Math.floor(a), j=(int)Math.floor(b);
        double u=ease(a-i),v=ease(b-j);
        int left=Math.floorMod(i,period),right=(left+1)%period;
        long key=seed^(salt*0x9e3779b97f4a7c15L);
        return (1-v)*((1-u)*Planet.point(left,j,key)+u*Planet.point(right,j,key))
                + v*((1-u)*Planet.point(left,j+1,key)+u*Planet.point(right,j+1,key));
    }
}
