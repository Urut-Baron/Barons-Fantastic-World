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
        var heights=new GlobeRaster.Heights(state,sea,depth);
        AtlasRelief relief=scale<=12?new AtlasRelief(state,bottom,depth,sea):null;
        for(int j=0;j<n;j++) {
            if(Thread.currentThread().isInterrupted())throw new CancellationException();
            int left=sea;
            for(int i=0;i<n;i++) {
                var p=view.point((2*i+1.)/n-1,1-(2*j+1.)/n);
                if(p==null) { above[i]=sea; continue; }
                var pos=view.block(p);
                int x=pos.x(),z=pos.z();
                int h=relief!=null?relief.height(x,z):heights.height(x,z);
                int bed=h;
                // 维护提示：和 AtlasSurface 同步水面高度，避免同一处湖泊在两种地图上显示不同海拔。
                h=CliffProfile.waterTop(x,z,h);
                int y=Math.max(h+1,sea);
                int rgb;
                if(layer==AtlasRelief.Layer.TERRAIN) {
                    rgb=terrain(h>bed?bed-h:h-sea,Math.abs(p.lat())*2/Math.PI);
                    if(h==bed && h>=sea && i>0 && j>0) {
                        double slope=(left*.6+above[i]*.4-h)/Math.max(36,scale*.7);
                        rgb=tone(rgb,1+.23*Math.tanh(slope));
                    }
                    // alpha.105 中远景给真实谷底加地势阴影。选点海拔、水深与群系不借用邻像素。
                    if(h==bed && h>=sea && scale>12)
                        rgb=blend(rgb,0x366d61,passShade(AtlasSettings.active.planet(),x,z,scale));
                } else {
                    double temp=climate.temperature().compute(new DensityFunction.SinglePointContext(x,y,z));
                    var biome=layer==AtlasRelief.Layer.BIOMES && h>=sea?biomes.sample(x,y,z):null;
                    rgb=AtlasRelief.color(sea,x,z,h,h,h,scale,layer,biome,bed,y,h<sea||h>bed,temp)&0xffffff;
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

    // alpha.105 在正射投影中估算谷横截面宽度，不让高纬、扇面展开和整像素取整吃掉细谷。
    static double passShade(Planet planet,int x,int z,int scale) {
        if(planet==null || !planet.options().valley().passes())return 0;
        var site=HangingValleys.at(planet.valleys(),x,z);
        if(site==null || !site.divided())return 0;
        var r=site.divide();
        double a=site.along(x,z)/r.scale();
        if(a< -560 || a>3180)return 0;
        double delta=Math.abs(site.across(x,z)-r.axis(site,a*r.scale(),0));
        // 东西向在高纬压缩；屏幕上一格像素可覆盖更多经度。上限限制在谷肩内，
        // 不能把小陆块整面山壁染成水道。缩放到实测地表时完全退去。
        double k=r.scale();
        if(delta>=365*k)return 0;
        double east=Math.cos(Math.PI*.5*z/planet.pole());
        double projected=Math.hypot(site.dz()*east,site.dx())*r.fan().acrossDistance(a*k,1);
        double radius=Math.min(365*k,Math.max(54*k,scale*1.48/Math.max(.35,projected)));
        return .64*PeakHeight.fade(a,-560,-185)*(1-PeakHeight.fade(a,2770,3180))
                *(1-PeakHeight.fade(delta,0,radius))*PeakHeight.fade(scale,12,48);
    }

    static int terrain(int height,double polar) {
        if(height<0) {
            int ocean=blend(0x103457,0x257799,(height+50)/43.);
            return blend(blend(ocean,0x5ac5bf,(height+10)/10.),0x8acbdc,(polar-.77)*4);
        }
        // alpha.103 按相对海拔区分低地、台面、岩脊和雪峰。Y≈790 的冰冠已在灰白带内。
        int land=height<100?blend(0x377c59,0x83a860,height/100.):
                height<345?blend(0x83a860,0xb6ac6f,(height-100)/245.):
                height<535?blend(0xb6ac6f,0xcdaf80,(height-345)/190.):
                height<640?blend(0xcdaf80,0x877e77,(height-535)/105.):
                height<810?blend(0x877e77,0xd3dce1,(height-640)/170.):
                blend(0xd3dce1,0xf8fafc,(height-810)/320.);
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
