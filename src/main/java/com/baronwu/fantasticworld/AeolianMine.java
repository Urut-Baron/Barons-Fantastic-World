package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RailBlock;
import net.minecraft.world.level.block.state.properties.RailShape;

/**
 * alpha.105 AeolianMesa 沿残台短轴就近取方块轴，AeolianSurface 在原有矿廊内搭木架。
 * 每列用同一个岩台原点确定轨向、支架和断轨位置，不读取未完成的邻区块。
 */
final class AeolianMine {
    private AeolianMine() {}

    static int cross(AeolianMesa.Site a,int dx,int dz) {
        return Math.abs(a.sin())>Math.abs(a.cos())?dz:dx;
    }

    static boolean decorate(WorldGenLevel world,AeolianDesert d,AeolianMesa.Site a,int x,int floor,int z) {
        boolean east=Math.abs(a.sin())>Math.abs(a.cos());
        int across=cross(a,x-a.x(),z-a.z());
        int along=east?x-a.x():z-a.z();
        if(Math.abs(along)>.80*a.depth())return false;
        var base=new BlockPos(x,floor,z);
        var old=world.getBlockState(base);
        if(!old.is(Blocks.SAND) && !old.is(Blocks.RED_SAND) && !old.is(Blocks.SANDSTONE)
                && !old.is(net.minecraft.tags.BlockTags.TERRACOTTA) && !old.is(Blocks.STONE))return false;
        if(AlpineFeatures.foreign(old) || !world.getBlockState(base.below()).isSolid())return false;
        for(int h=1;h<=4;h++)if(!world.isEmptyBlock(base.above(h)))return false;
        double wear=Planet.point(x,z,d.seed()^10527);
        // 断轨和木枕向洞外延伸。支架只留在厚岩颈内，中央三格可以并排步行。
        boolean frame=along%6==0 && Math.abs(along)<.51*a.depth();
        boolean changed=false;
        if(across==0 || Math.abs(across)==1 && along%3==0)
            changed=world.setBlock(base,Blocks.DARK_OAK_PLANKS.defaultBlockState(),2);
        if(frame) {
            if(Math.abs(across)==2)for(int h=1;h<=3;h++)
                changed|=world.setBlock(base.above(h),Blocks.DARK_OAK_LOG.defaultBlockState(),2);
            changed|=world.setBlock(base.above(4),Blocks.DARK_OAK_PLANKS.defaultBlockState(),2);
        }
        if(across==0 && wear>-.61) {
            var rail=Blocks.RAIL.defaultBlockState().setValue(RailBlock.SHAPE,east?RailShape.EAST_WEST:RailShape.NORTH_SOUTH);
            changed|=world.setBlock(base.above(),rail,2);
        } else if(frame && Math.abs(across)==1 && wear>.32) {
            changed|=world.setBlock(base.above(3),Blocks.COBWEB.defaultBlockState(),2);
        }
        return changed;
    }
}
