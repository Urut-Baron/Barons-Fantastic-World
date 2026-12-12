package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.*;
import java.util.concurrent.CancellationException;

final class GlobeRaster {
    static final int W=384, H=W/2, LENGTH=W*H;
    static final byte[] EMPTY=new byte[0];

    // 只采样海陆边界与抬升量。旋转全程复用这张图，不请求区块或向客户端发送种子。
    static byte[] sample(RandomState state,int pole,AtlasWrap wrap) {
        DensityFunction f=state.router().initialDensityWithoutJaggedness();
        while (f instanceof DensityFunctions.HolderHolder h) f=h.function().value();
        var lift=f instanceof ColumnLift column ? column.lift() : DensityFunctions.zero();
        var coast=state.sampler().continentalness();
        byte[] raster=new byte[LENGTH];
        for(int j=0;j<H;j++) {
            if(Thread.currentThread().isInterrupted()) throw new CancellationException();
            int z=wrap.z().canonical((int)Math.round(((j+.5)/H-.5)*2*pole));
            for(int i=0;i<W;i++) {
                int x=wrap.x().period()==0 ? (int)Math.round(((i+.5)/W-.5)*4*pole)
                        : wrap.x().min()+(int)((i+.5)/W*wrap.x().period());
                var p=new DensityFunction.SinglePointContext(x,0,z);
                double c=coast.compute(p);
                int value=c<-.19 ? Math.clamp((int)((c+.86)*22),0,15)
                        : 16+Math.clamp((int)(lift.compute(p)/3.8),0,239);
                raster[j*W+i]=(byte)value;
            }
        }
        return raster;
    }
    private GlobeRaster() {}
}
