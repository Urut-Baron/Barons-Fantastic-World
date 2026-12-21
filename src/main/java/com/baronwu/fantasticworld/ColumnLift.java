package com.baronwu.fantasticworld;

import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.Optional;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * 预估和最终密度共用山面。低地及旧世界保留按列平移，
 * alpha.55 新世界的高山只抬地表，让地下洞穴留在原高度。
 */
public record ColumnLift(DensityFunction argument, DensityFunction lift,
                         Optional<DensityFunction> mountainDepth,boolean carve) implements DensityFunction {
    public static final KeyDispatchDataCodec<ColumnLift> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(instance -> instance.group(
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(ColumnLift::argument),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("lift").forGetter(ColumnLift::lift),
                    DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("mountain_depth").forGetter(ColumnLift::mountainDepth),
                    com.mojang.serialization.Codec.BOOL.optionalFieldOf("carve",false).forGetter(ColumnLift::carve)
            ).apply(instance, ColumnLift::new)));

    // 32 格可以同时容纳区块内部和边界采样点；双槽避免预估密度与最终密度交替时互相驱逐。
    private static final ThreadLocal<Columns> COLUMNS = ThreadLocal.withInitial(Columns::new);

    private static final class Columns {
        HorizontalCache.Tile current = new HorizontalCache.Tile(32);
        HorizontalCache.Tile previous = new HorizontalCache.Tile(32);

        final MountainSurface surface = new MountainSurface();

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
        Columns columns = COLUMNS.get();
        double rise = columns.sample(lift, p);
        AtlasSettings settings = AtlasSettings.active;
        if (mountainDepth.isEmpty() || !settings.geography().smoothMountains()
                || settings.planet() == null) {
            return shifted(p, rise,1,1);
        }
        int y = p.blockY();
        var profile = columns.surface.profile(this, settings, p.blockX(), p.blockZ(), rise);
        double density=terrain(p,rise,settings,profile,y);
        // 在原密度求值之后取并集。直接提高混合权重会在原版低地和山脚之间切出直立台阶。
        if(profile.spur()<=MountainSurface.SEAL || y<=MountainSurface.CAVE_TOP || y>profile.spur()+10)return density;
        double solid=MountainSurface.density(profile.spur(),y);
        return density+PeakHeight.fade(y,MountainSurface.CAVE_TOP,MountainSurface.SEAL)*Math.max(0,solid-density);
    }

    private double terrain(FunctionContext p,double rise,AtlasSettings settings,MountainSurface.Profile profile,int y) {
        double blend = profile.blend();
        if (blend == 0 && (profile.shore() == 0 || y <= MountainSurface.SEA)) return shifted(p,rise,profile.low(),profile.depth());
        double mountain;
        if (y <= MountainSurface.CAVE_TOP) {
            mountain = argument.compute(p);
        } else {
            // 新山面已在按列估高时完成峰顶收束，旧世界继续使用原来的逆变换。
            mountain = MountainSurface.density(profile.height(), settings.geography().tallPeaks() ? y : sourceY(y));
            // 维护提示：这里只处理最终密度中的切削。若预览和实际山体轮廓都异常，先查上游 MountainSurface。
            if(carve && profile.cliff()!=null)
                mountain=profile.cliff().density(p.blockX(),y,p.blockZ(),profile.height(),mountain);
            if(carve && profile.gallery()!=null)
                mountain=profile.gallery().density(p.blockX(),y,p.blockZ(),profile.height(),mountain);
            if (y < MountainSurface.SEAL) {
                double cave = argument.compute(p);
                mountain = cave + PeakHeight.fade(y, MountainSurface.CAVE_TOP, MountainSurface.SEAL) * (mountain - cave);
            }
        }
        if (blend >= 1) return mountain;
        double low = shifted(p,rise,profile.low(),profile.depth());
        // 潮线以上允许削掉坡脚的直坎，零抬升列始终不能填海。
        if (y > MountainSurface.SEA && mountain < low) blend = Math.max(blend, profile.shore());
        return low + blend * (mountain - low);
    }

    private double shifted(FunctionContext p,double rise,double low,double depth) {
        int sampleY = sourceY(TerrainScale.sourceY(p.blockY(),low,depth)) - (int)Math.round(rise);
        if (sampleY == p.blockY()) return argument.compute(p);
        return argument.compute(new SinglePointContext(p.blockX(), sampleY, p.blockZ()));
    }

    @Override public void fillArray(double[] values, ContextProvider contexts) { contexts.fillAllDirectly(values, this); }

    @Override public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new ColumnLift(argument.mapAll(visitor), lift.mapAll(visitor),
                mountainDepth.map(depth -> depth.mapAll(visitor)),carve));
    }

    @Override public double minValue() { return Math.min(-MountainSurface.LIMIT, argument.minValue()); }
    @Override public double maxValue() { return Math.max(MountainSurface.LIMIT, argument.maxValue()); }
    @Override public KeyDispatchDataCodec<? extends DensityFunction> codec() { return CODEC; }
}
