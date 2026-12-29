package com.baronwu.cobbleconfig;

import com.cobblemon.mod.common.config.CobblemonConfig;
import com.cobblemon.mod.common.config.CobblemonConfigField;
import com.cobblemon.mod.common.config.constraint.IntConstraint;
import com.google.gson.*;
import java.util.*;
import java.util.function.Consumer;
import net.minecraft.client.resources.language.I18n;

/**
 * 1.0.0 把原生配置投影为可编辑的行。直接取已安装版本的翻译、字段类型和整数约束。
 * 只在用户确认后改编辑副本，不展示数据库凭据，不把非标字段强转成字符串。
 */
final class Options {
    record Row(String group, String label, String key, String hint, String value,
               boolean toggle, Consumer<String> change) {
        String display() { return toggle ? (Boolean.parseBoolean(value) ? "开启" : "关闭") : value; }
        String search() { return (group + " " + label + " " + key + " " + display()).toLowerCase(Locale.ROOT); }
    }

    static List<Row> main(JsonObject json) {
        List<Row> out = new ArrayList<>();
        for (var f : CobblemonConfig.class.getDeclaredFields()) {
            var field = f.getAnnotation(CobblemonConfigField.class);
            String key = f.getName();
            if (field == null || !json.has(key) || !json.get(key).isJsonPrimitive()) continue;
            String translation = "cobblemon.config.ui." + field.lang();
            String title = switch (key) {
                case "shinyRate" -> "异色概率分母（1/N）";
                case "pokemonPerChunk" -> "每区块宝可梦数量";
                case "ticksBetweenSpawnAttempts" -> "生成尝试间隔（刻）";
                case "maximumSpawnsPerPass" -> "单次生成上限";
                case "enableSpawning" -> "启用野外自然生成";
                case "exportStarterConfig" -> "导出初始伙伴配置";
                case "exportSpawnConfig" -> "导出生成权重配置";
                default -> translated(translation, key);
            };
            String group = switch (field.category().name()) {
                case "Spawning" -> "野外生成";
                case "Battles" -> "对战";
                case "Healing" -> "治疗";
                case "Riding" -> "骑乘";
                case "Storage", "Starter" -> "存储与初始";
                case "Pokedex", "Interface", "Debug" -> "图鉴与界面";
                case "Pokemon" -> "宝可梦";
                default -> "世界";
            };
            String tip = translated(translation + ".tooltip", key);
            if (key.equals("shinyRate")) tip = "分母越小，异色概率越高。填 2048 表示 1/2048，填 0 关闭异色。";
            if (key.equals("ticksBetweenSpawnAttempts")) tip = "正常速度下 20 刻为 1 秒。间隔越短，服务器负担越重。";
            if (f.getType() == boolean.class) flag(out, json, group, key, title, tip);
            else if (f.getType() == int.class || f.getType() == float.class || f.getType() == double.class) {
                var bound = f.getAnnotation(IntConstraint.class);
                int min = bound == null ? 0 : bound.min();
                int max = bound == null ? Integer.MAX_VALUE : bound.max();
                if (bound != null) tip += "（" + min + " 至 " + max + "）";
                out.add(new Row(group, title, key, tip, json.get(key).getAsString(), false,
                        value -> json.addProperty(key, Checks.number(key, value, f.getType() == int.class, min, max))));
            }
        }
        // 常用项优先，余下项目按原配置顺序保留，英文键始终可搜索。
        List<String> first = List.of("enableSpawning", "shinyRate", "pokemonPerChunk", "ticksBetweenSpawnAttempts",
                "maximumSpawnsPerPass", "experienceMultiplier", "maxPokemonLevel", "exportSpawnConfig", "exportStarterConfig");
        out.sort(Comparator.comparingInt(r -> first.contains(r.key) ? first.indexOf(r.key) : first.size()));
        return out;
    }

    private static void flag(List<Row> out, JsonObject json, String group, String key, String title, String tip) {
        if (!json.has(key) || !json.getAsJsonPrimitive(key).isBoolean()) return;
        out.add(new Row(group, title, key, tip, json.get(key).getAsString(), true,
                value -> json.addProperty(key, Boolean.parseBoolean(value))));
    }

    private static String translated(String key, String fallback) { return I18n.exists(key) ? I18n.get(key) : fallback; }

    static List<Row> buckets(JsonObject json) {
        var out = new ArrayList<Row>();
        for (String key : List.of("worldBuckets", "fishingBuckets", "activatedHabitatBuckets",
                "pokeSnackBuckets", "spawnablePositionTypeWeights")) {
            if (!json.has(key)) continue;
            var pool = json.getAsJsonObject(key);
            String group = switch (key) {
                case "worldBuckets" -> "野外";
                case "fishingBuckets" -> "钓鱼";
                case "activatedHabitatBuckets" -> "激活栖息地";
                case "pokeSnackBuckets" -> "零食";
                default -> "落点类型";
            };
            double sum = pool.entrySet().stream().mapToDouble(e -> e.getValue().getAsDouble()).sum();
            for (var e : pool.entrySet()) {
                String id = e.getKey();
                String label = switch (id) {
                    case "common" -> "常见";
                    case "uncommon" -> "少见";
                    case "rare" -> "稀有";
                    case "ultra-rare" -> "极稀有";
                    case "boss" -> "首领";
                    case "grounded" -> "地面";
                    case "submerged" -> "水下";
                    case "surface" -> "水面";
                    default -> id;
                };
                String share = sum > 0 ? String.format(Locale.ROOT, "%.2f%%", 100 * e.getValue().getAsDouble() / sum) : "—";
                out.add(new Row(group, group + " · " + label + "  " + share, key + "." + id,
                        "填写相对权重。百分比仅表示本组权重占比，实际生成还取决于可用候选和环境。",
                        e.getValue().getAsString(), false,
                        v -> pool.addProperty(id, Checks.number(id, v, false, 0, 1_000_000))));
            }
        }
        flag(out, json, "版本", "replaceWithNewVersion", "新版自动替换", "启用后，生成器配置升级时可能替换你的自定义值。");
        return out;
    }

    static List<Row> starters(JsonObject json, Set<String> names) {
        var out = new ArrayList<Row>();
        flag(out, json, "常规", "useConfigStarters", "使用本文件的初始伙伴", "关闭时游戏可能从数据包选取。要启用下面的自定义列表，请打开此项。");
        flag(out, json, "常规", "allowStarterOnJoin", "加入世界时允许领取", "影响符合领取条件的玩家，不重置已经领取的伙伴。");
        flag(out, json, "常规", "promptStarterOnceOnly", "只提示一次", "控制初次领取提示。");
        for (var entry : json.getAsJsonArray("starters")) {
            var cat = entry.getAsJsonObject();
            String name = cat.get("name").getAsString();
            String group = cat.has("displayName") ? translated(cat.get("displayName").getAsString(), name) : name;
            flag(out, cat, group, "randomStarter", group + " · 随机选择", "在本组伙伴中随机选择。");
            var team = cat.getAsJsonArray("pokemon");
            String example = "用英文 ID，可附等级与地区形态，如 vulpix alolan level=10。保留原有附加属性时请一并填写。";
            for (int i = 0; i < team.size(); i++) {
                int slot = i;
                String raw = team.get(i).getAsString();
                out.add(new Row(group, group + " · " + (i + 1), name + " #" + (i + 1), example + " 清空可移除此项。",
                        raw, false, v -> {
                    if (v.isBlank()) {
                        if (team.size() <= 1) throw new IllegalArgumentException("每组至少保留一个伙伴");
                        team.remove(slot);
                    } else team.set(slot, new JsonPrimitive(starter(v, names)));
                }));
            }
            out.add(new Row(group, group + " · 添加伙伴", name + " +", example, "", false,
                    v -> team.add(starter(v, names))));
        }
        return out;
    }

    static String starter(String value, Set<String> names) {
        String input = value.strip();
        String[] parts = input.split("\\s+");
        String id = SpawnRules.species(parts[0]);
        if (id.isBlank() || !names.contains(id)) throw new IllegalArgumentException("未识别物种，请用英文 ID 或先进入单机世界加载扩展");
        for (String part : parts) {
            if (part.startsWith("level=")) Checks.number("level", part.substring(6), true, 1, 1000);
            if (List.of("alolan", "galarian", "hisuian", "paldean").contains(part)) {
                String form = SpawnRules.form(id, List.of(part));
                if (!names.contains(id + "@" + form)) throw new IllegalArgumentException("该物种未找到这个地区形态");
            }
        }
        return input;
    }
}
