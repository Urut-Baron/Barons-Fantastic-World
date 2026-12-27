package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.*;
import java.util.concurrent.CancellationException;

/**
 * alpha.103 控制地球仪首帧和中景的海拔。先读本世界的密度包装与地貌配置，再单独判断水深。
 * GlobeTile 复用 Heights，精确选点仍走 AtlasSurface。
 */
final class GlobeRaster {
    static final int W=384, H=W/2, LENGTH=W*H;
    static final byte[] EMPTY=new byte[0];

    // alpha.103 风蚀层和缓存层包在抬升之外。只解开已知的单输入包装，不能在任选的密度分支里找峰值。
    static ColumnLift column(DensityFunction f) {
        while(true) {
            if(f instanceof DensityFunctions.HolderHolder holder)f=holder.function().value();
            else if(f instanceof AeolianCarve carve)f=carve.argument();
            else if(f instanceof DensityFunctions.MarkerOrMarked marker)f=marker.wrapped();
            else return f instanceof ColumnLift c?c:null;
        }
    }

    // 概览与中景统一采样实际海拔的近似值。近景另用密度零点补充局部细节。
    static final class Heights {
        private final int sea, depth;
        private final DensityFunction lift, coast;
        private final AtlasSettings settings=AtlasSettings.active;
        private final boolean tall;

        Heights(RandomState state,int sea,int depth) {
            this.sea=sea;
            this.depth=depth;
            var column=column(state.router().initialDensityWithoutJaggedness());
            lift=column!=null ? column.lift() : DensityFunctions.zero();
            coast=state.sampler().continentalness();
            tall=settings.planet()!=null && settings.geography().smoothMountains()
                    && settings.geography().tallPeaks() && column!=null && column.mountainDepth().isPresent();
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
                    // 保留河床到着色阶段，提前抬到水面会让中景的湖泊与河道消失。
                    if(cliff!=null)h=cliff.top(h);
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
                int bed=heights.height(x,z);
                int surface=CliffProfile.waterTop(x,z,bed);
                raster[j*W+i]=pack(surface>bed?bed-surface:bed-sea);
            }
        }
        return raster;
    }
    private GlobeRaster() {}
}
