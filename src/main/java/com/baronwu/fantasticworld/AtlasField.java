package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;

public record AtlasField(int channel, DensityFunction base, DensityFunction islands) implements DensityFunction {
    public static final KeyDispatchDataCodec<AtlasField> CODEC = KeyDispatchDataCodec.of(
        RecordCodecBuilder.mapCodec(i -> i.group(Codec.intRange(0,3).fieldOf("channel").forGetter(AtlasField::channel),
            DensityFunction.HOLDER_HELPER_CODEC.fieldOf("base").forGetter(AtlasField::base),
            DensityFunction.HOLDER_HELPER_CODEC.optionalFieldOf("islands", DensityFunctions.zero()).forGetter(AtlasField::islands)
        ).apply(i, AtlasField::new)));

    @Override public double compute(FunctionContext p) {
        var s = AtlasSettings.active;
        if (!s.enabled()) return base.compute(p);
        if (channel == 3) {
            double blend = Math.clamp((islands.compute(p)+.22)/.17,0,1);
            return base.compute(p)*blend*blend*(3-2*blend);
        }
        double scale = channel == 0 ? s.continentSize() : s.biomeSize();
        var q = new SinglePointContext((int)Math.floor(p.blockX()/scale),p.blockY(),(int)Math.floor(p.blockZ()/scale));
        double value = base.compute(q);
        if (channel == 0 && s.islandFrequency()>0 && value<.08) {
            double lift = Math.max(0, islands.compute(p) - (1.02-.22*Math.sqrt(s.islandFrequency())));
            value += Math.min(1, (.08-value)*5) * Math.min(.98, 2.5*lift);
        }
        if (channel == 1) {
            double latitude = Math.cos(Math.PI*p.blockZ()/s.poleDistance());
            return Math.clamp(.46*value+.81*latitude-Math.max(0,p.blockY()-110)*.0028,-1.65,1.4);
        }
        return value;
    }
    @Override public void fillArray(double[] a,ContextProvider c){c.fillAllDirectly(a,this);}
    @Override public DensityFunction mapAll(Visitor v){return v.apply(new AtlasField(channel,base.mapAll(v),islands.mapAll(v)));}
    @Override public double minValue(){return Math.min(-2,base.minValue());}
    @Override public double maxValue(){return Math.max(2,base.maxValue()+1);}
    @Override public KeyDispatchDataCodec<AtlasField> codec(){return CODEC;}
}
