package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** A finite fault with a widening outlet, in a seed-oriented local coordinate system. */
public record RegionalRift(DensityFunction layout, DensityFunction detail, boolean weight) implements DensityFunction {
    public static final KeyDispatchDataCodec<RegionalRift> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("layout").forGetter(RegionalRift::layout),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("detail").forGetter(RegionalRift::detail),
                    Codec.BOOL.fieldOf("weight").forGetter(RegionalRift::weight)
            ).apply(instance, RegionalRift::new)));

    private static double smooth(double start, double end, double value) {
        double t = Math.clamp((value - start) / (end - start), 0, 1);
        return t * t * (3 - 2 * t);
    }

    @Override public double compute(FunctionContext point) {
        int x = point.blockX(), z = point.blockZ();
        int cx = Math.floorDiv(x + 1024, 2048) * 2048;
        int cz = Math.floorDiv(z + 1024, 2048) * 2048;
        int dx = x - cx, dz = z - cz;
        if (dx * dx + dz * dz > 1000 * 1000) return 0;
        double seed = layout.compute(new SinglePointContext(cx, 0, cz));
        double angle = seed * 9;
        double along = dx * Math.cos(angle) + dz * Math.sin(angle);
        double lateral = dz * Math.cos(angle) - dx * Math.sin(angle);
        double progress = smooth(-500, 500, along);
        double bend = 46 * Math.sin(along / 170 + angle) + 22 * Math.sin(along / 91);
        double across = lateral - bend;
        double extent = Math.hypot(along / 846, lateral / 490);
        if (weight) return 1 - smooth(.77, 1, extent);
        double rock = detail.compute(point);
        double width = 15 + 144 * progress * progress;
        double bank = Math.abs(across) - width + rock * 8;
        double variant = layout.compute(new SinglePointContext(cx + 373, 0, cz - 219));
        double slopeVariant = layout.compute(new SinglePointContext(cx - 199, 0, cz + 431));
        double outletFloor = variant > 0 ? 139 : 70;
        double floor = 66 + (outletFloor - 66) * progress + rock * 6;
        double head = 1 - smooth(20, 625, along);
        double wall = smooth(-3, 27, bank);
        double shelf = smooth(20, 225, bank);
        if (across >= 0) {
            // One broad bank falls toward the fissure, the outlet, or both.
            double crossRise = slopeVariant < .15 ? 106 : 22;
            double longRise = slopeVariant > -.15 ? 100 : 24;
            return floor + head * (wall * 76 + shelf * crossRise
                    + wall * (1 - progress) * longRise + rock * wall * 14);
        }
        double crest = Math.max(0, 1 - Math.abs(rock * 1.6));
        return floor + head * (wall * 230 + shelf * (128 + crest * 135) + rock * wall * 19);
    }

    @Override public void fillArray(double[] values, ContextProvider contexts) { contexts.fillAllDirectly(values, this); }
    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new RegionalRift(layout.mapAll(visitor), detail.mapAll(visitor), weight));
    }
    @Override public double minValue() { return weight ? 0 : -128; }
    @Override public double maxValue() { return weight ? 1 : 1024; }
    @Override public KeyDispatchDataCodec<RegionalRift> codec() { return CODEC; }
}
