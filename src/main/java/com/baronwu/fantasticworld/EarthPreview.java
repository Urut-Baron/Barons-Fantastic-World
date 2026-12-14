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
    private record Chart(int[] pixels,double percent) {}

    EarthPreview(Screen parent,long seed,Geography geo,TerrainOptions.Band ocean) {
        super(Component.literal("海陆预览"));
        this.parent=parent;
        pole=geo.pole();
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
                pixels[j*W+i]=0xff000000|(Integer.reverseBytes(rgb)>>>8);
            }
        }
        return new Chart(pixels,100*area/total);
    }

    @Override protected void init() {
        h=Math.min((width-16)/2,height-77);
        w=2*h;
        left=(width-w)/2;
        top=(height-h-24)/2;
        addRenderableWidget(Button.builder(Component.literal("返回调整"),b->onClose())
                .bounds(width/2-55,height-25,110,19).build());
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0,0,width,height,0xff101f2a);
        if(!chart.isDone() || chart.isCompletedExceptionally()) {
            g.drawCenteredString(font,chart.isDone()?"海陆预览失败":"正在采样海岸线…",width/2,height/2,-1);
            return;
        }
        var map=chart.join();
        if(texture==null) {
            texture=new DynamicTexture(W,H,true);
            id=minecraft.getTextureManager().register("bfw_coasts",texture);
            for(int i=0;i<W*H;i++) texture.getPixels().setPixelRGBA(i%W,i/W,map.pixels[i]);
            texture.upload();
        }
        g.blit(id,left,top,w,h,0f,0f,W,H,W,H);
        g.drawCenteredString(font,String.format(Locale.ROOT,"球面估算   陆地 %.1f%%   海洋 %.1f%%",map.percent,100-map.percent),
                width/2,top-17,0xffd6e5ec);
        String info="绿色为陆地，蓝色为海洋  ·  参数尚未应用";
        if(mx>=left && mx<left+w && my>=top && my<top+h) {
            int x=(int)((mx-left+.5)*4*pole/w-2*pole);
            int z=(int)((my-top+.5)*2*pole/h-pole);
            info="X "+x+"   Z "+z+"   ·   海岸附近以实际地形为准";
        }
        g.drawCenteredString(font,info,width/2,top+h+6,0xffaac9cf);
    }
    @Override public void removed() {
        if(id!=null) minecraft.getTextureManager().release(id);
        id=null; texture=null;
    }
    @Override public void onClose() { minecraft.setScreen(parent); }
}
