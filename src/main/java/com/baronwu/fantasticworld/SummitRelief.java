package com.baronwu.fantasticworld;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

public record SummitRelief(DensityFunction envelope, DensityFunction ridge, DensityFunction saddle)
        implements DensityFunction {
    public static final KeyDispatchDataCodec<SummitRelief> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("envelope").forGetter(SummitRelief::envelope),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("ridge").forGetter(SummitRelief::ridge),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("saddle").forGetter(SummitRelief::saddle)
            ).apply(instance, SummitRelief::new)));

    @Override public double compute(FunctionContext point) {
        double lift = envelope.compute(point);
        if (lift <= 240.0) return lift;
        return shape(lift, ridge.compute(point), saddle.compute(point));
    }

    static double shape(double lift, double ridge, double saddle) {
        // alpha.20: 上界从 126/64 降到 60/30。上一版几乎全山都在减，主峰被削平（渲染图已确认）。
        double t = Math.clamp((lift - 240.0) / 660.0, 0.0, 1.0);
        double strength = t * t * (3.0 - 2.0 * t);
        // 两条独立的弯曲等值线相交处保留尖顶，沿主脊离开交点后逐渐降为鞍部。
        double flank = Math.abs(ridge);
        double notch = Math.abs(saddle);
        return lift - strength * (60.0 * flank / (0.42 + flank)
                + 30.0 * notch / (0.48 + notch));
    }

    @Override public void fillArray(double[] values, ContextProvider contexts) {
        contexts.fillAllDirectly(values, this);
    }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new SummitRelief(envelope.mapAll(visitor),
                ridge.mapAll(visitor), saddle.mapAll(visitor)));
    }

    @Override public double minValue() { return Math.min(0.0, envelope.minValue()); }
    @Override public double maxValue() { return envelope.maxValue(); }
    @Override public KeyDispatchDataCodec<SummitRelief> codec() { return CODEC; }
}
