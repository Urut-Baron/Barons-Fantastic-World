package com.baronwu.fantasticworld;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * alpha.49 出生地图的地理与地形设置。翻页不发布改动，应用时同时刷新采样器和本次建世界参数。
 * 旧布局保留原有地形页，防止出现对当前算法无效的大陆选项。
 */
final class TerrainScreen extends Screen {
    private final AtlasScreen parent;
    private final boolean earth=AtlasSettings.active.planet()!=null && AtlasSettings.active.geography().earth();
    private final boolean zones=earth && AtlasSettings.active.geography().reliefZones();
    private final String[] names={"高原","草原","山脉","海洋","裂谷","寒冷群系","大陆","岛屿","群岛","过渡"};
    private final String[] hints={zones?"每块非极地大陆一个主高原，权重为零时关闭":"高原覆盖范围与连片大小",
            "增加开阔草地倾向，仍受温度影响",zones?"高原边缘与寒冷海岸的山系强度和尺度":"额外山地覆盖与山系大小",
            "权重调整海陆占比，大小调整海湾跨度","权重为零时关闭裂谷","调整冷暖分布，两极仍保持寒冷",
            "提高权重增加大陆数量，增大尺寸使陆地更集中","权重为零关闭散岛和群岛，保留自然离岸碎片",
            "权重调节岛链密度，大小调节成群范围","拉长高原边缘到平原的坡面，越大过渡越缓，仅新布局生效"};
    private static final int[] GLOBAL={6,7,8,3}, LOCAL={0,9,1,2,4,5}, OLD={0,1,2,3,4,5};
    private static final int[] DISTANCES={16000,32000,64000,128000,256000};
    private final double[][] values=new double[10][2];
    private int start,step,pole;
    private boolean global=earth, travel=AtlasSettings.active.globeTravel();
    private Component travelText() {
        return Component.literal(PlanetTravel.external()?"外部环绕接管":"环游（实验） "+(travel?"开":"关"));
    }
    private Component worldText() {
        return Component.literal("世界范围  "+(4*pole)+" × "+(2*pole));
    }
    TerrainScreen(AtlasScreen parent) {
        super(Component.literal("地形权重与大小"));
        this.parent=parent;
        load(AtlasSettings.active.terrain(),AtlasSettings.active.coldWeight(),AtlasSettings.active.geography());
    }
    private void load(TerrainOptions t,double cold,Geography geo) {
        var bands=new TerrainOptions.Band[]{t.plateau(),t.grassland(),t.mountain(),t.ocean(),t.rift()};
        for(int i=0;i<5;i++) { values[i][0]=bands[i].weight(); values[i][1]=bands[i].size(); }
        values[5][0]=cold;
        values[6]=new double[]{geo.continents(),geo.size()};
        values[7]=new double[]{geo.islands(),geo.islandSize()};
        values[8]=new double[]{geo.chains(),geo.chainSize()};
        // alpha.69: 过渡倍率只有权重列一条滑条，随应用写入 TerrainOptions。
        values[9][0]=t.transition();
        pole=geo.pole();
    }
    private TerrainOptions.Band band(int i) {
        return new TerrainOptions.Band(values[i][0],values[i][1]);
    }
    private void slider(int x,int y,int i,int j) {
        double min=i==9 ? .5 : j==1 || i==3 || i==5 || i==6 ? .25 : 0;
        int max=i==6 && j==1 ? 8 : 4;
        // alpha.75 高原大小默认 0.60，四分之一档无法通过滑条调回原值。
        int steps=i==0 && j==1 ? 20 : 4;
        int slots=(int)((max-min)*steps);
        var slider=new AbstractSliderButton(x,y,110,18,Component.empty(),(values[i][j]-min)/(max-min)) {
            {updateMessage();}
            protected void updateMessage(){
                setMessage(Component.literal(String.format(Locale.ROOT,"%.2f×",values[i][j])));
            }
            protected void applyValue(){
                values[i][j]=min+Math.round(value*slots)/(double)steps;
                updateMessage();
            }
        };
        slider.active=i==5 || AtlasSettings.active.planet()!=null;
        addRenderableWidget(slider);
    }
    private Geography geography() {
        return earth?new Geography(true,pole,values[6][0],values[6][1],values[7][0],values[7][1],
                values[8][0],values[8][1],AtlasSettings.active.geography().sculpted(),AtlasSettings.active.geography().reliefZones(),
                AtlasSettings.active.geography().shapedHighlands(),AtlasSettings.active.geography().smoothMountains(),
                AtlasSettings.active.geography().tallPeaks(),AtlasSettings.active.geography().openValleys(),AtlasSettings.active.geography().canyonValleys(),AtlasSettings.active.geography().alpineRelief(),
                AtlasSettings.active.geography().detailedSlopes(),AtlasSettings.active.geography().broadPlateaus(),
                AtlasSettings.active.geography().plateauPeaks(),AtlasSettings.active.geography().alpineChains(),
                AtlasSettings.active.geography().alpineFlanks(),AtlasSettings.active.geography().hangingValleys(),AtlasSettings.active.geography().deepRavines(),AtlasSettings.active.geography().archedCliffs(),AtlasSettings.active.geography().curvedFoothills(),
                AtlasSettings.active.geography().snowyRanges(),
                AtlasSettings.active.geography().snowcapDetail(),AtlasSettings.active.geography().alpineBands(),
                AtlasSettings.active.geography().naturalFoothills(),AtlasSettings.active.geography().mountainValleys()):AtlasSettings.active.geography();
    }
    private int[] rows() { return global?GLOBAL:earth?LOCAL:OLD; }
    @Override protected void init() {
        start=Math.max(37,height/2-77);
        step=Math.min(24,(height-start-53)/6);
        int x=width/2-144;
        var rows=rows();
        for(int r=0;r<rows.length;r++) {
            int i=rows[r],y=start+r*step;
            slider(x+60,y,i,0);
            // alpha.69: 过渡与寒冷群系一样只有权重列一条滑条。
            if(i!=5 && i!=9) slider(x+178,y,i,1);
        }
        if(global) {
            addRenderableWidget(Button.builder(Component.literal("海陆预览"),b->{
                minecraft.setScreen(new EarthPreview(this,AtlasSettings.active.planet().seed(),geography(),band(3)));
            }).bounds(x,start+5*step,141,18).build());
            addRenderableWidget(Button.builder(worldText(),b->{
                int next=DISTANCES[0];
                for(int d:DISTANCES) if(d>pole) { next=d; break; }
                pole=next; b.setMessage(worldText());
            }).bounds(x,start+4*step,288,18).build());
        } else {
            var toggle=addRenderableWidget(Button.builder(travelText(),b->{
                travel=!travel;b.setMessage(travelText());
            }).bounds(x+178,start+(rows.length-1)*step,110,18).build());
            toggle.active=AtlasSettings.active.planet()!=null && !PlanetTravel.external();
        }
        if(earth) addRenderableWidget(Button.builder(Component.literal(global?"地形与气候 →":"← 全球地理"),b->{
            global=!global; rebuildWidgets();
        }).bounds(global?x+147:x+178,start+(global?5:1)*step,global?141:110,18).build());
        addRenderableWidget(Button.builder(Component.literal("恢复默认"),b->{
            travel=false;load(TerrainOptions.DEFAULT,1,earth?Geography.DEFAULT:AtlasSettings.active.geography());rebuildWidgets();
        }).bounds(x,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"),b->onClose()).bounds(x+98,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("应用"),b->{
            parent.applyOptions(new TerrainOptions(band(0),band(1),band(2),band(3),band(4),values[9][0]),values[5][0],travel,geography());
            onClose();
        }).bounds(x+196,height-26,92,20).build());
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0,0,width,height,0xff152328);
        int x=width/2-144;
        g.drawCenteredString(font,global?Component.literal("全球地理"):title,width/2,start-34,-1);
        g.drawCenteredString(font,"权重",x+115,start-14,0xff9ed4dd);
        g.drawCenteredString(font,"大小",x+233,start-14,0xff9ed4dd);
        String hint=AtlasSettings.active.planet()==null?"地形调节需要默认极地大陆布局":"应用后刷新预览，仅对本次新世界生效";
        var rows=rows();
        for(int r=0;r<rows.length;r++){
            int i=rows[r],y=start+r*step;
            boolean hover=my>=y && my<y+step;
            if(hover) {
                hint=hints[i];
                if(global && i==3) hint="目标海洋约 "+Math.round(100*(1-EarthLayout.landShare(values[3][0])))+"%，大小调节大洋连片程度";
                if(i==9 && mx>=x+178) hint="切换到大陆、岛屿和海洋设置";
                if(i==5 && mx>=x+178) hint="跨越极点或东西边界时传送";
            }
            g.drawString(font,names[i],x,y+5,hover?0xffffce70:-1);
        }
        if(global && my>=start+4*step && my<start+5*step) hint="点击切换世界大小，赤道到极点 "+pole+" 格";
        g.drawCenteredString(font,hint,width/2,height-43,0xffb3cdd1);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
