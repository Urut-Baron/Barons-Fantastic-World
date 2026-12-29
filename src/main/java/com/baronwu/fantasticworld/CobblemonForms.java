package com.baronwu.fantasticworld;

import java.util.Collection;
import java.util.Set;

/**
 * alpha.108 地区键供菜单、规则解析和生成事件共用。裸名仍代表全种，@normal 单独指定普通形态。
 * 只列出生就存在的地区形态，排除达摩狒狒战斗变身及只影响进化方向的 region-bias。
 */
final class CobblemonForms {
    private CobblemonForms() {}
    static String base(String id) {
        int at = id.indexOf('@');
        return at < 0 ? id : id.substring(0, at);
    }

    static String suffix(String id) {
        int at = id.indexOf('@');
        return at < 0 ? "" : id.substring(at + 1);
    }

    static String variant(String name, Collection<String> aspects) {
        if (aspects.contains("alolan")) return name + "@alola";
        if (aspects.contains("galarian")) return name + "@galar";
        if (aspects.contains("hisuian")) return name + "@hisui";
        if (aspects.contains("paldean")) {
            if (!name.equals("tauros")) return name + "@paldea";
            if (aspects.contains("aqua-breed")) return "tauros@aqua";
            if (aspects.contains("blaze-breed")) return "tauros@blaze";
            return "tauros@combat";
        }
        return name + "@normal";
    }

    static void register(Set<String> names, String name, Collection<String> aspects) {
        if (aspects.contains("zen-mode")) return;
        String id = variant(name, aspects);
        if (!id.endsWith("@normal")) {
            names.add(name + "@normal");
            names.add(id);
        }
    }

    static String label(String id) {
        return switch (suffix(id)) {
            case "normal" -> "普通";
            case "alola" -> "阿罗拉";
            case "galar" -> "伽勒尔";
            case "hisui" -> "洗翠";
            case "paldea" -> "帕底亚";
            case "combat" -> "帕底亚·斗战种";
            case "blaze" -> "帕底亚·火炽种";
            case "aqua" -> "帕底亚·水澜种";
            default -> "";
        };
    }

    static String properties(String id) {
        return base(id) + switch (suffix(id)) {
            case "normal", "" -> "";
            case "alola" -> " alolan";
            case "galar" -> " galarian";
            case "hisui" -> " hisuian";
            case "paldea" -> " paldean";
            case "combat", "blaze", "aqua" -> " paldean bull_breed=" + suffix(id);
            default -> throw new IllegalArgumentException("未识别的地区形态 " + id);
        };
    }
}
