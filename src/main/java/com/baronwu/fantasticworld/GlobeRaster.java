package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.*;
import java.util.concurrent.CancellationException;

final class GlobeRaster {
    static final int W=384, H=W/2, LENGTH=W*H;
    static final byte[] EMPTY=new byte[0];

    // 概览与中景统一采样实际海拔的近似值。近景另用密度零点补充局部细节。
    static final class Heights {
        private final int sea, depth;
        private final DensityFunction lift, coast;
        private final AtlasSettings settings=AtlasSettings.active;
        private final boolean tall;

        Heights(RandomState state,int sea,int depth) {
            this.sea=sea;
            this.depth=depth;
            DensityFunction f=state.router().initialDensityWithoutJaggedness();
            while (f instanceof DensityFunctions.HolderHolder h) f=h.function().value();
            lift=f instanceof ColumnLift column ? column.lift() : DensityFunctions.zero();
            coast=state.sampler().continentalness();
            tall=settings.planet()!=null && settings.geography().smoothMountains()
                    && settings.geography().tallPeaks() && f instanceof ColumnLift col && col.mountainDepth().isPresent();
        }

        int height(int x,int z) {
            var at=new DensityFunction.SinglePointContext(x,0,z);
            double c=coast.compute(at);
            if(c<-.19) {
                double ocean=tall?TerrainScale.ocean(settings.planet(),x,z):1;
                double d=(-.19-c)*74;
                return sea-1-(int)(d*ocean/(1+(ocean-1)*d/127));
            }
            double base=sea+24*(c+.19);
            double h=base+lift.compute(at);
            if(tall) {
                var zones=settings.planet().zones();
                double table=0;
                if(settings.geography().alpine() && zones!=null && h>94) {
                    var zone=zones.zone(x,z);
                    table=zone.plateau()*(1-zone.fjord());
                    if(zones.edge()!=null) h+=(88-base)*PeakHeight.fade(table,0,.17)
                            *(1-PeakHeight.fade(zone.range(),0,.28))*PeakHeight.fade(h,94,200);
                }
                h=settings.geography().alpine()?PeakHeight.balanced(h,table):PeakHeight.shape(h);
                h=TerrainScale.surface(settings.terrain(),h,table,TerrainScale.lowland(settings.planet(),x,z));
                if(zones!=null && zones.asymmetric()) {
                    var valley=Ravine.at(zones.routes(),x,z);
                    if(valley!=null)h-=valley.cut()*Math.max(0,h-valley.bed());
                    var site=HangingValleys.at(settings.planet().valleys(),x,z);
                    var cliff=site==null?null:CliffProfile.at(site,x,z);
                    if(cliff!=null) {
                        // 维护提示：地球仪也要套用局部山谷剖面，仅取大陆基础高度会漏掉出山谷地。
                        h=cliff.top(h);
                        if(site.divided() && cliff.waterBasin())h=Math.max(h,cliff.waterline());
                    }
                }
            }
            return (int)Math.round(Math.clamp(h,sea,sea+depth-1));
        }
    }

    // 每点仍占一个字节，陆地可编码到海面以上 1434 格。
    static byte pack(int h) {
        return (byte)(h<0?Math.clamp(16+Math.floorDiv(h,4),0,15):16+Math.clamp((h+3)/6,0,239));
    }
    static int unpack(int value) {return (value-16)*(value<16?4:6);}

    static byte[] sample(RandomState state,int pole,AtlasWrap wrap,int sea,int depth) {
        var heights=new Heights(state,sea,depth);
        byte[] raster=new byte[LENGTH];
        for(int j=0;j<H;j++) {
            if(Thread.currentThread().isInterrupted()) throw new CancellationException();
            int z=wrap.z().canonical((int)Math.round(((j+.5)/H-.5)*2*pole));
            for(int i=0;i<W;i++) {
                int x=wrap.x().period()==0 ? (int)Math.round(((i+.5)/W-.5)*4*pole)
                        : wrap.x().min()+(int)((i+.5)/W*wrap.x().period());
                raster[j*W+i]=pack(heights.height(x,z)-sea);
            }
        }
        return raster;
    }
    private GlobeRaster() {}
}
