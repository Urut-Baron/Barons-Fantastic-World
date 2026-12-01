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

    static double shape(double lift, double ridge, double spur) {
        // 山脚需要接回原坡面；将完整沟深留给山腰以上。
        double t = Math.clamp((lift - 240.0) / 260.0, 0.0, 1.0);
        double fade = t * t * (3.0 - 2.0 * t);
        double depth = 80.0 + 70.0 * Math.clamp((lift - 500.0) / 400.0, 0.0, 1.0);

        double trunk = ridged(ridge * 2.0);
        // 支脊从主脊两侧伸出，越远越低，以免另一张等高的脊网铺满山体。
        double reach = Math.max(0.0, 1.0 - Math.abs(ridge));
        double branch = 0.82 * reach * ridged(spur * 2.4);
        double valley = 1.0 - Math.max(trunk, branch);
        // 平方让脊肩附近保有宽度，深切集中在两条脊之间。
        return lift - fade * depth * valley * valley;
    }

    private static double ridged(double noise) {
        double crest = Math.max(0.0, 1.0 - Math.abs(noise));
        return crest * crest;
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
