package com.baronwu.fantasticworld;

import java.util.concurrent.CompletableFuture;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * alpha.49 只采样待应用的海陆边界。不会改变当前世界或请求区块。
 * 纬度余弦用于球面面积统计。绘图在后台完成，纹理只在客户端主线程创建。
 */
final class EarthPreview extends Screen {
    private static final int W=768,H=W/2;
    private final Screen parent;
    private final int pole;
    private final CompletableFuture<Chart> chart;
    private DynamicTexture texture;
    private ResourceLocation id;
    private int left,top,w,h;
    // alpha.52 使用与主地球仪相同的投影，复用一张待应用的经纬采样图。
    private GlobeView view;
    private boolean flat,dirty=true,dragging;
    private record Chart(int[] pixels,double percent) {}

    EarthPreview(Screen parent,long seed,Geography geo,TerrainOptions.Band ocean) {
        super(Component.literal("海陆预览"));
        this.parent=parent;
        pole=geo.pole();
        view=GlobeView.center(pole,-2*pole,4*pole,0,0);
        chart=CompletableFuture.supplyAsync(()->sample(seed,geo,ocean),net.minecraft.Util.backgroundExecutor());
    }

    private static Chart sample(long seed,Geography geo,TerrainOptions.Band ocean) {
        var layout=new EarthLayout(seed,geo,ocean.weight(),ocean.size());
        int[] pixels=new int[W*H];
        double area=0,total=0;
        for(int j=0;j<H;j++) {
            double lat=(j+.5)*2/H-1;
            double weight=Math.cos(lat*Math.PI/2);
            for(int i=0;i<W;i++) {
                int x=(int)(((i+.5)*4/W-2)*geo.pole());
                double d=layout.margin(x,(int)(lat*geo.pole()));
                total+=weight;
                if(d>=0) area+=weight;
                int rgb=d>=0 ? 0x95bb82 : d>-.02 ? 0x438996 : d>-.052 ? 0x225469 : 0x112d47;
                pixels[j*W+i]=rgb;
            }
        }
        return new Chart(pixels,100*area/total);
    }

    @Override protected void init() {
        release();
        dirty=true; dragging=false;
        h=Math.min((width-16)/(flat?2:1),height-77);
        w=flat?2*h:h;
        left=(width-w)/2;
        top=(height-h-24)/2;
        addRenderableWidget(Button.builder(Component.literal(flat?"地球仪":"平面图"),b->{
            flat=!flat;rebuildWidgets();
        }).bounds(width/2-102,height-25,98,19).build());
        addRenderableWidget(Button.builder(Component.literal("返回调整"),b->onClose())
                .bounds(width/2+4,height-25,98,19).build());
    }
    private double u(double x){return 2*(x-left)/w-1;}
    private double v(double y){return 1-2*(y-top)/h;}
    private void paint(Chart map,int n) {
        var image=texture.getPixels();
        for(int y=0;y<n;y++) for(int x=0;x<(flat?W:n);x++) {
            int color;
            if(flat)color=map.pixels[y*W+x];
            else {
                double a=(2*x+1.)/n-1,b=1-(2*y+1.)/n;
                var geo=view.point(a,b);
                if(geo==null)color=0x101f2a;
                else {
                    int i=Math.floorMod((int)Math.floor((geo.lon()/Math.TAU+.5)*W),W);
                    int j=Math.clamp((int)((.5-geo.lat()/Math.PI)*H),0,H-1);
                    color=GlobeTile.light(map.pixels[j*W+i],a/view.zoom(),b/view.zoom(),true);
                }
            }
            image.setPixelRGBA(x,y,0xff000000|(Integer.reverseBytes(color)>>>8));
        }
        texture.upload();dirty=false;
    }
    @Override public boolean mouseClicked(double x,double y,int key) {
        if(super.mouseClicked(x,y,key))return true;
        return dragging=key==0 && !flat && view.point(u(x),v(y))!=null;
    }
    @Override public boolean mouseDragged(double x,double y,int key,double dx,double dy) {
        if(!dragging || key!=0)return super.mouseDragged(x,y,key,dx,dy);
        view=view.move(view.lon()-2*dx/(w*view.zoom()),view.lat()+2*dy/(h*view.zoom()),view.zoom());
        dirty=true;return true;
    }
    @Override public boolean mouseReleased(double x,double y,int key) {
        dragging=false;return super.mouseReleased(x,y,key);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(flat || view.point(u(x),v(y))==null)return false;
        double goal=Math.clamp(view.zoom()*Math.pow(1.5,dy),1,4);
        view=view.focus(u(x),v(y),goal/view.zoom());dirty=true;return true;
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0,0,width,height,0xff101f2a);
        if(!chart.isDone() || chart.isCompletedExceptionally()) {
            g.drawCenteredString(font,chart.isDone()?"海陆预览失败":"正在采样海岸线…",width/2,height/2,-1);
            return;
        }
        var map=chart.join();
        int n=flat?H:Math.clamp(h*2,256,480);
        if(texture==null) {
            texture=new DynamicTexture(flat?W:n,n,true);
            texture.setFilter(true,false);
            id=minecraft.getTextureManager().register("bfw_coasts",texture);
        }
        if(dirty)paint(map,n);
        g.blit(id,left,top,w,h,0f,0f,flat?W:n,n,flat?W:n,n);
        g.drawCenteredString(font,String.format(Locale.ROOT,"球面估算   陆地 %.1f%%   海洋 %.1f%%",map.percent,100-map.percent),
                width/2,top-17,0xffd6e5ec);
        String info="绿色为陆地，蓝色为海洋  ·  参数尚未应用";
        if(!flat) {
            var geo=view.point(u(mx),v(my));
            info="拖动旋转  ·  滚轮缩放  ·  参数尚未应用";
            if(geo!=null) {
                var hit=view.block(geo);
                info="X "+hit.x()+"   Z "+hit.z()+"   ·   拖动旋转";
            }
        } else if(mx>=left && mx<left+w && my>=top && my<top+h) {
            int x=(int)((mx-left+.5)*4*pole/w-2*pole);
            int z=(int)((my-top+.5)*2*pole/h-pole);
            info="X "+x+"   Z "+z+"   ·   海岸附近以实际地形为准";
        }
        g.drawCenteredString(font,info,width/2,top+h+6,0xffaac9cf);
    }
    @Override public void removed() {release();}
    private void release() {
        if(id!=null) minecraft.getTextureManager().release(id);
        id=null; texture=null;
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
