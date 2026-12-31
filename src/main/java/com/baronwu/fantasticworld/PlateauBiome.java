package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.*;

/**
 * alpha.103 区域采样完成后决定高原、冰冠和风蚀群系。预览和区块共用同一套边界。
 * 坐标以四格为单位。气候兼容只保留上游已经选中的群系，不跨区域拼接候选。
 */
public final class PlateauBiome {
    public static final ResourceKey<Biome> KEY=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"plateau"));

    // alpha.85 冰冠峰脊自带降雪温度和独立草色。只在上部山坡取代草甸。
    public static final ResourceKey<Biome> ICE=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"ice_crown"));

    // alpha.91 风蚀沙漠自带干热气候与陶瓦层理。aeolianBiome 可改交还原版 badlands/desert。
    public static final ResourceKey<Biome> DESERT=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"aeolian_desert"));

    // alpha.111 远景只保留四格群系编号。两座湖各取深水、中层和浅岸三个代表色。
    public static final java.util.List<ResourceKey<Biome>> LAKES=java.util.stream.Stream.of(
            "tarn_deep","tarn","tarn_shore","glacial_lake_deep","glacial_lake","glacial_lake_shore")
            .map(id->ResourceKey.create(Registries.BIOME,ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,id)))
            .toList();

    private record LakeBand(int level,int palette) {
        static LakeBand at(Planet p,int x,int z) {
            if(!p.options().valley().expedition())return null;
            var site=HangingValleys.at(p.valleys(),x,z);
            if(site==null || !site.crests() || !site.valleyScale().expedition())return null;
            var r=site.divide();
            double a=site.along(x,z)/r.scale(),b=site.across(x,z)/r.scale();
            var m=site.relief().massif();
            var lake=a<80?m.tarn:m.lowLake;
            double distance=lake.distance(a,b);
            if(distance>1.08)return null;
            // 给四格群系采样的抖动留一格余量，河道和高原冰湖不参与混色。
            // 湖口的水床可以由溢流道接管，颜色仍以完整湖盆为准。否则四格群系
            // 会在交汇处透出旧河流或林地的蓝色，远景沿水流出现一条变色带。
            double d=Math.abs(b-r.center(site,a,r.arm(site,a,b)));
            var water=lake.basin(site,a,b,d);
            if(water==null || water.bank()>1.1)return null;
            return new LakeBand(lake.level(),(lake.high()?0:3)+(distance<.36?0:distance<.71?1:2));
        }
    }

    private static Holder<Biome> lakeChoice(Planet p,int x,int h,int z,Holder<Biome> original) {
        if(h<64 || h>1308 || !p.options().valley().expedition())return null;
        var column=CACHE.get();
        column.at(p,x,z);
        var band=column.lakes[(x&3)+4*(z&3)];
        // 最深湖底约 32 格。湖面上下各加一个群系单元，不能把洞穴和整座山改成湖。
        if(band==null || h>band.level+6 || h<band.level-36 || original.getKey()==null)return null;
        var key=LAKES.get(band.palette);
        if(original.is(key))return original;
        var lookup=original.unwrapLookup();
        return lookup==null?null:lookup.get(key).orElse(null);
    }

    private static ResourceKey<Biome> desertKey(String choice) {
        return switch(choice) {case "badlands"->Biomes.BADLANDS;case "desert"->Biomes.DESERT;default->DESERT;};
    }

    // alpha.92 第三方群系覆盖权重：0 全保留（旧兼容行为），4 全覆盖（新世界默认，保证沙漠群系与层理）。
    // 中间值用低频噪声（约 1024 格波长）成片判定，避免棋盘格群系边界。冰冠分支本就强制覆盖，不受此权重影响。
    static boolean overrideThirdParty(Planet planet,int x,int z) {
        double w=AtlasSettings.active.biomeOverride();
        if(w>=4)return true;
        if(w<=0)return false;
        return Planet.noise(x/256.,z/256.,planet.seed()^0xB10L)*.5+.5<w/4;
    }

    private enum Belt { OUTSIDE, TABLE, SHOULDER, MOUNTAIN }
    private static Belt classify(Planet planet,int x,int z) {
        if (Math.abs(z)>=.74*planet.pole()) return Belt.OUTSIDE;
        var zones=planet.zones();
        var zone=zones.zone(x,z);
        if (zone.plateau()<.87 || zone.fjord()>.02 || planet.earth().margin(x,z)<.02
                || zones.section(x,z).weight()>.10) return Belt.OUTSIDE;
        if (zones.alpineFlanks() && zone.range()>.008 && zones.trail(x,z)>.24) return Belt.SHOULDER;
        return zone.range()<.36 ? Belt.TABLE : Belt.MOUNTAIN;
    }

    static boolean tableAt(Planet planet,int x,int z) {
        return classify(planet,x,z)==Belt.TABLE;
    }

    // 区块内 16 个群系列跨高度复用，不缓存来自注册表的 Holder。
    private static final ThreadLocal<Columns> CACHE=ThreadLocal.withInitial(Columns::new);
    private static final class Columns {
        Planet owner;
        final long[] keys=new long[16];
        final LakeBand[] lakes=new LakeBand[16];
        final int[] coldFloor=new int[16];
        final Belt[] belts=new Belt[16];
        Belt at(Planet planet,int x,int z) {
            if (owner!=planet) {
                java.util.Arrays.fill(belts,null);
                owner=planet;
            }
            int i=(x&3)+4*(z&3);
            long key=((long)x<<32)|Integer.toUnsignedLong(z);
            if (belts[i]==null || keys[i]!=key) {
                int bx=QuartPos.toBlock(x),bz=QuartPos.toBlock(z);
                belts[i]=classify(planet,bx,bz);
                lakes[i]=LakeBand.at(planet,bx,bz);
                coldFloor[i]=AlpineClimate.biomeFloor(planet,bx,bz);
                keys[i]=key;
            }
            return belts[i];
        }
    }

    public static Holder<Biome> region(MultiNoiseBiomeSource source,Climate.Sampler sampler,int x,int y,int z) {
        return AtlasBiomes.scaledRegion(source,sampler,x,y,z);
    }

    // alpha.111 外层注入结束后只复核湖水和风蚀区，避免重跑整套山地选择。
    public static Holder<Biome> afterRegion(int x,int y,int z,Holder<Biome> original) {
        var planet=AtlasSettings.active.planet();
        if(planet==null || planet.zones()==null)return original;
        var lake=lakeChoice(planet,x,QuartPos.toBlock(y),z,original);
        if(lake!=null)return lake;
        if(!planet.options().useGardens()
                || QuartPos.toBlock(y)<56 || original.is(DESERT))return original;
        var selected=desertChoice(planet,x,QuartPos.toBlock(y),z,original);
        return selected==null?original:selected;
    }

    // 没命中风蚀区时返回 null，由调用者决定是否继续匹配山地。
    private static Holder<Biome> desertChoice(Planet planet,int x,int h,int z,Holder<Biome> original) {
        // alpha.91 风蚀沙漠是独立地貌，不受 plateauPeaks 门控。足迹内只替换地表群系，
        // 保留洞穴群系；权重阈值 .30 让群系边界略宽于地形过渡带，避免崖脚露出原群系草色。
        // alpha.92 第三方群系按 biomeOverrideWeight 覆盖，默认 4 保证「有沙漠地形必有沙漠群系」。
        // alpha.93 多斑块取主导沙漠。
        int dbx=QuartPos.toBlock(x), dbz=QuartPos.toBlock(z);
        var desert=planet.zones().dominant(dbx,dbz);
        if(desert!=null && h>=56 && original.getKey()!=null
                && (original.getKey().location().getNamespace().equals("minecraft") || overrideThirdParty(planet,x,z))
                && !ClimateHabitat.underground(original)
                && desert.weight(dbx,dbz)>=.30) {
            var lookup=original.unwrapLookup();
            if(lookup!=null)return lookup.get(desertKey(planet.options().aeolianBiome())).<Holder<Biome>>map(b->b).orElse(original);
        }
        return null;
    }

    public static Holder<Biome> choose(int x,int y,int z,Holder<Biome> original) {
        int h=QuartPos.toBlock(y);
        Planet planet=AtlasSettings.active.planet();
        if (planet==null || planet.zones()==null) return original;
        var lake=lakeChoice(planet,x,h,z,original);
        if(lake!=null)return lake;
        var desert=desertChoice(planet,x,h,z,original);
        if(desert!=null)return desert;
        if (!planet.zones().plateauPeaks()) return original;
        // 先处理真正处于雪线以上的山坡，再交给旧的台面和群系模组规则。
        // 高度只算一次。保留地下和洞穴群系；不再让暖草甸延伸到积雪中间。
        if(h>=208 && planet.options().valley().snowBelts()) {
            var column=CACHE.get();
            column.at(planet,x,z);
            if(h>=column.coldFloor[(x&3)+4*(z&3)] && original.getKey()!=null
                    && !ClimateHabitat.underground(original)) {
                if(ClimateHabitat.keep(original,true))return original;
                var lookup=original.unwrapLookup();
                if(lookup!=null)return lookup.get(ICE).<Holder<Biome>>map(b->b).orElse(original);
            }
        }
        double scale=planet.options().plateau().height();
        // 维护提示：低海拔繁茂洞穴替换仅针对旧冰崖。新山谷保留原群系，以便其他模组按自身群系规则布置植被。
        if(h<116+324*scale) {
            if(h<80||planet.valleys().isEmpty())return original;
            int bx=QuartPos.toBlock(x),bz=QuartPos.toBlock(z);
            var site=HangingValleys.at(planet.valleys(),bx,bz);
            if(site==null || site.valley() || Math.abs(site.across(bx,bz))>145 || Math.abs(site.along(bx,bz))>208)
                return original;
            var c=CliffProfile.at(site,bx,bz);
            if(c==null||c.wall()>-18||c.wall()< -115||h<c.floor()-10||h>c.floor()+72
                    ||original.getKey()==null||!original.getKey().location().getNamespace().equals("minecraft")
                    ||original.is(Biomes.DEEP_DARK)||original.is(Biomes.DRIPSTONE_CAVES))return original;
            var lookup=original.unwrapLookup();
            return lookup==null ? original : lookup.get(Biomes.LUSH_CAVES).<Holder<Biome>>map(b->b).orElse(original);
        }
        var belt=CACHE.get().at(planet,x,z);
        double upper=760+470*(scale-1);
        if (belt==Belt.OUTSIDE || (h>upper && belt==Belt.TABLE)) return original;
        // alpha.92 台面群系同样受 biomeOverrideWeight 控制；权重 0 时保留第三方群系（旧行为）。
        // 即使处在台面高度内，也不能把整合包标为地下的群系改成草甸。
        if (original.getKey()==null
                || AtlasSettings.active.climateHabitats() && ClimateHabitat.underground(original)
                || (!original.getKey().location().getNamespace().equals("minecraft") && !overrideThirdParty(planet,x,z))
                || original.is(Biomes.LUSH_CAVES) || original.is(Biomes.DRIPSTONE_CAVES)
                || original.is(Biomes.DEEP_DARK)) return original;
        ResourceKey<Biome> target;
        // 山脚与台面共用雨带。山腰交给石峰，上段进入雪峰气候。
        if (h<=upper || belt==Belt.SHOULDER && h<=upper+124) target=KEY;
        else target=h<840 ? Biomes.STONY_PEAKS : Biomes.JAGGED_PEAKS;
        // alpha.103 风蚀沙漠和山脊裸岩仍服从原来的专用规则。
        if(target==KEY && ClimateHabitat.keep(original,false))return original;
        var lookup=original.unwrapLookup();
        return lookup==null ? original : lookup.get(target).<Holder<Biome>>map(b->b).orElse(original);
    }
}
