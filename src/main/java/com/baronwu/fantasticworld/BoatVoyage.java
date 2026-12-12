package com.baronwu.fantasticworld;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.minecraft.network.protocol.game.ClientboundMoveVehiclePacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

final class BoatVoyage {
    private record Crossing(int boat, int tick) {}
    private static final WeakHashMap<ServerPlayer,Crossing> pending=new WeakHashMap<>();

    // 原版重建远端的载具时可能沿用上一次广播的坐标。等乘客包发完，再发送当前驾驶位置。
    static void paired(PlayerEvent.StartTracking event) {
        if(!(event.getEntity() instanceof ServerPlayer p) || !(event.getTarget() instanceof Boat boat)) return;
        Crossing trip=pending.get(p);
        if(trip==null || trip.boat()!=boat.getId()) return;
        pending.remove(p);
        if(p.tickCount-trip.tick()<=200 && p.getVehicle()==boat)
            p.connection.send(new ClientboundMoveVehiclePacket(boat));
    }

    static Boat solo(ServerPlayer player) {
        if(!(player.getVehicle() instanceof Boat boat)) return null;
        // 模组船可能另有物理约束，暂不根据继承关系推测是否可以整体平移。
        if(boat.getType()!=EntityType.BOAT && boat.getType()!=EntityType.CHEST_BOAT) return null;
        if(!boat.isAlive() || boat.isPassenger() || boat.getControllingPassenger()!=player
                || boat.getPassengers().size()!=1 || player.isVehicle()) return null;
        return boat;
    }

    static boolean openWater(ServerPlayer player, Boat boat, BlockPos surface) {
        var level=player.serverLevel();
        // 船头和船尾会伸入相邻列。要求完整水面以及乘客头顶的空间，避免撞冰或上岸。
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            var pos=surface.offset(dx,0,dz);
            if(!level.getWorldBorder().isWithinBounds(pos)) return false;
            var state=level.getBlockState(pos);
            if(!state.is(Blocks.WATER) || !state.getFluidState().isSource()
                    || !state.getFluidState().is(FluidTags.WATER)) return false;
            for(int dy=1;dy<=3;dy++) if(!level.getBlockState(pos.above(dy)).isAir()) return false;
        }
        var box=new AABB(surface).inflate(.98,0,.98).expandTowards(0,3,0);
        return level.noCollision(boat,box) && !ShipGuard.nearShip(player,box);
    }

    static void move(ServerPlayer player,Boat boat,BlockPos surface,boolean pole) {
        float turn=pole?180f:0f;
        float yaw=player.getYRot()+turn;
        var velocity=boat.getDeltaMovement();
        // 保留实体本身，避免拆船重建导致箱子内容或骑乘关系丢失。
        pending.put(player,new Crossing(boat.getId(),player.tickCount));
        boat.moveTo(surface.getX()+.5,surface.getY()+.65,surface.getZ()+.5,boat.getYRot()+turn,boat.getXRot());
        boat.setDeltaMovement(pole?velocity.multiply(-1,1,-1):velocity);
        // 驾驶员切换区块时客户端会重新接收船实体。强制下一次同步刷新位置基准，否则可能重发出发地坐标。
        boat.hasImpulse=true;
        boat.fallDistance=0;
        boat.positionRider(player);
        // 先让原版切换追踪范围，远端船重新配对时会一并恢复座位。仍在追踪范围内时直接更新船位。
        player.serverLevel().getChunkSource().move(player);
        player.connection.send(new ClientboundMoveVehiclePacket(boat));
        player.connection.teleport(player.getX(),player.getY(),player.getZ(),yaw,player.getXRot());
        player.connection.resetPosition();
        player.fallDistance=0;
    }
    private BoatVoyage() {}
}
