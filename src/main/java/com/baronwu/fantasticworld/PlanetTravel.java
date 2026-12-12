package com.baronwu.fantasticworld;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

final class PlanetTravel {
    private static final WeakHashMap<ServerPlayer,Track> tracks=new WeakHashMap<>();
    private record Track(double x,double z,int waiting,Target destination) {}
    record Target(double x,double z,boolean pole) {}

    static boolean external() {
        return ModList.get().isLoaded("circumnavigate");
    }

    // 只转换一次越界。北极外沿仍是北极，越过极点后经度相差半圈。
    static Target project(double x,double z,int d) {
        boolean polar=Math.abs(z)>d;
        if(polar) {
            x+=2*d;
            z=Math.copySign(2*d-Math.abs(z),z);
        }
        x-=4*d*Math.floor((x+2*d)/(4*d));
        return new Target(x,z,polar);
    }

    private static boolean inside(double x,double z,int d) {
        return x>=-2*d && x<2*d && Math.abs(z)<=d;
    }

    static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var settings=AtlasSettings.active;
        var level=player.serverLevel();
        if(!settings.travelEnabled() || level.dimension()!=Level.OVERWORLD || player.isPassenger()
                || player.isVehicle() || !player.isAlive() || player.isSleeping()
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)
                || !generator.stable(NoiseGeneratorSettings.OVERWORLD)) {
            tracks.remove(player);
            return;
        }
        int d=settings.poleDistance();
        double x=player.getX(), z=player.getZ();
        var prev=tracks.put(player,new Track(x,z,0,null));
        // 限制为从内向外的连续移动，避免旧位置、命令或维度切换触发意外传送。
        if(prev==null || inside(x,z,d)
                || prev.waiting==0 && !inside(prev.x,prev.z,d)
                || Math.abs(x-prev.x)>64 || Math.abs(z-prev.z)>64)return;
        if (prev.waiting>=2400) {
            player.displayClientMessage(Component.literal("对岸加载超时，请退回后重试"),true);
            return;
        }
        // 等候时锁定最初的目标区块，否则持续飞行会不断丢弃快要生成好的落点。
        var dest=prev.destination==null ? project(x,z,d) : prev.destination;
        int bx=(int)Math.floor(dest.x),bz=(int)Math.floor(dest.z);
        var cp=new ChunkPos(bx>>4,bz>>4);
        var chunks=level.getChunkSource();
        if(!level.getWorldBorder().isWithinBounds(new BlockPos(bx,0,bz)))return;
        // 用短期区块票异步等候，不能在玩家 tick 中同步生成远处的山地。
        chunks.addRegionTicket(TicketType.POST_TELEPORT,cp,1,player.getId());
        var chunk=chunks.getChunkNow(cp.x,cp.z);
        if(chunk==null) {
            tracks.put(player,new Track(x,z,prev.waiting+1,dest));
            if(prev.waiting%100==0)player.displayClientMessage(Component.literal("正在加载另一侧地形，退回可取消"),true);
            return;
        }
        int y=1+chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,bx&15,bz&15);
        var floor=new BlockPos(bx,y-1,bz);
        var block=chunk.getBlockState(floor);
        if(y<=level.getMinBuildHeight() || y+1>=level.getMaxBuildHeight() || block.getFluidState().is(FluidTags.LAVA)
                || block.is(Blocks.CACTUS) || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE)
                || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.MAGMA_BLOCK)
                || !chunk.getBlockState(floor.above()).isAir() || !chunk.getBlockState(floor.above(2)).isAir()){
            player.displayClientMessage(Component.literal("对岸没有安全落点，请换一处越界"),true);
            return;
        }
        double landing=player.getAbilities().flying || player.isFallFlying()?Math.max(y,player.getY()):y;
        double tx=bx+.5,tz=Math.clamp(bz+.5,-d+.5,d-.5);
        var speed=player.getDeltaMovement();
        player.connection.teleport(tx,landing,tz,player.getYRot()+(dest.pole?180:0),player.getXRot());
        player.fallDistance=0;
        player.setDeltaMovement(dest.pole?speed.multiply(-1,1,-1):speed);
        player.hurtMarked=true;
        tracks.put(player,new Track(tx,tz,0,null));
    }
    private PlanetTravel(){}
}
