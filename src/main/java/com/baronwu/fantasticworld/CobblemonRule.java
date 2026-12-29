package com.baronwu.fantasticworld;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

/**
 * alpha.108 单个群系内的物种设置。载入时校验，菜单与手改 TOML 使用同一套规则。
 * -1 代表沿用上游的等级、权重、异色或头目判定。海拔按游戏维度允许的高度范围校验。
 */
record CobblemonRule(String id, Mode mode, int rate, float weight, int minLevel, int maxLevel,
                     int bottom, int top, Time time, Weather weather, double shiny, double alpha) {
    static final int MIN_Y = -2032, MAX_Y = 2031;
    static final int DEFAULT_MIN = 5, DEFAULT_MAX = 30; // 沿用 alpha.107 手填条目的默认等级
    enum Mode {
        KEEP("沿用原生"), LAND("地面新增"), WATER("水中新增"), BOTH("水陆新增"), OFF("禁用");
        final String label;
        Mode(String label) { this.label = label; }
    }
    enum Time {
        ANY("全天"), DAY("白天"), NIGHT("夜间"), DAWN("清晨"), DUSK("黄昏");
        final String label;
        Time(String label) { this.label = label; }
        boolean matches(long ticks) {
            int t = Math.floorMod(ticks, 24000);
            return switch (this) {
                case ANY -> true;
                case DAY -> t < 12000;
                case NIGHT -> t >= 12000;
                case DAWN -> t >= 23000 || t < 1000;
                case DUSK -> t >= 11000 && t < 13000;
            };
        }
    }
    enum Weather {
        ANY("不限天气"), CLEAR("晴天"), RAIN("下雨"), SNOW("下雪"), THUNDER("雷暴");
        final String label;
        Weather(String label) { this.label = label; }
    }

    static CobblemonRule simple(String id, Mode mode, int rate) {
        return new CobblemonRule(id, mode, rate, -1, -1, -1, MIN_Y, MAX_Y, Time.ANY, Weather.ANY, -1, -1);
    }

    static CobblemonRule parse(String row, Set<String> names) {
        String[] tokens = row.strip().toLowerCase(Locale.ROOT).split("\\s+");
        String id = CobblemonSpeciesRules.key(tokens[0]);
        if (id.isEmpty() || !names.contains(id)) throw new IllegalArgumentException("物种或形态不可用");
        Map<String, String> keys = new HashMap<>();
        for (int i = 1; i < tokens.length; i++) {
            String[] kv = tokens[i].split("=", -1);
            if (kv.length != 2 || kv[1].isEmpty() || keys.put(kv[0], kv[1]) != null)
                throw new IllegalArgumentException("字段缺失或重复 " + tokens[i]);
        }
        Mode mode = choice(keys, "mode", Mode.KEEP);
        Time time = choice(keys, "time", Time.ANY);
        Weather weather = choice(keys, "weather", Weather.ANY);
        int rate = keys.containsKey("rate") ? integer(keys.remove("rate"), "放行率", 0, 100) : 100;
        float weight = (float)decimal(keys, "weight", 0.0001, 100000);
        double shiny = decimal(keys, "shiny", 0, 100), alpha = decimal(keys, "alpha", 0, 100);
        int[] levels = keys.containsKey("level") ? range(keys.remove("level"), "等级", 1, 100) : new int[]{-1, -1};
        int[] y = keys.containsKey("y") ? range(keys.remove("y"), "海拔", MIN_Y, MAX_Y) : new int[]{MIN_Y, MAX_Y};
        if (!keys.isEmpty()) throw new IllegalArgumentException("未知字段 " + keys.keySet());
        return new CobblemonRule(id, mode, rate, weight, levels[0], levels[1], y[0], y[1], time, weather, shiny, alpha);
    }

    private static <E extends Enum<E>> E choice(Map<String, String> keys, String name, E fallback) {
        String s = keys.remove(name);
        if (s == null) return fallback;
        try { return Enum.valueOf(fallback.getDeclaringClass(), s.toUpperCase(Locale.ROOT)); }
        catch (IllegalArgumentException error) { throw new IllegalArgumentException("无效的 " + name + " " + s); }
    }

    static int integer(String value, String field, int min, int max) {
        try {
            int n = Integer.parseInt(value.strip());
            if (n >= min && n <= max) return n;
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException(field + "须为 " + min + " 至 " + max + " 的整数");
    }

    private static double decimal(Map<String, String> keys, String name, double min, double max) {
        String raw = keys.remove(name);
        if (raw == null) return -1;
        try {
            double v = Double.parseDouble(raw);
            if (Double.isFinite(v) && v >= min && v <= max) return v;
        } catch (NumberFormatException ignored) {}
        throw new IllegalArgumentException(name + " 范围为 " + min + " 至 " + max);
    }

    private static int[] range(String value, String field, int min, int max) {
        String[] pair = value.split("\\.\\.", -1);
        int a = integer(pair[0], field, min, max), b = integer(pair[pair.length - 1], field, min, max);
        if (pair.length > 2 || a > b) throw new IllegalArgumentException(field + "范围有误，最小值不能大于最大值");
        return new int[]{a, b};
    }

    String encode() {
        StringBuilder row = new StringBuilder(id).append(" mode=").append(mode).append(" rate=").append(rate);
        if (weight > 0) row.append(" weight=").append(weight);
        if (minLevel > 0) row.append(" level=").append(minLevel).append("..").append(maxLevel);
        if (bottom != MIN_Y || top != MAX_Y) row.append(" y=").append(bottom).append("..").append(top);
        if (time != Time.ANY) row.append(" time=").append(time);
        if (weather != Weather.ANY) row.append(" weather=").append(weather);
        if (shiny >= 0) row.append(" shiny=").append(shiny);
        if (alpha >= 0) row.append(" alpha=").append(alpha);
        return row.toString().toLowerCase(Locale.ROOT);
    }

    boolean addsLand() { return mode == Mode.LAND || mode == Mode.BOTH; }
    boolean addsWater() { return mode == Mode.WATER || mode == Mode.BOTH; }
    int percent() { return mode == Mode.OFF ? 0 : rate; }
    boolean matches(int y, long ticks, Weather local, boolean thunder) {
        return y >= bottom && y <= top && time.matches(ticks)
                && (weather == Weather.ANY || weather == local || (weather == Weather.THUNDER && thunder));
    }
    static boolean roll(double percent) {
        return percent >= 100 || (percent > 0 && ThreadLocalRandom.current().nextDouble(100) < percent);
    }
}
