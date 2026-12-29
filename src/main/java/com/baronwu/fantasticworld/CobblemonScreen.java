package com.baronwu.fantasticworld;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;

/**
 * alpha.108 在 BFW 模组配置页搜索物种与地区形态。标题画面可用，未启用依赖时显示提示。
 * 打开时读取物种一次，搜索和翻页只更新当前页按钮。外服玩家不能通过此界面修改服务器。
 */
final class CobblemonScreen extends Screen {
    private final Screen parent;
    final CobblemonConfig config;
    final CobblemonCatalog catalog;
    CobblemonHabitat habitat = CobblemonHabitat.ICE;
    CobblemonConfig.Settings settings;
    String notice = "";
    private String query = "";
    private int page, filter;
    private final List<Button> rows = new ArrayList<>();
    private List<String> matches = List.of();
    private Button before, after, choose, category;
    private static final String[] FILTERS = {"已设置", "地区形态", "全部"};
    private static final int STEP = 22;

    static void register(ModContainer container, CobblemonConfig config) {
        container.registerExtensionPoint(IConfigScreenFactory.class, (mod, parent) -> new CobblemonScreen(parent, config));
    }

    CobblemonScreen(Screen parent, CobblemonConfig config) {
        super(Component.literal("方块宝可梦  /  野外生成"));
        this.parent = parent;
        this.config = config;
        catalog = config == null ? null : CobblemonCatalog.load();
    }

    private Button button(String label, int x, int y, int w, Runnable click) {
        return addRenderableWidget(Button.builder(Component.literal(label), b -> click.run()).bounds(x, y, w, 20).build());
    }

    private int span() { return Math.min(488, width - 24); }
    private boolean available() { return config != null && config.ready() && !catalog.names().isEmpty(); }

    @Override protected void init() {
        rows.clear();
        int w = span(), left = (width - w) / 2, bottom = height - 27;
        if (!available()) {
            button("返回", width / 2 - 50, bottom, 100, this::onClose);
            return;
        }
        settings = config.read(catalog.names());
        int col = (w - 8) / 3;
        choose = button("", left, 30, col, () -> {
            var all = CobblemonHabitat.values();
            habitat = all[Math.floorMod(habitat.ordinal() + (hasShiftDown() ? -1 : 1), all.length)];
            page = 0;
            notice = "";
            refresh();
        });
        choose.setTooltip(Tooltip.create(Component.literal("切换群系，按住 Shift 反向切换")));
        category = button("", left + col + 4, 30, col, () -> {
            filter = (filter + 1) % FILTERS.length;
            page = 0;
            refresh();
        });
        button("概率与白名单", left + 2 * (col + 4), 30, w - 2 * (col + 4),
                () -> minecraft.setScreen(new CobblemonEditor(this, null)));
        var search = addRenderableWidget(new EditBox(font, left + 1, 55, w - 2, 18, Component.literal("搜索宝可梦")));
        search.setMaxLength(64);
        search.setHint(Component.literal("搜索全部物种，例如 六尾、vulpix、阿罗拉"));
        search.setValue(query);
        search.setResponder(value -> { query = value; page = 0; notice = ""; refresh(); });
        int count = Math.max(1, (height - 130) / STEP);
        for (int i = 0; i < count; i++) {
            int index = i;
            rows.add(button("", left, 90 + i * STEP, w, () -> {
                String id = matches.get(page * rows.size() + index);
                minecraft.setScreen(new CobblemonEditor(this, id));
            }));
        }
        before = button("上一页", left, bottom, col, () -> turn(-1));
        after = button("下一页", left + col + 4, bottom, col, () -> turn(1));
        button("完成", left + 2 * (col + 4), bottom, w - 2 * (col + 4), this::onClose);
        refresh();
    }

    private void turn(int step) {
        if (page + step < 0 || (page + step) * rows.size() >= matches.size()) return;
        page += step;
        showPage();
    }

    private void refresh() {
        var local = settings.biomes().get(habitat);
        String search = query.strip().toLowerCase(Locale.ROOT);
        choose.setMessage(Component.literal(habitat.label + "  ›"));
        category.setMessage(Component.literal(search.isEmpty() ? FILTERS[filter] + "  ›" : "搜索全部"));
        category.active = search.isEmpty();
        matches = catalog.names().stream().filter(id -> {
            if (!search.isEmpty()) return id.contains(search) || catalog.labels().get(id).toLowerCase(Locale.ROOT).contains(search);
            return switch (filter) {
                case 0 -> local.listed(id) || settings.all().containsKey(id);
                case 1 -> id.contains("@") && !id.endsWith("@normal");
                default -> true;
            };
        }).sorted(Comparator.<String>comparingInt(id -> local.custom().containsKey(id) ? 0 : local.listed(id) ? 1 : 2)
                .thenComparing(Comparator.naturalOrder())).toList();
        page = Math.min(page, pages() - 1);
        showPage();
    }

    private int pages() { return Math.max(1, (matches.size() + rows.size() - 1) / rows.size()); }

    private void showPage() {
        var local = settings.biomes().get(habitat);
        for (int i = 0; i < rows.size(); i++) {
            Button b = rows.get(i);
            int index = page * rows.size() + i;
            b.visible = b.active = index < matches.size();
            if (!b.visible) continue;
            String id = matches.get(index);
            var rule = local.editorRule(id);
            String status = local.listed(id) ? rule.mode().label : "未单设";
            int threshold = settings.threshold(habitat, id);
            String rate = threshold == 0 ? "关闭" : java.math.BigDecimal.valueOf(threshold, 6).stripTrailingZeros().toPlainString() + "%";
            String label = catalog.labels().get(id) + "   " + id + "     " + status + "   " + rate;
            b.setMessage(Component.literal(font.width(label) <= b.getWidth() - 12 ? label
                    : catalog.labels().get(id) + "    " + status + "   " + rate));
            b.setTooltip(Tooltip.create(Component.literal(id + "   ·   点击调整形态、条件和放行率")));
        }
        before.active = page > 0;
        after.active = page + 1 < pages();
    }

    @Override public boolean mouseScrolled(double x, double y, double dx, double dy) {
        if (rows.isEmpty() || dy == 0) return super.mouseScrolled(x, y, dx, dy);
        turn(dy < 0 ? 1 : -1);
        return true;
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        g.drawCenteredString(font, title, width / 2, 11, 0xFFE6B1);
        if (!available()) {
            String msg = config == null ? "请先启用方块宝可梦及其依赖，再重启游戏。" :
                    "暂时找不到物种或配置。请先进入单机世界一次。";
            g.drawCenteredString(font, msg, width / 2, height / 2 - 5, 0xFFFFFF);
            return;
        }
        int left = (width - span()) / 2;
        String hint = settings.biomes().get(habitat).other() == 0 ? "仅名单" : "含原生候选";
        g.drawString(font, hint + "  ·  " + matches.size() + " 项", left, 78, 0xBCDCD6);
        String num = (page + 1) + " / " + pages();
        g.drawString(font, num, left + span() - font.width(num), 78, 0xBCDCD6);
        if (matches.isEmpty()) g.drawCenteredString(font, "没有匹配项，可尝试英文 ID 或切换筛选", width / 2, 103, 0xDDDDDD);
        boolean multiplayer = minecraft.level != null && !minecraft.hasSingleplayerServer();
        String status = multiplayer ? "当前为外服，修改只影响本机的单机世界" :
                notice.isEmpty() ? "选中物种进行编辑，保存后重新进入世界" : notice;
        g.drawCenteredString(font, status, width / 2, height - 39, 0xC3EBCF);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
