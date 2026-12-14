package com.baronwu.fantasticworld;

import java.util.concurrent.CancellationException;
import net.minecraft.world.level.levelgen.*;

/**
 * alpha.52 在静止视野内重新采样。概览取大陆度和抬升，近景用初始密度估高。
 * 只返回颜色，不传种子。精确地表与出生资格由独立的 AtlasSurface 查询决定。
 */
final class GlobeTile {
    // 远端一帧小于原本概览包的字节上限，坐标以微弧度传递。
    static final int REMOTE=144;
    static int[] query(GlobeView view, AtlasRelief.Layer layer) {
        return new int[]{(int)Math.round(Math.IEEEremainder(view.lon(),Math.TAU)*1e6),
                (int)Math.round(view.lat()*1e6),(int)Math.round(view.zoom()*1024),layer.ordinal()};
    }
    static boolean valid(int[] q) {
        return q.length==4 && Math.abs((long)q[0])<=3141593 && Math.abs((long)q[1])<=1570797
                && q[2]>=1024 && q[2]<=GlobeView.MAX_ZOOM*1024 && q[3]>=0 && q[3]<AtlasRelief.Layer.values().length;
    }
    static byte[] remote(WorldAtlasSource source,int[] q) {
        int pole=source.pole();
        var axis=source.wrap().x();
        var view=new GlobeView(pole,axis.period()>0?axis.min():-2*pole,axis.period()>0?axis.period():4*pole,
                q[0]/1e6,q[1]/1e6,q[2]/1024.);
        return render(view,AtlasRelief.Layer.values()[q[3]],REMOTE,source.state(),source.biomes(),
                source.bounds().getMinBuildHeight(),source.bounds().getHeight(),source.generator().getSeaLevel());
    }

    static byte[] render(GlobeView view,AtlasRelief.Layer layer,int n,RandomState state,
                         AtlasBiomes biomes,int bottom,int depth,int sea) {
        byte[] result=new byte[n*n*3];
        int[] above=new int[n];
        int scale=Math.max(1,(int)(view.span()/Math.PI/n/view.zoom()));
        var climate=state.sampler();
        DensityFunction f=state.router().initialDensityWithoutJaggedness();
        while(f instanceof DensityFunctions.HolderHolder h) f=h.function().value();
        var lift=f instanceof ColumnLift col?col.lift():DensityFunctions.zero();
        // 进入局部视野后，用与出生地图一致的噪声路由推算地表高度。
        AtlasRelief relief=scale<=12?new AtlasRelief(state,bottom,depth,sea):null;
        var settings = AtlasSettings.active;
        boolean tall = relief == null && settings.planet()!=null && settings.geography().smoothMountains()
                && settings.geography().tallPeaks() && f instanceof ColumnLift col && col.mountainDepth().isPresent();
        for(int j=0;j<n;j++) {
            if(Thread.currentThread().isInterrupted())throw new CancellationException();
            int left=sea;
            for(int i=0;i<n;i++) {
                var p=view.point((2*i+1.)/n-1,1-(2*j+1.)/n);
                if(p==null) { above[i]=sea; continue; }
                var pos=view.block(p);
                int x=pos.x(),z=pos.z();
                var at=new DensityFunction.SinglePointContext(x,0,z);
                double c=climate.continentalness().compute(at);
                int h=relief!=null?relief.height(x,z):c<-.19?sea-1-(int)((-.19-c)*74)
                        :sea+Math.clamp((int)(24*(c+.19)+lift.compute(at)),0,depth-1);
                if(tall) {
                    var zones=settings.planet().zones();
                    double table=0;
                    if(settings.geography().alpine() && zones!=null && h>94) {
                        var zone=zones.zone(x,z);
                        table=zone.plateau()*(1-zone.fjord());
                    }
                    h=(int)Math.round(settings.geography().alpine()
                            ? PeakHeight.balanced(h,table) : PeakHeight.shape(h));
                }
                int y=Math.max(h+1,sea);
                int rgb;
                if(layer==AtlasRelief.Layer.TERRAIN) {
                    rgb=terrain(h-sea,Math.abs(p.lat())*2/Math.PI);
                    if(h>=sea && i>0 && j>0) {
                        double slope=(left*.6+above[i]*.4-h)/Math.max(36,scale*.7);
                        rgb=tone(rgb,1+.23*Math.tanh(slope));
                    }
                } else {
                    double temp=climate.temperature().compute(new DensityFunction.SinglePointContext(x,y,z));
                    var biome=layer==AtlasRelief.Layer.BIOMES && h>=sea?biomes.sample(x,y,z):null;
                    rgb=AtlasRelief.color(sea,x,z,h,h,h,scale,layer,biome,h,y,h<sea,temp)&0xffffff;
                }
                // 独立服务端没有客户端草色纹理，空色表会返回纯黑。按纬度补色。
                if(layer==AtlasRelief.Layer.BIOMES && rgb==0)
                    rgb=blend(0x739f65,0xc4d6c3,Math.abs(p.lat())*.63);
                left=above[i]=h;
                int k=3*(j*n+i);
                result[k]=(byte)(rgb>>16);result[k+1]=(byte)(rgb>>8);result[k+2]=(byte)rgb;
            }
        }
        return result;
    }

    static int terrain(int height,double polar) {
        if(height<0) {
            int ocean=blend(0x103457,0x257799,(height+50)/43.);
            return blend(blend(ocean,0x5ac5bf,(height+10)/10.),0x8acbdc,(polar-.77)*4);
        }
        int land=height<90?blend(0x397e59,0x93ac63,height/90.):
                height<225?blend(0x93ac63,0xb19466,(height-90)/135.):
                height<380?blend(0xb19466,0x807e78,(height-225)/155.):blend(0x807e78,0xf8f8f5,(height-380)/260.);
        return blend(land,0xe1f1f5,(polar-.61)*4.6);
    }
    static int blend(int a,int b,double t) {
        t=Math.clamp(t,0,1);
        return (int)((a>>16)*(1-t)+(b>>16)*t)<<16 |
                (int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t)<<8 | (int)((a&255)*(1-t)+(b&255)*t);
    }
    private static int tone(int rgb,double shade) {
        return shade>1?blend(rgb,0xfff4d5,(shade-1)*.6):blend(rgb,0x05172a,1-shade);
    }

    // 灯光与球缘大气只作用于地势图。温度和群系图保持图例颜色不变。
    static int light(int rgb,double u,double v,boolean terrain) {
        if(!terrain)return rgb;
        double front=Math.sqrt(Math.max(0,1-u*u-v*v));
        double shade=.69+.35*front-.23*u+.19*v;
        double limb=1-front;
        return blend(tone(rgb,shade),0x99e6ff,limb*limb*limb*.85);
    }
    private GlobeTile() {}
}
