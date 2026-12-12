package com.baronwu.fantasticworld;

import java.lang.reflect.Constructor;
import java.lang.reflect.Method;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.fml.ModList;

final class ShipGuard {
    private static final boolean SABLE=ModList.get().isLoaded("sable");
    private static final Probe PROBE=SABLE ? probe() : null;

    // 甲板上的玩家可能没有骑乘关系。只在航行区检查碰撞范围，避免硬依赖航空学。
    private record Probe(Method container, Constructor<?> box, Method query) {}
    private static Probe probe() {
        try {
            var type=Class.forName("dev.ryanhcode.sable.api.sublevel.SubLevelContainer");
            var box=Class.forName("dev.ryanhcode.sable.companion.math.BoundingBox3d");
            return new Probe(type.getMethod("getContainer",Level.class),box.getConstructor(AABB.class),
                    type.getMethod("queryIntersecting",Class.forName(box.getName()+"c")));
        } catch(ReflectiveOperationException | LinkageError ex) {
            return null;
        }
    }
    static boolean aboard(ServerPlayer player) {
        if(player.isPassenger() || player.isVehicle()) return true;
        if(!SABLE) return false;
        if(PROBE==null) return true;
        try {
            var container=PROBE.container.invoke(null,player.level());
            if(container==null) return true;
            var bounds=PROBE.box.newInstance(player.getBoundingBox().inflate(1.5));
            return ((Iterable<?>)PROBE.query.invoke(container,bounds)).iterator().hasNext();
        } catch(ReflectiveOperationException | LinkageError ex) {
            // 接口不兼容时宁可保留导航，也不要单独移走船员。
            return true;
        }
    }
    private ShipGuard() {}
}
