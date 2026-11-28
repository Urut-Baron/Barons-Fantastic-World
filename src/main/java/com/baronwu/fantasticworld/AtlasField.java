package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

public record AtlasField(int channel, DensityFunction base, DensityFunction islands, DensityFunction regional) implements DensityFunction {
    public static final KeyDispatchDataCodec<AtlasField> CODEC = KeyDispatchDataCodec.of(
        RecordCodecBuilder.mapCodec(i -> i.group(Codec.intRange(0,3).fieldOf("channel").forGetter(AtlasField::channel),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("base").forGetter(AtlasField::base),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("islands", DensityFunctions.zero()).forGetter(AtlasField::islands),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("regional", DensityFunctions.zero()).forGetter(AtlasField::regional)
        ).apply(i, AtlasField::new)));

    @Override public double compute(FunctionContext p) {
        var s = AtlasSettings.active;
        if (!s.enabled()) return base.compute(p);
        if (channel == 3) {
            double extent = base.compute(p);
            if (extent == 0) return 0;
            // Continentalness includes small islands and four-block climate cells.
            // Interpolate a broader coastal mask before using it for mountain relief.
            int x = Math.floorDiv(p.blockX(), 128) * 128;
            int z = Math.floorDiv(p.blockZ(), 128) * 128;
            double tx = ease((p.blockX() - x) / 128.0);
            double tz = ease((p.blockZ() - z) / 128.0);
            Corners cell = COAST_CELL.get();
            if (cell.source.get() != islands || cell.settings != s || cell.x != x || cell.z != z) {
                cell.nw = land(x,z);
                cell.ne = land(x+128,z);
                cell.sw = land(x,z+128);
                cell.se = land(x+128,z+128);
                if (cell.source.get() != islands) cell.source = new java.lang.ref.WeakReference<>(islands);
                cell.settings = s;
                cell.x = x;
                cell.z = z;
            }
            double north = net.minecraft.util.Mth.lerp(tx, cell.nw, cell.ne);
            double south = net.minecraft.util.Mth.lerp(tx, cell.sw, cell.se);
            return extent * net.minecraft.util.Mth.lerp(tz, north, south);
        }
        double scale = channel == 0 ? s.continentSize() : s.biomeSize();
        var q = new SinglePointContext((int)Math.floor(p.blockX()/scale),p.blockY(),(int)Math.floor(p.blockZ()/scale));
        double value = base.compute(q);
        if (channel == 0 && s.regionalContinents()) {
            // Broad land cores and basins survive the finer bays and peninsulas.
            value = 1.26 * regional.compute(q) + .32 * value - .12;
            if (s.islandFrequency() > 0 && value < .04 && value > -.84) {
                double shelf = ease(Math.clamp((value + .84) / .32, 0, 1))
                        * ease(Math.clamp((.04 - value) / .20, 0, 1));
                double crest = Math.max(0, islands.compute(q) - (.88 - .27 * Math.sqrt(s.islandFrequency())));
                value += shelf * Math.min(.68, 1.45 * crest);
            }
            return value;
        }
        if (channel == 0 && s.islandFrequency()>0 && value<.08) {
            double lift = Math.max(0, islands.compute(p) - (1.02-.22*Math.sqrt(s.islandFrequency())));
            value += Math.min(1, (.08-value)*5) * Math.min(.98, 2.5*lift);
        }
        if (channel == 1) {
            double latitude = Math.cos(Math.PI*p.blockZ()/s.poleDistance());
            return Math.clamp(.46*value+.81*latitude-Math.max(0,p.blockY()-110)*.0028 - .55 * (Math.log(s.coldWeight()) / Math.log(2)), -1.65,1.4);
        }
        return value;
    }
    // A mapped source identifies its random state. Avoid retaining an unloaded chunk on a worker.
    private static final ThreadLocal<Corners> COAST_CELL = ThreadLocal.withInitial(Corners::new);
    private static final class Corners {
        java.lang.ref.WeakReference<DensityFunction> source = new java.lang.ref.WeakReference<>(null);
        AtlasSettings settings;
        int x, z;
        double nw, ne, sw, se;
    }

    private double land(int x, int z) {
        double continentalness = islands.compute(new SinglePointContext(x, 0, z));
        return ease(Math.clamp((continentalness + .22) / .17, 0, 1));
    }

    private static double ease(double t) {
        return t*t*(3-2*t);
    }
    @Override public void fillArray(double[] a,ContextProvider c){c.fillAllDirectly(a,this);}
    @Override public DensityFunction mapAll(Visitor v){return v.apply(new AtlasField(channel,base.mapAll(v),islands.mapAll(v),regional.mapAll(v)));}
    @Override public double minValue(){return Math.min(-2,base.minValue());}
    @Override public double maxValue(){return Math.max(2,base.maxValue()+1);}
    @Override public KeyDispatchDataCodec<AtlasField> codec(){return CODEC;}
}
