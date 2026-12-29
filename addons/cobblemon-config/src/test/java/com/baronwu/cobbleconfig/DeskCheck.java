package com.baronwu.cobbleconfig;

import com.google.gson.*;
import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;

/**
 * 1.0.0 在临时目录验证文件往返、格式错误、备份、外部并发写入及物种优先级。
 * 可传入一个真实 config 目录，只把三份原生文件复制进临时目录测试。
 */
public final class DeskCheck {
    private static int tests;
    @FunctionalInterface interface Action { void run() throws Exception; }
    private static void ok(boolean condition) {
        if (!condition) throw new AssertionError("check " + tests);
        tests++;
    }
    private static void reject(Action test) throws Exception {
        try { test.run(); throw new AssertionError("accepted invalid input " + tests); }
        catch (IllegalArgumentException | IOException expected) { tests++; }
    }
    private static JsonObject json(String s) { return JsonParser.parseString(s).getAsJsonObject(); }

    public static void main(String[] args) throws Exception {
        Path dir = Files.createTempDirectory("cobbleconfig-");
        try {
            var f = new ConfigFile(dir, Kind.MAIN);
            reject(f::open);
            Files.createDirectories(f.file.getParent());
            String baseline = "{\"enableSpawning\":true,\"shinyRate\":2048.0,\"unknown\":[null,{\"extra\":42}]}";
            Files.writeString(f.file, baseline);
            var draft = f.open().deepCopy();
            draft.addProperty("shinyRate", 1024);
            ok(Files.readString(f.file).equals(baseline));
            f.save(draft);
            ok(Files.readString(f.backup).equals(baseline));
            ok(f.open().equals(draft));
            f.restore();
            ok(Files.readString(f.file).equals(baseline));
            f.restore();
            ok(f.open().equals(draft));
            Files.writeString(f.file, baseline);
            reject(() -> f.save(draft));
            reject(f::restore);
            ok(Files.readString(f.file).equals(baseline));
            for (String bad : List.of("null", "{}", "{oops", "{\"enableSpawning\":false,\"enableSpawning\":true}",
                    "{\"enableSpawning\":true} trailing", "{\"enableSpawning\":1}", "{\"enableSpawning\":false,\"v\":NaN}")) {
                Files.writeString(f.file, bad);
                reject(f::open);
                ok(Files.readString(f.file).equals(bad));
            }
            var rules = new ConfigFile(dir, Kind.RULES);
            rules.initializeRules();
            ok(SpawnRules.compile(rules.open()).table().isEmpty());
            var raw = json("""
                    {"rules":{"*":{"vulpix":12,"vulpix@alola":33.25},
                      "minecraft:snowy_slopes":{"vulpix":0,"vulpix@normal":100},
                      "other:highland":{"tauros@aqua":5}}}
                    """);
            rules.save(raw);
            rules.initializeRules();
            var t = SpawnRules.compile(rules.open());
            ok(t.rate("minecraft:snowy_slopes", "vulpix", "normal") == 100);
            ok(t.rate("minecraft:snowy_slopes", "vulpix", "alola") == 0);
            ok(t.rate("minecraft:plains", "vulpix", "alola") == 33.25);
            ok(t.rate("minecraft:plains", "vulpix", "normal") == 12);
            ok(t.rate("other:highland", "tauros", "aqua") == 5);
            ok(t.rate("other:highland", "tauros", "combat") == 100);
            ok(SpawnRules.form("tauros", Set.of("paldean","blaze-breed")).equals("blaze"));
            ok(SpawnRules.form("vulpix", Set.of("alolan")).equals("alola"));
            ok(SpawnRules.species("cobblemon:Farfetch’d").equals("farfetchd"));
            for (String bad : List.of("-1","101","null","\"12\""))
                reject(() -> SpawnRules.compile(json("{\"rules\":{\"*\":{\"eevee\":" + bad + "}}}")));
            reject(() -> Checks.number("abc", "1.1", true, 0, 100));
            reject(() -> Checks.number("ticksBetweenSpawnAttempts", "0", false, 0, 100));
            reject(() -> Checks.number("rate", "101", false, 0, 100));
            reject(() -> Checks.number("rate", "NaN", false, 0, 100));
            reject(() -> Checks.validate(Kind.MAIN, json("{\"despawnerMinAgeTicks\":42,\"despawnerMaxAgeTicks\":4}")));
            reject(() -> Checks.validate(Kind.POOL, json("{\"worldBuckets\":{\"rare\":0}}")));
            reject(() -> Checks.validate(Kind.START, json("{\"starters\":[{\"pokemon\":[]}]}")));
            if (args.length != 0) for (var kind : List.of(Kind.MAIN, Kind.POOL, Kind.START)) {
                var file = new ConfigFile(dir, kind);
                Files.createDirectories(file.file.getParent());
                Files.copy(Path.of(args[0]).resolve(kind.path), file.file, StandardCopyOption.REPLACE_EXISTING);
                var old = file.open().deepCopy();
                Checks.validate(kind, old);
                file.save(old);
                ok(file.open().equals(old));
                System.out.println("Round trip " + kind + " OK");
            }
            System.out.println("DESK_CHECK PASS " + tests);
        } finally {
            try (var paths = Files.walk(dir)) {
                for (var p : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        }
    }
}
