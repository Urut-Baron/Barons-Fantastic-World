package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 一次处理一列。积雪、冰槽与岩性取不同尺度，陡壁深度按相邻裸露面延伸。 */
record AlpineMantle(WorldGenLevel world, Planet planet, DensityFunction climate, NormalNoise drift,
                     NormalNoise folds, NormalNoise mass, NormalNoise veins) {
    boolean paint(BlockPos.MutableBlockPos pos, int x,int y,int z, int[] heights,int k,int side,
                  double slope,double hollow,double crown,boolean dust) {
        int foot=Math.min(Math.min(heights[k-1],heights[k+1]),Math.min(heights[k-side],heights[k+side]));
        int face=Math.clamp(y-foot,0,64);
        var zones=planet.zones();
        double plateau=zones==null ? 0 : zones.highland(x,y,z);
        double steep=fade(slope,.22,1.45);
        // 取低地气温计算当地雪线。海拔已体现在雪线之上的高度差中。
        double warmth=climate.compute(new DensityFunction.SinglePointContext(x,110,z));
        double dx=22*drift.getValue(x+173,0,z-61);
        double dz=19*drift.getValue(x-157,0,z+281);
        double u=x+dx,v=z+dz;
        double wind=drift.getValue(u,0,v);
        double field=veins.getValue(.61*u,13,.61*v);
        double grain=folds.getValue(u,.08*y,v);
        double rockLine=405 + plateau*(249-146*steep) - 126*steep - 81*wind - 39*grain - 115*crown;
        double basin=Math.clamp(hollow/Math.sqrt(1+slope*slope),-1,1);
        double tongue=veins.getValue(.91*u+53,11,.91*v-97);
        double snowLine=638 + 195*warmth + 112*steep - 144*wind - 67*field - 28*grain
                - 106*tongue*steep
                - 62*basin - 145*crown;
        // 陡峭凸脊露出整片岩面，雪线不再逐格追随坡面的小台阶。
        double rib=.78*mass.getValue(u,0,v)+.74*field+.28*grain-.36*basin;
        double snow=y-snowLine-430*fade(slope,1.2,3.3)*fade(rib,.32,.74);
        if (snow<=0 && y<rockLine) return false;

        // 冰层在阴坡凹槽内成片出现，雪盖越厚，谷壁露出冰层所需的侵蚀越强。
        double channel=drift.getValue(u*.78+243,41,v*.83+17)
                +.48*veins.getValue(u*.67,76,v*.67)+.3*basin+.16*steep;
        double ice=fade(channel,.10,.56)*fade(snow,14,85);
        int frost=snow<=0 ? 0 : 3+(int)(12*fade(snow,0,310)+4*Math.max(0,basin));
        int cover=frost==0 ? 0 : frost+(int)Math.ceil(face*(.5+.5*fade(snow,0,120)));
        int cap=(int)Math.round(cover*(1-ice));
        int depth=Math.max(cover+2,Math.max(face+3,7+(int)(4*grain)));
        boolean changed=false;
        for(int d=0;d<depth;d++) {
            int h=y-d;
            var old=world.getBlockState(pos.set(x,h,z));
            if (!AlpineSurface.natural(old)) break;
            Block next;
            if (d<cap) next=Blocks.SNOW_BLOCK;
            else if (d<cover) next=channel>.92 && h<y-1 ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            else {
                // 岩层倾角随区域变化，远处保留大的岩性分区，近处露出次级夹层。
                double seam=h*.39+.23*u-.17*v+41*wind+12*field;
                double province=mass.getValue(u,.65*h,v);
                double strata=veins.getValue(u*.89,seam,v*.89);
                double layer=province+.56*strata+.22*folds.getValue(u,.19*h,v);
                next=layer>.62 ? Blocks.BLACKSTONE : layer>.21 ? Blocks.DEEPSLATE
                        : layer>-.13 ? Blocks.ANDESITE : layer>-.51 ? Blocks.STONE
                        : province<-.47 ? Blocks.GRANITE : Blocks.DIORITE;
            }
            // 矿簇只在露岩的表面和背后两格延续。白名单已排除已有矿物与地物。
            if (cover==0 && h>=350 && slope>.48 && d<=face+2) {
                var ore=Outcrop.sample(planet.seed(),x,h,z);
                if (ore!=null) {
                    boolean dark=next==Blocks.DEEPSLATE || next==Blocks.BLACKSTONE;
                    next=switch (ore) {
                        case IRON -> dark ? Blocks.DEEPSLATE_IRON_ORE : Blocks.IRON_ORE;
                        case COPPER -> dark ? Blocks.DEEPSLATE_COPPER_ORE : Blocks.COPPER_ORE;
                        case COAL -> dark ? Blocks.DEEPSLATE_COAL_ORE : Blocks.COAL_ORE;
                    };
                }
            }
            if(!old.is(next)) changed |= world.setBlock(pos,next.defaultBlockState(),2);
        }
        if (dust && (cap==0 || slope>1))
            changed |= world.setBlock(pos.set(x,y+1,z),Blocks.AIR.defaultBlockState(),2);
        return changed;
    }
}
