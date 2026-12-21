package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

public record AtlasField(int channel, DensityFunction base, DensityFunction islands, DensityFunction regional) implements DensityFunction {
    public static final KeyDispatchDataCodec<AtlasField> CODEC = KeyDispatchDataCodec.of(
        RecordCodecBuilder.mapCodec(i -> i.group(Codec.intRange(0,7).fieldOf("channel").forGetter(AtlasField::channel),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("base").forGetter(AtlasField::base),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("islands", DensityFunctions.zero()).forGetter(AtlasField::islands),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("regional", DensityFunctions.zero()).forGetter(AtlasField::regional)
        ).apply(i, AtlasField::new)));

    @Override public double compute(FunctionContext p) {
        var s = AtlasSettings.active;
        var planet=s.planet();
        // alpha.65 岩檐与空气间没有地下水压。只排除崖面附近的高空含水格，
        // 否则原版会在檐下每隔几十格生成水平水片和挡水石板。
        if(channel==6) {
            if(planet!=null && p.blockY()>64) {
                int x=p.blockX(),z=p.blockZ();
                var site=HangingValleys.at(planet.valleys(),x,z);
                if(site!=null && site.arched() && Math.abs(site.along(x,z)-330)<245
                        && site.across(x,z)>290)return -1;
                if(site!=null && Math.abs(site.across(x,z))<710
                        && Math.abs(site.along(x,z))<499)return -1;
            }
            return base.compute(p);
        }
        if (channel == 5) {
            if (planet==null) return base.compute(p);
            var band=s.terrain().mountain();
            if (band.weight()==0) return 1;
            var q=band.size()==1 ? p : new SinglePointContext((int)Math.floor(p.blockX()/band.size()),0,
                    (int)Math.floor(p.blockZ()/band.size()));
            return base.compute(q)-.135*Math.log(band.weight());
        }
        if (channel == 4 && s.rift() != null) return base.compute(p);
        if (channel == 3 || channel == 4) {
            double mountain = channel == 3 && s.rift() != null ? 1-s.rift().weight(p.blockX(),p.blockZ()) : 1;
            if (mountain == 0) return 0;
            // 关闭自定义大陆布局时仍需保护原版海洋；两种布局都从群系所用的大陆度取值。
            double factor = landFraction(islands, p);
            if (factor == 0) return 0;
            double peak=base.compute(p);
            if (channel==3 && planet!=null) {
                int x=p.blockX(),z=p.blockZ();
                peak=planet.lift(x,z,peak);
                // 大陆度还包含群系噪声。仅在远离海岸的高原恢复因它而丢失的抬升量。
                if(factor<1 && s.geography().broad() && planet.zones()!=null) {
                    double land=PeakHeight.fade(planet.earth().cachedMargin(x,z),.016,.036);
                    double table=PeakHeight.fade(planet.zones().zone(x,z).plateau(),0,.30);
                    factor+=(1-factor)*land*table;
                }
            }
            return mountain*factor*peak;
        }
        if (!s.enabled()) return base.compute(p);
        // 7 只用于新版群系路由内部的噪声。外层裂谷权重、纬度和地形必须看真实坐标。
        // 维护提示：群系尺度要同时核对这里的气候采样和 AtlasBiomes 的区域选择，只改地图像素大小不会改变实景。
        boolean scaled=s.terrain().scaled();
        if(channel==7 && (!scaled || s.biomeSize()==1))return base.compute(p);
        double scale = channel == 0 ? s.continentSize() : channel==1 && scaled ? 1 : s.biomeSize();
        var q = channel==1 && scaled?p:new SinglePointContext((int)Math.floor(p.blockX()/scale),p.blockY(),(int)Math.floor(p.blockZ()/scale));
        if (channel == 0 && s.singleContinent()) {
            if (planet!=null) return planet.land(p.blockX(),p.blockZ(),
                    (x,z)->regional.compute(new SinglePointContext(x,0,z)),()->base.compute(q));
            return SingleContinent.land(q.blockX(),q.blockZ(),
                    (x,z)->regional.compute(new SinglePointContext(x,0,z)),()->base.compute(q));
        }
        double value = base.compute(q);
        if (channel == 0 && s.regionalContinents()) {
            // Broad land cores and basins survive the finer bays and peninsulas.
            value = 1.26 * regional.compute(q) + .32 * value - .12;
            if (s.islandFrequency() > 0 && value < .04 && value > -.84) {
                double shelf = ease(Math.clamp((value + .84) / .32, 0, 1))
                        * ease(Math.clamp((.04 - value) / .20, 0, 1));
                double crest = Math.max(0, islands.compute(q) - (.88 - .27 * Math.sqrt(s.islandFrequency())));
                value += shelf * Math.min(.68, 1.45 * crest);
            }
            return value;
        }
        if (channel == 0 && s.islandFrequency()>0 && value<.08) {
            double lift = Math.max(0, islands.compute(p) - (1.02-.22*Math.sqrt(s.islandFrequency())));
            value += Math.min(1, (.08-value)*5) * Math.min(.98, 2.5*lift);
        }
        if (channel==2 && planet!=null && Math.abs(p.blockZ())<.74*s.poleDistance()) {
            // 草原只引导湿度，温度和第三方的群系选择仍由各自的气候表决定。
            double grass=planet.grass(p.blockX(),p.blockZ());
            double local=value+grass*(-.22-value);
            // 在原草原分区结束前淡出，避免极圈湿度突变。
            double edge=Math.clamp((.74-Math.abs((double)p.blockZ())/s.poleDistance())/.1,0,1);
            if(planet.marine()!=null)local+=edge*(planet.marine().humidity(p.blockX(),p.blockZ(),local)-local);
            return planet.zones()==null?local:planet.zones().humidity(p.blockX(),p.blockY(),p.blockZ(),local,edge);
        }
        if (channel == 1) {
            if (s.singleContinent()) {
                // 台面抬升的部分温差由海拔换算吸收，防止整片高原被推到永久雪线以上。
                int climateY=p.blockY();
                if(s.geography().alpine() && planet!=null && planet.zones()!=null && climateY>170)
                    climateY=planet.zones().climateHeight(p.blockX(),climateY,p.blockZ());
                double baseTemp=SingleContinent.temperature(p.blockZ(),climateY,s.poleDistance(),value,s.coldWeight(),s.fixedPoles());
                if(planet!=null && planet.marine()!=null)
                    baseTemp=planet.marine().temperature(p.blockX(),p.blockY(),p.blockZ(),baseTemp);
                return planet==null || planet.zones()==null ? baseTemp :
                        planet.zones().temperature(p.blockX(),p.blockY(),p.blockZ(),baseTemp);
            }
            double latitude = Math.cos(Math.PI*p.blockZ()/s.poleDistance());
            return Math.clamp(.46*value+.81*latitude-Math.max(0,p.blockY()-110)*.0028 - .55 * (Math.log(s.coldWeight()) / Math.log(2)), -1.65,1.4);
        }
        return value;
    }
    private static final ThreadLocal<HorizontalCache.Tile> COAST =
            ThreadLocal.withInitial(() -> new HorizontalCache.Tile(32));

    private static double landFraction(DensityFunction continents, FunctionContext p) {
        int x = p.blockX(), z = p.blockZ();
        int cellX = x & ~3, cellZ = z & ~3;
        HorizontalCache.Tile tile = COAST.get();
        double local = tile.interpolate(continents, cellX, cellZ, 4, 0, 0);
        // 在本地海洋气候格内直接归零，防止相邻陆地通过插值抬起窄海湾。
        if (local <= -0.19) return 0.0;
        double c = tile.interpolate(continents, cellX, cellZ, 4, x & 3, z & 3);
        // 海岸留出潮滩，沿陆地方向平滑恢复；完全内陆时保留原有峰高。
        return ease(Math.clamp((c + 0.16) / 0.28, 0.0, 1.0));
    }

    private static double ease(double t) {
        return t*t*(3-2*t);
    }
    @Override public void fillArray(double[] a,ContextProvider c){c.fillAllDirectly(a,this);}
    @Override public DensityFunction mapAll(Visitor v){return v.apply(new AtlasField(channel,base.mapAll(v),islands.mapAll(v),regional.mapAll(v)));}
    @Override public double minValue(){return Math.min(-2,base.minValue());}
    @Override public double maxValue(){return Math.max(2,base.maxValue()+1);}
    @Override public KeyDispatchDataCodec<AtlasField> codec(){return CODEC;}
}
