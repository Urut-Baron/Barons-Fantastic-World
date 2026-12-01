package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 供主世界最终密度使用。阶段 A 将相位固定在世界高度上，
 * 让同一剖面可以直接对照周期、振幅和上下界。
 */
public record Strata(DensityFunction argument, int period, double amplitude, int minY, int maxY)
        implements DensityFunction {
    public static final KeyDispatchDataCodec<Strata> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(Strata::argument),
                    Codec.intRange(1, Integer.MAX_VALUE).fieldOf("period").forGetter(Strata::period),
                    Codec.doubleRange(0.0, Double.MAX_VALUE).fieldOf("amplitude").forGetter(Strata::amplitude),
                    Codec.INT.fieldOf("min_y").forGetter(Strata::minY),
                    Codec.INT.fieldOf("max_y").forGetter(Strata::maxY)
            ).apply(i, Strata::new)));

    // alpha.24: 固定相位使整层共享槽深，常用周期只需计算一次余弦表。
    private static final double[] REGULAR_NOTCH = new double[16];
    static {
        for (int i = 0; i < REGULAR_NOTCH.length; i++) {
            REGULAR_NOTCH[i] = notch(i, REGULAR_NOTCH.length);
        }
    }

    private static double notch(int offset, int period) {
        double crest = Math.max(0.0, Math.cos(2.0 * Math.PI * offset / period));
        double square = crest * crest;
        return square * square * square;
    }

    private static double fade(double distance) {
        // 两端各留 60 格过渡，使层理在高度边界连续消失。
        double t = Math.clamp(distance / 60.0, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private double cut(int y) {
        if (y <= minY || y >= maxY) return 0.0;
        int offset = Math.floorMod(y, period);
        double groove = period == REGULAR_NOTCH.length ? REGULAR_NOTCH[offset] : notch(offset, period);
        return amplitude * fade((double)y - minY) * fade((double)maxY - y) * groove;
    }

    @Override public double compute(FunctionContext p) {
        return argument.compute(p) - cut(p.blockY());
    }

    @Override public void fillArray(double[] values, ContextProvider provider) {
        argument.fillArray(values, provider);
        for (int i = 0; i < values.length; i++) {
            values[i] -= cut(provider.forIndex(i).blockY());
        }
    }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new Strata(argument.mapAll(visitor), period, amplitude, minY, maxY));
    }

    @Override public double minValue() { return argument.minValue() - amplitude; }
    @Override public double maxValue() { return argument.maxValue(); }
    @Override public KeyDispatchDataCodec<Strata> codec() { return CODEC; }
}
