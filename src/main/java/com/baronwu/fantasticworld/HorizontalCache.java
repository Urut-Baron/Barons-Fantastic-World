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
    private static final class Tile {
        WeakReference<DensityFunction> source = new WeakReference<>(null);
        AtlasSettings settings;
        final long[] keys = new long[256];
        final double[] values = new double[256];
    }

    @Override public double compute(FunctionContext point) {
        Tile tile = TILES.get()[slot];
        AtlasSettings settings = AtlasSettings.active;
        if (tile.source.get() != input || tile.settings != settings) {
            tile.source = new WeakReference<>(input);
            tile.settings = settings;
            Arrays.fill(tile.keys, Long.MIN_VALUE);
        }
        int x = point.blockX(), z = point.blockZ();
        int index = (x & 15) | ((z & 15) << 4);
        long key = ((long)x << 32) | Integer.toUnsignedLong(z);
        if (tile.keys[index] != key) {
            tile.values[index] = input.compute(point);
            tile.keys[index] = key;
        }
        return tile.values[index];
    }

    @Override public void fillArray(double[] values, ContextProvider provider) { provider.fillAllDirectly(values,this); }
    @Override public DensityFunction mapAll(Visitor visitor) { return visitor.apply(new HorizontalCache(slot,input.mapAll(visitor))); }
    @Override public double minValue() { return input.minValue(); }
    @Override public double maxValue() { return input.maxValue(); }
    @Override public KeyDispatchDataCodec<HorizontalCache> codec() { return CODEC; }
}
