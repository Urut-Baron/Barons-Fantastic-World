package com.baronwu.cobbleconfig;

import net.minecraft.client.gui.screens.ConfirmScreen;
import java.util.*;
import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;

/**
 * 1.0.0 统一入口。列出真实文件及启用条件，目录始终指向本次运行的实例。
 * 若安装 BFW alpha.108 或更新版本，通过其公开配置入口管理额外候选，避免两份 TOML 冲突。
 */
final class DeskScreen extends Page {
    static final String BFW = "barons_fantastic_world";
    private final Map<Kind, Button> files = new EnumMap<>(Kind.class);
    private Button bfw;
    private int col;
    private static final String[] HELP = {"异色、经验、生成频率", "野外、钓鱼、栖息地",
            "地区、等级、随机领取", "按群系调整野生放行率"};

    static void register(ModContainer mod) {
        mod.registerExtensionPoint(IConfigScreenFactory.class, (container, parent) -> new DeskScreen(parent));
    }

    DeskScreen(Screen parent) { super(parent, "方块宝可梦配置"); }

    private Optional<IConfigScreenFactory> factory() {
        return ModList.get().getModContainerById(BFW).flatMap(mod -> IConfigScreenFactory.getForMod(mod.getModInfo()));
    }

    @Override protected void init() {
        size(422, 224);
        Catalog.begin();
        col = (span - 8) / 2;
        for (var k : Kind.values()) {
            int i = k.ordinal();
            var b = button(k.label, left + (i % 2) * (col + 8), top + 42 + i / 2 * 40, col, () -> open(k));
            b.setTooltip(Tooltip.create(text("config/" + k.path)));
            files.put(k, b);
        }
        bfw = button("BFW 群系补充", left, top + 123, col, () -> factory().ifPresent(f ->
                minecraft.setScreen(f.createScreen(ModList.get().getModContainerById(BFW).orElseThrow(), this))));
        bfw.setTooltip(Tooltip.create(text("由 BFW alpha.108 起提供。可向特定群系加入候选，管理 config/bfw-cobblemon.toml。")));
        bfw.active = CobbleConfig.enabled() && factory().isPresent();
        var folder = button("打开配置目录", left + col + 8, top + 123, col,
                () -> Util.getPlatform().openPath(FMLPaths.CONFIGDIR.get()));
        folder.setTooltip(Tooltip.create(text(FMLPaths.CONFIGDIR.get().toAbsolutePath().toString())));
        button("重新检查", left, end - 20, col, () -> { notice = ""; rebuildWidgets(); });
        button("完成", left + col + 8, end - 20, col, this::onClose);
        tick();
    }

    @Override public void tick() {
        for (var k : Kind.values()) {
            boolean index = k == Kind.RULES || k == Kind.START;
            var b = files.get(k);
            b.active = CobbleConfig.enabled() && (!index || Catalog.ready());
            b.setMessage(text(CobbleConfig.enabled() && index && !Catalog.ready() ? "正在读取物种…" : k.label));
        }
    }

    private void open(Kind k) {
        var config = CobbleConfig.config(k);
        try {
            var export = Exports.check(config);
            if (export != null) {
                minecraft.setScreen(new ConfirmScreen(answer -> {
                    minecraft.setScreen(this);
                    if (!answer) return;
                    try {
                        export.enable();
                        open(k);
                    } catch (Exception e) {
                        notice = e instanceof java.io.IOException ? e.getMessage() : "无法启用，请检查文件格式和权限";
                    }
                }, text("启用" + k.label + "配置？"), text(export.description()), text("启用并打开"), text("取消")));
                return;
            }
            config.open();
            Checks.validate(k, config.data);
            notice = "";
            minecraft.setScreen(new Editor(this, config));
        } catch (Exception e) {
            notice = e instanceof java.io.IOException || e instanceof IllegalArgumentException
                    ? e.getMessage() : "请检查文件格式，原文件未改动";
            if (notice == null) notice = "无法打开配置，请检查文件";
        }
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        center(g, CobbleConfig.enabled() ? "本机配置   /   config/cobblemon" : "请启用方块宝可梦及其依赖并重启",
                top + 25, CobbleConfig.enabled() ? AQUA : ALERT);
        for (int i = 0; i < HELP.length; i++) {
            g.drawCenteredString(font, fit(HELP[i], col), left + (i % 2) * (col + 8) + col / 2, top + 66 + i / 2 * 40, MUTED);
        }
        String missing = ModList.get().isLoaded(BFW) ? "BFW 群系补充需要 alpha.108 或更新版本" : "独立运行，无需安装 BFW";
        center(g, bfw.active ? "BFW 规则与本附属的放行率分别生效" : missing, top + 150, MUTED);
        center(g, notice.isEmpty() ? "只改本机配置，原生设置保存后请重启游戏" : notice,
                end - 40, notice.isEmpty() ? MUTED : ALERT);
    }
}
