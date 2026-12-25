package com.baronwu.fantasticworld;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.*;

/** 与地图共用同一套台面边界。群系坐标以四格为单位。 */
public final class PlateauBiome {
    public static final ResourceKey<Biome> KEY=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"plateau"));

    // alpha.85 冰冠峰脊自带降雪温度和独立草色。只在上部山坡取代草甸。
    public static final ResourceKey<Biome> ICE=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"ice_crown"));

    // alpha.91 风蚀沙漠自带干热气候与陶瓦层理。aeolianBiome 可改交还原版 badlands/desert。
    public static final ResourceKey<Biome> DESERT=ResourceKey.create(Registries.BIOME,
            ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"aeolian_desert"));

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
                coldFloor[i]=AlpineClimate.biomeFloor(planet,bx,bz);
                keys[i]=key;
            }
            return belts[i];
        }
    }

    public static Holder<Biome> region(MultiNoiseBiomeSource source,Climate.Sampler sampler,int x,int y,int z) {
        return AtlasBiomes.scaledRegion(source,sampler,x,y,z);
    }

    public static Holder<Biome> choose(int x,int y,int z,Holder<Biome> original) {
        int h=QuartPos.toBlock(y);
        Planet planet=AtlasSettings.active.planet();
        if (planet==null || planet.zones()==null) return original;
        // alpha.91 风蚀沙漠是独立地貌，不受 plateauPeaks 门控。足迹内只替换地表群系，
        // 保留洞穴群系；权重阈值 .30 让群系边界略宽于地形过渡带，避免崖脚露出原群系草色。
        // alpha.92 第三方群系按 biomeOverrideWeight 覆盖，默认 4 保证「有沙漠地形必有沙漠群系」。
        // alpha.93 多斑块取主导沙漠。
        int dbx=QuartPos.toBlock(x), dbz=QuartPos.toBlock(z);
        var desert=planet.zones().dominant(dbx,dbz);
        if(desert!=null && h>=56 && original.getKey()!=null
                && (original.getKey().location().getNamespace().equals("minecraft") || overrideThirdParty(planet,x,z))
                && !original.is(net.neoforged.neoforge.common.Tags.Biomes.IS_CAVE)
                && !original.is(net.neoforged.neoforge.common.Tags.Biomes.IS_UNDERGROUND)
                && !original.is(Biomes.LUSH_CAVES) && !original.is(Biomes.DRIPSTONE_CAVES)
                && !original.is(Biomes.DEEP_DARK)
                && desert.weight(dbx,dbz)>=.30) {
            var lookup=original.unwrapLookup();
            if(lookup!=null)return lookup.get(desertKey(planet.options().aeolianBiome())).<Holder<Biome>>map(b->b).orElse(original);
        }
        if (!planet.zones().plateauPeaks()) return original;
        // 先处理真正处于雪线以上的山坡，再交给旧的台面和群系模组规则。
        // 高度只算一次。保留地下和洞穴群系；不再让暖草甸延伸到积雪中间。
        if(h>=208 && planet.options().valley().snowBelts()) {
            var column=CACHE.get();
            column.at(planet,x,z);
            if(h>=column.coldFloor[(x&3)+4*(z&3)] && original.getKey()!=null
                    && !original.is(net.neoforged.neoforge.common.Tags.Biomes.IS_CAVE)
                    && !original.is(net.neoforged.neoforge.common.Tags.Biomes.IS_UNDERGROUND)
                    && !original.is(Biomes.LUSH_CAVES) && !original.is(Biomes.DRIPSTONE_CAVES)
                    && !original.is(Biomes.DEEP_DARK)) {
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
        if (original.getKey()==null
                || (!original.getKey().location().getNamespace().equals("minecraft") && !overrideThirdParty(planet,x,z))
                || original.is(Biomes.LUSH_CAVES) || original.is(Biomes.DRIPSTONE_CAVES)
                || original.is(Biomes.DEEP_DARK)) return original;
        ResourceKey<Biome> target;
        // 山脚与台面共用雨带。山腰交给石峰，上段进入雪峰气候。
        if (h<=upper || belt==Belt.SHOULDER && h<=upper+124) target=KEY;
        else target=h<840 ? Biomes.STONY_PEAKS : Biomes.JAGGED_PEAKS;
        var lookup=original.unwrapLookup();
        return lookup==null ? original : lookup.get(target).<Holder<Biome>>map(b->b).orElse(original);
    }
}
