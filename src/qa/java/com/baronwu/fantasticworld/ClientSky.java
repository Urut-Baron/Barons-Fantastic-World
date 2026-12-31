package com.baronwu.fantasticworld;
import java.nio.file.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.renderer.BiomeColors;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public class ClientSky {
    static boolean sent;
    static int ticks;
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) throws Exception {
        var mc=Minecraft.getInstance();
        if(!sent && mc.screen instanceof TitleScreen && mc.getOverlay()==null){
            sent=true;
            var settings=new LevelSettings("BFW alpine",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.options.renderDistance().set(3);
            mc.options.simulationDistance().set(5);
            mc.createWorldOpenFlows().createFreshLevel("alpine111",settings,new WorldOptions(487361L,false,false),
                    WorldPresets::createNormalWorldDimensions,mc.screen);
        }
        if(mc.level==null || mc.player==null || ++ticks!=90)return;
        var p=AtlasSettings.active.planet();
        if(p==null || p.seed()!=487361L || !p.options().valley().expedition())throw new AssertionError("world settings");
        BlockPos pos=new BlockPos(1824,550,2282);
        BlockAndTintGetter getter=(BlockAndTintGetter)java.lang.reflect.Proxy.newProxyInstance(
                ClientSky.class.getClassLoader(),new Class[]{BlockAndTintGetter.class},(o,m,a)->0x86b65d);
        int grass=BiomeColors.getAverageGrassColor(getter,pos);
        int outside=BiomeColors.getAverageGrassColor(getter,new BlockPos(1824,65,2282));
        int leaves=BiomeColors.getAverageFoliageColor(getter,pos);
        if(grass!=0xafe2bf || outside!=0x86b65d || leaves!=outside)throw new AssertionError("wrong tint "+Integer.toHexString(grass));
        var s=p.valleys().get(0);
        var group=s.relief().massif();
        var palette=new java.util.HashSet<Integer>();
        for(var key:PlateauBiome.LAKES) {
            var biome=mc.level.registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME)
                    .getHolderOrThrow(key).value();
            palette.add(biome.getWaterColor());
        }
        if(palette.size()!=6 || palette.contains(0x3f76e4))throw new AssertionError("bad lake registry");
        int hi=0,lo=0;
        for(var lake:java.util.List.of(group.tarn,group.lowLake)) {
            double k=s.divide().scale();
            int x=s.x(lake.a()*k,lake.b()*k);
            int z=s.z(lake.a()*k,lake.b()*k);
            int c=BiomeColors.getAverageWaterColor(getter,new BlockPos(x,lake.level(),z));
            if(c!=lake.color(0))throw new AssertionError("missing water tint "+Integer.toHexString(c));
            if(lake.high())hi=c;else lo=c;
        }
        int ordinary=BiomeColors.getAverageWaterColor(getter,pos);
        if(hi==lo || ordinary!=outside)throw new AssertionError("lake palette");
        String result="ALPINE CLIENT 487361 grass="+Integer.toHexString(grass)+" outside="+Integer.toHexString(outside)+" leaves="+Integer.toHexString(leaves)+" tarn="+Integer.toHexString(hi)+" valley="+Integer.toHexString(lo)+" water="+Integer.toHexString(ordinary)+" palette="+palette;
        System.out.println(result);
        Files.writeString(Path.of("alpine.txt"),result);
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            try {
                var site=p.valleys().get(3);
                var level=server.overworld();
                walk(level,site,false);
                walk(level,site,true);
                int water=0,air=0;
                for(int a=-132;a<536;a+=2) {
                    var r=site.divide();
                    double k=r.scale(),b=HangingFalls.axis(site,a);
                    int x=site.x(a*k,b*k),z=site.z(a*k,b*k);
                    var w=Meltwater.at(r,site,site.along(x,z)/k,site.across(x,z)/k);
                    if(w==null) {air++;continue;}
                    var base=new BlockPos(x,w.level(),z);
                    level.getChunk(x>>4,z>>4);
                    for(int j=w.level();j<=Math.max(w.level(),w.fall());j++) {
                        if(level.getBlockState(base.atY(j)).isAir())air++;
                        else if(!level.getFluidState(base.atY(j)).isEmpty())water++;
                    }
                }
                System.out.println("FIELD falls water="+water+" air="+air);
                if(air>0)throw new AssertionError("dry waterfall");
                Files.writeString(Path.of("walk.txt"),"Both passes and three falls OK");
            }catch(Throwable e){e.printStackTrace();}finally{mc.execute(mc::stop);}
        });
    }
    private record Cell(int x,int z) {}
    private static int sample(net.minecraft.server.level.ServerLevel level,Cell c) {
        int x=c.x,z=c.z;
        int y=level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        var p=new BlockPos.MutableBlockPos(x,y,z);
        if(level.getBlockState(p).is(net.minecraft.world.level.block.Blocks.SNOW))p.move(net.minecraft.core.Direction.DOWN);
        var ground=level.getBlockState(p);
        if(!ground.isCollisionShapeFullBlock(level,p) || ground.is(net.minecraft.tags.BlockTags.LOGS)
                || !ground.getFluidState().isEmpty())return -9999;
        int height=(p.getY()+1)*8;
        for(int i=1;i<=3;i++) {
            p.move(net.minecraft.core.Direction.UP);
            var state=level.getBlockState(p);
            if(i==1 && state.is(net.minecraft.world.level.block.Blocks.SNOW))
                height+=state.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS)-1;
            else if(!state.getFluidState().isEmpty() || !state.getCollisionShape(level,p).isEmpty())return -9999;
        }
        return height;
    }
    static void walk(net.minecraft.server.level.ServerLevel level,HangingValleys.Site s,boolean outer) throws Exception {
        var r=s.divide();
        var t=s.relief().massif().traverse;
        double k=r.scale();
        var scan=new java.util.LinkedHashSet<Cell>();
        Cell start=null,end=null;
        for(int a=outer?AlpineShoulder.START:AlpineTraverse.START;a>=(outer?AlpineShoulder.PASS:AlpineTraverse.PASS);a--){
            double b=outer?AlpineShoulder.ridge(s,r,a):t.ridge(s,r,a);
            var center=new Cell(s.x(a*k,b*k),s.z(a*k,b*k));
            if(start==null)start=center;
            end=center;
            for(int dx=-11;dx<=11;dx++)for(int dz=-11;dz<=11;dz++)
                scan.add(new Cell(center.x+dx,center.z+dz));
        }
        var points=new java.util.HashMap<Cell,Integer>();
        var chunks=new java.util.HashSet<ChunkPos>();
        System.out.println("FIELD outer="+outer+" start="+start+" end="+end+" samples="+scan.size());
        for(var c:scan) {
            var cp=new ChunkPos(c.x>>4,c.z>>4);
            if(chunks.add(cp)){
                level.getChunk(cp.x,cp.z);
                if(chunks.size()%40==0)System.out.println("FIELD chunks="+chunks.size());
            }
        }
        for(var c:scan)points.put(c,sample(level,c));
        System.out.println("FIELD chunks="+chunks.size()+" start="+points.get(start)+" end="+points.get(end));
        var queue=new java.util.ArrayDeque<Cell>();var parent=new java.util.HashMap<Cell,Cell>();
        for(var c:scan)if(points.get(c)>0 && c.equals(start)){
            parent.put(c,null);queue.add(c);
        }
        Cell near=null;
        double left=Double.MAX_VALUE;
        while(!queue.isEmpty()){
            var c=queue.removeFirst();
            double distance=Math.hypot(c.x-end.x,c.z-end.z);
            if(distance<left){left=distance;near=c;}
            if(c.equals(end))break;
            for(var n:java.util.List.of(new Cell(c.x-1,c.z),new Cell(c.x+1,c.z),new Cell(c.x,c.z-1),new Cell(c.x,c.z+1))){
                if(parent.containsKey(n) || !points.containsKey(n) || points.get(n)<0)continue;
                if(Math.abs(points.get(n)-points.get(c))>8)continue;
                parent.put(n,c);queue.add(n);
            }
        }
        var path=new java.util.ArrayList<Cell>();
        for(Cell c=near;c!=null;c=parent.get(c))path.add(c);
        java.util.Collections.reverse(path);
        System.out.println("FIELD walk="+(path.size()-1)+" left="+left+" reached="+near);
        try(var out=Files.newBufferedWriter(Path.of(outer?"walk2.tsv":"walk.tsv"))){
            for(int i=0;i<path.size();i++) {
                var c=path.get(i);
                if(i%7==0 || i==path.size()-1)System.out.println("BFW_PATH "+outer+" "+i+" "+c.x+" "+points.get(c)/8.0+" "+c.z);
                out.write(c.x+"\t"+points.get(c)/8.0+"\t"+c.z+"\n");
            }
        }
        if(left>0)throw new AssertionError("broken ridge");
    }
}
