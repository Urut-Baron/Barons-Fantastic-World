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
    private record Probe(Object helper, Constructor<?> box, Method query) {}
    private static Probe probe() {
        try {
            // Reflecting on SubLevelContainer also resolves its ClientLevel overload on a dedicated server.
            var helper=Class.forName("dev.ryanhcode.sable.Sable").getField("HELPER").get(null);
            var box=Class.forName("dev.ryanhcode.sable.companion.math.BoundingBox3d");
            return new Probe(helper,box.getConstructor(AABB.class),
                    helper.getClass().getMethod("getAllIntersecting",Level.class,Class.forName(box.getName()+"c")));
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ex) {
            return null;
        }
    }
    static boolean nearShip(ServerPlayer player,AABB region) {
        if(!SABLE) return false;
        if(PROBE==null) return true;
        try {
            var bounds=PROBE.box.newInstance(region);
            return ((Iterable<?>)PROBE.query.invoke(PROBE.helper,player.level(),bounds)).iterator().hasNext();
        } catch(ReflectiveOperationException | RuntimeException | LinkageError ex) {
            // 接口不兼容时宁可保留导航，也不要单独移走船员。
            return true;
        }
    }
    private ShipGuard() {}
}
