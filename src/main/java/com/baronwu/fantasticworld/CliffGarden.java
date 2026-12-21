package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * alpha.67 只处理当前区块。按山壁坐标系布置冰刺、岩台和湖盆，
 * 让色带、洞厅与悬挑的实际表面相交。不给相邻区块写方块。
 */
final class CliffGarden {
    private CliffGarden() {}

    // 在所有群系的树木装饰之前露出脊背碎石。只换天然土表，不砍成树或清空整列。
    static boolean prepare(WorldGenLevel world,Planet planet,int x0,int z0) {
        var s=HangingValleys.at(planet.valleys(),x0+8,z0+8);
        if(s==null)return false;
        double u=s.along(x0+8,z0+8),v=s.across(x0+8,z0+8);
        // 维护提示：这里用非短路或，写水成功后仍要准备岸边植被。改成短路或会跳过后半段。
        if(s.divided())return Meltwater.place(world,s,x0,z0,false) | FoothillFlora.prepare(world,s,x0,z0);
        if(s.curved()) {
            boolean changed=fillBasin(world,s,x0,z0);
            changed|=FoothillFlora.prepare(world,s,x0,z0);
            return changed;
        }
        if(!s.arched() || Math.abs(v-StoneArch.axis(s,u))>38)return fillBasin(world,s,x0,z0);
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int x=x0;x<x0+16;x++)for(int z=z0;z<z0+16;z++) {
            if(!StoneArch.clearing(s,s.along(x,z),s.across(x,z)))continue;
            int y=world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,x,z)-1;
            var state=world.getBlockState(p.set(x,y,z));
            if(!state.is(net.minecraft.tags.BlockTags.DIRT))continue;
            double patch=s.noise(x/13.,z/13.,922)+.47*s.noise(x/4.,z/4.,923);
            var rock=patch<-.33?Blocks.TUFF:patch>.22?Blocks.ANDESITE:Blocks.GRAVEL;
            changed|=world.setBlock(p,rock.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean fillBasin(WorldGenLevel world,HangingValleys.Site s,int x0,int z0) {
        if(s.valley()) {
            if(!byWater(s,x0,z0))return false;
        } else if(Math.abs(s.across(x0+8,z0+8))>285
                ||Math.abs(s.along(x0+8,z0+8)-190)>380)return false;
        var p=new BlockPos.MutableBlockPos();
        if(!s.lake() && !s.natural()) {
            if(s.curved())return false;
            if(Math.abs(s.along(x0+8,z0+8)-142)>43||Math.abs(s.across(x0+8,z0+8))>81)return false;
            var climate=world.getLevel().getChunkSource().randomState().sampler().temperature();
            for(var f:FrostSpire.plan(s,cold(s,climate)))
                if(f.melt())return splash(world,p,s,f,x0,z0);
            return false;
        }
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            var c=CliffProfile.at(s,x,z);
            if(c!=null&&c.waterBasin())
                changed|=lake(world,p,c,x,z);
        }
        return changed;
    }

    // 先在落点铺一小片冲刷裸岩，避免邻区的树从水柱下方长出。水在植被阶段后再落下。
    private static boolean splash(WorldGenLevel world,BlockPos.MutableBlockPos p,HangingValleys.Site s,
                                  FrostSpire tip,int x0,int z0) {
        boolean changed=false;
        for(int x=x0;x<x0+16;x++)for(int z=z0;z<z0+16;z++) {
            double distance=Math.hypot(x-tip.tipX(),z-tip.tipZ());
            if(distance>14)continue;
            double patch=s.noise(x/5.,z/5.,864);
            if(distance>10+3*patch+Planet.point(x,z,s.seed()))continue;
            int y=world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG,x,z)-1;
            var bed=world.getBlockState(p.set(x,y,z));
            if(!bed.is(Blocks.MUD)&&!bed.is(Blocks.DIRT)&&!bed.is(Blocks.GRASS_BLOCK)
                    && !bed.is(Blocks.PODZOL)&&!bed.is(Blocks.COARSE_DIRT)&&!bed.is(Blocks.CLAY))continue;
            var rock=patch<-.3?Blocks.ANDESITE:patch>.28?Blocks.TUFF:Blocks.STONE;
            changed|=world.setBlock(p,rock.defaultBlockState(),2);
        }
        return changed;
    }

    private static double cold(HangingValleys.Site s,DensityFunction climate) {
        return -climate.compute(new DensityFunction.SinglePointContext(s.x(),810,s.z()));
    }

    static boolean place(WorldGenLevel world,Planet planet,int x0,int z0,DensityFunction climate) {
        var s=HangingValleys.at(planet.valleys(),x0+8,z0+8);
        if(s==null)return false;
        if(s.divided())return Meltwater.place(world,s,x0,z0,true);
        if(s.valley())return valleyBanks(world,s,x0,z0);
        if(s.arched() && s.across(x0+8,z0+8)>470)
            return arch(world,planet.seed(),s,x0,z0);
        if(s.along(x0+8,z0+8)>551 || s.along(x0+8,z0+8)<-310
                || Math.abs(s.across(x0+8,z0+8))>470)return false;
        // 整面崖用同一处的气候分型，防止相邻区块在晶体中段截断。
        var spires=FrostSpire.plan(s,cold(s,climate));
        var trail=CliffTrail.plan(s);
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            var c=CliffProfile.at(s,x,z);
            if(c==null)continue;
            for(var spire:spires)changed|=spire.place(world,p,c,x,z);
            for(var spire:spires)changed|=spire.finish(world,p,c,x,z);
            changed|=trail.place(world,p,c,x,z);
            if(c.weight()<.85)continue;
            double wall=c.wall();
            // 末阶段只对被邻区植被或雪层抢占的浅水边缘补水。
            if(c.shore()<1.09 && c.floor()<=c.waterline()
                    && world.isEmptyBlock(p.set(x,c.waterline(),z)))changed|=lake(world,p,c,x,z);
            if((!s.curved() || s.lake() || s.natural()) && c.shore()<1.30 && wall>16 && c.floor()>c.waterline() && c.floor()<c.waterline()+13)
                changed|=bank(world,p,c,x,z);
            if(wall>=-209&&wall<14) {
                changed|=face(world,p,c,x,z,planet.seed());
            }
        }
        return changed;
    }

    // alpha.76 水位与上游植被阶段一致，检查范围外扩一个区块覆盖斜向岸线。
    private static boolean byWater(HangingValleys.Site s,int x0,int z0) {
        double u=s.along(x0+8,z0+8);
        return u>280 && u<1004 && Math.abs(s.across(x0+8,z0+8))<304;
    }

    private static boolean valleyBanks(WorldGenLevel world,HangingValleys.Site s,int x0,int z0) {
        if(!byWater(s,x0,z0))return false;
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            var c=CliffProfile.at(s,x,z);
            if(c==null || c.shore()>1.29)continue;
            if(c.floor()>c.waterline())changed|=bank(world,p,c,x,z);
            else if(c.waterBasin() && world.isEmptyBlock(p.set(x,c.waterline(),z)))
                changed|=lake(world,p,c,x,z);
        }
        return changed;
    }

    // 地表着色只能看到最高的一层。按实际拱腹补岩层，并给洞底石面留些湿润的苔藓。
    private static boolean arch(WorldGenLevel world,long seed,HangingValleys.Site s,int x0,int z0) {
        if(Math.abs(s.along(x0+8,z0+8)-StoneArch.BEND)>216)return false;
        var p=new BlockPos.MutableBlockPos();
        boolean changed=false;
        for(int z=z0;z<z0+16;z++)for(int x=x0;x<x0+16;x++) {
            double u=s.along(x,z),v=s.across(x,z);
            var a=StoneArch.column(s,u,v);
            if(a==null || a.ceiling()<=a.ground()+5 || a.surface()<a.ceiling())continue;
            var beds=MountainBeds.column(seed,x,z);
            int roof=(int)Math.floor(a.ceiling());
            for(int y=roof;y<=roof+8;y++) {
                if(!world.getBlockState(p.set(x,y,z)).is(Blocks.STONE))continue;
                var block=AlpineMantle.block(beds.at(y));
                if(block!=Blocks.STONE)changed|=world.setBlock(p,block.defaultBlockState(),2);
            }
            int floor=(int)Math.floor(a.ground());
            double patch=s.noise(u/21,v/27,918)+.32*s.noise(u/6,v/7,919);
            if(patch>.14 && world.isEmptyBlock(p.set(x,floor+1,z))
                    && world.getBlockState(p.set(x,floor,z)).is(Blocks.STONE)) {
                var block=patch>.49?Blocks.MOSS_BLOCK:Blocks.TUFF;
                changed|=world.setBlock(p,block.defaultBlockState(),2);
            }
        }
        return changed;
    }

    // 岸边由贴水的卵石滩逐渐过渡为苔藓和蕨丛，不把整圈湖岸染成同色。
    private static boolean bank(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z) {
        int y=world.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,x,z)-1;
        if(y<c.waterline()||y>c.waterline()+13 || !AlpineSurface.natural(world.getBlockState(p.set(x,y,z))))
            return false;
        double patch=c.site().noise(x/21.,z/21.,87)+.38*c.groove();
        var b=y<=c.waterline()+2? (patch<0?Blocks.ANDESITE:Blocks.TUFF):
                patch<-.32?Blocks.COARSE_DIRT:patch>.14?Blocks.MOSS_BLOCK:Blocks.GRASS_BLOCK;
        if(c.site().valley() && y<=c.waterline()+2)
            b=patch<-.22 ? Blocks.ANDESITE : patch>.31 ? Blocks.SAND : Blocks.GRAVEL;
        boolean changed=world.setBlock(p,b.defaultBlockState(),2);
        if(b==Blocks.MOSS_BLOCK && Planet.point(x,z,c.site().seed())>.38 && world.isEmptyBlock(p.set(x,y+1,z))) {
            var fern=patch>.70 ? Blocks.FLOWERING_AZALEA : Blocks.FERN;
            if(fern.defaultBlockState().canSurvive(world,p))changed|=world.setBlock(p,fern.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean lake(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z) {
        int line=c.waterline();
        // 只填预测谷床以上的空格，保留已有结构和矿物。不能根据树冠猜湖底。
        boolean changed=false;
        for(int y=(int)c.floor();y<=line;y++) {
            var b=world.getBlockState(p.set(x,y,z));
            if(b.isAir()||b.getBlock() instanceof BushBlock||b.is(Blocks.SNOW)
                    ||b.is(Blocks.MOSS_CARPET)||b.is(Blocks.CAVE_VINES)||b.is(Blocks.CAVE_VINES_PLANT))
                changed|=world.setBlock(p,Blocks.WATER.defaultBlockState(),2);
        }
        return changed;
    }

    private static boolean face(WorldGenLevel world,BlockPos.MutableBlockPos p,CliffProfile c,int x,int z,long worldSeed) {
        var s=c.site();
        var beds=MountainBeds.column(s.linked()?worldSeed:s.seed(),x,z,s.natural());
        boolean changed=false;
        int floor=(int)c.floor();
        double join=PeakHeight.fade(c.wall()+15*c.groove(),-205,-146);
        if(join<=0)return false;
        // 上层露出随褶皱弯曲的岩层，避开已有矿脉、结构与人工方块。
        for(int y=floor+2;y<=c.lip()+15;y++) {
            var b=world.getBlockState(p.set(x,y,z));
            if(!b.is(Blocks.STONE))continue;
            // 让岩层的交界沿褶皱破碎，防止涂色范围末端留下垂直切线。
            if(join<1 && .5+.5*FaceNoise.field(s.seed()^0xa22,x,y,z,8,11)>join)continue;
            double joint=FaceNoise.field(s.seed()^0xd81,x,y,z,13,21);
            var rock=AlpineMantle.block(beds.at(y+(int)Math.round(9*joint+3*c.groove())));
            if(joint>.61)rock=Blocks.TUFF;
            if(rock!=Blocks.STONE)changed|=world.setBlock(p,rock.defaultBlockState(),2);
        }
        if(c.wall()>-17||c.wall()< -120||Math.abs(c.v())>151||floor<c.waterline()&&s.lake())return changed;
        double patch=s.noise(x/18.,z/18.,64)+.31*s.noise(x/5.,z/5.,65);
        if(patch<-.32)return changed;
        for(int y=floor+6;y>=floor-4;y--) {
            if(!world.isEmptyBlock(p.set(x,y+1,z)))continue;
            if(!AlpineSurface.natural(world.getBlockState(p.set(x,y,z))))continue;
            changed|=world.setBlock(p,Blocks.MOSS_BLOCK.defaultBlockState(),2);
            double pick=Planet.point(x,z,s.seed());
            var plant=pick>.955?Blocks.FLOWERING_AZALEA:pick>.73?Blocks.FERN:pick>.02?Blocks.MOSS_CARPET:null;
            if(plant!=null&&plant.defaultBlockState().canSurvive(world,p.set(x,y+1,z)))
                changed|=world.setBlock(p,plant.defaultBlockState(),2);
            break;
        }
        if(Planet.point(x,z,s.seed()^54)>.89) {
            int roof=floor+15;
            while(roof<c.lip()&&world.isEmptyBlock(p.set(x,roof,z)))roof++;
            if(!AlpineSurface.mountainMaterial(world.getBlockState(p)))return changed;
            int length=2+(int)(8*(1+patch));
            for(int i=1;i<=length&&roof-i>floor+4;i++) {
                if(!world.isEmptyBlock(p.set(x,roof-i,z)))break;
                var vine=(i==length||roof-i==floor+5?Blocks.CAVE_VINES:Blocks.CAVE_VINES_PLANT)
                        .defaultBlockState().setValue(CaveVines.BERRIES,i==length||i%5==0);
                changed|=world.setBlock(p,vine,2);
            }
        }
        return changed;
    }

}
