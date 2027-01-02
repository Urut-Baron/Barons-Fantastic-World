package com.baronwu.fantasticworld;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * alpha.77 出生地图的地理与地形设置。翻页不发布改动，应用时同时刷新采样器和本次建世界参数。
 * 旧布局保留原有地形页，防止出现对当前算法无效的大陆选项。
 */
final class TerrainScreen extends Screen {
    private final AtlasScreen parent;
    private final boolean earth=AtlasSettings.active.planet()!=null && AtlasSettings.active.geography().earth();
    private final boolean zones=earth && AtlasSettings.active.geography().reliefZones();
    private final String[] names={"高原","草原","山脉","海洋","裂谷","气候","大陆","岛屿","群岛","山谷","风蚀"};
    private final String[] hints={"水平调台面范围，垂直调台面抬升。权重为零时关闭",
            "水平调草原斑块，垂直调草原地表起伏","水平调山脊宽度，垂直调相对台面的峰高",
            "权重调海洋占比，水平调连片范围，垂直调水深","独立冰冠裂谷的范围与谷肩高度，权重为零时关闭",
            "寒冷权重调冷暖，群系大小调气候斑块。请切到群系图查看",
            "权重调大陆数量，水平调集中程度，垂直调陆地基底",
            "散岛跨度与高度，权重为零时也关闭群岛","岛链的分布范围与岛上起伏，受岛屿权重影响",
            "水平调两岸间距，垂直调谷肩起伏。谷口水位不变",
            "风蚀沙漠的范围与残丘高度，权重为零时关闭。群系由 aeolianBiome 配置"};
    private static final int[] GLOBAL={6,7,8,3,5}, LOCAL={0,1,2,9,4,10,5}, OLD={0,1,2,3,4,5};
    private static final int[] DISTANCES={16000,32000,64000,128000,256000};
    private final double[][] values=new double[11][3];
    private int start,step,pole;
    private boolean global=earth, travel=AtlasSettings.active.globeTravel();
    private Component travelText() {
        return Component.literal(PlanetTravel.external()?"外部环绕接管":"环游（实验） "+(travel?"开":"关"));
    }
    private Component worldText() {
        return Component.literal("世界范围  "+(4*pole)+" × "+(2*pole));
    }
    TerrainScreen(AtlasScreen parent) {
        super(Component.literal("地形与气候"));
        this.parent=parent;
        var active=AtlasSettings.active;
        load(active.terrain(),active.coldWeight(),active.biomeSize(),active.geography());
    }
    private void load(TerrainOptions t,double cold,double biome,Geography geo) {
        var bands=new TerrainOptions.Band[]{t.plateau(),t.grassland(),t.mountain(),t.ocean(),t.rift()};
        for(int i=0;i<5;i++)values[i]=new double[]{bands[i].weight(),bands[i].size(),bands[i].height()};
        values[5]=new double[]{cold,biome,1};
        values[6]=new double[]{geo.continents(),geo.size(),t.land().continent()};
        values[7]=new double[]{geo.islands(),geo.islandSize(),t.land().island()};
        values[8]=new double[]{geo.chains(),geo.chainSize(),t.land().chain()};
        values[9]=new double[]{1,t.valley().width(),t.valley().height()};
        values[10]=new double[]{t.aeolian().weight(),t.aeolian().size(),t.aeolian().height()};
        pole=geo.pole();
    }
    private TerrainOptions.Band band(int i) {
        return new TerrainOptions.Band(values[i][0],values[i][1],values[i][2]);
    }
    private TerrainOptions terrain() {
        var valley=AtlasSettings.active.terrain().valley();
        return new TerrainOptions(band(0),band(1),band(2),band(3),band(4),band(10),
                // alpha.91 群系选择不在滑块里，原样带回存档值，避免拖动滑块重置 aeolianBiome。
                AtlasSettings.active.terrain().aeolianBiome(),
                // alpha.93 分布版本同样原样带回，避免拖动滑块切换单/多斑块算法。
                AtlasSettings.active.terrain().aeolianClimate(),
                // alpha.96 3D 侵蚀开关不在滑块里，原样带回存档值，避免拖动滑块重置新旧算法。
                AtlasSettings.active.terrain().aeolianErosion3d(),
                // alpha.97 结构性地貌开关同样原样带回，避免拖动滑块切换拱门/蘑菇石算法。
                AtlasSettings.active.terrain().aeolianStructures(),
                // alpha.102 在预览里调节地貌比例时保留风蚀算法版本。
                AtlasSettings.active.terrain().aeolianMesas(),
                // alpha.104 改动滑块时沿用当前沙漠版本，避免预览与新存档选用不同剖面。
                AtlasSettings.active.terrain().aeolianGardens(),
                // alpha.105 两个版本开关随当前预览传入服务端，调节尺寸时不重置。
                AtlasSettings.active.terrain().aeolianGalleries(),TerrainOptions.DEFAULT.transition(),
                // alpha.103 调整宽高时原样带回存档的布局开关，避免拖动滑块意外切换山谷生成版本。
                // alpha.109 调整谷宽时保留世界原有的登山脊版本。
                new TerrainOptions.Valley(values[9][1],values[9][2],valley.plateauFloor(),valley.spurs(),valley.ranges(),
                        valley.divides(),valley.cascades(),valley.fan(),valley.massifs(),valley.snowBelts(),valley.faces(),valley.saddles(),valley.shoulders(),valley.watersheds(),valley.rim(),valley.front(),valley.crests(),valley.runoff(),valley.passes(),valley.traverse(),valley.cirques(),valley.expedition(),valley.snowfields(),valley.buttresses(),valley.drifts()),
                new TerrainOptions.Land(values[6][2],values[7][2],values[8][2]),true);
    }
    private void slider(int x,int y,int i,int j) {
        boolean relief=j==2 || i==9;
        double min=relief?.5:j==1 || i==3 || i==5 || i==6 ? .25 : 0;
        double max=relief?1.5:(i==6 || i==5) && j==1 ? 8 : 4;
        int steps=relief || i==0 && j==1 ? 20 : 4;
        int slots=(int)Math.round((max-min)*steps);
        String label=i!=5?"":j==0?"寒冷 ":"群系大小 ";
        var slider=new AbstractSliderButton(x,y,i==5 && j==1?154:74,18,Component.empty(),(values[i][j]-min)/(max-min)) {
            {updateMessage();}
            protected void updateMessage(){
                setMessage(Component.literal(label+String.format(Locale.ROOT,"%.2f×",values[i][j])));
            }
            protected void applyValue(){
                values[i][j]=(Math.round(min*steps)+Math.round(value*slots))/(double)steps;
                updateMessage();
            }
        };
        var active=AtlasSettings.active;
        slider.active=i==5 || active.planet()!=null;
        if(i==9)slider.active=zones && active.planet().zones().mountainValleys();
        if(j==2 && i!=4 && i!=9 && i!=10)slider.active=zones && active.geography().smoothMountains();
        if(j==2 && (i==0 || i==2))slider.active=zones && active.geography().broad();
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
        start=Math.max(37,height/2-82);
        step=Math.min(24,(height-start-49)/7);
        int x=width/2-144;
        var rows=rows();
        for(int r=0;r<rows.length;r++) {
            int i=rows[r],y=start+r*step;
            if(i!=9)slider(x+54,y,i,0);
            slider(x+134,y,i,1);
            if(i!=5)slider(x+214,y,i,2);
        }
        if(global) {
            addRenderableWidget(Button.builder(Component.literal("海陆预览"),b->{
                minecraft.setScreen(new EarthPreview(this,AtlasSettings.active.planet().seed(),geography(),band(3)));
            }).bounds(x,start+6*step,141,18).build());
            addRenderableWidget(Button.builder(worldText(),b->{
                int next=DISTANCES[0];
                for(int d:DISTANCES) if(d>pole) { next=d; break; }
                pole=next; b.setMessage(worldText());
            }).bounds(x,start+5*step,288,18).build());
        } else {
            var toggle=addRenderableWidget(Button.builder(travelText(),b->{
                travel=!travel;b.setMessage(travelText());
            }).bounds(x,start+6*step,141,18).build());
            toggle.active=AtlasSettings.active.planet()!=null && !PlanetTravel.external();
        }
        if(earth) addRenderableWidget(Button.builder(Component.literal(global?"地形与气候 →":"← 全球地理"),b->{
            global=!global; rebuildWidgets();
        }).bounds(x+147,start+6*step,141,18).build());
        addRenderableWidget(Button.builder(Component.literal("恢复默认"),b->{
            travel=false;load(TerrainOptions.DEFAULT,1,1,earth?Geography.DEFAULT:AtlasSettings.active.geography());rebuildWidgets();
        }).bounds(x,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"),b->onClose()).bounds(x+98,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("应用"),b->{
            parent.applyOptions(terrain(),values[5][0],values[5][1],travel,geography());
            onClose();
        }).bounds(x+196,height-26,92,20).build());
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0,0,width,height,0xff152328);
        int x=width/2-144;
        g.drawCenteredString(font,global?Component.literal("全球地理"):title,width/2,start-34,-1);
        g.drawCenteredString(font,"权重",x+91,start-14,0xff9ed4dd);
        g.drawCenteredString(font,"水平缩放",x+171,start-14,0xff9ed4dd);
        g.drawCenteredString(font,"垂直缩放",x+251,start-14,0xff9ed4dd);
        String hint=AtlasSettings.active.planet()==null?"地形调节需要默认极地大陆布局":"应用后刷新预览，仅对本次新世界生效";
        var rows=rows();
        for(int r=0;r<rows.length;r++){
            int i=rows[r],y=start+r*step;
            boolean hover=my>=y && my<y+step;
            if(hover) {
                hint=hints[i];
                if(global && i==3 && mx<x+134)hint="目标海洋约 "+Math.round(100*(1-EarthLayout.landShare(values[3][0])))+"%，海平面保持不变";
                if(i==9 && (!zones || !AtlasSettings.active.planet().zones().mountainValleys()))hint="当前布局未启用山谷";
            }
            g.drawString(font,names[i],x,y+5,hover?0xffffce70:-1);
        }
        if(global && my>=start+5*step && my<start+6*step)hint="点击切换世界大小，赤道到极点 "+pole+" 格";
        g.drawCenteredString(font,hint,width/2,height-43,0xffb3cdd1);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
