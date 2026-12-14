package com.baronwu.fantasticworld;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 供 peak_lift 按列塑造山脊与峰顶。两组噪声分别控制主脊和较细的支脊，
 * 复用支脊采样，使峰顶也能随较小尺度的地形变化。
 */
public record SummitRelief(DensityFunction envelope, DensityFunction ridge, DensityFunction saddle)
        implements DensityFunction {
    public static final KeyDispatchDataCodec<SummitRelief> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("envelope").forGetter(SummitRelief::envelope),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("ridge").forGetter(SummitRelief::ridge),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("saddle").forGetter(SummitRelief::saddle)
            ).apply(instance, SummitRelief::new)));

    private static final ThreadLocal<HorizontalCache.Tile> ENVELOPES =
            ThreadLocal.withInitial(() -> new HorizontalCache.Tile(32));

    // alpha.40: 把被侵蚀噪声放大的局部尖刺摊到山肩。52 格约为两侧各 30 格的平滑半径，
    // 又能对齐四格气候网格，四个相邻节点在 32 格缓存中不会互相覆盖。
    private static final int STEP = 52;
    private static final double[][] WEIGHTS = weights(STEP);
    private static final ThreadLocal<HorizontalCache.Tile> MASSIFS =
            ThreadLocal.withInitial(() -> new HorizontalCache.Tile(32));

    static double[][] weights(int stride) {
        // 三次 B 样条在采样格边缘保持斜率连续，非负权重也不会产生额外超高的山峰。
        double[][] table = new double[stride][4];
        for (int i = 0; i < stride; i++) {
            double t = (double)i / stride, u = 1 - t;
            table[i][0] = u*u*u / 6;
            table[i][1] = (4 - 6*t*t + 3*t*t*t) / 6;
            table[i][2] = (4 - 6*u*u + 3*u*u*u) / 6;
            table[i][3] = t*t*t / 6;
        }
        return table;
    }

    private double broaden(int x, int z, double raw) {
        int dx = Math.floorMod(x, STEP), dz = Math.floorMod(z, STEP);
        double[] wx = WEIGHTS[dx], wz = WEIGHTS[dz];
        HorizontalCache.Tile cache = MASSIFS.get();
        double broad = 0;
        for (int j = 0; j < 4; j++) {
            double row = 0;
            for (int i = 0; i < 4; i++) {
                row += wx[i] * cache.at(envelope, x - dx + (i-1)*STEP, z - dz + (j-1)*STEP);
            }
            broad += wz[j] * row;
        }
        // 山脚沿用原有边界。山腰保留两成小起伏，补回平滑损失的肩部体积，峰顶不加高。
        double t = Math.min(1, raw / 240);
        double mix = 0.80 * t*t*(3 - 2*t);
        double body = raw + mix * (broad - raw);
        return body + mix * 0.32 * body * (1 - body / 900);
    }

    @Override public double compute(FunctionContext point) {
        int x = point.blockX(), z = point.blockZ();
        // 抬升系数很大，直接沿用粗网格的常值会把微小侵蚀差放大成一道直壁。
        double lift = ENVELOPES.get().interpolate(envelope, x & ~3, z & ~3, 4, x & 3, z & 3);
        if (lift <= 0) return lift;
        lift = broaden(x, z, lift);
        if (lift <= 240.0) return lift;
        return shape(lift, ridge.compute(point), saddle.compute(point));
    }

    static double shape(double lift, double ridge, double spur) {
        // 山脚需要接回原坡面；将完整沟深留给山腰以上。
        double t = Math.clamp((lift - 240.0) / 260.0, 0.0, 1.0);
        double fade = t * t * (3.0 - 2.0 * t);
        double upper = Math.clamp((lift - 500.0) / 400.0, 0.0, 1.0);
        // 保留高处的深沟，把约五分之一的深切让给支脊和两侧坡肩。
        double depth = 80.0 + (192.0 - 80.0) * upper;

        // 放宽主脊和支脊的有效范围，脊线交点仍保留峰尖。
        double trunk = ridged(ridge * 1.20);
        // 支脊从主脊两侧伸出，越远越低，以免另一张等高的脊网铺满山体。
        double reach = Math.max(0.0, 1.0 - Math.abs(ridge));
        double fineCrest = ridged(spur * 1.65);
        double branch = 0.82 * reach * fineCrest;
        double valley = 1.0 - Math.max(trunk, branch);
        // 平方让脊肩附近保有宽度，深切集中在两条脊之间。
        double cut = valley * valley;
        // 主脊和细脊交会处留下尖顶；远离交点时，最多只削去峰肩约 29 格。
        double shoulder = trunk * (1.0 - fineCrest);
        double summitCut = 0.12 * upper * shoulder;
        // 在同一深度预算内混合，沟底不会叠加第二次下切。
        return lift - fade * depth * (cut + (1.0 - cut) * summitCut);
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
