package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.worldgen.features.TreeFeatures;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import java.util.ArrayList;
import static com.baronwu.fantasticworld.Planet.noise;
import static com.baronwu.fantasticworld.Planet.point;

/**
 * alpha.104 AeolianSurface 在本区块绘制沙面和苔斑，记录留给植物的空位。
 * 岩檐下与露天谷底都用同一份岩台剖面。等地表和绿洲完成后才生成高株和地被。
 */
final class AeolianGarden {
    enum Cover { SAND, RED, MOSS, TURF }
    enum Plant { NONE, CANOPY, SAGUARO, CACTUS, HERB, SCRUB }
    record Patch(Cover cover,Plant plant) {}
    private record Spot(BlockPos base,Plant plant,long seed) {}
    private final ArrayList<Spot> spots=new ArrayList<>();

    // 同一区域的高株只取半径内最强种点，避免按区块抽签留下接缝。
    private static boolean dominant(int x,int z,long salt,double chance,int gap) {
        double apex=point(x,z,salt);
        if(apex<1-2*chance)return false;
        for(int dx=-gap;dx<=gap;dx++)for(int dz=-gap;dz<=gap;dz++)
            if(dx*dx+dz*dz<=gap*gap && point(x+dx,z+dz,salt)>apex)return false;
        return true;
    }

    static Patch sample(AeolianDesert d,AeolianMesa.Section section,int x,int y,int z,boolean covered,boolean road) {
        if(road)return new Patch(Cover.SAND,Plant.NONE);
        long seed=d.seed();
        boolean valley=y<=section.floor()+3;
        boolean cap=!valley && section.table()>section.top();
        // 大片湿润沙床沿崖脚延伸，短波扰动只打散边缘。岩檐下更湿，干台顶保留少量苔斑。
        double wet=.66*noise(x/24.,z/18.,seed^0xAD01)+.34*noise(x/7.,z/7.,seed^0xAD02);
        // 露天约四分之一铺苔，檐下约三分之二。中间用窄草带过渡到沙地。
        if(valley)wet+=covered?.43:.035;
        double tint=.71*noise(x/17.,z/15.,seed^0xAE31)+.29*noise(x/5.,z/6.,seed^0xAE32);
        // alpha.105 沙、苔藓和原生草斑在边缘交错。保留高株竞争距离和模组植物优先级。
        if(d.galleries()) {
            wet+=.22*noise(x/3.,z/4.,seed^10524)+.10*point(x,z,seed^10525);
            tint+=.25*noise(x/4.,z/3.,seed^10526);
        }
        double cut=cap?.63:valley?.27:.39;
        Cover cover=wet>cut?Cover.MOSS:wet>cut-.12 && !cap?Cover.TURF:
                tint>(valley?.44:.22)?Cover.RED:Cover.SAND;
        boolean green=cover==Cover.MOSS || cover==Cover.TURF;
        double roll=.5+.5*point(x,z,seed^0xAD03);
        // 残台上以巨柱为主，后方高崖以伞冠为轮廓。谷底留出足够宽的干燥通道。
        if(!cap && (valley?green:wet>-.14) && Math.abs(AeolianMesa.offset(d,x,z))>10
                && dominant(x,z,seed^0xAD04,valley?.016:.012,5))
            return new Patch(cover,Plant.CANOPY);
        if(green)return new Patch(cover,roll<.19?Plant.HERB:Plant.NONE);
        // 分叉株侧枝占地较宽，台面上的高株中心保持至少六格间距。
        if(!covered && dominant(x,z,seed^0xAD05,cap?.006:valley?.0011:.002,6))
            return new Patch(cover,Plant.SAGUARO);
        if(roll<(cap?.012:valley?.006:.004))return new Patch(cover,Plant.CACTUS);
        return new Patch(cover,roll>.96?Plant.SCRUB:Plant.NONE);
    }

    boolean surface(WorldGenLevel world,AeolianDesert d,AeolianMesa.Section section,int x,int y,int z,
                    boolean covered,boolean road) {
        var plan=sample(d,section,x,y,z,covered,road);
        var soil=switch(plan.cover()) {
            case SAND -> Blocks.SAND;
            case RED -> Blocks.RED_SAND;
            case MOSS -> Blocks.MOSS_BLOCK;
            case TURF -> Blocks.GRASS_BLOCK;
        };
        var base=new BlockPos(x,y,z);
        if(plan.plant()!=Plant.NONE)spots.add(new Spot(base,plan.plant(),d.seed()));
        return !world.getBlockState(base).is(soil) && world.setBlock(base,soil.defaultBlockState(),2);
    }

    // 只交给地物已查过净空的落点。遇到石拱顶、现有树木和结构时保留原貌。
    private static boolean room(WorldGenLevel world,BlockPos ground,int height) {
        var p=new BlockPos.MutableBlockPos();
        for(int dy=1;dy<=height;dy++)for(int dx=-1;dx<=1;dx++)for(int dz=-1;dz<=1;dz++)
            if(!world.isEmptyBlock(p.setWithOffset(ground,dx,dy,dz)))return false;
        return true;
    }

    private static boolean tree(FeaturePlaceContext<?> ctx,DunePlants plants,BlockPos base,RandomSource rng) {
        var world=ctx.level();
        if(!room(world,base,10))return false;
        // alpha.104 本区块先栽树，仙人掌会按实际叶片验空。相邻区块可能已经种好仙人掌，
        // 给弯曲树干、伞冠和一格生存间隙合计留出 7 格，避免后长的叶片贴住高柱。
        var cursor=new BlockPos.MutableBlockPos();
        for(int dx=-7;dx<=7;dx++)for(int dz=-7;dz<=7;dz++)for(int dy=1;dy<=12;dy++)
            if(world.getBlockState(cursor.setWithOffset(base,dx,dy,dz)).is(Blocks.CACTUS))return false;
        var old=world.getBlockState(base);
        world.setBlock(base,Blocks.DIRT.defaultBlockState(),2);
        var root=base.above();
        if(plants.canopy(ctx,root,rng))return true;
        // 模组地物拒绝该点后，仍须确认根位空闲。保留原版金合欢作为无依赖的树种。
        if(world.isEmptyBlock(root) && world.registryAccess().registryOrThrow(Registries.CONFIGURED_FEATURE)
                .getOrThrow(TreeFeatures.ACACIA).place(world,ctx.chunkGenerator(),rng,root))return true;
        if(world.getBlockState(base).is(Blocks.DIRT) && world.isEmptyBlock(root))world.setBlock(base,old,2);
        return false;
    }

    private static boolean cactus(FeaturePlaceContext<?> ctx,DunePlants plants,BlockPos base,RandomSource rng,boolean giant) {
        var world=ctx.level();
        if(giant && room(world,base,11) && plants.saguaro(ctx,base.above(),rng))return true;
        // 没有模组巨柱时使用能自然存活的原版直柱。矮株和高株共存，逐节验空避免掉落。
        int height=giant?6+rng.nextInt(4):1+rng.nextInt(4);
        var cactus=Blocks.CACTUS.defaultBlockState();
        for(int h=1;h<=height;h++) {
            var p=base.above(h);
            if(!world.isEmptyBlock(p) || !cactus.canSurvive(world,p))return h>1;
            world.setBlock(p,cactus,2);
        }
        return true;
    }

    boolean finish(FeaturePlaceContext<?> ctx) {
        if(spots.isEmpty())return false;
        var world=ctx.level();
        var plants=new DunePlants(world);
        boolean changed=false;
        // 高植株先占位，小草只能补空。复查地面，避免覆写随后生成的绿洲、水与模组根系。
        for(Plant pass:Plant.values())for(var spot:spots) {
            if(spot.plant()!=pass)continue;
            var base=spot.base();
            var soil=world.getBlockState(base);
            boolean sand=soil.is(Blocks.SAND) || soil.is(Blocks.RED_SAND);
            if(!sand && !soil.is(Blocks.MOSS_BLOCK) && !soil.is(Blocks.GRASS_BLOCK))continue;
            var p=base.above();
            if(!world.isEmptyBlock(p))continue;
            var rng=RandomSource.create(spot.seed()^base.asLong()^0xAD06);
            if(pass==Plant.CANOPY)changed|=tree(ctx,plants,base,rng);
            else if(pass==Plant.SAGUARO || pass==Plant.CACTUS) {
                if(sand)changed|=cactus(ctx,plants,base,rng,pass==Plant.SAGUARO);
            } else if(plants.herb(ctx,p,rng))changed=true;
            else {
                // 限制谷底碎花比例，露出成片苔面，干旱处保留枯灌木。
                int pick=rng.nextInt(12);
                var plant=sand?Blocks.DEAD_BUSH:pick==0?Blocks.FLOWERING_AZALEA:pick==1?Blocks.ALLIUM:
                        pick<4?Blocks.AZALEA:pick<7?Blocks.MOSS_CARPET:Blocks.SHORT_GRASS;
                var state=plant.defaultBlockState();
                if(state.canSurvive(world,p))changed|=world.setBlock(p,state,2);
            }
        }
        return changed;
    }
}
