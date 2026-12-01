package com.baronwu.fantasticworld;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.lang.ref.WeakReference;
import java.util.Arrays;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/** For the two Y-independent rift fields. Retain a tile while the generator visits successive heights. */
public record HorizontalCache(int slot, DensityFunction input) implements DensityFunction {
    public static final KeyDispatchDataCodec<HorizontalCache> CODEC = KeyDispatchDataCodec.of(
            RecordCodecBuilder.mapCodec(i -> i.group(
                    Codec.intRange(0,1).fieldOf("slot").forGetter(HorizontalCache::slot),
                    DensityFunction.HOLDER_HELPER_CODEC.fieldOf("argument").forGetter(HorizontalCache::input)
            ).apply(i, HorizontalCache::new)));

    private static final ThreadLocal<Tile[]> TILES = ThreadLocal.withInitial(() -> new Tile[]{new Tile(),new Tile()});
    static final class Tile {
        private final int mask;
        private final int side;
        private final long[] keys;
        private final double[] values;
        private final boolean[] occupied;

        Tile() { this(16); }

        Tile(int side) {
            this.side = side;
            this.mask = side - 1;
            keys = new long[side * side];
            values = new double[keys.length];
            occupied = new boolean[keys.length];
        }

        WeakReference<DensityFunction> source = new WeakReference<>(null);
        AtlasSettings settings;
        double sample(DensityFunction input, FunctionContext point, boolean atZeroY) {
            AtlasSettings settingsNow = AtlasSettings.active;
            if (source.get() != input || settings != settingsNow) {
                source = new WeakReference<>(input);
                settings = settingsNow;
                Arrays.fill(occupied, false);
            }
            int x = point.blockX(), z = point.blockZ();
            int index = (x & mask) + (z & mask) * side;
            long key = ((long)x << 32) | Integer.toUnsignedLong(z);
            if (!occupied[index] || keys[index] != key) {
                FunctionContext sample = atZeroY ? new SinglePointContext(x, 0, z) : point;
                values[index] = input.compute(sample);
                keys[index] = key;
                occupied[index] = true;
            }
            return values[index];
        }
    }

    @Override public double compute(FunctionContext point) {
        return TILES.get()[slot].sample(input, point, false);
    }

    @Override public void fillArray(double[] values, ContextProvider provider) { provider.fillAllDirectly(values,this); }
    @Override public DensityFunction mapAll(Visitor visitor) { return visitor.apply(new HorizontalCache(slot,input.mapAll(visitor))); }
    @Override public double minValue() { return input.minValue(); }
    @Override public double maxValue() { return input.maxValue(); }
    @Override public KeyDispatchDataCodec<HorizontalCache> codec() { return CODEC; }
}
