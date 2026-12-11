package com.baronwu.fantasticworld;

import java.util.LinkedHashMap;

final class AtlasSampleCache<T> {
    interface Sampler<T> { T sample(int x, int z); }

    private final LinkedHashMap<Long,T> samples = new LinkedHashMap<>(256,.75f,true);
    private final int limit;

    AtlasSampleCache(int limit) { this.limit = limit; }

    // 同一预览的工作线程串行访问；更换世界或气候时使用新的实例，避免旧任务污染新图。
    T peek(int x,int z) { return samples.get(((long)x << 32) | Integer.toUnsignedLong(z)); }
    void put(int x,int z,T value) {
        samples.put(((long)x << 32) | Integer.toUnsignedLong(z),value);
        if (samples.size() > limit) samples.pollFirstEntry();
    }
    T get(int x, int z, Sampler<T> source) {
        long key = ((long)x << 32) | (z & 0xffffffffL);
        T value = samples.get(key);
        if (value == null) {
            value = source.sample(x,z);
            put(x,z,value);
        }
        return value;
    }
}
