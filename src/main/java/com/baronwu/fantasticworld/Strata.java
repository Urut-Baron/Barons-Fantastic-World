package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 供主世界最终密度使用。阶段 A 将相位固定在世界高度上，
 * 让同一剖面可以直接对照周期、振幅和上下界。
 */
public record Strata(DensityFunction argument, int period, double amplitude, int minY, int maxY,
                     Optional<DensityFunction> slopeLift,
                     Optional<DensityFunction> phase,
                     Optional<DensityFunction> mask, boolean scales)
        implements DensityFunction {
    public static final KeyDispatchDataCodec<Strata> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(Strata::argument),
                    Codec.intRange(1, Integer.MAX_VALUE).fieldOf("period").forGetter(Strata::period),
                    Codec.doubleRange(0.0, Double.MAX_VALUE).fieldOf("amplitude").forGetter(Strata::amplitude),
                    Codec.INT.fieldOf("min_y").forGetter(Strata::minY),
                    Codec.INT.fieldOf("max_y").forGetter(Strata::maxY),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("slope_lift").forGetter(Strata::slopeLift),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("phase").forGetter(Strata::phase),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("mask").forGetter(Strata::mask),
                    Codec.BOOL.optionalFieldOf("scales", false).forGetter(Strata::scales)
            ).apply(i, Strata::new)));

    // alpha.24: 固定相位使整层共享槽深，常用周期只需计算一次余弦表。
    private static final double[] REGULAR_NOTCH = new double[48];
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

    // alpha.26: 相位与区域掩码都按列缓存，同一列只算一次。
    private static final ThreadLocal<HorizontalCache.Tile> PHASE = ThreadLocal.withInitial(() -> new HorizontalCache.Tile(16));
    private static final ThreadLocal<HorizontalCache.Tile> MASK = ThreadLocal.withInitial(() -> new HorizontalCache.Tile(16));

    private double grooveAt(int y, FunctionContext p) {
        if (phase.isEmpty()) {
            int offset = Math.floorMod(y, period);
            return period == REGULAR_NOTCH.length ? REGULAR_NOTCH[offset] : notch(offset, period);
        }
        // 相位把整层上下错开最多 ±period/3，打破水平一致。
        double shift = PHASE.get().sample(phase.get(), p, true) * period * 0.5;
        double t = (y - shift) / period;
        double crest = Math.max(0.0, Math.cos(2.0 * Math.PI * t));
        double square = crest * crest;
        return square * square * square;
    }

    private double maskAt(FunctionContext p) {
        if (mask.isEmpty()) return 1.0;
        return Math.clamp(MASK.get().sample(mask.get(), p, true), 0.0, 1.0);
    }

    private double cut(int y, FunctionContext p) {
        if (y <= minY || y >= maxY) return 0.0;
        double groove = grooveAt(y, p);
        if (groove == 0.0) return 0.0;
        double m = maskAt(p);
        if (m == 0.0) return 0.0;
        return amplitude * fade((double)y - minY) * fade((double)maxY - y) * groove * m;
    }

    // alpha.25: 同列各层只需要一个坡度；固定八格基线避免单格起伏被误判为陡壁。
    private static final ThreadLocal<Slopes> SLOPES = ThreadLocal.withInitial(Slopes::new);

    private static final class Slopes {
        private final HorizontalCache.Tile lifts = new HorizontalCache.Tile(32);
        private final long[] keys = new long[1024];
        private final double[] uphillX = new double[1024], uphillZ = new double[1024];
        private final double[] masks = new double[1024];
        private final boolean[] present = new boolean[1024];
        private WeakReference<DensityFunction> source = new WeakReference<>(null);
        private AtlasSettings settings;

        double sample(DensityFunction lift, FunctionContext p) {
            if (source.get() != lift || settings != AtlasSettings.active) {
                source = new WeakReference<>(lift);
                settings = AtlasSettings.active;
                Arrays.fill(present, false);
            }
            int x = p.blockX(), z = p.blockZ();
            int index = (x & 31) | ((z & 31) << 5);
            long key = ((long)x << 32) | Integer.toUnsignedLong(z);
            if (!present[index] || keys[index] != key) {
                double dx = (height(lift, x + 4, z) - height(lift, x - 4, z)) / 8.0;
                double dz = (height(lift, x, z + 4) - height(lift, x, z - 4)) / 8.0;
                masks[index] = slopeMask(dx, dz);
                double length = Math.hypot(dx, dz);
                uphillX[index] = length == 0 ? 0 : dx / length;
                uphillZ[index] = length == 0 ? 0 : dz / length;
                keys[index] = key;
                present[index] = true;
            }
            return masks[index];
        }

        private double height(DensityFunction lift, int x, int z) {
            return lifts.sample(lift, new SinglePointContext(x, 0, z), false);
        }
    }

    static double slopeMask(double dx, double dz) {
        // 每水平一格升高 0.75 格以下保留缓坡，达到 1.5 格时才使用完整振幅。
        double t = Math.clamp((Math.sqrt(dx * dx + dz * dz) - 0.75) / 0.75, 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    private double maskedCut(FunctionContext p) {
        double amount = cut(p.blockY(), p);
        if (amount == 0.0 || slopeLift.isEmpty()) return amount;
        return amount * SLOPES.get().sample(slopeLift.get(), p);
    }

    // alpha.29: 同一片岩板越靠外越薄。上下范围固定，外缘不能沿崖面一直拖到底。
    static double reach(double y, double layer, int period) {
        double distance = Math.abs(Math.IEEEremainder(y - layer, period));
        return 8.0 * Math.max(0.0, 1.0 - distance / 4.0);
    }

    private double sculpt(FunctionContext p, double base) {
        if (!scales) return base - maskedCut(p);
        int y = p.blockY();
        if (base > 0 || slopeLift.isEmpty() || y <= minY || y >= maxY) return base;
        double region = maskAt(p);
        if (region <= 0) return base;
        double layer = phase.isPresent() ? PHASE.get().sample(phase.get(), p, true) * period * 0.5 : 0;
        double span = reach(y, layer, period) * region * fade((double)y-minY) * fade((double)maxY-y);
        if (span < 1) return base;
        Slopes slopes = SLOPES.get();
        span *= slopes.sample(slopeLift.get(), p);
        int index = (p.blockX() & 31) | ((p.blockZ() & 31) << 5);
        // 从候选外缘向山体寻找同高度的实岩，找不到根部就保留空气。
        int step = (int)span;
        if (step == 0) return base;
        int x = p.blockX() + (int)Math.round(step * slopes.uphillX[index]);
        int z = p.blockZ() + (int)Math.round(step * slopes.uphillZ[index]);
        double rock = argument.compute(new SinglePointContext(x, y, z));
        return rock > 0 ? rock : base;
    }

    @Override public double compute(FunctionContext p) {
        return sculpt(p, argument.compute(p));
    }

    @Override public void fillArray(double[] values, ContextProvider provider) {
        argument.fillArray(values, provider);
        for (int i = 0; i < values.length; i++) {
            values[i] = sculpt(provider.forIndex(i), values[i]);
        }
    }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new Strata(argument.mapAll(visitor), period, amplitude, minY, maxY,
                slopeLift.map(lift -> lift.mapAll(visitor)),
                phase.map(fn -> fn.mapAll(visitor)),
                mask.map(fn -> fn.mapAll(visitor)), scales));
    }

    @Override public double minValue() { return argument.minValue() - amplitude; }
    @Override public double maxValue() { return argument.maxValue(); }
    @Override public KeyDispatchDataCodec<Strata> codec() { return CODEC; }
}
