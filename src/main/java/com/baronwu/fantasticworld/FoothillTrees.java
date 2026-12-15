package com.baronwu.fantasticworld;

import com.mojang.serialization.MapCodec;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.placement.*;
import static com.baronwu.fantasticworld.PeakHeight.fade;

/** 只影响高原草甸自带的树。低处成片，越接近雪沟或陡壁越稀。 */
final class FoothillTrees extends PlacementFilter {
    private final boolean meadow;
    private FoothillTrees(boolean meadow) { this.meadow=meadow; }
    static final MapCodec<FoothillTrees> CODEC=Codec.BOOL.fieldOf("meadow")
            .xmap(FoothillTrees::new,filter->filter.meadow);
    static final PlacementModifierType<FoothillTrees> TYPE=()->CODEC;
    @Override public PlacementModifierType<?> type() {return TYPE;}

    @Override protected boolean shouldPlace(PlacementContext ctx,RandomSource random,BlockPos pos) {
        var planet=AtlasSettings.active.planet();
        if (planet==null || planet.zones()==null || !planet.zones().alpineChains()) return meadow;
        int x=pos.getX(),y=pos.getY(),z=pos.getZ();
        if(y>=733)return false;
        // 新山坡等草皮完成后按该列的温度种树，避免旧针叶林抢先覆盖暖坡。
        if (planet.zones().alpineFlanks() && y>=495 && planet.zones().zone(x,z).range()>.008)
            return false;
        if (!meadow) {
            double r=planet.zones().zone(x,z).range();
            double foot=fade(r,.012,.12)*(1-fade(y,645,733));
            if (foot<=0) return false;
            double grove=FaceNoise.field(planet.seed()^0x112cL,x,0,z,123,1)
                    +.32*FaceNoise.field(planet.seed()^0x719L,x,0,z,37,1);
            if (random.nextDouble()>=foot*fade(grove,-.16,.43)) return false;
        }
        for(int i=-1;i<=1;i++) for(int k=-1;k<=1;k++) {
            if (i==0 && k==0) continue;
            int h=ctx.getHeight(Heightmap.Types.OCEAN_FLOOR,x+3*i,z+3*k);
            if (Math.abs(h-y)>2) return false;
        }
        return true;
    }
}
