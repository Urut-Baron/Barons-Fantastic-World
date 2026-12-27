package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import static com.baronwu.fantasticworld.HangingValleys.Site;

/**
 * alpha.103 由 Meltwater 在装饰收尾时处理主瀑的湿岩、潭缘和岩肋。
 * 两道唇线共用 ValleyRunoff 参数。只读写当前列，保护树根、矿脉、结构及模组方块。
 */
final class CascadeRock {
    private CascadeRock() {}

    static boolean paint(WorldGenLevel world,Site s,AlpineDivide r,BlockPos.MutableBlockPos p,
                         int x,int z,double a,double b,Meltwater w) {
        double upper=a-CascadeValley.lip(r,s,b);
        double lower=upper-r.runoff().bench(s,b);
        if(upper< -27 || lower>86)return false;
        int top=world.getHeight(Heightmap.Types.OCEAN_FLOOR,x,z)-1;
        if(top<w.level()-4 || top>w.level()+9)return false;
        // 内唇和外唇的局部湿壁沿水帘向下延伸。远离落差只染潭缘一两层。
        double face=upper<0?upper:lower;
        // alpha.105 错层岩池的两道湿壁随各自的水帘结束。
        double lowerShare=r.runoff().lowerShare(s,b);
        double portion=upper<0?1-lowerShare:lowerShare;
        int wall=(int)Math.round((r.head()-91)*CascadeValley.last(s)*portion);
        int depth=face> -5 && face<0 ? wall+2:2;
        double shade=s.noise(a/13,b/9,10320);
        boolean changed=false;
        for(int h=top;h>top-depth;h--) {
            var old=world.getBlockState(p.set(x,h,z));
            // 白名单停在夹层处，避免从地表穿过树木、矿石或洞顶。
            if(!old.is(Blocks.STONE) && !old.is(Blocks.ANDESITE) && !old.is(Blocks.TUFF)
                    && !old.is(Blocks.GRAVEL) && !old.is(Blocks.GRANITE) && !old.is(Blocks.DIORITE))break;
            double seam=s.noise(b/8,h/4.,10321)+.37*shade;
            double spray=(depth>2 && top-h>wall*.68 || lower>7) ? .25:0;
            var block=seam+spray>.66 ? Blocks.MOSSY_COBBLESTONE : seam>.23 ? Blocks.TUFF
                    :seam<-.48 ? Blocks.COBBLESTONE : h<top && depth>2 ? Blocks.STONE:Blocks.ANDESITE;
            if(!old.is(block))changed|=world.setBlock(p,block.defaultBlockState(),2);
        }
        return changed;
    }
}
