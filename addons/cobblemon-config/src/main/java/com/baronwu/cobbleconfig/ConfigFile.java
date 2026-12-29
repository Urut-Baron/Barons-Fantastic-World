package com.baronwu.cobbleconfig;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.*;
import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.Arrays;
import static java.nio.file.LinkOption.NOFOLLOW_LINKS;
import static java.nio.file.StandardCopyOption.*;

/**
 * 1.0.0 编辑器只接触列出的配置。用打开时的字节检查并发写入，恢复也经过相同的校验。
 * 保留未知字段和原始备份，避免外部编辑、损坏文件或符号链接导致误覆盖。
 */
final class ConfigFile {
    enum Kind {
        MAIN("cobblemon/main.json", "常规设置"),
        POOL("cobblemon/spawning/best-spawner-config.json", "生成权重"),
        START("cobblemon/starters.json", "初始伙伴"),
        RULES("cobbleconfig/spawn-rules.json", "物种与形态");
        final String path, label;
        Kind(String path, String label) { this.path = path; this.label = label; }
    }

    private static final Gson GSON = new GsonBuilder().serializeNulls().disableHtmlEscaping().setPrettyPrinting().create();
    // 实际文件约几 KB。限制异常输入的大小和嵌套层数，保护渲染线程。
    private static final int LIMIT = 4 * 1024 * 1024;
    final Kind kind;
    final Path file, backup;
    private final Path root;
    private byte[] snapshot;
    JsonObject data;

    ConfigFile(Path root, Kind kind) {
        this.root = root;
        this.kind = kind;
        file = root.resolve(kind.path);
        backup = root.resolve("cobbleconfig/backups/" + file.getFileName() + ".bak");
    }

    private void guard(Path path) throws IOException {
        for (Path p = path; !p.equals(root); p = p.getParent()) {
            if (Files.isSymbolicLink(p)) throw new IOException("请先检查配置路径中的符号链接");
        }
    }

    private byte[] read(Path path) throws IOException {
        guard(path);
        if (!Files.isRegularFile(path, NOFOLLOW_LINKS)) throw new IOException("文件不存在，请确认已启用并导出配置");
        try (var in = Files.newInputStream(path, NOFOLLOW_LINKS)) {
            byte[] bytes = in.readNBytes(LIMIT + 1);
            if (bytes.length > LIMIT) throw new IOException("文件超过 4 MiB，请用外部工具检查");
            return bytes;
        }
    }

    void initializeRules() throws IOException {
        if (kind != Kind.RULES) throw new IllegalStateException();
        guard(file);
        if (Files.notExists(file, NOFOLLOW_LINKS)) {
            Files.createDirectories(file.getParent());
            Files.writeString(file, "{\n  \"rules\": {}\n}\n", StandardOpenOption.CREATE_NEW);
        }
    }

    void createMissing(byte[] bytes) throws IOException {
        if (kind != Kind.POOL && kind != Kind.START) throw new IllegalStateException();
        guard(file);
        Checks.validate(kind, decode(bytes));
        Files.createDirectories(file.getParent());
        // 与游戏或外部工具同时创建时，让已存在的那份获胜。
        try { Files.write(file, bytes, StandardOpenOption.CREATE_NEW); }
        catch (FileAlreadyExistsException ignored) { guard(file); }
    }

    JsonObject open() throws IOException {
        byte[] raw = read(file);
        JsonObject json = decode(raw);
        snapshot = raw;
        data = json;
        return data;
    }

    private JsonObject decode(byte[] bytes) throws IOException {
        try (var reader = new JsonReader(new StringReader(StandardCharsets.UTF_8.newDecoder()
                .decode(ByteBuffer.wrap(bytes)).toString()))) {
            JsonElement value = parse(reader, 0);
            if (reader.peek() != JsonToken.END_DOCUMENT || !value.isJsonObject()) throw new IOException();
            JsonObject object = value.getAsJsonObject();
            String required = switch (kind) {
                case MAIN -> "enableSpawning";
                case POOL -> "worldBuckets";
                case START -> "starters";
                case RULES -> "rules";
            };
            var marker = object.get(required);
            if (marker == null || !(switch (kind) {
                case MAIN -> marker.isJsonPrimitive() && marker.getAsJsonPrimitive().isBoolean();
                case START -> marker.isJsonArray();
                default -> marker.isJsonObject();
            })) throw new IOException();
            return object;
        } catch (IOException | RuntimeException bad) {
            throw new IOException("无法解析 " + file.getFileName() + "，请检查格式或还原备份", bad);
        }
    }

    private static JsonElement parse(JsonReader r, int depth) throws IOException {
        if (depth > 48) throw new IOException();
        return switch (r.peek()) {
            case BEGIN_OBJECT -> {
                var obj = new JsonObject();
                r.beginObject();
                while (r.hasNext()) {
                    String key = r.nextName();
                    if (obj.has(key)) throw new IOException();
                    obj.add(key, parse(r, depth + 1));
                }
                r.endObject();
                yield obj;
            }
            case BEGIN_ARRAY -> {
                var array = new JsonArray();
                r.beginArray();
                while (r.hasNext()) array.add(parse(r, depth + 1));
                r.endArray();
                yield array;
            }
            case NUMBER -> new JsonPrimitive(new BigDecimal(r.nextString()));
            case STRING -> new JsonPrimitive(r.nextString());
            case BOOLEAN -> new JsonPrimitive(r.nextBoolean());
            case NULL -> { r.nextNull(); yield JsonNull.INSTANCE; }
            default -> throw new IOException();
        };
    }

    boolean hasBackup() { return Files.isRegularFile(backup, NOFOLLOW_LINKS); }

    void save(JsonObject next) throws IOException {
        byte[] raw = (GSON.toJson(next) + "\n").getBytes(StandardCharsets.UTF_8);
        if (raw.length > LIMIT) throw new IOException("配置超过大小上限");
        JsonObject checked = decode(raw);
        replace(raw, checked);
    }

    void restore() throws IOException {
        byte[] raw = read(backup);
        var previous = decode(raw);
        if (kind == Kind.RULES) SpawnRules.compile(previous);
        replace(raw, previous);
    }

    private void unchanged() throws IOException {
        if (snapshot == null || !Arrays.equals(read(file), snapshot))
            throw new IOException("文件已被外部修改，请退出后重新打开");
    }

    private synchronized void replace(byte[] bytes, JsonObject checked) throws IOException {
        unchanged();
        if (Arrays.equals(snapshot, bytes)) return;
        guard(backup);
        Files.createDirectories(backup.getParent());
        write(backup, snapshot, false);
        write(file, bytes, true);
        snapshot = bytes;
        data = checked;
    }

    private void write(Path target, byte[] bytes, boolean check) throws IOException {
        Path tmp = Files.createTempFile(target.getParent(), ".cobbleconfig-", ".tmp");
        try {
            try (var channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                var buf = ByteBuffer.wrap(bytes);
                while (buf.hasRemaining()) channel.write(buf);
                channel.force(true);
            }
            guard(target);
            if (check) unchanged();
            Files.move(tmp, target, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }
}
