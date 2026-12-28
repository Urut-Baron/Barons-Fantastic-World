package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.HeightColumn;
import net.minecraft.world.level.levelgen.NoiseChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * alpha.106 保存 HeightQueryMixin 传入的列索引，供 BFW 最外层密度读取。
 * 普通区块的标记始终为空，避免并行采样、嵌套生成或异常退出后污染后续请求。
 */
@Mixin(NoiseChunk.class)
abstract class NoiseColumnMixin implements HeightColumn.Target {
    @Unique private HeightColumn bfw$column;

    @Override public void bfw$setHeightColumn(HeightColumn column) { bfw$column = column; }
    @Override public HeightColumn bfw$heightColumn() { return bfw$column; }
}
