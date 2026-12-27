package com.baronwu.fantasticworld;

import java.util.SplittableRandom;

/**
 * alpha.52 在视窗内对照正投影与反投影。覆盖东西接缝、两极、高倍选点和滚轮锚点。
 * 不需要窗口或客户端纹理。
 */
public final class GlobeViewCheck {
    public static void main(String[] args) {
        // alpha.103 地球仪的首帧与精图都要区分高原、冰冠和低地。概览量化精度为六格。
        for(int h:new int[]{-44,32,517,728,1265}) {
            int decoded=GlobeRaster.unpack(GlobeRaster.pack(h)&255);
            if(Math.abs(decoded-h)>3)throw new AssertionError("globe elevation "+decoded);
            int rgb=GlobeTile.terrain(decoded,.18);
            if(h==728 && (rgb&255)<160 || h==517 && (rgb>>16)<180 || h==32 && (rgb>>16)>126)
                throw new AssertionError("globe palette "+h);
        }
        var random=new SplittableRandom(52190);
        int checked=0,anchors=0;
        for(int pole:new int[]{16000,64000,256000,1000000}) {
            var base=GlobeView.center(pole,-2*pole,4*pole,0,0);
            for(int x:new int[]{-2*pole,-2*pole+1,2*pole-1,0}) {
                for(int z:new int[]{-pole,-pole+1,pole-1,pole,0}) {
                    var view=GlobeView.center(pole,-2*pole,4*pole,x,z);
                    var hit=view.block(view.point(0,0));
                    if(hit.x()!=x || hit.z()!=z)throw new AssertionError(hit+" != "+x+","+z);
                }
            }
            if(base.project(2*pole-1,0)!=null || base.point(1,1)!=null)throw new AssertionError("backside");
            for(int i=0;i<10000;i++) {
                double zoom=Math.pow(2,random.nextDouble(0,12));
                var view=base.move(random.nextDouble(-Math.PI,Math.PI),random.nextDouble(-1.57,1.57),zoom);
                double u=random.nextDouble(-.99,.99),v=random.nextDouble(-.99,.99);
                var geo=view.point(u,v);
                if(geo==null)continue;
                var pixel=view.project(geo);
                if(pixel==null || Math.hypot(pixel.x()-u,pixel.y()-v)>1e-6)throw new AssertionError("projection "+view);
                checked++;
                if(Math.abs(view.lat())<1.18 && Math.abs(geo.lat())<1.25){
                    var next=view.focus(u,v,1.5);
                    if(!view.block(geo).equals(next.block(next.point(u,v)))) throw new AssertionError("zoom anchor "+view);
                    anchors++;
                }
            }
        }
        System.out.println("projection="+checked+" zoom="+anchors);
    }
}
