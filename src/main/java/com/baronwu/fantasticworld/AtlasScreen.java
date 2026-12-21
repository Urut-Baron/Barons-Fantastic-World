package com.baronwu.fantasticworld;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.neoforged.neoforge.network.PacketDistributor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.levelgen.*;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public final class AtlasScreen extends Screen {
    private static final int CELL = 8;
    private final Screen parent;
    private final LiveAtlas live;
    private final AtlasWrap previewWrap;
    private double panStartX, panStartY;
    private int panCenterX, panCenterZ;
    private boolean panning, dragged, validSelection;
    private long nextPanUpdate;
    private final NoiseBasedChunkGenerator generator;
    // alpha.13: 这三个不再是 final —— 拖动寒冷权重后必须整个重建，
    // 否则噪声路由里的缓存会让预览停留在旧气候上（调回默认值也不恢复）。
    private RandomState random;
    private AtlasBiomes biomes;
    private final long seed;

    private int centerX, centerZ, scale=256, row, column, stride;
    private Grid grid;
    private int paintedRows;
    private ExecutorService sampler;
    private Future<?> sampling;
    private AtlasSampleCache<AtlasSurface> cache;
    private int drawnOriginX, drawnOriginZ, drawnScale;

    private static final class Grid {
        final int[][] heights;
        final AtlasSurface[][] samples;
        volatile int readyRows;
        volatile boolean failed;
        Grid(int width,int height) { heights=new int[height][width]; samples=new AtlasSurface[height][width]; }
    }
    private DynamicTexture texture;
    private ResourceLocation textureId;
    private AtlasRelief.Layer layer = AtlasRelief.Layer.TERRAIN;
    private int selectedX,selectedZ;
    private String detail="";
    private java.util.concurrent.CompletableFuture<byte[]> globeImage;
    private Button globeButton;
    private Button confirm, riftButton, northButton, southButton;
    private int hoverX=Integer.MIN_VALUE, hoverY, hoverZ;
    private String hoverName="";

    // alpha.52 首次进入固定极点世界时直达球面。外部南北包裹和无极点维度使用平面。
    private boolean firstView=true;
    private GlobeView resumeView;
    String biomeName(AtlasSurface sample) {
        return sample.biome().unwrapKey().map(key->{
            var id=key.location();
            String name=Component.translatableWithFallback(id.toLanguageKey("biome"),id.toString()).getString();
            return name.equals(id.toString()) ? name : name+" ("+id+")";
        }).orElse("?");
    }
    private static java.lang.ref.WeakReference<CreateWorldScreen> owner=new java.lang.ref.WeakReference<>(null);

    @SubscribeEvent public static void attach(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof net.minecraft.client.gui.screens.PauseScreen pause && pause.showsPauseMenu()) {
            var mc = Minecraft.getInstance();
            if (mc.level != null && mc.player != null && mc.getConnection() != null
                    && (mc.getSingleplayerServer() != null || mc.getConnection().hasChannel(AtlasProtocol.Query.TYPE))) {
                event.addListener(Button.builder(Component.literal("世界地图"), b -> mc.setScreen(new AtlasScreen(pause,mc)))
                        .bounds(4,4,64,20).build());
            }
            return;
        }
        if (!(event.getScreen() instanceof CreateWorldScreen screen)) return;
        if (owner.get()!=screen) { AtlasSpawn.pending=null; AtlasSettings.choice=null; owner=new java.lang.ref.WeakReference<>(screen); }
        var ui=screen.getUiState();
        var open = Button.builder(Component.literal("出生地图"),b->{
            if (ui.getSettings().selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator g) {
                // alpha.13: 种子留空时这里以前写入的是 0（随机世界的占位值），预览与实际世界不是同一个种子，
                // 于是「选这里出生」的坐标对不上，出生点检查全部失败。改成当场生成一个真种子写进输入框。
                if (ui.getSeed().isBlank()) ui.setSeed(Long.toString(new java.util.Random().nextLong()));
                Minecraft.getInstance().setScreen(new AtlasScreen(screen,g));
            }
        }).bounds(4,4,56,18).build();
        open.active=ui.getSettings().selectedDimensions().overworld() instanceof NoiseBasedChunkGenerator;
        event.addListener(open);
    }

    private AtlasScreen(CreateWorldScreen parent,NoiseBasedChunkGenerator g) {
        super(Component.literal("出生地图"));
        this.parent=parent; generator=g; live=null;
        previewWrap = AtlasWrap.read(parent, net.minecraft.world.level.Level.OVERWORLD);
        var ctx=((CreateWorldScreen)parent).getUiState().getSettings();
        seed=WorldOptions.parseSeed(((CreateWorldScreen)parent).getUiState().getSeed()).orElse(ctx.options().seed());
        AtlasSettings.active=AtlasSettings.forSeed(seed);
        rebuild();
    }
    private AtlasScreen(Screen parent, Minecraft mc) {
        super(Component.literal("世界地图"));
        this.parent = parent;
        live = new LiveAtlas(mc.level);
        previewWrap = AtlasWrap.OPEN;
        generator = null;
        seed = 0;
        centerX = mc.player.getBlockX();
        centerZ = mc.player.getBlockZ();
        cache = new AtlasSampleCache<>(65536);
    }
    // alpha.13: 寒冷权重进入温度函数，而温度函数被噪声路由缓存。
    // 只重画不重建时，调回 1.00× 预览仍是上一次的雪地；所以每次改权重都换一套 RandomState。
    private void rebuild() {
        globeImage=null;
        cache=new AtlasSampleCache<>(65536);
        drawnScale=0;
        var ctx=((CreateWorldScreen)parent).getUiState().getSettings();
        random=RandomState.create(generator.generatorSettings().value(),
                ctx.worldgenLoadContext().registryOrThrow(Registries.NOISE).asLookup(),seed);
        biomes=AtlasBiomes.preview(generator.getBiomeSource(), random.sampler(), ctx.worldgenLoadContext(),seed);
    }
    private Button button(int x,int w,String label,Runnable action) {
        return addRenderableWidget(Button.builder(Component.literal(label),b->action.run()).bounds(x,height-23,w,20).build());
    }
    // 维护提示：验证设置生效要对照同一布局的预览和实际生成，避免把更换布局造成的差异当成缩放效果。
    void applyOptions(TerrainOptions terrain,double cold,double biomeSize,boolean travel,Geography geography) {
        var current=AtlasSettings.active;
        if (terrain.equals(current.terrain()) && cold==current.coldWeight() && biomeSize==current.biomeSize()
                && travel==current.globeTravel() && geography.equals(current.geography())) return;
        var choice=new AtlasSettings.ClimateChoice(seed,cold,biomeSize,terrain,travel,geography);
        AtlasSettings.active=current.withChoice(choice);
        AtlasSettings.choice=choice;
        AtlasSpawn.pending=null;
        detail="";
        hoverX=Integer.MIN_VALUE;
        rebuild();
    }

    void locate(int x,int z) {
        centerX=x; centerZ=z; scale=32;
        detail=""; validSelection=false;
        layer=AtlasRelief.Layer.TERRAIN;
    }

    boolean remoteGlobe() { return live!=null && live.local==null; }
    boolean globeConnected() { return live==null || minecraft.level==live.level && minecraft.player!=null; }
    boolean estimated() { return live==null && biomes.estimated(); }
    int riftX() { return live!=null && live.info!=null?live.info.riftX():AtlasProtocol.NO_RIFT; }
    int riftZ() { return live.info.riftZ(); }
    AtlasSurface inspect(int x,int z) throws InterruptedException {
        if(live==null) return AtlasSurface.sample(generator,LevelHeightAccessor.create(generator.getMinY(),generator.getGenDepth()),random,biomes,x,z);
        var single=new AtlasSampleCache<AtlasSurface>(1);
        live.fetch(new int[]{x,z},2,single);
        return single.peek(x,z);
    }
    // alpha.56 两种世界地图共用确认流程。出生地图仍只写入待定出生点。
    private boolean canJump() {
        if (live==null || !globeConnected() || minecraft.getConnection()==null) return false;
        return live.local!=null || (minecraft.getConnection().hasChannel(AtlasProtocol.Jump.TYPE)
                && minecraft.player.hasPermissions(2));
    }
    void updateJump(Button button, boolean selected) {
        boolean allowed=canJump();
        button.active=selected && allowed;
        String hint=!allowed?"需要服务端支持和传送指令权限":selected?"确认后传送到附近安全地面":"请先左键选中陆地";
        button.setTooltip(Tooltip.create(Component.literal(hint)));
    }
    void jump(Screen back,int x,int z) {
        if (!canJump()) return;
        minecraft.setScreen(new ConfirmScreen(yes -> {
            if (!globeConnected()) { minecraft.setScreen(null); return; }
            if (!yes || !canJump()) { minecraft.setScreen(back); return; }
            var target=new AtlasProtocol.Jump(live.level.dimension().location(),x,z);
            // 退出暂停菜单后，单人服务器才能继续加载落点区块。
            minecraft.setScreen(null);
            PacketDistributor.sendToServer(target);
        },Component.literal("传送到所选位置？"),
          Component.literal("X "+x+"    Z "+z+"\n在目标附近 6 格内寻找安全地面。找不到时留在原地。"),
          Component.literal("确认传送"),Component.literal("取消")));
    }
    boolean dry(AtlasSurface sample) {
        return sample!=null && !sample.wet() && sample.floor()>=(live==null?generator.getMinY():live.level.getMinBuildHeight());
    }
    void chooseSpawn(GlobeView.Block block) {
        AtlasSpawn.pending=block==null?null:new AtlasSpawn.Choice(((CreateWorldScreen)parent).getUiState().getTargetFolder(),seed,block.x(),block.z());
        onClose();
    }
    void editGlobe(GlobeView view) {
        resumeView=view;
        firstView=true;
        minecraft.setScreen(new TerrainScreen(this));
    }
    byte[] tile(GlobeView view,AtlasRelief.Layer mode,int side) throws InterruptedException {
        if(remoteGlobe())return live.tile(view,mode);
        var gen=live==null?generator:live.local.generator();
        return GlobeTile.render(view,mode,side,live==null?random:live.local.state(),live==null?biomes:live.local.biomes(),
                gen.getMinY(),gen.getGenDepth(),gen.getSeaLevel());
    }
    private boolean useGlobe() {
        if(!hasFixedPoles() || wrap().z().period()!=0 || Math.abs(centerZ)>poleDistance())return false;
        var axis=wrap().x();
        return axis.period()!=0 || Math.abs((long)centerX)<2L*poleDistance();
    }
    private void openGlobe() {
        if(globeImage==null || globeImage.isCompletedExceptionally()) {
            var state=random;
            var topology=wrap();
            int distance=poleDistance();
            globeImage=java.util.concurrent.CompletableFuture.supplyAsync(()->{
                try { return live==null ? GlobeRaster.sample(state,distance,topology,generator.getSeaLevel(),generator.getGenDepth()) : live.globe(); }
                catch(InterruptedException ex){Thread.currentThread().interrupt();throw new java.util.concurrent.CompletionException(ex);}
            },net.minecraft.Util.backgroundExecutor());
        }
        var view=resumeView;
        resumeView=null;
        minecraft.setScreen(new GlobeScreen(this,poleDistance(),wrap(),centerX,centerZ,live!=null,globeImage,view));
    }

    private int poleDistance() {
        if (live != null) return live.info == null ? 0 : live.info.pole();
        var settings = AtlasSettings.active;
        return settings.rift() != null && generator.stable(NoiseGeneratorSettings.OVERWORLD) ? settings.poleDistance() : 0;
    }
    private boolean hasFixedPoles() {
        return poleDistance() > 0 && (live == null ? AtlasSettings.active.fixedPoles() : live.info.fixedPoles());
    }
    private Button poleButton(int x, String label, int sign) {
        var button = addRenderableWidget(Button.builder(Component.literal(label), b -> {
            layer = AtlasRelief.Layer.TEMPERATURE;
            centerOn(0, sign * poleDistance());
        }).bounds(x,21,34,18).build());
        button.visible = hasFixedPoles();
        return button;
    }
    @Override protected void init() {
        // 首帧先取得多人服务器的维度信息。已知球面布局时跳过整张平面图的排队。
        if(firstView && useGlobe()) return;
        northButton = poleButton(6,"北极",-1);
        southButton = poleButton(width-40,"南极",1);
        globeButton=addRenderableWidget(Button.builder(Component.literal("地球仪"),b->openGlobe()).bounds(44,21,48,18).build());
        globeButton.visible=hasFixedPoles() && wrap().z().period()==0;
        if (live == null) {
            var weights=addRenderableWidget(Button.builder(Component.literal("地形设置"),b->minecraft.setScreen(new TerrainScreen(this)))
                    .bounds(width/2-33,21,66,18).build());
            weights.active=AtlasSettings.active.enabled();
        }
        int x = width/2 - (live == null ? 150 : 156);
        button(x,42,"图层",()->{layer=AtlasRelief.Layer.values()[(layer.ordinal()+1)%AtlasRelief.Layer.values().length]; restart(false);});
        button(x+45,28,"−",()->zoom(2)); button(x+75,28,"+",()->zoom(.5));
        if (live == null) {
            button(x+106,59,"回到中心",()->{centerX=centerZ=0;restart(true);});
            confirm=addRenderableWidget(Button.builder(Component.literal("选这里出生"),b->{
                AtlasSpawn.pending=new AtlasSpawn.Choice(((CreateWorldScreen)parent).getUiState().getTargetFolder(),seed,selectedX,selectedZ);
                onClose();
            }).bounds(x+168,height-23,77,20).build());
            confirm.active=!detail.isEmpty() && validSelection;
            button(x+248,53,"随机出生",()->{AtlasSpawn.pending=null;onClose();});
        } else {
            button(x+106,60,"我的位置",()->{
                if (minecraft.player != null) centerOn(minecraft.player.getBlockX(),minecraft.player.getBlockZ());
            });
            riftButton = button(x+169,49,"冰川裂谷",()->{
                var info = live.info;
                if (info != null && info.riftX() != AtlasProtocol.NO_RIFT) {
                    scale=32;
                    centerOn(info.riftX(),info.riftZ());
                }
            });
            riftButton.active = live.info != null && live.info.riftX() != AtlasProtocol.NO_RIFT;
            confirm=button(x+221,48,"传送",()->{
                if (validSelection) jump(this,selectedX,selectedZ);
            });
            updateJump(confirm,validSelection);
            button(x+272,40,"返回",this::onClose);
        }
        releaseTexture();
        if(sampler==null || sampler.isShutdown()) sampler=Executors.newSingleThreadExecutor(job->{
            Thread thread=new Thread(job,"BFW atlas terrain");
            thread.setDaemon(true);
            return thread;
        });
        drawnScale=0;
        texture=new DynamicTexture(Math.max(1,(width-12)/CELL),Math.max(1,(height-88)/CELL),true);
        texture.setFilter(false,false);
        textureId=minecraft.getTextureManager().register("bfw_atlas",texture);
        restart(true);
    }
    private AtlasWrap wrap() {
        return live != null && live.info != null ? live.info.wrap() : live==null ? previewWrap.forAtlas() : previewWrap;
    }
    private void clearJump() {
        if (live==null) return;
        detail="";
        validSelection=false;
        updateJump(confirm,false);
    }
    private void centerOn(int x, int z) {
        clearJump();
        centerX = x;
        centerZ = z;
        restart(true);
    }
    private void releaseTexture() {
        if(textureId!=null) minecraft.getTextureManager().release(textureId);
        textureId=null;
        texture=null;
    }
    @Override public void removed() {
        if(sampling!=null) sampling.cancel(true);
        if(sampler!=null) sampler.shutdownNow();
        releaseTexture();
    }

    private void restart(boolean moved) {
        if(moved) {
            if(sampling!=null) sampling.cancel(true);
            Grid target=new Grid(texture.getPixels().getWidth(),texture.getPixels().getHeight());
            grid=target;
            int originX=wx(0),originZ=wz(0),step=scale;
            var state=random;
            var lookup=biomes;
            var currentCache=cache;
            reproject(target,originX,originZ,step);
            sampling=sampler.submit(()->sampleGrid(target,originX,originZ,step,state,lookup,currentCache));
        }
        paintedRows=0;
        if(!moved) texture.getPixels().fillRect(0,0,grid.heights[0].length,grid.heights.length,0xff282315);
        texture.upload();
        stride=8; row=column=0;
    }
    private void reproject(Grid target,int originX,int originZ,int step) {
        var pixels=texture.getPixels();
        int w=target.heights[0].length,h=target.heights.length;
        int[] old=new int[w*h];
        if(drawnScale>0) {
            for(int z=0;z<h;z++) for(int x=0;x<w;x++) old[z*w+x]=pixels.getPixelRGBA(x,z);
        }
        int projectedX=wrap().x().near(originX,drawnOriginX);
        int projectedZ=wrap().z().near(originZ,drawnOriginZ);
        for(int z=0;z<h;z++) for(int x=0;x<w;x++) {
            int color=0xff282315;
            if(drawnScale>0) {
                int u=Math.floorDiv(projectedX+x*step-drawnOriginX,drawnScale);
                int v=Math.floorDiv(projectedZ+z*step-drawnOriginZ,drawnScale);
                if(u>=0 && u<w && v>=0 && v<h) color=old[v*w+u];
            }
            pixels.setPixelRGBA(x,z,color);
        }
        drawnOriginX=originX; drawnOriginZ=originZ; drawnScale=step;
    }
    private void zoom(double factor) {
        int next=(int)Math.clamp(scale*factor,2,6144);
        if(scale==next) return;
        clearJump();
        scale=next;
        restart(true);
    }
    private int wx(int col){return centerX+(col-grid.heights[0].length/2)*scale;}
    private int wz(int r){return centerZ+(r-grid.heights.length/2)*scale;}
    private void sampleGrid(Grid target,int originX,int originZ,int step, RandomState state, AtlasBiomes lookup, AtlasSampleCache<AtlasSurface> currentCache) {
        var bounds=live == null ? LevelHeightAccessor.create(generator.getMinY(),generator.getGenDepth()) : null;
        AtlasSampleCache.Sampler<AtlasSurface> source=(x,z)->AtlasSurface.sample(generator,bounds,state,lookup,x,z);
        int[][] values=target.heights;
        int[] points = new int[AtlasProtocol.LIMIT*2];
        try {
            // alpha.39: 远程先读取服务器范围，否则第一批样本会以界外坐标进入缓存。
            if (live != null && live.info == null) live.fetch(points,0,currentCache);
            var topology = wrap();
            for(int spacing=8;spacing>0;spacing/=2) {
                for(int r=0;r<values.length;r+=spacing) {
                    if (live != null) {
                        int count=0;
                        for (int c=0; c<values[r].length; c+=spacing) {
                            if (spacing<8 && r%(spacing*2)==0 && c%(spacing*2)==0) continue;
                            int x=topology.x().canonical(originX+c*step), z=topology.z().canonical(originZ+r*step);
                            if (currentCache.peek(x,z) != null) continue;
                            points[count++]=x;
                            points[count++]=z;
                            if (count == points.length) { live.fetch(points,count,currentCache); count=0; }
                        }
                        if (count>0) live.fetch(points,count,currentCache);
                    }
                    for(int c=0;c<values[r].length;c+=spacing) {
                        if(Thread.currentThread().isInterrupted()) return;
                        if(spacing<8 && r%(spacing*2)==0 && c%(spacing*2)==0) continue;
                        int x=topology.x().canonical(originX+c*step), z=topology.z().canonical(originZ+r*step);
                        var sample=live == null ? currentCache.get(x,z,source) : currentCache.peek(x,z);
                        target.samples[r][c]=sample;
                        values[r][c]=sample.floor();
                    }
                    target.readyRows++;
                }
            }
        } catch(InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch(RuntimeException e) {
            com.mojang.logging.LogUtils.getLogger().error("Could not sample the spawn atlas",e);
            target.failed=true;
        }
    }
    private boolean rowReady() {
        int ahead = scale>32 && row+stride<grid.heights.length ? 1 : 0;
        return paintedRows+ahead<grid.readyRows;
    }
    @Override public void tick() {
        if (live != null && (minecraft.level != live.level || minecraft.player == null)) { minecraft.setScreen(null); return; }
        if(firstView && (live==null || live.info!=null)) {
            firstView=false;
            if(useGlobe()) { openGlobe(); return; }
        }
        if(globeButton==null) return;
        northButton.visible = southButton.visible = hasFixedPoles();
        globeButton.visible=hasFixedPoles() && wrap().z().period()==0;
        if (riftButton != null) riftButton.active = live.info != null && live.info.riftX() != AtlasProtocol.NO_RIFT;
        if(stride==0 || texture==null || !rowReady()) return;
        long until=System.nanoTime()+7_000_000;
        int cols=grid.heights[0].length;
        do {
            int h=AtlasRelief.mapHeight(grid.heights,column,row,stride,scale);
            int west=AtlasRelief.mapHeight(grid.heights,Math.max(0,column-stride),row,stride,scale);
            int north=AtlasRelief.mapHeight(grid.heights,column,Math.max(0,row-stride),stride,scale);
            AtlasSurface sample=grid.samples[row][column];
            int argb=AtlasRelief.color(live == null ? generator.getSeaLevel() : live.info.sea(),wrap().x().canonical(wx(column)),wrap().z().canonical(wz(row)),h,west,north,scale*stride,layer,sample.biome(),
                    sample.floor(),sample.y(),sample.wet(),sample.temperature());
            int abgr=Integer.reverseBytes(argb)>>>8 | 0xff000000;
            texture.getPixels().fillRect(column,row,Math.min(stride,cols-column),Math.min(stride,grid.heights.length-row),abgr);
            column+=stride;
            if(column>=cols){column=0;row+=stride;paintedRows++;}
            if(row>=grid.heights.length){row=0;stride/=2;}
        } while(stride>0 && rowReady() && System.nanoTime()<until);
        texture.upload();
    }
    @Override public boolean mouseClicked(double mx,double my,int key) {
        if(super.mouseClicked(mx,my,key)) return true;
        if(texture==null)return false;
        int c=(int)(mx-6)/CELL,r=(int)(my-44)/CELL;
        if(mx<6 || my<44 || r>=grid.heights.length || c>=grid.heights[0].length || key!=0 && key!=1)return false;
        int x=wrap().x().canonical(wx(c)),z=wrap().z().canonical(wz(r));
        if (key==1) {
            panning=true; dragged=false; nextPanUpdate=0;
            panStartX=mx; panStartY=my; panCenterX=centerX; panCenterZ=centerZ;
            return true;
        }
        if (live==null && AtlasSettings.active.travelEnabled() && Math.abs(z)>poleDistance()) {
            detail="环游世界的出生点需在两极之间"; confirm.active=validSelection=false;
            return true;
        }
        AtlasSurface sample=grid.samples[r][c];
        selectedX=x;selectedZ=z;
        validSelection=dry(sample);
        if (live!=null) updateJump(confirm,validSelection);
        else confirm.active=validSelection;
        if(sample==null) { detail="此处正在采样";return true; }
        detail="已选 X "+x+"  Z "+z+"  Y "+sample.y()+"  "+(live==null && biomes.estimated()?"≈ ":"")+biomeName(sample)+(sample.wet()?"  水域":"");
        return true;
    }
    private void panTo(int x, int z) {
        int nextX = Math.clamp(wrap().x().canonical(x),-29000000,29000000);
        int nextZ = Math.clamp(wrap().z().canonical(z),-29000000,29000000);
        if (nextX!=centerX || nextZ!=centerZ) centerOn(nextX,nextZ);
    }
    @Override public boolean mouseDragged(double mx,double my,int key,double dx,double dy) {
        if (!panning || key!=1) return super.mouseDragged(mx,my,key,dx,dy);
        if (Math.hypot(mx-panStartX,my-panStartY)>=3) dragged=true;
        if (dragged && System.nanoTime()>=nextPanUpdate) {
            panTo(panCenterX-(int)Math.round((mx-panStartX)*scale/CELL),panCenterZ-(int)Math.round((my-panStartY)*scale/CELL));
            nextPanUpdate=System.nanoTime()+100_000_000L;
        }
        return true;
    }
    @Override public boolean mouseReleased(double mx,double my,int key) {
        if (!panning || key!=1) return super.mouseReleased(mx,my,key);
        panning=false;
        if (dragged) panTo(panCenterX-(int)Math.round((mx-panStartX)*scale/CELL),panCenterZ-(int)Math.round((my-panStartY)*scale/CELL));
        else panTo(wx((int)(panStartX-6)/CELL),wz((int)(panStartY-44)/CELL));
        return true;
    }
    @Override public void renderBackground(GuiGraphics g,int mx,int my,float delta) {
        g.fill(0,0,width,height,0xff152328);
        if(textureId==null)return;
        g.blit(textureId,6,44,CELL*grid.heights[0].length,CELL*grid.heights.length,0f,0f,grid.heights[0].length,grid.heights.length,grid.heights[0].length,grid.heights.length);
        if (hasFixedPoles()) {
            int pole = poleDistance();
            drawPole(g, -pole, "北极");
            drawPole(g, pole, "南极");
        }
        if(!detail.isEmpty()){
            int x=6+CELL*((wrap().x().near(selectedX,centerX)-centerX)/(scale)+grid.heights[0].length/2), y=44+CELL*((wrap().z().near(selectedZ,centerZ)-centerZ)/(scale)+grid.heights.length/2);
            if(x>=6 && x<width-6 && y>=44 && y<height-40){g.fill(x-3,y,x+5,y+2,-1);g.fill(x,y-3,x+2,y+5,-1);}
        }
        if (live != null && minecraft.player != null) {
            int px=minecraft.player.getBlockX(), pz=minecraft.player.getBlockZ();
            int x=6+(int)Math.floor((wrap().x().near(px,centerX)-(double)wx(0))*CELL/scale)+CELL/2;
            int z=44+(int)Math.floor((wrap().z().near(pz,centerZ)-(double)wz(0))*CELL/scale)+CELL/2;
            if (x>=6 && x<6+CELL*grid.heights[0].length && z>=44 && z<44+CELL*grid.heights.length) {
                g.fill(x-4,z-1,x+5,z+2,0xff241811); g.fill(x-1,z-4,x+2,z+5,0xff241811);
                g.fill(x-3,z,x+4,z+1,0xffffbd3c); g.fill(x,z-3,x+1,z+4,0xffffbd3c);
            }
            g.drawCenteredString(font,"我的位置  X "+wrap().x().canonical(px)+"  Z "+wrap().z().canonical(pz),width/2+24,26,0xffffce70);
        }
        String legend=switch(layer){
            case TERRAIN -> "地形 · 蓝海洋 / 绿低地 / 棕高原 / 白高山";
            case TEMPERATURE -> "地表温度 · 蓝冷 / 橙暖";
            case BIOMES -> (live==null && biomes.estimated()?"群系估算":"群系")+" · "+(live==null ? biomes.path() : "世界")+" · 移动指针看名称";
        };
        g.drawCenteredString(font,legend+"   每格 "+(scale)+" 方块"+(grid.failed?" · 采样中断":stride>0?" · 绘制中":""),width/2,7,-1);
        String footer=detail.isEmpty()?"左键查看地表 · 右键定位或拖动":detail;
        int c=Math.floorDiv(mx-6,CELL),r=Math.floorDiv(my-44,CELL);
        if((live==null || !validSelection) && (layer==AtlasRelief.Layer.BIOMES || layer==AtlasRelief.Layer.TEMPERATURE) && stride==0 && c>=0 && r>=0
                && c<grid.heights[0].length && r<grid.heights.length) {
            int x=wrap().x().canonical(wx(c)),z=wrap().z().canonical(wz(r)),y=grid.samples[r][c].y();
            if(x!=hoverX || y!=hoverY || z!=hoverZ){
                hoverName=biomeName(grid.samples[r][c]);
                hoverX=x;hoverY=y;hoverZ=z;
            }
            if(layer==AtlasRelief.Layer.TEMPERATURE) {
                int pole=poleDistance();
                String reference=pole>0
                        ? String.format(java.util.Locale.ROOT,"  纬度基准 %+.2f",SingleContinent.latitude(z,pole,hasFixedPoles())) : "";
                footer=String.format(java.util.Locale.ROOT,"X %d  Z %d  Y %d  地表温度 %+.2f%s",
                        x,z,y,grid.samples[r][c].temperature(),reference);
            } else footer="指针 X "+x+" Z "+z+" Y "+y+"  "+(live==null && biomes.estimated()?"≈ ":"")+hoverName;
        }
        g.drawCenteredString(font,footer,width/2,height-38,-1);
    }
    private void drawPole(GuiGraphics g, int poleZ, String name) {
        int x = 6 + (int)Math.floor((wrap().x().near(0,centerX) - (double)wx(0)) * CELL / scale) + CELL / 2;
        int y = 44 + (int)Math.floor((wrap().z().near(poleZ,centerZ) - (double)wz(0)) * CELL / scale) + CELL / 2;
        if (x < 10 || x + 6 + font.width(name) >= 6 + CELL * grid.heights[0].length
                || y < 50 || y + 5 >= 44 + CELL * grid.heights.length) return;
        g.fill(x-2,y-2,x+3,y+3,0xff163044);
        g.fill(x-1,y-1,x+2,y+2,0xffaefaff);
        g.drawString(font,name,x+5,y-4,0xffd7fcff);
    }
    @Override public void onClose(){minecraft.setScreen(parent);}
}
