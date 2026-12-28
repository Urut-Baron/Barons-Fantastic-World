package com.baronwu.fantasticworld;

import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.DensityFunctions;
import net.minecraft.world.level.levelgen.NoiseSettings;

/**
 * alpha.106 给单次 getBaseHeight 标出原版噪声单元内实际消费的一列。
 * HeightQueryMixin 创建标记，AeolianCarve 只在同一个 NoiseChunk 上使用，绝不跨任务或跨世界缓存。
 */
public record HeightColumn(int offset, int stride, int length) {
    public interface Target {
        void bfw$setHeightColumn(HeightColumn column);
        HeightColumn bfw$heightColumn();
    }

    public static HeightColumn forQuery(DensityFunction root, NoiseSettings settings, int x, int z) {
        if (root instanceof DensityFunctions.HolderHolder wrapped) root = wrapped.function().value();
        // 改写了最终密度的整合包可能依赖邻列，保留它们原有的整格求值路径。
        if (!(root instanceof AeolianCarve)) return null;
        return at(settings.getCellWidth(), settings.getCellHeight(), x, z);
    }

    static HeightColumn at(int width, int height, int x, int z) {
        // NoiseChunk.forIndex 从顶到底，每层先 X 后 Z。负坐标使用与原版相同的向下取模。
        int offset = Math.floorMod(x, width) * width + Math.floorMod(z, width);
        int stride = width * width;
        return new HeightColumn(offset, stride, stride * height);
    }
}
