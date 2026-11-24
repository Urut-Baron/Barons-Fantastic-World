package com.baronwu.fantasticworld;

import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** 把游戏提供的裂谷距离送进横截面函数，再换成预设所用的密度单位。 */
public record RiftProfileDensity(DensityFunction distance) implements DensityFunction {
    public static final KeyDispatchDataCodec<RiftProfileDensity> CODEC = KeyDispatchDataCodec.of(
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("distance")
                    .xmap(RiftProfileDensity::new, RiftProfileDensity::distance));

    @Override public double compute(FunctionContext context) {
        return RiftProfile.height(distance.compute(context)) / 100.0;
    }
    @Override public void fillArray(double[] values, ContextProvider contexts) {
        contexts.fillAllDirectly(values, this);
    }
    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new RiftProfileDensity(distance.mapAll(visitor)));
    }
    @Override public double minValue() { return RiftProfile.height(0) / 100.0; }
    @Override public double maxValue() { return RiftProfile.height(Double.POSITIVE_INFINITY) / 100.0; }
    @Override public KeyDispatchDataCodec<RiftProfileDensity> codec() { return CODEC; }
}
