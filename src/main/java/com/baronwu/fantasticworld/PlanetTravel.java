package com.baronwu.fantasticworld;

import java.util.WeakHashMap;
import com.baronwu.fantasticworld.VoyageProtocol.Phase;
import net.minecraft.core.Direction;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.neoforged.neoforge.network.PacketDistributor;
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
    private static long sequence;
    private static final class Track {
        double x,z,originX,originZ,best;
        int waiting, vehicle, readyTicks;
        boolean covered;
        long started=-1;
        long token;
        Target destination;
        Object ship;
        java.util.Set<Object> formation;
        Direction edge;
        boolean guidanceOnly,confirmed,atSea,outside,near;
        Track(double x,double z) {
            this.x=originX=x;
            this.z=originZ=z;
        }
        void publish(ServerPlayer player,double distance) {
            PacketDistributor.sendToPlayer(player,new VoyageProtocol.Prompt(token,guidanceOnly,
                    edge==null?"":edge.getName(),confirmed,Math.max(0,(int)Math.ceil(distance))));
        }
        void cue(ServerPlayer player,Phase phase) {
            PacketDistributor.sendToPlayer(player,new VoyageProtocol.Cue(token,phase,0,0,0));
        }
        void clear(ServerPlayer player) {
            if(token==0) return;
            if(destination!=null) cue(player,Phase.CANCELLED);
            readyTicks=0;
            covered=false;
            token=0;
            edge=null;
            destination=null;
            formation=null;
            ship=null;
            waiting=0;
            confirmed=false;
            started=-1;
            publish(player,0);
        }
    }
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

    private static double distance(Direction edge,double x,double z,int d) {
        return edge.getStepX()!=0 ? 2*d-edge.getStepX()*x : d-edge.getStepZ()*z;
    }

    private static Direction approach(Track t,ServerPlayer p,int d) {
        double x=t.x,z=t.z;
        double eastWest=2*d-Math.abs(x),northSouth=d-Math.abs(z);
        // 近边界保留陆路和极地通行。远洋只采样气候，不加载沿途区块。
        if(Math.min(eastWest,northSouth)<=Math.min(512,d/4)) {
            return eastWest<northSouth ? (x<0?Direction.WEST:Direction.EAST)
                    : (z<0?Direction.NORTH:Direction.SOUTH);
        }
        if(p.tickCount%10==0) {
            var level=p.serverLevel();
            var sampler=level.getChunkSource().randomState().sampler();
            t.atSea=p.getY()>=level.getSeaLevel()-4 && sampler.continentalness().compute(
                    new DensityFunction.SinglePointContext(p.getBlockX(),0,p.getBlockZ()))<-.45;
            if(!t.atSea) { t.originX=x; t.originZ=z; }
        }
        if(!t.atSea) return null;
        if(t.edge!=null) return t.edge;
        double dx=x-t.originX,dz=z-t.originZ;
        if(dx*dx+dz*dz<128*128) return null;
        return Math.abs(dx)>Math.abs(dz) ? (dx<0?Direction.WEST:Direction.EAST)
                : (dz<0?Direction.NORTH:Direction.SOUTH);
    }

    static void hold(ServerPlayer player,VoyageProtocol.Hold packet) {
        var t=tracks.get(player);
        if(t==null || t.token==0 || packet.token()!=t.token) return;
        if(t.confirmed) {
            if(packet.action()==VoyageProtocol.ABORT && t.destination!=null) reset(player);
            if(packet.action()==VoyageProtocol.COVERED && t.readyTicks>0) t.covered=true;
            return;
        }
        switch(packet.action()) {
            case VoyageProtocol.START -> t.started=net.minecraft.Util.getMillis();
            case VoyageProtocol.CANCEL -> t.started=-1;
            case VoyageProtocol.FINISH -> {
                long duration=net.minecraft.Util.getMillis()-t.started;
                // 区块生成会拖慢服务端 tick，远程校验用单调时钟。单机由同一进程的按键计时，避免主线程积压误判。
                if(t.started>=0 && duration<=8000 && (player.connection.getConnection().isMemoryConnection()
                        || duration>=VoyageProtocol.HOLD_TICKS*50L-250)) {
                    if(t.ship!=null && !t.guidanceOnly) {
                        var group=ShipVoyage.inspect(player.serverLevel(),t.ship);
                        if(group==null || !group.players().contains(player)) {
                            cancelShip(player,"joint");
                            return;
                        }
                        t.formation=group.bodies();
                    }
                    t.confirmed=true;
                    t.publish(player,distance(t.edge,t.x,t.z,AtlasSettings.active.poleDistance()));
                } else {
                    player.displayClientMessage(Component.translatable("voyage.bfw.retry"),true);
                }
                t.started=-1;
            }
        }
    }

    private static void reset(ServerPlayer player) {
        var prev=tracks.remove(player);
        if(prev!=null) prev.clear(player);
    }

    static void tick(PlayerTickEvent.Post event) {
        if(!(event.getEntity() instanceof ServerPlayer player))return;
        var settings=AtlasSettings.active;
        var level=player.serverLevel();
        if(!settings.travelEnabled() || level.dimension()!=Level.OVERWORLD
                || !player.isAlive() || player.isSleeping()
                || !(level.getChunkSource().getGenerator() instanceof NoiseBasedChunkGenerator generator)
                || !generator.stable(NoiseGeneratorSettings.OVERWORLD)
                || !(player.connection.getConnection().isMemoryConnection() || player.connection.hasChannel(VoyageProtocol.Cue.TYPE))) {
            reset(player);
            return;
        }
        int d=settings.poleDistance();
        double x=player.getX(), z=player.getZ();
        var t=tracks.get(player);
        boolean outside=!inside(x,z,d);
        // 只有从内向外连续移动才允许越界，指令直达边界外不触发。
        if(t==null || Math.abs(x-t.x)>64 || Math.abs(z-t.z)>64 || (t.outside && !outside)) {
            reset(player);
            if(!outside) tracks.put(player,new Track(x,z));
            return;
        }
        t.x=x; t.z=z; t.outside=outside;
        Direction edge=approach(t,player,d);
        if(edge==null) { t.clear(player); return; }
        double remaining=distance(edge,x,z,d);
        if(remaining < -512 && t.destination==null) { reset(player); return; }
        var boat=BoatVoyage.solo(player);
        var ship=ShipVoyage.aboard(player);
        boolean guidanceOnly=ship!=null ? ship==ShipVoyage.BLOCKED : (boat==null && (player.isPassenger() || player.isVehicle()))
                || ShipGuard.nearShip(player,player.getBoundingBox().inflate(1.5));
        int vehicle=player.getRootVehicle().getId();
        if(remaining>t.best+96 && t.edge==edge && remaining>512) {
            t.clear(player);
            t.originX=x; t.originZ=z;
            return;
        }
        if(edge!=t.edge || guidanceOnly!=t.guidanceOnly || t.ship!=ship || t.vehicle!=vehicle || remaining>t.best+96) {
            t.clear(player);
            t.originX=x; t.originZ=z;
            t.token=++sequence;
            t.vehicle=vehicle;
            t.ship=ship;
            t.guidanceOnly=guidanceOnly;
            t.near=remaining<=512;
            t.best=remaining;
            t.edge=edge;
            t.publish(player,remaining);
        }
        t.best=Math.min(remaining,t.best);
        if(t.near!=(remaining<=512) || (t.confirmed && player.tickCount%20==0)) {
            t.near=remaining<=512;
            t.publish(player,remaining);
        }
        // 载具状态在等待期间也可能改变，只有同一驾驶员和同一艘船能沿用确认。
        if(!outside || !t.confirmed || guidanceOnly || remaining>0) return;
        if(++t.waiting>=2400 || t.readyTicks>=400) {
            player.displayClientMessage(Component.literal("对岸加载超时，请退回后重试"),true);
            reset(player);
            return;
        }
        if(ship!=null) {
            crossShip(player,t,d);
            return;
        }
        // 等候时锁定最初的目标区块，否则持续飞行会不断丢弃快要生成好的落点。
        if(t.destination==null) {
            t.destination=project(x,z,d);
            t.cue(player,Phase.DEPART);
        }
        var dest=t.destination;
        int bx=(int)Math.floor(dest.x),bz=(int)Math.floor(dest.z);
        var cp=new ChunkPos(bx>>4,bz>>4);
        var chunks=level.getChunkSource();
        if(!level.getWorldBorder().isWithinBounds(new BlockPos(bx,0,bz))) { reset(player); return; }
        // 用短期区块票异步等候，不能在玩家 tick 中同步生成远处的山地。
        chunks.addRegionTicket(TicketType.POST_TELEPORT,cp,1,player.getId());
        var chunk=chunks.getChunkNow(cp.x,cp.z);
        if(chunk==null) return;
        // 邻区也要就绪，避免镜头拉高后只看到脚下的一个区块。
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            if(chunks.getChunkNow(cp.x+dx,cp.z+dz)==null) return;
        }
        int y=1+chunk.getHeight(Heightmap.Types.MOTION_BLOCKING,bx&15,bz&15);
        var floor=new BlockPos(bx,y-1,bz);
        var block=chunk.getBlockState(floor);
        if(y<=level.getMinBuildHeight() || y+1>=level.getMaxBuildHeight() || block.getFluidState().is(FluidTags.LAVA)
                || block.is(Blocks.CACTUS) || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE)
                || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.MAGMA_BLOCK)
                || !chunk.getBlockState(floor.above()).isAir() || !chunk.getBlockState(floor.above(2)).isAir()){
            player.displayClientMessage(Component.literal("对岸没有安全落点，请换一处越界"),true);
            reset(player);
            return;
        }
        if(boat!=null && !BoatVoyage.openWater(player,boat,floor)) {
            player.displayClientMessage(Component.translatable("voyage.bfw.water"),true);
            reset(player);
            return;
        }
        // 不用固定延时猜测客户端的帧率。收到遮罩回执后仍在本 tick 重新检查落点与乘坐状态。
        if(t.readyTicks++==0) t.cue(player,Phase.READY);
        if(!t.covered) return;
        if(boat!=null) {
            BoatVoyage.move(player,boat,floor,dest.pole);
        } else {
            double landing=player.getAbilities().flying || player.isFallFlying()?Math.max(y,player.getY()):y;
            double tx=bx+.5,tz=Math.clamp(bz+.5,-d+.5,d-.5);
            var speed=player.getDeltaMovement();
            player.connection.teleport(tx,landing,tz,player.getYRot()+(dest.pole?180:0),player.getXRot());
            player.fallDistance=0;
            player.setDeltaMovement(dest.pole?speed.multiply(-1,1,-1):speed);
            player.hurtMarked=true;
        }
        PacketDistributor.sendToPlayer(player,new VoyageProtocol.Cue(t.token,Phase.ARRIVED,bx,y-1,bz));
        t.destination=null;
        reset(player);
    }
    // Every player must have independently confirmed this edge on the same vessel.
    // Re-read the graph, deck occupants, velocity and clearance after the whiteout.
    private static void crossShip(ServerPlayer player,Track t,int d) {
        var group=ShipVoyage.inspect(player.serverLevel(),t.ship);
        if(group==null || !group.bodies().equals(t.formation)) {
            cancelShip(player,"joint");
            return;
        }
        var crew=group.players();
        if(!crew.contains(player)) { cancelShip(player,"joint"); return; }
        for(var other:crew) {
            var track=tracks.get(other);
            if(track==null || !track.confirmed || track.edge!=t.edge || track.guidanceOnly
                    || track.vehicle!=other.getRootVehicle().getId() || track.ship!=ShipVoyage.aboard(other)
                    || !group.bodies().contains(track.ship) || other.isSleeping()) {
                if(t.destination!=null) cancelShip(player,"crew");
                else if(t.waiting%40==1) player.displayClientMessage(Component.translatable("voyage.bfw.crew"),true);
                return;
            }
        }
        // Wait for the last passenger to cross before starting any whiteout.
        for(var other:crew) {
            if(!tracks.get(other).outside) {
                if(t.destination!=null) cancelShip(player,"crew");
                return;
            }
        }
        if(t.destination==null) {
            t.destination=project(t.x,t.z,d);
            t.cue(player,Phase.DEPART);
        }
        var dest=t.destination;
        double sign=dest.pole?-1:1;
        var transform=new ShipVoyage.Transform(dest.x-sign*t.x,dest.z-sign*t.z,dest.pole);
        switch(ShipVoyage.check(player,group,transform)) {
            case WAIT -> { return; }
            case BLOCKED -> { cancelShip(player,"clearance"); return; }
            case READY -> { if(t.readyTicks++==0) t.cue(player,Phase.READY); }
        }
        for(var other:crew) {
            var track=tracks.get(other);
            if(!track.covered || !group.bodies().equals(track.formation)) return;
        }
        if(!ShipVoyage.move(group,transform)) {
            for(var other:crew) cancelShip(other,"joint");
            return;
        }
        for(var other:crew) {
            var track=tracks.get(other);
            PacketDistributor.sendToPlayer(other,new VoyageProtocol.Cue(track.token,Phase.ARRIVED,
                    other.getBlockX(),other.getBlockY(),other.getBlockZ()));
            track.destination=null;
            reset(other);
        }
    }
    private static void cancelShip(ServerPlayer player,String reason) {
        reset(player);
        player.displayClientMessage(Component.translatable("voyage.bfw."+reason),true);
    }
    private PlanetTravel(){}
}
