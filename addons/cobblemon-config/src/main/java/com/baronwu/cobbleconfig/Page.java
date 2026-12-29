package com.baronwu.cobbleconfig;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * 1.0.0 共用的中文面板。以 Minecraft 最小逻辑分辨率 320×240 排版，
 * 每次修改 GUI 比例都重排按钮，长文件名与物种名按实际字宽裁切。
 */
abstract class Page extends Screen {
    static final int GOLD = 0xFFEDCA85, AQUA = 0xFF91E0CB, MUTED = 0xFFBCCED7, ALERT = 0xFFFFA79B;
    final Screen parent;
    int left, span, top, end;
    String notice = "";

    Page(Screen parent, String title) {
        super(text(title));
        this.parent = parent;
    }

    static Component text(String s) { return Component.literal(s); }

    void size(int maxWidth, int maxHeight) {
        span = Math.min(maxWidth, width - 28);
        top = Math.max(12, (height - maxHeight) / 2);
        left = (width - span) / 2;
        end = height - top;
    }

    Button button(String label, int x, int y, int w, Runnable click) {
        return addRenderableWidget(Button.builder(text(label), b -> click.run()).bounds(x, y, w, 20).build());
    }

    EditBox box(String label, String value, int x, int y, int w, int limit) {
        var input = addRenderableWidget(new EditBox(font, x + 1, y + 1, w - 2, 18, text(label)));
        input.setMaxLength(Math.max(limit, value.length()));
        input.setHint(text(label));
        input.setValue(value);
        return input;
    }

    String fit(String str, int width) {
        return font.width(str) <= width ? str : font.plainSubstrByWidth(str, Math.max(0, width - font.width("…"))) + "…";
    }

    void center(GuiGraphics g, String s, int y, int color) {
        g.drawCenteredString(font, fit(s, span), width / 2, y, color);
    }

    @Override public void renderBackground(GuiGraphics g, int x, int y, float delta) {
        super.renderBackground(g, x, y, delta);
        g.fill(left - 9, top - 7, left + span + 9, end + 7, 0xEB101D29);
        g.fill(left - 9, top - 7, left + span + 9, top - 5, AQUA);
        g.fill(left, top + 17, left + span, top + 18, 0x665B858E);
        center(g, title.getString(), top + 3, GOLD);
    }

    @Override public void onClose() { minecraft.setScreen(parent); }
}
