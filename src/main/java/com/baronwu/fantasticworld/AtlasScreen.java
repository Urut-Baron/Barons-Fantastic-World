package com.baronwu.fantasticworld;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public final class AtlasScreen extends Screen {
    private final CreateWorldScreen parent;
    private final NoiseBasedChunkGenerator generator;
    private final RandomState random;
    private final long seed;
    private int centerX,centerZ,scale=96,rows;
    private int[][] colors;
    private boolean climate;
    private int selectedX,selectedZ;
    private String detail="";
    private Button confirm;
    private static java.lang.ref.WeakReference<CreateWorldScreen> owner=new java.lang.ref.WeakReference<>(null);

    @SubscribeEvent public static void attach(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof CreateWorldScreen screen)) return;
        if (owner.get()!=screen) { AtlasSpawn.pending=null; owner=new java.lang.ref.WeakReference<>(screen); }
        var ui=screen.getUiState();
        var open = Button.builder(Component.literal("出生地图"),b->{
            if (ui.getSettings().selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator g) {
                if (ui.getSeed().isBlank()) ui.setSeed(Long.toString(ui.getSettings().options().seed()));
                Minecraft.getInstance().setScreen(new AtlasScreen(screen,g));
            }
        }).bounds(4,4,56,18).build();
        open.active=ui.getSettings().selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator;
        event.addListener(open);
    }

    private AtlasScreen(CreateWorldScreen parent,NoiseBasedChunkGenerator g) {
        super(Component.literal("出生地图"));
        this.parent=parent; generator=g;
        var ctx=parent.getUiState().getSettings();
        seed=ctx.options().seed();
        AtlasSettings.active=AtlasSettings.preview();
        random=RandomState.create(g.generatorSettings().value(),ctx.worldgenLoadContext().registryOrThrow(Registries.NOISE).asLookup(),seed);
    }
    private void button(int x,int w,String label,Runnable action) {
        addRenderableWidget(Button.builder(Component.literal(label),b->action.run()).bounds(x,height-23,w,20).build());
    }
    @Override protected void init() {
        int x=width/2-150;
        button(x,42,"图层",()->{climate=!climate;rows=0;});
        button(x+45,28,"−",()->zoom(2)); button(x+75,28,"+",()->zoom(.5));
        button(x+106,59,"回到中心",()->{centerX=centerZ=0;rows=0;});
        confirm=addRenderableWidget(Button.builder(Component.literal("选这里出生"),b->{
            AtlasSpawn.pending=new AtlasSpawn.Choice(parent.getUiState().getTargetFolder(),seed,selectedX,selectedZ);
            onClose();
        }).bounds(x+168,height-23,77,20).build());
        confirm.active=false;
        button(x+248,53,"随机出生",()->{AtlasSpawn.pending=null;onClose();});
        colors=new int[Math.max(1,(height-66)/3)][Math.max(1,(width-12)/3)];
        rows=0;
    }
    private void zoom(double factor) {
        scale=(int)Math.clamp(scale*factor,3,1536);rows=0;
    }
    private int wx(int col){return centerX+(col-colors[0].length/2)*scale;}
    private int wz(int row){return centerZ+(row-colors.length/2)*scale;}
    private net.minecraft.core.Holder<Biome> biome(int x,int y,int z) {
        return generator.getBiomeSource().getNoiseBiome(QuartPos.fromBlock(x),QuartPos.fromBlock(y),QuartPos.fromBlock(z),random.sampler());
    }
    private int color(int x,int z) {
        var b=biome(x,generator.getSeaLevel()+1,z);
        if (b.is(BiomeTags.IS_OCEAN)) return 0xff24597d;
        if (b.is(BiomeTags.IS_RIVER)) return 0xff539abb;
        if (!climate) {
            int hash=b.unwrapKey().map(k->k.location().toString().hashCode()).orElse(0);
            return 0xff000000 | java.awt.Color.HSBtoRGB((hash&65535)/65535f,.46f,.74f);
        }
        double t=random.sampler().temperature().compute(new DensityFunction.SinglePointContext(x,generator.getSeaLevel()+1,z));
        return t<-.55?0xffcbeaf2:t<-.15?0xff79adb3:t<.25?0xff77a472:t<.65?0xffc1b46d:0xffce8955;
    }
    @Override public void tick() {
        for(int work=0;rows<colors.length && work<6;work++,rows++){
            for(int c=0;c<colors[rows].length;c++) colors[rows][c]=color(wx(c),wz(rows));
        }
    }
    @Override public boolean mouseClicked(double mx,double my,int key) {
        if(super.mouseClicked(mx,my,key)) return true;
        int c=(int)(mx-6)/3,r=(int)(my-22)/3;
        if(mx<6 || my<22 || r>=rows || c>=colors[0].length || key!=0 && key!=1)return false;
        int x=wx(c),z=wz(r);
        if(key==1){centerX=Math.clamp(x,-29000000,29000000);centerZ=Math.clamp(z,-29000000,29000000);rows=0;return true;}
        var h=LevelHeightAccessor.create(generator.getMinY(),generator.getGenDepth());
        int y=generator.getBaseHeight(x,z,Heightmap.Types.OCEAN_FLOOR_WG,h,random);
        var b=biome(x,y,z);
        selectedX=x;selectedZ=z;confirm.active=y>generator.getSeaLevel();
        detail="X "+x+"  Z "+z+"  Y≈"+y+"  "+b.unwrapKey().map(k->k.location().toString()).orElse("?")+(confirm.active?"":"  水域");
        return true;
    }
    @Override public void render(GuiGraphics g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xff152328);
        for(int r=0;r<rows;r++) {
            int[] line=colors[r];
            for(int c=0;c<line.length;) {
                int end=c+1;while(end<line.length && line[end]==line[c])end++;
                g.fill(6+c*3,22+r*3,6+end*3,25+r*3,line[c]);c=end;
            }
        }
        if(!detail.isEmpty()){
            int x=6+3*((selectedX-centerX)/scale+colors[0].length/2), y=22+3*((selectedZ-centerZ)/scale+colors.length/2);
            if(x>=6 && x<width-6 && y>=22 && y<height-40){g.fill(x-3,y,x+5,y+2,-1);g.fill(x,y-3,x+2,y+5,-1);}
        }
        g.drawCenteredString(font,(climate?"温度 · 蓝冷 / 橙暖":"群系 · 蓝色为水域")+"   左键选点 · 右键居中 · 每格 "+scale+" 方块",width/2,7,-1);
        g.drawCenteredString(font,detail,width/2,height-38,-1);
        super.render(g,mx,my,delta);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
