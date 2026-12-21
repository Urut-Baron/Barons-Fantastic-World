package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** A finite fault with a widening outlet, in a seed-oriented local coordinate system. */
public record RegionalRift(DensityFunction layout, DensityFunction detail, DensityFunction meander, DensityFunction spur, boolean weight) implements DensityFunction {
    public static final KeyDispatchDataCodec<RegionalRift> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("layout").forGetter(RegionalRift::layout),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("detail").forGetter(RegionalRift::detail),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("meander", net.minecraft.world.level.levelgen.DensityFunctions.zero()).forGetter(RegionalRift::meander),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("spur", net.minecraft.world.level.levelgen.DensityFunctions.zero()).forGetter(RegionalRift::spur),
                    Codec.BOOL.fieldOf("weight").forGetter(RegionalRift::weight)
            ).apply(instance, RegionalRift::new)));

    private static double smooth(double start, double end, double value) {
        double t = Math.clamp((value - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    private static final ThreadLocal<HorizontalCache.Tile> WARP = ThreadLocal.withInitial(HorizontalCache.Tile::new);

    @Override public double compute(FunctionContext point) {
        int blockX = point.blockX(), blockZ = point.blockZ();
        var icecrown = AtlasSettings.active.rift();
        if (icecrown != null) {
            double influence = icecrown.weight(blockX,blockZ);
            if (weight || influence == 0) return influence;
            double h=icecrown.height(blockX,blockZ,meander.compute(point),detail.compute(point),spur.compute(point));
            var settings=AtlasSettings.active;
            if(settings.planet()==null)return h;
            if(settings.geography().hangingValleys())
                h=CanyonRock.sculpt(settings.planet().seed(),blockX,blockZ,h,smooth(.1,.76,influence));
            // 固定裂谷河床 Y61，只放大两岸的相对高差。
            // 维护提示：以基准水位为锚点缩放露出部分，不能直接乘整个高度，否则水下地形也会漂移。
            return h+Math.max(0,h-61)*(settings.terrain().rift().height()-1);
        }
        double x = blockX, z = blockZ;
        boolean regional = AtlasSettings.active.enabled() && AtlasSettings.active.regionalContinents();
        if (regional) {
            int px = Math.floorDiv(blockX, 4), pz = Math.floorDiv(blockZ, 4);
            int subX = Math.floorMod(blockX, 4), subZ = Math.floorMod(blockZ, 4);
            HorizontalCache.Tile tile = WARP.get();
            x += 1450 * tile.interpolate(layout, px + 6723, pz, 1, subX, subZ);
            z += 1450 * tile.interpolate(layout, px, pz - 8291, 1, subX, subZ);
        }
        int cx = (int)Math.floor((x + 1024) / 2048) * 2048;
        int cz = (int)Math.floor((z + 1024) / 2048) * 2048;
        double dx = x - cx, dz = z - cz;
        if (dx * dx + dz * dz > 1000 * 1000) return 0;
        double seed = layout.compute(new SinglePointContext(cx, 0, cz));
        double angle = seed * 9;
        double along = dx * Math.cos(angle) + dz * Math.sin(angle);
        double lateral = dz * Math.cos(angle) - dx * Math.sin(angle);
        double progress = smooth(-500, 500, along);
        double extent = Math.hypot(along / 885, lateral / 730);
        if (weight && regional) {
            double prominence = layout.compute(new SinglePointContext(cx - 837, 0, cz + 1249));
            double edge = extent + .13 * meander.compute(point);
            return smooth(-.40, .20, prominence) * (1 - smooth(.44, .98, edge))
                    * (1 - smooth(850, 1000, Math.hypot(dx, dz)));
        }
        if (weight) return 1 - smooth(.76, 1, extent);
        double rock = detail.compute(point);
        double spurNoise = spur.compute(point);
        double regionalBend = meander.compute(point);
        double across = lateral - (104 * regionalBend + 18 * rock);
        double width = 24 + 138 * progress * progress + 12 * spurNoise;
        double bank = Math.abs(across) - width;
        double variant = layout.compute(new SinglePointContext(cx + 373, 0, cz - 219));
        double slopeVariant = layout.compute(new SinglePointContext(cx - 199, 0, cz + 431));
        double outletFloor = variant > 0 ? 139 : 70;
        double floor = 66 + (outletFloor - 66) * progress + rock * 6;
        double head = 1 - smooth(20, 625, along);
        double shoulder = smooth(2, 345, bank);
        double roughness = smooth(0, 55, bank);
        if (across >= 0) {
            double crossRise = slopeVariant < .15 ? 102 : 41;
            double longRise = slopeVariant > -.15 ? 97 : 35;
            return floor + head * (shoulder * (crossRise + (1 - progress) * longRise)
                    + roughness * (10 * rock + 4 * spurNoise));
        }
        // A broad buttress reaches the crest from the outlet. Deeper inside the
        // canyon, independent noise fields break the face into scarps and spurs.
        double approach = smooth(-205, 340, along + 68 * regionalBend);
        double bluff = smooth(-5, 67 + 90 * approach, bank);
        double broadBack = smooth(14, 395 + 40 * regionalBend, bank);
        double summit = 200 + 42 * regionalBend + 20 * rock;
        return floor + head * (bluff * (118 - 90 * approach) + broadBack * summit
                + roughness * (16 * rock + 7 * spurNoise));

    }

    @Override public void fillArray(double[] values, ContextProvider contexts) { contexts.fillAllDirectly(values, this); }
    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new RegionalRift(layout.mapAll(visitor), detail.mapAll(visitor), meander.mapAll(visitor), spur.mapAll(visitor), weight));
    }
    @Override public double minValue() { return weight ? 0 : -128; }
    @Override public double maxValue() { return weight ? 1 : 1024; }
    @Override public KeyDispatchDataCodec<RegionalRift> codec() { return CODEC; }
}
