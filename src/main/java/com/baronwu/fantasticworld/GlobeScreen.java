package com.baronwu.fantasticworld;

import java.util.concurrent.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

final class GlobeScreen extends Screen {
    private final AtlasScreen parent;
    private final AtlasWrap wrap;
    private final int pole, west, span;
    private final boolean live;
    private double lon,lat,dragX,dragY,startLon,startLat;
    private int diameter,cy;
    private boolean dragging,moved,dirty=true;
    private DynamicTexture texture;
    private ResourceLocation id;
    private final CompletableFuture<byte[]> image;

    GlobeScreen(AtlasScreen parent,int pole,AtlasWrap wrap,int x,int z,boolean live,CompletableFuture<byte[]> image) {
        super(Component.literal("地球仪"));
        this.parent=parent;
        this.pole=pole;
        this.wrap=wrap;
        this.live=live;
        this.image=image;
        west=wrap.x().period()==0 ? -2*pole : wrap.x().min();
        span=wrap.x().period()==0 ? 4*pole : wrap.x().period();
        lon=longitude(x);
        lat=-Math.PI*.5*Math.clamp((double)z/pole,-1,1);
    }

    private double longitude(int x) {return ((x-(double)west)/span-.5)*Math.TAU;}
    private void turn(double a,double b) {lon=a;lat=b;dirty=true;}
    private void button(String name,int dx,Runnable run) {
        addRenderableWidget(Button.builder(Component.literal(name),b->run.run()).bounds(width/2+dx,height-24,64,19).build());
    }
    @Override protected void init() {
        diameter=Math.min(width-22,height-81)&~1;
        cy=23+diameter/2;
        button("北极",-134,()->turn(0,Math.PI/2));
        button("主大陆",-66,()->turn(0,0));
        button("南极",2,()->turn(0,-Math.PI/2));
        button("平面地图",70,this::onClose);
        release();
        int side=Math.clamp(diameter*2,192,768);
        texture=new DynamicTexture(side,side,true);
        texture.setFilter(true,false);
        id=minecraft.getTextureManager().register("bfw_globe",texture);
        dirty=true;
    }
    private void release(){
        if(id!=null)minecraft.getTextureManager().release(id);
        id=null;
    }
    @Override public void removed(){release();}
    @Override public void onClose(){minecraft.setScreen(parent);}

    // 逆正射投影。纬度穿过 ±90° 时保留旋转角，另一侧经度自然相差半圈。
    private record Geo(double lon,double lat){}
    private Geo point(double x,double y) {
        double u=(x-width/2)*2/diameter,v=(cy-y)*2/diameter;
        if(u*u+v*v>1)return null;
        double front=Math.sqrt(Math.max(0,1-u*u-v*v));
        double b=Math.asin(Math.clamp(v*Math.cos(lat)+front*Math.sin(lat),-1,1));
        double a=lon+Math.atan2(u,front*Math.cos(lat)-v*Math.sin(lat));
        return new Geo(a,b);
    }
    private int blockX(Geo p){
        if(Math.abs(Math.cos(p.lat))<1e-8)return wrap.x().canonical(0);
        return west+(int)Math.floorMod(Math.round((p.lon/Math.TAU+.5)*span),span);
    }
    private int blockZ(Geo p){return wrap.z().canonical((int)Math.round(-p.lat*pole*2/Math.PI));}

    private static int blend(int a,int b,double t){
        t=Math.clamp(t,0,1);
        int r=(int)((a>>16)*(1-t)+(b>>16)*t);
        int g=(int)(((a>>8)&255)*(1-t)+((b>>8)&255)*t);
        int blue=(int)((a&255)*(1-t)+(b&255)*t);
        return (r<<16)|(g<<8)|blue;
    }
    private void paint(byte[] map) {
        var pixels=texture.getPixels();
        int n=pixels.getWidth();
        double sin=Math.sin(lat),cos=Math.cos(lat);
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            double u=(2*x+1.0)/n-1,v=1-(2*y+1.0)/n;
            double d=1-u*u-v*v;
            if(d<=0){pixels.setPixelRGBA(x,y,0xff24170d);continue;}
            double front=Math.sqrt(d);
            double b=Math.asin(Math.clamp(v*cos+front*sin,-1,1));
            double a=lon+Math.atan2(u,front*cos-v*sin);
            int col=Math.floorMod((int)Math.floor((a/Math.TAU+.5)*GlobeRaster.W),GlobeRaster.W);
            int row=Math.clamp((int)((.5-b/Math.PI)*GlobeRaster.H),0,GlobeRaster.H-1);
            int k=row*GlobeRaster.W+col;
            int h=map[k]&255;
            double polar=Math.abs(b)*2/Math.PI;
            int color;
            if(h<16) {
                color=blend(0x12466c,0x439faa,h/15.);
                color=blend(color,0x87c5d6,(polar-.68)*3);
            } else {
                color=h<48 ? blend(0x508665,0x96a669,(h-16)/32.) :
                        h<86 ? blend(0xb09d6f,0x8c8175,(h-48)/38.) : blend(0x938578,0xe8ece3,(h-86)/94.);
                color=blend(color,0xf0f5f6,(polar-.58)*4.3);
                int nw=map[Math.max(0,k-GlobeRaster.W-(col>0?1:0))]&255;
                color=blend(color,nw>h?0x122934:0xfff5da,Math.min(.24,Math.abs(nw-h)*.003));
            }
            double shade=.74+.27*front-.20*u+.20*v;
            color=shade>1 ? blend(color,0xfff5e1,(shade-1)*.48):blend(color,0x061626,1-shade);
            color=blend(color,0x96deee,Math.pow(1-front,4)*.86);
            pixels.setPixelRGBA(x,y,0xff000000|(Integer.reverseBytes(color)>>>8));
        }
        texture.upload();dirty=false;
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt){
        g.fill(0,0,width,height,0xff0d1724);
        g.drawCenteredString(font,"地球仪  ·  海陆与地势概览",width/2,8,0xffd1e8f4);
        if(image.isCompletedExceptionally())g.drawCenteredString(font,"无法读取概览，请返回平面地图",width/2,cy,-1);
        else if(!image.isDone())g.drawCenteredString(font,"正在绘制海陆…",width/2,cy,-1);
        else {
            if(dirty)paint(image.join());
            int side=texture.getPixels().getWidth();
            g.blit(id,(width-diameter)/2,cy-diameter/2,diameter,diameter,0,0,side,side,side,side);
            if(live && minecraft.player!=null)drawPlayer(g);
        }
        var p=point(mx,my);
        String guide=wrap.z().period()!=0?"南北环绕由外部模组控制": "拖动旋转 · 点击定位到平面地图";
        g.drawCenteredString(font,guide,width/2,height-39,0xffc1d7e3);
        if(p!=null)g.drawCenteredString(font,"X "+blockX(p)+"   Z "+blockZ(p),width/2,height-53,0xffffd48a);
    }
    private void drawPlayer(GuiGraphics g){
        int x=wrap.x().canonical(minecraft.player.getBlockX()),z=wrap.z().canonical(minecraft.player.getBlockZ());
        if(x<west || x>=west+span || Math.abs(z)>pole) return;
        double a=longitude(x)-lon,b=-Math.PI*.5*z/pole;
        double t=Math.cos(b)*Math.cos(a);
        if(t*Math.cos(lat)+Math.sin(b)*Math.sin(lat)<0)return;
        int sx=width/2+(int)Math.round(diameter*.5*Math.cos(b)*Math.sin(a));
        int sy=cy-(int)Math.round(diameter*.5*(Math.sin(b)*Math.cos(lat)-t*Math.sin(lat)));
        g.fill(sx-3,sy-3,sx+4,sy+4,0xff122432);g.fill(sx-2,sy-2,sx+3,sy+3,0xffffb744);
    }
    @Override public boolean mouseClicked(double x,double y,int key){
        if(super.mouseClicked(x,y,key))return true;
        if(key!=0 || point(x,y)==null)return false;
        dragX=x;dragY=y;startLat=lat;startLon=lon;dragging=true;moved=false;return true;
    }
    @Override public boolean mouseDragged(double x,double y,int key,double dx,double dy){
        if(key!=0 || !dragging)return super.mouseDragged(x,y,key,dx,dy);
        if(Math.hypot(x-dragX,y-dragY)>2)moved=true;
        if(moved)turn(startLon-(x-dragX)*Math.PI/diameter*Math.copySign(1,Math.cos(startLat)),startLat+(y-dragY)*Math.PI/diameter);
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int key){
        if(!dragging || key!=0)return super.mouseReleased(x,y,key);
        dragging=false;
        var p=point(x,y);
        if(!moved && p!=null && image.isDone() && !image.isCompletedExceptionally()){
            parent.locate(blockX(p),blockZ(p));
            onClose();
        }
        return true;
    }
}
