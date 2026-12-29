package com.baronwu.cobbleconfig;

import com.google.gson.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.ConfirmScreen;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;
import static com.baronwu.cobbleconfig.Options.Row;

/**
 * 1.0.0 每次只编辑一个独立文件。切页、搜索、调整窗口和从子界面返回都保留草稿。
 * 只有明确保存或确认还原才写入磁盘。按 Esc 离开前如有改动则确认。
 */
final class Editor extends Page {
    private static final int ROW = 22;
    private final ConfigFile file;
    private final Set<String> names;
    private final List<Button> buttons = new ArrayList<>();
    private final List<String> groups = new ArrayList<>();
    private JsonObject draft;
    private List<Row> all, matches;
    private String query = "", group = "全部", biome = "*";
    private boolean choosing;
    private int page;
    private Button previous, next, filter, save, restore, scope;
    private EditBox search;

    Editor(DeskScreen parent, ConfigFile file) {
        super(parent, file.kind.label);
        this.file = file;
        draft = file.data.deepCopy();
        names = file.kind == Kind.RULES || file.kind == Kind.START ? Catalog.names() : Set.of();
    }

    private List<Row> rules() {
        var rows = new ArrayList<Row>();
        var root = draft.getAsJsonObject("rules");
        if (choosing) {
            var ids = new LinkedHashSet<String>();
            ids.add("*");
            ids.addAll(root.keySet());
            ids.addAll(Catalog.biomes());
            for (String id : ids) rows.add(new Row("全部", Catalog.biomeLabel(id), id, "选择群系", id, false, null));
            return rows;
        }
        var current = root.has(biome) ? root.getAsJsonObject(biome) : new JsonObject();
        var keys = new LinkedHashSet<>(current.keySet());
        keys.addAll(names);
        for (String id : keys) {
            boolean custom = current.has(id);
            String value = custom ? current.get(id).getAsString() : "";
            String hint = "野生候选放行率 0–100%。0 禁止，100 允许。清空可移除覆盖。不会添加原本没有的候选。";
            rows.add(new Row(custom ? "已设置" : "未设置", Catalog.label(id), id, hint, value, false, raw -> {
                if (raw.isBlank()) {
                    current.remove(id);
                    if (current.size() == 0) root.remove(biome);
                } else {
                    current.addProperty(id, Checks.number("rate", raw, false, 0, 100));
                    root.add(biome, current);
                }
            }));
        }
        return rows;
    }

    @Override protected void init() {
        size(472, 380);
        buttons.clear();
        groups.clear();
        groups.add("全部");
        all = switch (file.kind) {
            case MAIN -> Options.main(draft);
            case POOL -> Options.buckets(draft);
            case START -> Options.starters(draft, names);
            case RULES -> rules();
        };
        if (file.kind == Kind.RULES) groups.addAll(List.of("已设置", "地区形态"));
        else for (var row : all) if (!groups.contains(row.group())) groups.add(row.group());
        if (!groups.contains(group)) group = "全部";
        int col = (span - 12) / 4;
        int searchWidth = span - col - 4;
        if (file.kind == Kind.RULES) {
            int scopeWidth = Math.min(124, span / 3);
            searchWidth -= scopeWidth + 4;
            scope = button(choosing ? "取消选择" : fit(Catalog.biomeLabel(biome), scopeWidth - 10),
                    left + searchWidth + 4, top + 23, scopeWidth, () -> choose(!choosing));
            scope.setTooltip(Tooltip.create(text("切换群系 · " + biome + "。进入单机后会收录其他模组的群系。")));
        }
        search = box(choosing ? "搜索群系或输入完整 ID" : "搜索中文或英文 ID", query, left, top + 23, searchWidth, 160);
        filter = button("", left + span - col, top + 23, col, () -> {
            if (choosing) {
                String id = query.strip().toLowerCase(Locale.ROOT);
                if (!SpawnRules.scope(id)) { notice = "请输入完整群系 ID，例如 minecraft:plains"; return; }
                biome = id;
                choose(false);
            } else {
                group = groups.get((groups.indexOf(group) + 1) % groups.size());
                page = 0;
                refresh();
            }
        });
        int count = Math.max(1, (end - top - 124) / ROW);
        for (int i = 0; i < count; i++) {
            final int slot = i;
            buttons.add(button("", left, top + 61 + i * ROW, span, () -> click(matches.get(page * buttons.size() + slot))));
        }
        previous = button("上一页", left, end - 44, col, () -> turn(-1));
        next = button("下一页", left + col + 4, end - 44, col, () -> turn(1));
        restore = button("还原备份", left + (col + 4) * 2, end - 44, col, this::restore);
        restore.setTooltip(Tooltip.create(text("还原上一次保存前的文件。保存草稿或取消改动后可使用。")));
        save = button("保存", left + (col + 4) * 3, end - 44, span - (col + 4) * 3, this::save);
        button("返回", left + span - col, end - 20, col, this::onClose);
        search.setResponder(input -> { query = input; page = 0; notice = ""; refresh(); });
        refresh();
    }

    private void choose(boolean selecting) {
        choosing = selecting;
        query = "";
        group = "全部";
        page = 0;
        notice = "";
        rebuildWidgets();
    }

    private void click(Row row) {
        if (choosing) {
            biome = row.key();
            choose(false);
        } else if (row.toggle()) {
            row.change().accept(Boolean.toString(!Boolean.parseBoolean(row.value())));
            notice = "已暂存，点击保存后写入";
            rebuildWidgets();
        } else minecraft.setScreen(new EditValue(this, row, file.kind));
    }

    private void turn(int delta) {
        page = Math.clamp(page + delta, 0, pages() - 1);
        renderRows();
    }

    private int pages() { return Math.max(1, Math.ceilDiv(matches.size(), buttons.size())); }

    private void refresh() {
        String needle = query.strip().toLowerCase(Locale.ROOT);
        matches = all.stream().filter(r -> group.equals("全部") || group.equals(r.group())
                || (group.equals("地区形态") && r.key().contains("@") && !r.key().endsWith("@normal")))
                .filter(r -> needle.isEmpty() || r.search().contains(needle)).toList();
        filter.setMessage(text(choosing ? "使用 ID" : fit(group, filter.getWidth() - 8)));
        boolean dirty = !draft.equals(file.data);
        save.active = dirty && !choosing;
        restore.active = !dirty && !choosing && file.hasBackup();
        turn(0);
    }

    private void renderRows() {
        for (int i = 0; i < buttons.size(); i++) {
            Button b = buttons.get(i);
            int idx = page * buttons.size() + i;
            b.visible = b.active = idx < matches.size();
            if (!b.visible) continue;
            var r = matches.get(idx);
            String name = r.label(), value = r.display();
            if (file.kind == Kind.RULES && !choosing) {
                name += "  " + r.key();
                value = value.isEmpty() ? "继承" : value + "%";
            } else if (file.kind == Kind.START && value.isBlank()) value = "＋";
            value = fit(value, span / 2);
            b.setMessage(text(fit(name, span - font.width(value) - 30) + "    " + value));
            b.setTooltip(Tooltip.create(text(r.key() + "\n" + r.hint())));
        }
        previous.active = page > 0;
        next.active = page + 1 < pages();
    }

    private void save() {
        try {
            Checks.validate(file.kind, draft);
            file.save(draft);
            finish("已备份并保存");
        } catch (Exception e) { error(e); }
    }

    private void restore() {
        minecraft.setScreen(new ConfirmScreen(answer -> {
            if (answer) {
                try {
                    file.restore();
                    finish("已还原，原文件已备份");
                } catch (Exception e) { error(e); }
            }
            minecraft.setScreen(this);
        }, text("还原上次备份？"), text(file.kind.path + " 将恢复到上次保存前，当前版本会成为新备份。")));
    }

    private void finish(String label) {
        draft = file.data.deepCopy();
        if (file.kind == Kind.RULES) {
            CobbleConfig.rules = SpawnRules.compile(draft);
            notice = label + "，本机规则已更新";
        } else notice = label + "，请重启游戏";
        rebuildWidgets();
    }

    private void error(Exception e) {
        notice = e instanceof IllegalArgumentException || e instanceof java.io.IOException
                ? Objects.toString(e.getMessage(), "请检查配置文件") : "操作失败，已保留草稿";
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (dy == 0) return false;
        turn(dy < 0 ? 1 : -1);
        return true;
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        String count = matches.size() + " 项   " + (page + 1) + " / " + pages();
        String path = choosing ? "选择群系或输入命名空间 ID" : file.kind.path;
        g.drawString(font, fit(path, span - font.width(count) - 10), left, top + 48, MUTED);
        g.drawString(font, count, left + span - font.width(count), top + 48, AQUA);
        if (matches.isEmpty()) center(g, "未找到匹配项，请检查搜索词和分类", top + 72, MUTED);
        String hint = switch (file.kind) {
            case MAIN -> "点击切换或输入数值，原生设置需重启";
            case POOL -> "数值为权重，百分比为组内占比";
            case START -> "自定义列表需开启“使用本文件的初始伙伴”";
            case RULES -> "仅筛选野生候选，清空放行率可取消覆盖";
        };
        int avail = span - (span - 12) / 4 - 6;
        String status = notice.isEmpty() ? hint : notice;
        g.drawString(font, fit(status, avail), left, end - 14, notice.isEmpty() ? MUTED : GOLD);
        if (font.width(status) > avail && y > end - 22 && x < left + avail) setTooltipForNextRenderPass(text(status));
    }

    @Override public void onClose() {
        if (choosing) choose(false);
        else if (!draft.equals(file.data)) minecraft.setScreen(new ConfirmScreen(
                yes -> minecraft.setScreen(yes ? parent : this), text("放弃未保存的更改？"),
                text("返回编辑器并点击保存，才能将草稿写入文件。"), text("放弃更改"), text("继续编辑")));
        else super.onClose();
    }
}
