package com.baronwu.fantasticworld;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;

/** 在已有山地洞室中补充繁茂洞穴植被。装饰阶段光照尚未计算，用岩顶厚度排除露天列。 */
final class ShelteredCaves {
    private ShelteredCaves() {}

    static boolean place(WorldGenLevel world, ChunkAccess chunk, Planet planet) {
        if (chunk.hasAnyStructureReferences()) return false;
        int x0=chunk.getPos().getMinBlockX(), z0=chunk.getPos().getMinBlockZ();
        var zones=planet.zones();
        if (zones==null) return false;
        var pos=new BlockPos.MutableBlockPos();
        boolean changed=false;
        // 整段实心的高山不扫描。只从石质洞底开始，跨区段读取同一列的洞顶。
        for (int s=chunk.getSectionIndex(-32); s<=chunk.getHighestFilledSectionIndex(); s++) {
            var section=chunk.getSection(s);
            if (section.hasOnlyAir() || !section.maybeHas(BlockState::isAir)) continue;
            int base=chunk.getSectionYFromSectionIndex(s)*16;
            for (int z=0;z<16;z++) for (int x=0;x<16;x++) {
                int bx=x0+x, bz=z0+z;
                for (int h=0;h<16;h++) {
                    if (!section.getBlockState(x,h,z).isAir()) continue;
                    int y=base+h;
                    if (!rock(chunk.getBlockState(pos.set(bx,y-1,bz)))) continue;
                    int roof=y;
                    int limit=Math.min(y+80,chunk.getMaxBuildHeight()-3);
                    while (roof<limit && chunk.getBlockState(pos.set(bx,roof,bz)).isAir()) roof++;
                    h=roof-base;
                    if (roof==limit || roof-y<5 || !rock(chunk.getBlockState(pos))) continue;
                    if (!rock(chunk.getBlockState(pos.set(bx,roof+1,bz)))
                            || !rock(chunk.getBlockState(pos.set(bx,roof+2,bz)))) continue;
                    if (y<96 && zones.zone(bx,bz).plateau()<.1 && zones.section(bx,bz).weight()<.2
                            && zones.fjord(bx,bz)<.15) continue;
                    // 同一洞室可以跨越多个三维群系，不能只依据脚下的群系判断藤蔓能否生长。
                    if (protectedCave(world,pos,bx,bz,y-1,roof)) continue;
                    changed |= garden(world,bx,y,bz,roof,planet.seed(),pos);
                }
            }
        }
        return changed;
    }

    private static boolean protectedCave(WorldGenLevel world, BlockPos.MutableBlockPos pos,
                                         int x,int z,int bottom,int roof) {
        for (int y=bottom;y<=roof;y++) {
            var biome=world.getBiome(pos.set(x,y,z));
            if (biome.is(Biomes.DEEP_DARK) || biome.is(Biomes.DRIPSTONE_CAVES)
                    || biome.is(Biomes.LUSH_CAVES)) return true;
        }
        return false;
    }

    private static boolean garden(WorldGenLevel world, int x, int y, int z, int roof,
                                  long seed, BlockPos.MutableBlockPos pos) {
        double patch=Planet.noise(x/16.,z/16.,seed^0x736fL)
                +.55*Planet.noise(x/5.,z/5.,seed^0x24b9L);
        double leaf=Planet.point(x,z,seed+31L*y);
        double vine=Planet.point(x,z,seed-53L*roof);
        if (patch<-.34 && vine<.95) return false;
        boolean changed=false;
        if (patch>-.19) {
            changed=world.setBlock(pos.set(x,y-1,z),Blocks.MOSS_BLOCK.defaultBlockState(),2);
            var plant=leaf>.93 ? Blocks.FLOWERING_AZALEA : leaf>.72 ? Blocks.FERN :
                    leaf>.16 ? Blocks.MOSS_CARPET : null;
            if (plant!=null && plant.defaultBlockState().canSurvive(world,pos.set(x,y,z)))
                changed |= world.setBlock(pos,plant.defaultBlockState(),2);
        }
        if (vine>.87) {
            // 藤蔓末端带浆果，保留至少三格通道。整个跨度已经确认是空气。
            int length=Math.min(roof-y-3,1+(int)(3*(1+leaf)));
            for (int i=1;i<=length;i++) {
                boolean tip=i==length;
                var state=(tip ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT)
                        .defaultBlockState().setValue(CaveVines.BERRIES,tip);
                changed |= world.setBlock(pos.set(x,roof-i,z),state,2);
            }
        } else if (vine<-.965 && patch>.18) {
            var flower=Blocks.SPORE_BLOSSOM.defaultBlockState();
            if (flower.canSurvive(world,pos.set(x,roof-1,z))) changed |= world.setBlock(pos,flower,2);
        }
        return changed;
    }

    private static boolean rock(BlockState s) {
        return s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE) || s.is(Blocks.GRANITE)
                || s.is(Blocks.DIORITE) || s.is(Blocks.ANDESITE) || s.is(Blocks.TUFF);
    }
}
