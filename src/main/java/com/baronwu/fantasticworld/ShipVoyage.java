package com.baronwu.fantasticworld;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;
import org.joml.Vector3d;

public final class ShipVoyage {
    private static final SableAccess API=access();
    private static SableAccess access() {
        if(ModList.get().isLoaded("sable")) try {
            return new SableAccess();
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
            LogUtils.getLogger().warn("Sable ship travel unavailable",e);
        }
        return null;
    }

    static Object aboard(ServerPlayer player) {
        if(API!=null) try { return API.aboard(player); }
        catch(ReflectiveOperationException | RuntimeException | LinkageError e) { return BLOCKED; }
        return null;
    }
    static final Object BLOCKED=new Object();

    public static void prune(ShipLinks links) {
        if(API!=null) try { API.prune(links); }
        catch(ReflectiveOperationException | RuntimeException | LinkageError e) { LogUtils.getLogger().warn("Cannot inspect joints",e); }
    }

    record Transform(double x,double z,boolean turn) {
        static final Transform IDENTITY=new Transform(0,0,false);
        Vector3d vector(Vector3d v) { return new Vector3d(turn?-v.x:v.x,v.y,turn?-v.z:v.z); }
        Vector3d point(Vector3d p) { return vector(p).add(x,0,z); }
        Vec3 vector(Vec3 v) { return turn?v.multiply(-1,1,-1):v; }
        Vec3 point(Vec3 p) { return vector(p).add(x,0,z); }
        AABB box(AABB b) { return new AABB(point(b.getMinPosition()),point(b.getMaxPosition())); }
    }

    record Rider(Entity entity,Vec3 pos,Vec3 velocity,float yaw,float pitch,float fall) {
        Rider(Entity e) { this(e,e.position(),e.getDeltaMovement(),e.getYRot(),e.getXRot(),e.fallDistance); }
        void place(Transform transform) {
            var to=transform.point(pos);
            float angle=yaw+(transform.turn?180:0);
            // Seats and contraption entities live in the plot. Only move their world-space passengers.
            if(entity instanceof ServerPlayer p) {
                p.connection.teleport(to.x,to.y,to.z,angle,pitch);
                p.connection.resetPosition();
                p.serverLevel().getChunkSource().move(p);
            } else entity.moveTo(to.x,to.y,to.z,angle,pitch);
            entity.setDeltaMovement(transform.vector(velocity));
            entity.fallDistance=fall;
            entity.hurtMarked=true;
        }
    }

    record Group(Set<Object> bodies,List<Rider> riders,AABB bounds) {
        List<ServerPlayer> players() {
            return riders.stream().map(Rider::entity).filter(ServerPlayer.class::isInstance)
                    .map(ServerPlayer.class::cast).toList();
        }
    }

    static Group inspect(ServerLevel level,Object root) {
        try {
            var bodies=API.group(level,root);
            if(bodies==null) return null;
            AABB bounds=API.bounds(root);
            for(Object body:bodies) bounds=bounds.minmax(API.bounds(body));
            if(!Double.isFinite(bounds.getSize()) || bounds.getXsize()>96 || bounds.getZsize()>96 || bounds.getYsize()>128) return null;
            var riders=new ArrayList<Rider>();
            var vicinity=bounds.inflate(6);
            var candidates=new ArrayList<>(level.getEntities((Entity)null,vicinity));
            for(var p:level.players()) if(!candidates.contains(p)) candidates.add(p);
            for(var e:candidates) {
                if(!bodies.contains(API.aboard(e))) continue;
                if(!e.isAlive() || e.isVehicle() || e instanceof Mob m && m.isLeashed()
                        || !vicinity.intersects(e.getBoundingBox())) return null;
                riders.add(new Rider(e));
                bounds=bounds.minmax(e.getBoundingBox());
            }
            return new Group(bodies,riders,bounds);
        } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
            LogUtils.getLogger().warn("Cannot inspect Sable vessel",e);
            return null;
        }
    }

    enum Status { WAIT, BLOCKED, READY }
    static Status check(ServerPlayer player, Group group,Transform t) {
        var level=player.serverLevel();
        AABB box=t.box(group.bounds).inflate(1);
        if(!Double.isFinite(box.getSize()) || box.minY<level.getMinBuildHeight() || box.maxY>=level.getMaxBuildHeight()
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(box.minX,box.minY,box.minZ))
                || !level.getWorldBorder().isWithinBounds(BlockPos.containing(box.maxX,box.maxY,box.maxZ)))
            return Status.BLOCKED;
        int x0=(int)Math.floor(box.minX),x1=(int)Math.floor(box.maxX);
        int z0=(int)Math.floor(box.minZ),z1=(int)Math.floor(box.maxZ);
        var chunks=level.getChunkSource();
        boolean waiting=false;
        for(int x=x0>>4;x<=x1>>4;x++) for(int z=z0>>4;z<=z1>>4;z++) {
            // A readable chunk can still unload unmanned parts on the next physics step.
            chunks.addRegionTicket(TicketType.POST_TELEPORT,new ChunkPos(x,z),2,player.getId());
            try {
                if(chunks.getChunkNow(x,z)==null || !API.ticking(level,x,z)) waiting=true;
            } catch(ReflectiveOperationException | RuntimeException | LinkageError e) {
                return Status.BLOCKED;
            }
        }
        if(waiting) return Status.WAIT;
        // Airships stay at flight altitude. Reject a mountain, water or another vessel under any part.
        for(int x=x0;x<=x1;x++) for(int z=z0;z<=z1;z++)
            if(chunks.getChunkNow(x>>4,z>>4).getHeight(Heightmap.Types.WORLD_SURFACE,x&15,z&15)+1>box.minY)
                return Status.BLOCKED;
        if(ShipGuard.nearShip(player,box) || !level.getEntities((Entity)null,box).isEmpty()) return Status.BLOCKED;
        return Status.READY;
    }

    static boolean move(Group group,Transform transform) {
        var snapshots=new ArrayList<SableAccess.Body>();
        int moved=0,people=0;
        try {
            for(var body:group.bodies) snapshots.add(API.snapshot(body));
            for(var state:snapshots) { moved++; API.place(state,transform); }
            for(var rider:group.riders) { people++; rider.place(transform); }
            return true;
        } catch(ReflectiveOperationException | RuntimeException | LinkageError failure) {
            for(int i=0;i<moved;i++) try { API.place(snapshots.get(i),Transform.IDENTITY); }
            catch(ReflectiveOperationException | RuntimeException | LinkageError e) { failure.addSuppressed(e); }
            for(int i=0;i<people;i++) try { group.riders.get(i).place(Transform.IDENTITY); }
            catch(RuntimeException | LinkageError e) { failure.addSuppressed(e); }
            LogUtils.getLogger().error("Sable vessel transfer failed, rollback attempted",failure);
            return false;
        }
    }
    private ShipVoyage() {}
}
