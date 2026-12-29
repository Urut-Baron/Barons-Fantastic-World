package com.baronwu.cobbleconfig;

import com.cobblemon.mod.common.Cobblemon;
import com.cobblemon.mod.common.config.starter.StarterConfig;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;

/**
 * 1.0.0 只在玩家点击启用后补齐原生导出。使用当前安装版本的资源及序列化器，
 * 从不覆盖已有列表。先校验目标文件，最后才写主配置的导出开关。
 */
record Exports(ConfigFile target, ConfigFile main, String flag) {
    static Exports check(ConfigFile target) throws IOException {
        if (target.kind != Kind.POOL && target.kind != Kind.START) return null;
        String flag = target.kind == Kind.POOL ? "exportSpawnConfig" : "exportStarterConfig";
        var main = CobbleConfig.config(Kind.MAIN);
        var json = main.open();
        if (!json.has(flag) || !json.getAsJsonPrimitive(flag).isBoolean())
            throw new IOException("当前版本没有可识别的导出开关");
        if (json.get(flag).getAsBoolean() && Files.isRegularFile(target.file)) return null;
        return new Exports(target, main, flag);
    }

    String description() {
        return (Files.exists(target.file) ? "保留现有文件。" : "用已安装版本的默认值创建 " + target.file.getFileName() + "。")
                + (main.data.get(flag).getAsBoolean() ? "" : "备份 main.json 并开启 " + flag + "。")
                + "重启游戏后生效。";
    }

    void enable() throws IOException {
        if (Files.notExists(target.file)) {
            if (target.kind == Kind.POOL) {
                try (var in = Cobblemon.class.getResourceAsStream("/data/cobblemon/spawning/best-spawner-config.json")) {
                    if (in == null) throw new IOException("当前版本没有内置生成器配置");
                    target.createMissing(in.readAllBytes());
                }
            } else {
                String defaults = StarterConfig.Companion.getGSON().toJson(new StarterConfig());
                target.createMissing(defaults.getBytes(StandardCharsets.UTF_8));
            }
        }
        Checks.validate(target.kind, target.open());
        if (!main.data.get(flag).getAsBoolean()) {
            var copy = main.data.deepCopy();
            copy.addProperty(flag, true);
            main.save(copy);
        }
    }
}
