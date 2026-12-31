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
        mc.stop();
    }
}
