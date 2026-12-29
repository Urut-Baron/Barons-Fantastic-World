package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * alpha.108 编辑单一形态或者当前群系的总开关。输入保存在草稿里，只有全部校验通过才写回配置。
 * 取消、关闭或调整窗口不会提交半成品，恢复操作需要二次确认。
 */
final class CobblemonEditor extends Screen {
    private final CobblemonScreen parent;
    private final String id;
    private final Map<String, String> fields = new LinkedHashMap<>();
    private record Caption(int x, int y, String label) {}
    private final List<Caption> captions = new ArrayList<>();
    private CobblemonRule.Mode mode;
    private CobblemonRule.Time time;
    private CobblemonRule.Weather weather;
    private String error = "";
    private int left, w, col, top;

    CobblemonEditor(CobblemonScreen parent, String id) {
        super(Component.literal(parent.habitat.label + "  /  " + (id == null ? "概率与白名单" : parent.catalog.labels().get(id))));
        this.parent = parent;
        this.id = id;
        var settings = parent.settings;
        var local = settings.biomes().get(parent.habitat);
        if (id == null) {
            fields.put("total", "" + settings.global());
            fields.put("biome", "" + settings.local().get(parent.habitat));
            fields.put("other", "" + local.other());
            return;
        }
        var rule = local.editorRule(id);
        mode = rule.mode();
        time = rule.time();
        weather = rule.weather();
        fields.put("rate", Integer.toString(rule.rate()));
        fields.put("weight", rule.weight() < 0 ? "" : Float.toString(rule.weight()));
        fields.put("all", settings.all().containsKey(id) ? "" + settings.all().get(id) : "");
        fields.put("level", rule.minLevel() < 0 ? "" : rule.minLevel() + ".." + rule.maxLevel());
        fields.put("y", rule.bottom() == CobblemonRule.MIN_Y && rule.top() == CobblemonRule.MAX_Y
                ? "" : rule.bottom() + ".." + rule.top());
        fields.put("shiny", chance(rule.shiny()));
        fields.put("alpha", chance(rule.alpha()));
    }

    private static String chance(double n) {
        return n < 0 ? "" : java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString();
    }

    private Button button(String label, int column, int y, String tip, Button.OnPress action) {
        int size = column == 2 ? w - 2 * (col + 4) : col;
        var b = addRenderableWidget(Button.builder(Component.literal(label), action)
                .bounds(left + column * (col + 4), y, size, 20).build());
        b.setTooltip(Tooltip.create(Component.literal(tip)));
        return b;
    }

    private void input(String key, String label, String hint, int x, int y, int width, String tip) {
        captions.add(new Caption(x, y, label));
        var field = addRenderableWidget(new EditBox(font, x + 1, y + 12, width - 2, 17, Component.literal(label)));
        field.setMaxLength(22);
        field.setHint(Component.literal(hint));
        field.setValue(fields.get(key));
        field.setTooltip(Tooltip.create(Component.literal(tip)));
        field.setResponder(value -> { fields.put(key, value); error = ""; });
    }

    @Override protected void init() {
        captions.clear();
        w = Math.min(422, width - 24);
        left = (width - w) / 2;
        col = (w - 8) / 3;
        top = Math.max(0, (height - 234) / 2);
        int mid = left + col + 4, last = mid + col + 4, half = (w - 4) / 2;
        if (id == null) {
            input("total", "六群系总值 %", "100", left, top + 61, col, "所有 BFW 群系共同的放行率");
            input("biome", "本群系 %", "100", mid, top + 61, col, "填 0 可关闭此群系全部野外生成");
            input("other", "未列物种 %", "100", last, top + 61, col, "填 0 切换为仅名单并暂停地区补充");
        } else {
            button(mode.label + "  ›", 0, top + 34, "沿用原生只调已有候选。新增使用普通池，选全形态会加入该种的每个形态", b -> {
                mode = next(mode);
                b.setMessage(Component.literal(mode.label + "  ›"));
            });
            button(time.label + "  ›", 1, top + 34, "切换生成时段", b -> {
                time = next(time);
                b.setMessage(Component.literal(time.label + "  ›"));
            });
            button(weather.label + "  ›", 2, top + 34, "下雨和下雪按当前落点的群系温度区分", b -> {
                weather = next(weather);
                b.setMessage(Component.literal(weather.label + "  ›"));
            });
            input("rate", "本地放行 %", "100", left, top + 62, col, "0 到 100 的整数，0 禁用");
            input("weight", "基础权重", "默认", mid, top + 62, col, "可填正小数。数值越大，在同一稀有度中越容易被抽中");
            input("all", "跨群系放行 %", "默认", last, top + 62, col, "只对当前物种或形态生效，与本地概率相乘");
            input("level", "等级  1 至 100", "5..30", left, top + 100, half, "填单个数字或用两个英文句点连接上下限");
            input("y", "落点海拔 Y", "不限", left + half + 4, top + 100, half, "例如 -32..1200，包含端点");
            input("shiny", "异色概率 %", "沿用原判定", left, top + 138, half, "支持小数，0 强制非异色，100 必定异色");
            input("alpha", "头目概率 %", "沿用原判定", left + half + 4, top + 138, half, "支持小数，0 强制普通个体，100 必定头目");
        }
        int bottom = top + 205;
        button(id == null ? "恢复本群系" : "移除并恢复", 0, bottom, "恢复前会再次确认", b -> restore());
        button("取消", 1, bottom, "丢弃本次编辑", b -> onClose());
        button("保存", 2, bottom, "写入本地配置，下次进入单机世界生效", b -> save());
    }

    private static <E extends Enum<E>> E next(E value) {
        E[] all = value.getDeclaringClass().getEnumConstants();
        return all[Math.floorMod(value.ordinal() + (hasShiftDown() ? -1 : 1), all.length)];
    }

    private int percent(String key, String name) {
        return CobblemonRule.integer(fields.get(key), name, 0, 100);
    }

    private void save() {
        try {
            var h = parent.habitat;
            if (id == null) {
                parent.config.saveGroup(h, percent("total", "总值"), percent("biome", "本群系"), percent("other", "未列物种"));
            } else {
                StringBuilder row = new StringBuilder(id).append(" mode=").append(mode)
                        .append(" time=").append(time).append(" weather=").append(weather);
                for (var field : fields.entrySet()) {
                    String k = field.getKey(), v = field.getValue().strip();
                    if (k.equals("all")) continue;
                    if (v.isEmpty() && !k.equals("rate")) continue;
                    if (!v.matches("[-+.0-9eE]+")) throw new IllegalArgumentException("请填写数字，范围用两个英文句点连接");
                    row.append(" ").append(k).append("=").append(v);
                }
                var parsed = CobblemonRule.parse(row.toString(), parent.catalog.names());
                Integer all = fields.get("all").isBlank() ? null : percent("all", "跨群系放行");
                parent.config.saveRule(h, id, parsed, all);
            }
            done();
        } catch (IllegalArgumentException invalid) {
            error = invalid.getMessage();
        } catch (RuntimeException failure) {
            failed(failure);
        }
    }

    private void restore() {
        String msg = id == null ? "会清空本群系的手动设置，保留跨群系设置。" : "会移除本项的手动设置及其跨群系放行率。";
        minecraft.setScreen(new ConfirmScreen(ok -> {
            if (!ok) { minecraft.setScreen(this); return; }
            try {
                if (id == null) parent.config.restoreGroup(parent.habitat);
                else parent.config.saveRule(parent.habitat, id, null, null);
                done();
            } catch (RuntimeException failure) {
                failed(failure);
                minecraft.setScreen(this);
            }
        }, Component.literal("确认恢复？"), Component.literal(msg)));
    }

    private void failed(RuntimeException failure) {
        com.mojang.logging.LogUtils.getLogger().error("无法保存 bfw-cobblemon.toml", failure);
        error = "保存失败，请检查配置文件及日志";
    }

    private void done() {
        parent.notice = "已保存，重新进入单机世界生效";
        onClose();
    }

    @Override public void onClose() { minecraft.setScreen(parent); }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        g.drawCenteredString(font, title, width / 2, top + 5, 0xFFE6B1);
        if (id != null) g.drawCenteredString(font, id, width / 2, top + 19, 0xBCDCD6);
        else {
            g.drawCenteredString(font, "全部使用 0 到 100 的整数，各项相乘", width / 2, top + 33, 0xBCDCD6);
            g.drawCenteredString(font, "未列物种填 0 只允许名单中的物种", width / 2, top + 109, 0xFFFFFF);
            g.drawCenteredString(font, "仅名单模式会暂停自动地区补充", width / 2, top + 126, 0xFFFFFF);
            g.drawCenteredString(font, "可单独保存想保留的地区形态", width / 2, top + 143, 0xFFFFFF);
        }
        for (var c : captions) g.drawString(font, c.label(), c.x(), c.y(), 0xF1F1F1);
        String line = id == null ? "手动设置和原有英文名单仍然有效" :
                "等级或海拔可填 5..30，留空沿用默认值";
        g.drawCenteredString(font, error.isEmpty() ? line : error, width / 2, top + 182,
                error.isEmpty() ? 0xBCDCD6 : 0xFF9999);
    }
}
