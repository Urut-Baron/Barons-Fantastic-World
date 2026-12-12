package com.baronwu.fantasticworld;

import java.lang.reflect.Method;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import org.joml.Quaterniond;
import org.joml.Quaterniondc;
import org.joml.Vector3d;
import org.joml.Vector3dc;

/** Resolve the optional API once. Never attempt a partial transfer with a missing method. */
final class SableAccess {
    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName("dev.ryanhcode.sable."+name);
    }
    private final Object helper=type("Sable").getField("HELPER").get(null);
    private final Method aboard=helper.getClass().getMethod("getTrackingOrVehicleSubLevel",Entity.class);
    private final Class<?> ship=type("sublevel.ServerSubLevel");
    private final Class<?> system=type("sublevel.system.SubLevelPhysicsSystem");
    private final Method physics=system.getMethod("require",net.minecraft.world.level.Level.class);
    private final Method pipeline=system.getMethod("getPipeline");
    private final Method ticking=type("sublevel.system.ticket.PhysicsChunkTicketManager")
            .getMethod("isChunkLoadedEnough",ServerLevel.class,int.class,int.class);
    private final Method objects=system.getMethod("getArbitraryObjects");
    private final Class<?> rope=type("api.physics.object.rope.RopePhysicsObject");
    private final Method valid=type("api.physics.constraint.PhysicsConstraintHandle").getMethod("isValid");
    private final Method level=ship.getMethod("getLevel"), removed=ship.getMethod("isRemoved");
    private final Method bounds=ship.getMethod("boundingBox");
    private final Method box=type("companion.math.BoundingBox3dc").getMethod("toMojang");
    private final Method pose=ship.getMethod("logicalPose");
    private final Method position=pose.getReturnType().getMethod("position");
    private final Method orientation=pose.getReturnType().getMethod("orientation");
    private final Method previous=ship.getMethod("updateLastPose");
    private final Method update=ship.getMethod("updateBoundingBox");
    private final Method refresh=ship.getMethod("forceUpdateGlobalBounds");
    private final Class<?> handle=type("api.physics.handle.RigidBodyHandle");
    private final Method of=handle.getMethod("of",ship);
    private final Method linear=handle.getMethod("getLinearVelocity");
    private final Method angular=handle.getMethod("getAngularVelocity");
    private final Method teleport=handle.getMethod("teleport",Vector3dc.class,Quaterniondc.class);
    private final Method accelerate=handle.getMethod("addLinearAndAngularVelocity",Vector3dc.class,Vector3dc.class);

    SableAccess() throws ReflectiveOperationException {}

    boolean ticking(ServerLevel world,int x,int z) throws ReflectiveOperationException {
        return (boolean)ticking.invoke(null,world,x,z);
    }

    Object aboard(Entity e) throws ReflectiveOperationException { return aboard.invoke(helper,e); }

    AABB bounds(Object body) throws ReflectiveOperationException {
        return (AABB) box.invoke(bounds.invoke(body));
    }

    void prune(ShipLinks links) throws ReflectiveOperationException {
        for(var it=links.bfw$joints().iterator();it.hasNext();)
            if(!(boolean)valid.invoke(it.next().handle())) it.remove();
    }

    Set<Object> group(ServerLevel world,Object root) throws ReflectiveOperationException {
        var sys=physics.invoke(null,world);
        if(!(pipeline.invoke(sys) instanceof ShipLinks links)) return null;
        prune(links);
        Set<Object> bodies=new LinkedHashSet<>();
        bodies.add(root);
        int size;
        do {
            size=bodies.size();
            for(var edge:links.bfw$joints()) {
                if(bodies.contains(edge.a())) bodies.add(edge.b());
                if(bodies.contains(edge.b())) bodies.add(edge.a());
                if(bodies.contains(null) || bodies.size()>64) return null;
            }
        } while(size!=bodies.size());
        for(Object body:bodies)
            if(!ship.isInstance(body) || level.invoke(body)!=world || (boolean)removed.invoke(body)) return null;
        // Cables have independent world-space segments, even when both ends are on deck.
        for(Object obj:(Iterable<?>)objects.invoke(sys))
            if(rope.isInstance(obj) && (!(obj instanceof ShipLinks.Rope r) || r.bfw$attached(bodies))) return null;
        return bodies;
    }

    record Body(Object ship,Object handle,Vector3d pos,Quaterniond rotation,Vector3d velocity,Vector3d spin) {}

    Body snapshot(Object body) throws ReflectiveOperationException {
        var h=of.invoke(null,body);
        var p=pose.invoke(body);
        var state=new Body(body,h,new Vector3d((Vector3dc)position.invoke(p)),
                new Quaterniond((Quaterniondc)orientation.invoke(p)),
                new Vector3d((Vector3dc)linear.invoke(h)),new Vector3d((Vector3dc)angular.invoke(h)));
        if(!state.pos.isFinite() || !state.rotation.isFinite() || !state.velocity.isFinite() || !state.spin.isFinite())
            throw new IllegalStateException("Non-finite Sable pose or velocity");
        return state;
    }

    void place(Body b,ShipVoyage.Transform transform) throws ReflectiveOperationException {
        var rotation=new Quaterniond(b.rotation);
        if(transform.turn()) rotation.rotateLocalY(Math.PI);
        var pos=transform.point(b.pos);
        teleport.invoke(b.handle,pos,rotation);
        // Some pipelines preserve velocity on teleport. Apply only the missing delta.
        var dv=transform.vector(b.velocity).sub((Vector3dc)linear.invoke(b.handle));
        var dw=transform.vector(b.spin).sub((Vector3dc)angular.invoke(b.handle));
        if(dv.lengthSquared()+dw.lengthSquared()>0) accelerate.invoke(b.handle,dv,dw);
        previous.invoke(b.ship);
        update.invoke(b.ship);
        refresh.invoke(b.ship);
    }
}
