package com.baronwu.fantasticworld;

import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractSliderButton;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class TerrainScreen extends Screen {
    private final AtlasScreen parent;
    private final String[] names={"高原","草原","山脉","海洋","裂谷","寒冷群系"};
    private final String[] hints={"台面覆盖范围与连片大小","提高开阔草地倾向，仍受温度影响","额外山地覆盖与山系大小",
            "权重调整海陆占比，大小调整海湾跨度","主大陆最多一条，权重为零时关闭","调整冷暖分布，两极仍保持寒冷"};
    private final double[][] values=new double[6][2];
    private int start,step;
    private boolean travel=AtlasSettings.active.globeTravel();
    private Component travelText() {
        return Component.literal(PlanetTravel.external()?"外部环绕接管":"环游（实验） "+(travel?"开":"关"));
    }
    TerrainScreen(AtlasScreen parent) {
        super(Component.literal("地形权重与大小"));
        this.parent=parent;
        load(AtlasSettings.active.terrain(),AtlasSettings.active.coldWeight());
    }
    private void load(TerrainOptions t,double cold) {
        var bands=new TerrainOptions.Band[]{t.plateau(),t.grassland(),t.mountain(),t.ocean(),t.rift()};
        for(int i=0;i<5;i++) {values[i][0]=bands[i].weight();values[i][1]=bands[i].size();}
        values[5][0]=cold;
    }
    private TerrainOptions.Band band(int i) {
        return new TerrainOptions.Band(values[i][0],values[i][1]);
    }
    private void slider(int x,int w,int i,int j) {
        double min=j==1 || i==3 || i==5 ? .25 : 0;
        int slots=(int)((4-min)*4);
        var slider=new AbstractSliderButton(x,start+i*step,w,18,Component.empty(),(values[i][j]-min)/(4-min)) {
            {updateMessage();}
            protected void updateMessage(){
                setMessage(Component.literal(String.format(Locale.ROOT,"%.2f×",values[i][j])));
            }
            protected void applyValue(){
                values[i][j]=min+.25*Math.round(value*slots);
                updateMessage();
            }
        };
        slider.active=i==5 || AtlasSettings.active.planet()!=null;
        addRenderableWidget(slider);
    }
    @Override protected void init() {
        start=Math.max(37,height/2-77);
        step=Math.min(24,(height-start-53)/6);
        int x=width/2-144;
        for(int i=0;i<6;i++) {
            slider(x+60,110,i,0);
            if(i<5)slider(x+178,110,i,1);
        }
        var toggle=addRenderableWidget(Button.builder(travelText(),b->{
            travel=!travel;b.setMessage(travelText());
        }).bounds(x+178,start+5*step,110,18).build());
        toggle.active=AtlasSettings.active.planet()!=null && !PlanetTravel.external();
        addRenderableWidget(Button.builder(Component.literal("恢复默认"),b->{
            travel=false;load(TerrainOptions.DEFAULT,1);rebuildWidgets();
        }).bounds(x,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("取消"),b->onClose()).bounds(x+98,height-26,92,20).build());
        addRenderableWidget(Button.builder(Component.literal("应用"),b->{
            parent.applyOptions(new TerrainOptions(band(0),band(1),band(2),band(3),band(4)),values[5][0],travel);
            onClose();
        }).bounds(x+196,height-26,92,20).build());
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float dt) {
        g.fill(0,0,width,height,0xff152328);
        int x=width/2-144;
        g.drawCenteredString(font,title,width/2,start-34,-1);
        g.drawCenteredString(font,"权重",x+115,start-14,0xff9ed4dd);
        g.drawCenteredString(font,"大小",x+233,start-14,0xff9ed4dd);
        String hint=AtlasSettings.active.planet()==null?"地形调节需要默认极地大陆布局":"应用后刷新预览，仅对本次新世界生效";
        for(int i=0;i<6;i++){
            int y=start+i*step;
            boolean hover=my>=y && my<y+step;
            if(hover) hint=hints[i];
            g.drawString(font,names[i],x,y+5,hover?0xffffce70:-1);
        }
        if(my>=start+5*step && my<start+6*step && mx>=x+178)hint="跨极和东西边界会传送，仅支持未骑乘玩家";
        g.drawCenteredString(font,hint,width/2,height-43,0xffb3cdd1);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
