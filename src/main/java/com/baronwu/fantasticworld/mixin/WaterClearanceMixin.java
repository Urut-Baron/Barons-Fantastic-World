package com.baronwu.fantasticworld.mixin;

import com.baronwu.fantasticworld.WaterClearance;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplateManager;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * alpha.105 仅在主世界尝试新结构时检查。拒绝水下屋址后让原版继续选择其他候选，
 * 不改写 StructureStart 本身的有效性或旧区块的引用。
 */
@Mixin(ChunkGenerator.class)
abstract class WaterClearanceMixin {
    @WrapOperation(method="tryGenerateStructure",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/levelgen/structure/StructureStart;isValid()Z"))
    private boolean bfw$drySite(StructureStart start,Operation<Boolean> original,
                                StructureSet.StructureSelectionEntry entry,StructureManager manager,
                                RegistryAccess registry,RandomState random,StructureTemplateManager templates,long seed) {
        if(!original.call(start))return false;
        return !((Object)this instanceof NoiseBasedChunkGenerator gen)
                || !gen.stable(NoiseGeneratorSettings.OVERWORLD) || !WaterClearance.overlaps(start,seed);
    }
}
