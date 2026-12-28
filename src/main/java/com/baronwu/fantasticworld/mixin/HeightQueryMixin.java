package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.HeightColumn;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseChunk;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.apache.commons.lang3.mutable.MutableObject;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * alpha.106 河流规划等工具会密集查询主世界高度。只标记为此查询临时创建的 NoiseChunk。
 * 整区块生成走 forChunk，不经过这里。getBaseColumn 仍走完整路径，保留逐格对照。
 */
@Mixin(NoiseBasedChunkGenerator.class)
abstract class HeightQueryMixin {
    @ModifyExpressionValue(method="iterateNoiseColumn", at=@At(value="NEW",
            target="net/minecraft/world/level/levelgen/NoiseChunk"), require=0)
    private NoiseChunk bfw$heightQuery(NoiseChunk noise, LevelHeightAccessor bounds, RandomState random,
                                       int x, int z, MutableObject<NoiseColumn> column) {
        var generator = (NoiseBasedChunkGenerator)(Object)this;
        if (column == null && generator.stable(NoiseGeneratorSettings.OVERWORLD)
                && noise instanceof HeightColumn.Target target) {
            target.bfw$setHeightColumn(HeightColumn.forQuery(random.router().finalDensity(),
                    generator.generatorSettings().value().noiseSettings(), x, z));
        }
        return noise;
    }
}
