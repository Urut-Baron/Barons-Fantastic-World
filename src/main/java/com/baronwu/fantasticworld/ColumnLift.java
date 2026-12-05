package com.baronwu.fantasticworld;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * alpha.14: 整列抬升。
 *
 * <p>高山区把采样高度整体下移 {@code lift} 格，再把结果交给原来的密度函数。
 * 地形轮廓（崖壁、洞穴、悬垂）完全保留，只是被抬高；不会像压平 depth 那样
 * 在原本应该是天空的地方留下孤立碎块。
 *
 * <p>lift 固定在 Y=0 取样，以便同一根柱子的所有高度共用抬升量。
 */
public record ColumnLift(DensityFunction argument, DensityFunction lift) implements DensityFunction {
    public static final KeyDispatchDataCodec<ColumnLift> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(ColumnLift::argument),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("lift").forGetter(ColumnLift::lift)
            ).apply(instance, ColumnLift::new)));

    // 32 格可以同时容纳区块内部和边界采样点；双槽避免预估密度与最终密度交替时互相驱逐。
    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);

    private static final class Columns {
        HorizontalCache.Tile current = new HorizontalCache.Tile(32);
        HorizontalCache.Tile previous = new HorizontalCache.Tile(32);

        double sample(DensityFunction source, FunctionContext point) {
            if (current.source.get() != source) {
                HorizontalCache.Tile swap = current;
                current = previous;
                previous = swap;
            }
            return current.sample(source, point, true);
        }
    }

    private static final int SHOULDER_Y = 864;
    private static final int SKY_Y = 1008;
    // 原始裂谷高度至多 1024，整列抬升至多 900；超过两者之和已经是天空。
    private static final int SOURCE_SKY_Y = 1925;
    private static final int[] UPPER_Y = upperSamples();

    private static int[] upperSamples() {
        int span = SKY_Y - SHOULDER_Y;
        int[] samples = new int[span];
        for (int rise = 0; rise < span; rise++) {
            // 逆变换在起点斜率为 1，让旧山肩平顺接入；预计算避免逐体素做除法。
            samples[rise] = Math.min(SOURCE_SKY_Y,
                    SHOULDER_Y + (int)Math.round((double)span * rise / (span - rise)));
        }
        return samples;
    }

    static int sourceY(int y) {
        if (y <= SHOULDER_Y) return y;
        return y >= SKY_Y ? SOURCE_SKY_Y : UPPER_Y[y - SHOULDER_Y];
    }

    @Override public double compute(FunctionContext p) {
        int dy = (int)Math.round(COLUMNS.get().sample(lift, p));
        int sampleY = sourceY(p.blockY()) - dy;
        if (sampleY == p.blockY()) return argument.compute(p);
        return argument.compute(new SinglePointContext(p.blockX(), sampleY, p.blockZ()));
    }

    @Override public void fillArray(double[] values, ContextProvider contexts) { contexts.fillAllDirectly(values, this); }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new ColumnLift(argument.mapAll(visitor), lift.mapAll(visitor)));
    }

    @Override public double minValue() { return argument.minValue(); }
    @Override public double maxValue() { return argument.maxValue(); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
