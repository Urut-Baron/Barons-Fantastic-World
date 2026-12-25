package com.baronwu.fantasticworld;

import java.util.SplittableRandom;
import java.util.function.DoubleSupplier;

/** 新世界的海陆和地貌分区。纬度用真实坐标，缩放群系不会搬动南北极。 */
record Planet(long seed, int pole, TerrainOptions options, boolean north, double halfWidth, double halfLength,
              double southAngle, double northAngle, EarthLayout earth, MarineClimate marine, ReliefZones zones, java.util.List<HangingValleys.Site> valleys) {
    static Planet create(long seed, Geography geo, TerrainOptions options) {
        int pole=geo.pole();
        double size=geo.size();
        var random = new SplittableRandom(seed ^ 0x59be81aa32810fa5L);
        // 即便大陆尺寸取最大值，也要给南北两侧留出海峡，东西两端留出深洋。
        double ocean = Math.pow(options.ocean().weight(),-.21);
        var layout=geo.earth()?new EarthLayout(seed,geo,options.ocean().weight(),options.ocean().size()):null;
        double width=Math.min(14500*size*ocean,1.23*pole), length=Math.min(7800*size*ocean,.49*pole);
        double scale=Math.min(1,Math.min(pole/16000.,Math.min(width/14500,length/7800)));
        // alpha.93 先算海洋气候，沙漠选址要用真实水汽影响（含内陆湖），而不是仅外海的网格步数。
        var marine=layout!=null && geo.sculpted()?new MarineClimate(layout,pole):null;
        var zones=layout!=null && geo.reliefZones()?new ReliefZones(layout,seed,options,geo,scale,marine):null;
        var base=new Planet(seed,pole,options,random.nextBoolean(),width,length,random.nextDouble(2*Math.PI),random.nextDouble(2*Math.PI),
                layout,marine,zones,java.util.List.of());
        if(zones==null || !geo.hangingValleys() || !geo.flanksEnabled() || !geo.openValleys() || !geo.canyonValleys()
                || (!zones.linked() && options.mountain().weight()<.5) || options.plateau().weight()==0)return base;
        // 维护提示：从这里追踪山组选址。预览和区块生成要复用同一布局，单独重选会让地图标记偏离实际谷口。
        var sites=zones.linked() ? zones.mountainSites() : HangingValleys.plan(zones,layout,pole,seed,base.rift());
        return new Planet(seed,pole,options,base.north,base.halfWidth,base.halfLength,base.southAngle,
                base.northAngle,layout,base.marine,base.zones,sites);
    }

    IcecrownRift rift() {
        var original = IcecrownRift.place(seed,1);
        double size = Math.min(1,Math.min(halfWidth/14500,halfLength/7800));
        if(earth!=null) {
            // 随地图尺度收缩裂谷，沿原方向向陆核回退，避免把谷口生成在海上。
            double scale=Math.min(size,pole/16000.0);
            if(zones!=null)return zones.rift(original,scale);
            int x=(int)(original.x()*scale),z=(int)(original.z()*.4*scale);
            for(int i=0;i<8 && earth.margin(x,z)<.08;i++) { x/=2; z/=2; }
            return new IcecrownRift(x,z,original.cos(),original.sin(),
                    scale*Math.pow(options.rift().size(),.4),options.rift().weight());
        }
        return new IcecrownRift((int)Math.round(original.x()*halfWidth/14500),
                (int)Math.round(original.z()*halfLength/23500),original.cos(),original.sin(),
                size*Math.pow(options.rift().size(),.4), options.rift().weight());
    }

    double land(int x,int z,SingleContinent.CoastNoise coast,DoubleSupplier inland) {
        if (earth!=null) return earth.land(x,z,inland);
        double latitude = Math.abs((double)z)/pole;
        if (latitude > .74) {
            if ((z<0 && !north) || latitude>1.3 || Math.abs(x)>2.3*pole) return -.86;
            double lon=Math.PI*x/(2*pole), phase=z<0?northAngle:southAngle;
            // 整数谐波在换日线两边连续。最后一段经线收拢成实心陆核，不能因噪声挖空极点。
            double coastLat=.842 + .039*Math.sin(3*lon+phase) + .025*Math.cos(5*lon-2*phase)
                    + .013*Math.sin(11*lon+3*phase) + .007*Math.sin(19*lon-phase);
            double margin=Math.min(1-Math.abs(latitude-1)-coastLat,2.14-Math.abs((double)x)/pole);
            return -.86+1.39*smooth((margin+.042)/.084);
        }
        double dx=x/halfWidth,dz=z/halfLength;
        // 海洋大小控制海湾和海岬的横向跨度；权重控制海陆面积，二者不共用一个倍率。
        double span=options.ocean().size();
        return SingleContinent.land(dx,dz,(a,b)->coast.sample((int)Math.round(a/span),(int)Math.round(b/span)),inland);
    }

    double grass(int x,int z) {
        return grass(seed,options,x,z);
    }

    static double grass(long seed,TerrainOptions options,int x,int z) {
        return region(seed,x,z,options.grassland(),1290*options.grassland().size(),0x79c76dL);
    }

    double lift(int x,int z,double peak) {
        if(zones!=null)return zones.lift(x,z,peak);
        if (Math.abs(z)>.74*pole) {
            // 海岸遮罩由调用者统一处理，冰盖内部保留一些起伏。
            double cap=smooth((Math.abs((double)z)/pole-.8)/.18);
            return 65+cap*68+peak*(.42-.36*cap);
        }
        double plateau=region(seed,x,z,options.plateau(),1810*options.plateauScale(),0xaf230aL);
        double ground=plateau*(140+28*noise(x/430.0,z/430.0,seed));
        // 高原留出成片的平缓台面，也允许较强的山系长出台面。
        double hills=peak*(1-.9*grass(x,z))*(1-.75*plateau*(1-smooth((peak-220)/430)));
        return ground+(1-ground/900)*hills;
    }

    private static double region(long seed,int x,int z,TerrainOptions.Band band,double span,long salt) {
        if (band.weight()==0) return 0;
        double u=x/span, v=z/span;
        double n=.77*noise(u,v,seed^salt)+.23*noise(u*3.13,v*3.13,seed+salt);
        return Math.min(1,band.weight()*2)*smooth((n-.11+.27*Math.log(band.weight()))/.30);
    }

    static double noise(double x,double z,long seed) {
        int i=(int)Math.floor(x),j=(int)Math.floor(z);
        double u=smooth(x-i),v=smooth(z-j);
        return (1-v)*((1-u)*point(i,j,seed)+u*point(i+1,j,seed))
                + v*((1-u)*point(i,j+1,seed)+u*point(i+1,j+1,seed));
    }

    static double point(int i,int j,long seed) {
        long h=seed+i*0x9E3779B97F4A7C15L+j*0xD1B54A32D192ED03L;
        h=(h^(h>>>30))*0xBF58476D1CE4E5B9L;
        h=(h^(h>>>27))*0x94D049BB133111EBL;
        return ((h^(h>>>31))>>>11)*0x1.0p-52-1;
    }
    private static double smooth(double t) {
        t=Math.clamp(t,0,1);
        return t*t*(3-2*t);
    }
}
