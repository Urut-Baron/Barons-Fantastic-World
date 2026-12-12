package com.baronwu.fantasticworld;

import java.util.Map;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;

/**
 * 两张地图从建世界界面或当前存档读取每个维度的实际范围，统一采样、选点和标记。
 * 环绕是可选的；反射仅在读取设置时使用，采样线程只处理方块坐标。
 */
record AtlasWrap(Axis x, Axis z) {
    record Axis(int min, int period) {
        static final Axis OPEN = new Axis(0, 0);

        int canonical(int position) {
            return period == 0 ? position : min + Math.floorMod((long)position - min, period);
        }

        // 标记取离视图中心最近的副本，跨过接缝时仍能看见身旁的玩家和选点。
        int near(int position, int center) {
            if (period == 0) return position;
            return center + Math.floorMod((long)position - center + period / 2, period) - period / 2;
        }

        static Axis chunks(int low, int high, int disabled) {
            if (low == -disabled || high == disabled || high <= low) return OPEN;
            return new Axis(Math.multiplyExact(low, 16), Math.toIntExact(((long)high - low) * 16));
        }
    }

    static final AtlasWrap OPEN = new AtlasWrap(Axis.OPEN, Axis.OPEN);

    AtlasWrap forAtlas() {
        int d=AtlasSettings.active.poleDistance();
        return AtlasSettings.active.travelEnabled() ? new AtlasWrap(new Axis(-2*d,4*d),Axis.OPEN) : this;
    }

    static AtlasWrap read(Object owner, ResourceKey<Level> dimension) {
        try {
            var accessor = Class.forName("com.fexl.circumnavigate.accessors.WorldWrappingSettingsAccessor");
            if (!accessor.isInstance(owner)) return OPEN;
            Object world = accessor.getMethod("getWorldWrappingSettings").invoke(owner);
            if (world == null) return OPEN;
            var dimensions = (Map<?, ?>)world.getClass().getMethod("dimensions").invoke(world);
            Object bounds = dimensions.get(dimension);
            if (bounds == null) return OPEN;
            int disabled = Class.forName("com.fexl.circumnavigate.core.CoordinateConstants")
                    .getField("DISABLING_CHUNK_POS").getInt(null);
            return new AtlasWrap(axis(bounds, "x", disabled), axis(bounds, "z", disabled));
        } catch (ClassNotFoundException absent) {
            return OPEN;
        } catch (ReflectiveOperationException | ArithmeticException incompatible) {
            com.mojang.logging.LogUtils.getLogger().warn("Could not read Circumnavigate atlas bounds", incompatible);
            return OPEN;
        }
    }

    private static Axis axis(Object bounds, String prefix, int disabled) throws ReflectiveOperationException {
        var type = bounds.getClass();
        int low = (int)type.getMethod(prefix + "ChunkBoundMin").invoke(bounds);
        int high = (int)type.getMethod(prefix + "ChunkBoundMax").invoke(bounds);
        return Axis.chunks(low, high, disabled);
    }
}
