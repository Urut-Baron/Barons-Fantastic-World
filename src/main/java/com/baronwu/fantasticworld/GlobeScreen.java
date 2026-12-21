package com.baronwu.fantasticworld;

import java.util.Locale;
import java.util.concurrent.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * alpha.52 出生地图与世界地图的球面入口。拖动时即时投影，停下后只细化可见区域。
 * 点选查询和制图独立排队。切换目标后忽略旧查询，禁止在等待地表时使用上次的出生点。
 */
final class GlobeScreen extends Screen {
    private final AtlasScreen parent;
    private final AtlasWrap wrap;
    private final boolean live;
    private final CompletableFuture<byte[]> image;
    private GlobeView view,startView,previous;
    private byte[] previousMap;
    private int previousSide;
    private AtlasRelief.Layer layer=AtlasRelief.Layer.TERRAIN;
    private int size,cx,cy;
    private boolean dragging,moved,dirty=true,coarse,refined,failed;
    private double dragX,dragY;
    private long idle,hoverAfter;
    private DynamicTexture texture;
    private ResourceLocation id;
    private ExecutorService painter,reader;
    private Future<byte[]> tile;
    private Future<AtlasSurface> lookup;
    private GlobeView.Block chosen,cursor,reading;
    private AtlasSurface sample;
    private Button confirm,plus,minus,rift;
    private boolean queryFailed;

    GlobeScreen(AtlasScreen parent,int pole,AtlasWrap wrap,int x,int z,boolean live,
                CompletableFuture<byte[]> image,GlobeView resume) {
        super(Component.literal("地球仪"));
        this.parent=parent; this.wrap=wrap; this.live=live; this.image=image;
        int west=wrap.x().period()==0?-2*pole:wrap.x().min();
        int span=wrap.x().period()==0?4*pole:wrap.x().period();
        view=GlobeView.center(pole,west,span,wrap.x().canonical(x),z);
        if(resume!=null)view=view.move(resume.lon(),resume.lat(),resume.zoom());
    }
    private static ExecutorService worker(String name) {
        return Executors.newSingleThreadExecutor(task->{
            var thread=new Thread(task,name); thread.setDaemon(true); return thread;
        });
    }
    private Button button(String label,int x,int y,int w,Runnable run) {
        return addRenderableWidget(Button.builder(Component.literal(label),b->run.run()).bounds(x,y,w,18).build());
    }
    private String mode() {
        return switch(layer) { case TERRAIN->"地形"; case TEMPERATURE->"温度"; case BIOMES->"群系"; };
    }
    @Override protected void init() {
        release();
        painter=worker("BFW globe tiles"); reader=worker("BFW globe probe");
        size=Math.min(width-130,height-84)&~1;
        cx=width/2;cy=23+size/2;
        int left=cx-size/2-62,right=cx+size/2+9;
        button("北极",left,cy-32,53,()->turn(view.move(0,Math.PI/2,1)));
        button("赤道",left,cy-9,53,()->turn(view.move(0,0,1)));
        button("南极",left,cy+14,53,()->turn(view.move(0,-Math.PI/2,1)));
        plus=button("＋",right,cy-32,53,()->zoom(0,0,2));
        minus=button("−",right,cy-9,53,()->zoom(0,0,.5));
        button("全球",right,cy+14,53,()->turn(view.move(view.lon(),view.lat(),1)));
        int y=height-24;
        button("图层 · "+mode(),cx-154,y,65,()->{
            previous=null; previousMap=null;
            layer=AtlasRelief.Layer.values()[(layer.ordinal()+1)%AtlasRelief.Layer.values().length];
            rebuildWidgets();
        });
        button("平面图",cx-86,y,52,()->{
            var p=chosen!=null?chosen:view.block(view.point(0,0));
            parent.locate(p.x(),p.z()); minecraft.setScreen(parent);
        });
        if(live) {
            button("我的位置",cx-31,y,62,()->center(minecraft.player.getBlockX(),minecraft.player.getBlockZ()));
            rift=button("冰川裂谷",cx+34,y,64,()->center(parent.riftX(),parent.riftZ()));
            rift.active=parent.riftX()!=AtlasProtocol.NO_RIFT;
            confirm=button("传送",right,cy+40,53,()->{
                if(chosen!=null && chosen.equals(reading) && parent.dry(sample))
                    parent.jump(this,chosen.x(),chosen.z());
            });
            parent.updateJump(confirm,false);
            button("返回",cx+101,y,53,this::onClose);
        } else {
            // 维护提示：地球仪和地图共用设置入口，返回时应保留当前观察方向，便于比较同一片地形。
            button("地形设置",cx-31,y,57,()->parent.editGlobe(view));
            button("随机出生",cx+29,y,54,()->parent.chooseSpawn(null));
            confirm=button("选这里出生",cx+86,y,68,()->{
                if(chosen!=null && chosen.equals(reading) && parent.dry(sample))parent.chooseSpawn(chosen);
            });
            confirm.active=false;
        }
        int side=Math.clamp(size*2,288,512);
        texture=new DynamicTexture(side,side,true);
        texture.setFilter(true,false);
        id=minecraft.getTextureManager().register("bfw_globe",texture);
        previous=null; previousMap=null; coarse=false; dragging=false;
        turn(view);
        read(chosen);
    }
    private void release() {
        if(painter!=null)painter.shutdownNow();
        if(reader!=null)reader.shutdownNow();
        if(id!=null)minecraft.getTextureManager().release(id);
        id=null; texture=null; tile=null; lookup=null;
    }
    @Override public void removed(){release();}
    @Override public void onClose(){parent.onClose();}

    private void center(int x,int z) {
        chosen=null; read(null);
        var c=GlobeView.center(view.pole(),view.west(),view.span(),wrap.x().canonical(x),z);
        turn(c.move(c.lon(),c.lat(),Math.max(4,view.zoom())));
    }
    private void turn(GlobeView next) {
        view=next;
        if(tile!=null)tile.cancel(true);
        tile=null; dirty=true; refined=false; failed=false;
        idle=System.nanoTime()+180_000_000L;
        plus.active=view.zoom()<GlobeView.MAX_ZOOM; minus.active=view.zoom()>1;
        cursor=null;
        if(chosen==null)read(null);
    }
    private void zoom(double u,double v,double factor) { turn(view.focus(u,v,factor)); }
    private double u(double x){return (x-cx)*2/size;}
    private double v(double y){return (cy-y)*2/size;}
    private GlobeView.Block at(double x,double y) {
        var p=view.point(u(x),v(y));
        return p==null?null:view.block(p);
    }
    private void read(GlobeView.Block point) {
        if(lookup!=null)lookup.cancel(true);
        reading=point; sample=null; queryFailed=false;
        if(live)parent.updateJump(confirm,false);
        else confirm.active=false;
        lookup=point==null?null:reader.submit(()->parent.inspect(point.x(),point.z()));
    }

    @Override public void tick() {
        if(!parent.globeConnected()){minecraft.setScreen(null);return;}
        if(lookup!=null && lookup.isDone()) {
            try {
                sample=lookup.get();
                boolean valid=chosen!=null && chosen.equals(reading) && parent.dry(sample);
                if(live)parent.updateJump(confirm,valid);
                else confirm.active=valid;
            } catch(Exception ex){queryFailed=true;}
            lookup=null;
        }
        if(!dragging && chosen==null && cursor!=null && !cursor.equals(reading) && System.nanoTime()>hoverAfter)
            read(cursor);
        if(!dragging && !refined && !failed && tile==null && System.nanoTime()>idle) {
            var camera=view; var mode=layer;
            int side=detailSize();
            tile=painter.submit(()->parent.tile(camera,mode,side));
        }
        if(tile!=null && tile.isDone()) {
            try {
                var pixels=tile.get();
                paint(null,pixels);
                previous=view; previousMap=pixels; previousSide=detailSize();
                refined=true; dirty=false;
            }
            catch(Exception ex) {
                failed=true;
                com.mojang.logging.LogUtils.getLogger().warn("Globe detail unavailable",ex);
            }
            tile=null;
        }
    }
    private int detailSize() {
        if(parent.remoteGlobe())return GlobeTile.REMOTE;
        // 高倍视野使用开销更高的高度估算，限制每次刷新列数。
        return view.zoom()>=32?144:layer==AtlasRelief.Layer.TERRAIN?320:192;
    }
    private void paint(byte[] map,byte[] detail) {
        var pixels=texture.getPixels();
        int n=pixels.getWidth(),side=detailSize();
        for(int y=0;y<n;y++)for(int x=0;x<n;x++){
            double a=(2*x+1.)/n-1,b=1-(2*y+1.)/n;
            double u=a/view.zoom(),v=b/view.zoom(),d=u*u+v*v;
            if(d>=1){ pixels.setPixelRGBA(x,y,0);continue; }
            int rgb=0;
            if(detail!=null) {
                int k=3*((int)((y+.5)*side/n)*side+(int)((x+.5)*side/n));
                rgb=((detail[k]&255)<<16)|((detail[k+1]&255)<<8)|(detail[k+2]&255);
            }
            boolean reuse=false;
            // 近景拖动和滚轮缩放时重投影上一次视野，只对新露出的区域回退到全球图。
            if(detail==null && previous!=null && view.zoom()>=3) {
                var geo=view.point(a,b);
                if(geo!=null) {
                    var old=previous.project(geo);
                    if(old!=null) {
                        int i=Math.clamp((int)((1+old.x())*.5*previousSide),0,previousSide-1);
                        int j=Math.clamp((int)((1-old.y())*.5*previousSide),0,previousSide-1);
                        int k=(j*previousSide+i)*3;
                        rgb=((previousMap[k]&255)<<16)|((previousMap[k+1]&255)<<8)|(previousMap[k+2]&255);
                        reuse=rgb!=0;
                    }
                }
            }
            if(rgb==0) {
                var p=view.point(a,b);
                if(p==null){pixels.setPixelRGBA(x,y,0);continue;}
                int col=Math.floorMod((int)Math.floor((p.lon()/Math.TAU+.5)*GlobeRaster.W),GlobeRaster.W);
                int row=Math.clamp((int)((.5-p.lat()/Math.PI)*GlobeRaster.H),0,GlobeRaster.H-1);
                int h=map==null?0:map[row*GlobeRaster.W+col]&255;
                rgb=GlobeTile.terrain(GlobeRaster.unpack(h),Math.abs(p.lat())*2/Math.PI);
            }
            rgb=GlobeTile.light(rgb,u,v,detail==null && !reuse || layer==AtlasRelief.Layer.TERRAIN);
            pixels.setPixelRGBA(x,y,0xff000000|(Integer.reverseBytes(rgb)>>>8));
        }
        texture.upload();
        coarse=true;
    }
    private void marker(GuiGraphics g,int x,int z,int color) {
        var p=view.project(x,z); if(p==null)return;
        int sx=cx+(int)Math.round(p.x()*size/2),sy=cy-(int)Math.round(p.y()*size/2);
        g.fill(sx-4,sy-1,sx+5,sy+2,0xff101f29);g.fill(sx-1,sy-4,sx+2,sy+5,0xff101f29);
        g.fill(sx-4,sy,sx+5,sy+1,color);g.fill(sx,sy-4,sx+1,sy+5,color);
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fillGradient(0,0,width,height,0xff071320,0xff122c39);
        if(dirty && image.isDone()) {
            if(!image.isCompletedExceptionally())paint(image.join(),null);
            else coarse=false;
            dirty=false;
        }
        String status=failed?"  ·  仅全球概览":refined?"": "  ·  正在采样";
        g.drawCenteredString(font,"地球仪   /   "+(refined?mode()+"估算":"地势概览")+"   "+String.format(Locale.ROOT,"%.1f×",view.zoom())+status,cx,7,0xffd5edf6);
        if(coarse) {
            int side=texture.getPixels().getWidth();
            com.mojang.blaze3d.systems.RenderSystem.enableBlend();
            g.blit(id,cx-size/2,cy-size/2,size,size,0f,0f,side,side,side,side);
            com.mojang.blaze3d.systems.RenderSystem.disableBlend();
            if(live && minecraft.player!=null)marker(g,wrap.x().canonical(minecraft.player.getBlockX()),minecraft.player.getBlockZ(),0xffffb744);
            if(chosen!=null)marker(g,chosen.x(),chosen.z(),0xffffffff);
        } else g.drawCenteredString(font,failed?"请切换到平面图":"正在绘制海陆…",cx,cy,-1);
        var point=at(mx,my);
        if(!java.util.Objects.equals(point,cursor)) {cursor=point;hoverAfter=System.nanoTime()+200_000_000L;}
        var show=chosen==null?cursor:chosen;
        String help=chosen==null?"拖动旋转  ·  滚轮缩放  ·  左键选点  ·  右键居中":"右键重新定位或清除选点";
        if(show!=null) {
            boolean ready=show.equals(reading);
            String line=(chosen==null?"":"已选  ")+"X "+show.x()+"   Z "+show.z();
            if(ready && sample!=null) {
                line+="   Y "+sample.y()+"   "+(parent.estimated()?"≈":"")+parent.biomeName(sample)+(sample.wet()?"  水域":"");
                help=String.format(Locale.ROOT,"地表温度 %+.2f  ·  %s",sample.temperature(),chosen==null?"左键选点":live && confirm.active?"点传送前往  ·  右键清除":"右键清除选点");
            } else if(ready)line+=queryFailed?"   无法读取地表":"   查询中…";
            g.drawCenteredString(font,font.plainSubstrByWidth(line,width-12),cx,height-51,0xffffd48a);
        } else {
            String legend=switch(layer) {
                case TERRAIN -> "地势估算  ·  绿低地 / 褐高地 / 白高山与极地";
                case TEMPERATURE -> "温度估算  ·  蓝冷 / 橙暖";
                case BIOMES -> "群系估算  ·  悬停查看地表群系";
            };
            g.drawCenteredString(font,legend,cx,height-51,0xffb0ceda);
        }
        g.drawCenteredString(font,help,cx,height-37,0xffb2cdd9);
    }
    @Override public boolean mouseScrolled(double x,double y,double dx,double dy) {
        if(dy==0 || at(x,y)==null)return false;
        zoom(u(x),v(y),Math.pow(1.5,Math.clamp(dy,-2,2)));return true;
    }
    @Override public boolean mouseClicked(double x,double y,int key) {
        if(super.mouseClicked(x,y,key))return true;
        var p=at(x,y);
        if(key==1) {
            boolean locked=chosen!=null;
            chosen=null;read(null);
            if(!locked && p!=null) {
                var position=view.point(u(x),v(y));
                turn(view.move(position.lon(),position.lat(),view.zoom()));
            }
            return true;
        }
        if(key!=0 || p==null)return false;
        dragX=x;dragY=y;startView=view;dragging=true;moved=false;return true;
    }
    @Override public boolean mouseDragged(double x,double y,int key,double dx,double dy) {
        if(key!=0 || !dragging)return super.mouseDragged(x,y,key,dx,dy);
        if(Math.hypot(x-dragX,y-dragY)>2)moved=true;
        if(moved) {
            double rate=2/(size*startView.zoom());
            double cos=Math.max(1/startView.zoom(),Math.abs(Math.cos(startView.lat())));
            turn(startView.move(startView.lon()-(x-dragX)*rate/cos,startView.lat()+(y-dragY)*rate,startView.zoom()));
        }
        return true;
    }
    @Override public boolean mouseReleased(double x,double y,int key) {
        if(!dragging || key!=0)return super.mouseReleased(x,y,key);
        dragging=false;
        var p=at(x,y);
        if(!moved && p!=null){chosen=p;read(chosen);}
        return true;
    }
}
