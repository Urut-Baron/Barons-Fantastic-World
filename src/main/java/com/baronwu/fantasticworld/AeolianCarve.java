package com.baronwu.fantasticworld;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * alpha.96 风蚀沙漠真 3D 差异侵蚀的密度函数包装：把 AeolianCarveField 的掏蚀场接进 noise_router。
 * 读 argument（column_lift 输出）；包在 final_density 与 initial_density_without_jaggedness 外层，
 * 保证预估与最终密度一致。掏蚀几何与门控全部在 AeolianCarveField（纯数学，可独立检查）。
 */
public record AeolianCarve(DensityFunction argument) implements DensityFunction {
    public static final KeyDispatchDataCodec<AeolianCarve> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(AeolianCarve::argument)
            ).apply(i, AeolianCarve::new)));

    @Override public double compute(FunctionContext p) {
        return AeolianCarveField.sculpt(p.blockX(), p.blockY(), p.blockZ(), argument.compute(p));
    }

    @Override public void fillArray(double[] values, ContextProvider provider) {
        // alpha.106 单列查高只读每层同一个槽。跳过其余列，保留原版角点插值、含水层与高度判定。
        if (provider instanceof HeightColumn.Target target && argument instanceof ColumnLift) {
            HeightColumn column = target.bfw$heightColumn();
            if (column != null && values.length == column.length()) {
                for (int i = column.offset(); i < values.length; i += column.stride())
                    values[i] = compute(provider.forIndex(i));
                return;
            }
        }
        argument.fillArray(values, provider);
        for (int i = 0; i < values.length; i++) {
            FunctionContext p = provider.forIndex(i);
            values[i] = AeolianCarveField.sculpt(p.blockX(), p.blockY(), p.blockZ(), values[i]);
        }
    }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new AeolianCarve(argument.mapAll(visitor)));
    }

    @Override public double minValue() { return argument.minValue() - AeolianCarveField.MAX_CARVE; }
    @Override public double maxValue() { return argument.maxValue(); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
