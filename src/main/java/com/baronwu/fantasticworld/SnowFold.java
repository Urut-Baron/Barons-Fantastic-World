package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * alpha.105 AlpineSurface 装饰结束后，用相邻地形高度估算半格内的积雪深度。
 * 只加薄雪，不挖雪顶。冰川裂隙、树叶、岩石和模组植物维持各自的表面。
 */
final class SnowFold {
    private SnowFold() {}

    static int layers(long seed,int x,int z,int[] h,int i,int stride) {
        // 凹处多积雪，凸缘少积雪。邻格的悬崖与树冠最多贡献一格，不把阴影当雪堆。
        int sum=Math.clamp(h[i-1]-h[i],-1,1)+Math.clamp(h[i+1]-h[i],-1,1)
                +Math.clamp(h[i-stride]-h[i],-1,1)+Math.clamp(h[i+stride]-h[i],-1,1);
        double wave=Planet.noise(x/16.,z/23.,seed^10510)+.43*Planet.noise(x/6.,z/7.,seed^10511);
        return Math.clamp((int)Math.round(4+1.42*sum+2.4*wave),1,8);
    }

    // alpha.105 低地可能只有一小段雪岸，四格间隔的针叶林采样会漏掉它。
    // 先查本区块调色板。无雪低地不读邻区块，不启动山地补植。
    static boolean present(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        for(int i=chunk.getHighestFilledSectionIndex();i>=0;i--) {
            var section=chunk.getSection(i);
            if(!section.hasOnlyAir() && section.maybeHas(b->b.is(Blocks.SNOW) || b.is(Blocks.SNOW_BLOCK)))return true;
        }
        return false;
    }

    static boolean place(WorldGenLevel world,Planet planet,int x0,int z0,int[] h,int stride) {
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        int pad=(stride-16)/2;
        for(int x=x0;x<x0+16;x++)for(int z=z0;z<z0+16;z++) {
            int y=world.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
            if(y>=world.getMaxBuildHeight()-1)continue;
            if(world.getBlockState(pos.set(x,y,z)).is(Blocks.SNOW))y--;
            var ground=world.getBlockState(pos.setY(y));
            var above=world.getBlockState(pos.setY(y+1));
            boolean dust=above.is(Blocks.SNOW);
            // 草地之外只增厚原有薄雪，不向裸露的泥土或灰化土扩张雪线。
            if(!ground.is(Blocks.SNOW_BLOCK) && !(dust && (ground.is(Blocks.GRASS_BLOCK)
                    || ground.is(Blocks.DIRT) || ground.is(Blocks.COARSE_DIRT) || ground.is(Blocks.PODZOL))))continue;
            if(!dust && !above.isAir())continue;
            if(ValleyWeather.warm(planet,x,y,z))continue;
            int n=layers(planet.seed(),x,z,h,(z-z0+pad)*stride+x-x0+pad,stride);
            if(dust && above.getValue(SnowLayerBlock.LAYERS)>=n)continue;
            var layer=Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,n);
            if(layer.canSurvive(world,pos))changed|=world.setBlock(pos,layer,2);
        }
        return changed;
    }
}
