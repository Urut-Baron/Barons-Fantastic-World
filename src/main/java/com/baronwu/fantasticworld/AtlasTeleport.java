package com.baronwu.fantasticworld;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * alpha.56 由服务端处理世界地图的选点。请求只包含当前维度和水平坐标。
 * 用临时区块票等待真实地面，避免在网络回调里同步生成远处区块。
 */
final class AtlasTeleport {
    // 半径不超过半个区块，中心及相邻八个区块足以覆盖所有候选列。
    private static final int RADIUS = 6, TIMEOUT = 30 * 20;
    // 维护提示：定位传送可指定观察方向，普通地图传送要保留玩家原朝向，不能把缺省角度当成零度。
    private record Pending(AtlasProtocol.Jump request, int start, Float yaw, float pitch) {}
    private static final Map<ServerPlayer, Pending> pending = new WeakHashMap<>();

    static void clear() { pending.clear(); }

    private static void say(ServerPlayer player, String text) {
        player.displayClientMessage(Component.literal(text), true);
    }

    private static boolean inside(ServerLevel level, int x, int z) {
        var pos = new BlockPos(x, level.getMinBuildHeight(), z);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return false;
        var settings = AtlasSettings.active;
        if (level.dimension() != Level.OVERWORLD || !settings.travelEnabled()) return true;
        int pole = settings.poleDistance();
        return x >= -2*pole && x < 2*pole && Math.abs((long)z) <= pole;
    }

    private static boolean allowed(ServerPlayer player, AtlasProtocol.Jump q) {
        var level = player.serverLevel();
        boolean owner = level.getServer().isSingleplayerOwner(player.getGameProfile())
                && player.connection.getConnection().isMemoryConnection();
        if (!owner && !player.hasPermissions(2)) {
            say(player, "地图传送需要传送指令权限");
            return false;
        }
        if (!q.dimension().equals(level.dimension().location()) || !inside(level,q.x(),q.z())) {
            say(player, "目标不在当前世界范围内");
            return false;
        }
        if (!player.isAlive() || player.isRemoved() || player.isSleeping() || player.isChangingDimension()
                || player.isPassenger() || player.isVehicle() || player.isFallFlying()) {
            say(player, "请先结束乘坐、滑翔或睡眠再传送");
            return false;
        }
        return true;
    }

    static void request(ServerPlayer player, AtlasProtocol.Jump q) {
        request(player,q,null,0);
    }

    static void request(ServerPlayer player, AtlasProtocol.Jump q, Float yaw, float pitch) {
        if (!allowed(player,q)) return;
        if (pending.putIfAbsent(player,new Pending(q,player.tickCount,yaw,pitch)) != null) {
            say(player, "正在准备上一次选择的落点");
            return;
        }
        say(player, "正在寻找安全落点…");
    }

    static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var task = pending.get(player);
        if (task == null) return;
        var q = task.request();
        if (player.hasDisconnected() || !allowed(player,q)) {
            pending.remove(player);
            return;
        }
        if (player.tickCount - task.start() >= TIMEOUT) {
            pending.remove(player);
            say(player, "目标区块加载超时，传送已取消");
            return;
        }
        var level = player.serverLevel();
        var chunks = level.getChunkSource();
        var center = new ChunkPos(q.x() >> 4,q.z() >> 4);
        chunks.addRegionTicket(TicketType.POST_TELEPORT,center,1,player.getId());
        for (int i=-1;i<=1;i++) for (int j=-1;j<=1;j++)
            if (chunks.getChunkNow(center.x+i,center.z+j)==null) return;
        pending.remove(player);
        var feet = landing(level,q.x(),q.z());
        if (feet == null) {
            say(player, "附近没有安全地面，请换一个位置");
            return;
        }
        player.connection.teleport(feet.getX()+.5,feet.getY(),feet.getZ()+.5,task.yaw()==null?player.getYRot():task.yaw(),
                task.yaw()==null?player.getXRot():task.pitch());
        player.resetFallDistance();
        player.setDeltaMovement(Vec3.ZERO);
        player.hurtMarked = true;
        say(player, "已到达  X "+feet.getX()+"  Y "+feet.getY()+"  Z "+feet.getZ());
    }

    static BlockPos landing(ServerLevel level, int x, int z) {
        // 优先选中的列，再从近到远找平坦干地。没有安全点时不搭平台、不强制传送。
        for (int r=0;r<=RADIUS;r++) for (int dx=-r;dx<=r;dx++) for (int dz=-r;dz<=r;dz++) {
            if (Math.max(Math.abs(dx),Math.abs(dz))!=r) continue;
            int bx=x+dx,bz=z+dz;
            if (!inside(level,bx,bz)) continue;
            var chunk = level.getChunkSource().getChunkNow(bx>>4,bz>>4);
            if (chunk==null) continue;
            int y=chunk.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,bx&15,bz&15)+1;
            if (y<=level.getMinBuildHeight() || y+1>=level.getMaxBuildHeight()) continue;
            if (level.dimensionType().hasCeiling() && y>=level.getMinBuildHeight()+level.dimensionType().logicalHeight()) continue;
            var floor=new BlockPos(bx,y-1,bz);
            var block=chunk.getBlockState(floor);
            if (!block.getFluidState().isEmpty() || !block.isFaceSturdy(level,floor,Direction.UP)
                    || block.is(BlockTags.LEAVES) || block.is(Blocks.POWDER_SNOW) || block.is(Blocks.MAGMA_BLOCK)
                    || block.is(Blocks.CACTUS) || block.is(Blocks.CAMPFIRE) || block.is(Blocks.SOUL_CAMPFIRE)) continue;
            var feet=floor.above();
            var lower=chunk.getBlockState(feet);
            if (!chunk.getBlockState(feet.above()).isAir()) continue;
            if (lower.isAir()) return feet;
            // 薄雪不一定计入高度图，站在雪上方，避免把正常雪峰排除。
            if (lower.is(Blocks.SNOW) && y+2<level.getMaxBuildHeight() && chunk.getBlockState(feet.above(2)).isAir())
                return feet.above();
        }
        return null;
    }

    private AtlasTeleport() {}
}
