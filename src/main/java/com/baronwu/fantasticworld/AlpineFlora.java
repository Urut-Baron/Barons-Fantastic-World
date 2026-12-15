package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.ChunkGenerator;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 等本区块岩层、土和雪都铺好，再从裸露草皮中挑选树根和草本位置。 */
final class AlpineFlora {
    private final int[] ground=new int[256];
    private final double[] temperatures=new double[256];
    private final boolean[] stable=new boolean[256];

    void candidate(int x,int y,int z,double temperature,double slope,int depth,int[] heights,int k,int side) {
        if (slope>1.18 || temperature<-.71 || y>=945) return;
        int slot=(x&15)+16*(z&15);
        ground[slot]=y;
        temperatures[slot]=temperature;
        if (depth<3 || slope>.67 || y>=865) return;
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++)
            if (Math.abs(heights[k+3*(i+j*side)]-y)>2) return;
        stable[slot]=true;
    }

    boolean grow(WorldGenLevel world,ChunkGenerator gen,RandomSource random,long seed,int x0,int z0) {
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for (int k=0;k<ground.length;k++) {
            int y=ground[k];
            if (y==0) continue;
            int x=x0+(k&15),z=z0+(k>>4);
            if (!world.getBlockState(pos.set(x,y,z)).is(Blocks.GRASS_BLOCK)
                    || !world.isEmptyBlock(pos.set(x,y+1,z))) continue;
            double t=temperatures[k];
            if (stable[k] && random.nextDouble()<.042*fade(t,-.53,-.14)*(1-fade(y,776,865))) {
                double grove=FaceNoise.field(seed^0x112cL,x,0,z,123,1)
                        +.32*FaceNoise.field(seed^0x719L,x,0,z,37,1);
                if (random.nextDouble()<fade(grove,-.35,.37)) {
                    double mix=t+.29*(random.nextDouble()-.5);
                    var tree=mix>.55 ? TreeFeatures.OAK : mix>.315 ? TreeFeatures.BIRCH : TreeFeatures.SPRUCE;
                    var feature=world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE).getOrThrow(tree);
                    if (feature.place(world,gen,random,pos.immutable())) {
                        changed=true;
                        continue;
                    }
                }
            }
            if (random.nextDouble()>.19*fade(t,-.71,-.20)) continue;
            double patch=FaceNoise.field(seed^0x143bL,x,0,z,18,1);
            if (patch<-.27) continue;
            double roll=random.nextDouble();
            var plant=t<-.08 ? (roll<.10 ? Blocks.AZURE_BLUET : Blocks.SHORT_GRASS)
                    : t<.33 ? (roll<.62 ? Blocks.FERN : Blocks.SHORT_GRASS)
                    : roll<.82 ? Blocks.SHORT_GRASS : patch>.34 ? Blocks.OXEYE_DAISY : Blocks.DANDELION;
            if (world.isEmptyBlock(pos) && plant.defaultBlockState().canSurvive(world,pos))
                changed|=world.setBlock(pos,plant.defaultBlockState(),2);
        }
        return changed;
    }
}
