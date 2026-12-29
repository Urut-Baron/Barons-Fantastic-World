package com.baronwu.cobbleconfig;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;

/**
 * 1.0.0 单项修改先写入上层草稿。输入错误时停留在这里，便于保留和修正输入。
 * 数字框和初始伙伴共用此页，物种放行率另外提供快捷值。
 */
final class EditValue extends Page {
    private final Options.Row row;
    private final Kind kind;
    private String value;
    private EditBox input;

    EditValue(Screen parent, Options.Row row, Kind kind) {
        super(parent, row.label());
        this.row = row;
        this.kind = kind;
        value = row.value();
    }

    @Override protected void init() {
        size(392, 212);
        String hint = switch (kind) {
            case RULES -> "放行率 0 至 100，留空继承";
            case START -> "英文 ID 与初始属性";
            default -> "输入数值";
        };
        input = box(hint, value, left, top + 88, span, kind == Kind.START ? 512 : 24);
        input.setResponder(v -> { value = v; notice = ""; });
        setInitialFocus(input);
        input.setHighlightPos(0);
        if (kind == Kind.RULES) {
            int col = (span - 12) / 4;
            String[] choices = {"0", "50", "100", ""};
            for (int i = 0; i < choices.length; i++) {
                String s = choices[i];
                button(s.isEmpty() ? "继承" : s + "%", left + (col + 4) * i, top + 117, col, () -> input.setValue(s));
            }
        } else {
            button("恢复打开时的值", left, top + 117, span, () -> input.setValue(row.value()));
        }
        button("取消", left, end - 20, (span - 4) / 2, this::onClose);
        button("应用到草稿", left + (span + 4) / 2, end - 20, (span - 4) / 2, this::apply);
    }

    private void apply() {
        try {
            row.change().accept(value);
            ((Editor) parent).notice = "已暂存，点击保存后写入";
            onClose();
        } catch (IllegalArgumentException e) { notice = e.getMessage(); }
    }

    @Override public boolean keyPressed(int key, int scan, int modifiers) {
        if (input.isFocused() && (key == 257 || key == 335)) { apply(); return true; }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override public void render(GuiGraphics g, int x, int y, float delta) {
        super.render(g, x, y, delta);
        center(g, row.key(), top + 25, AQUA);
        int line = top + 42;
        for (var s : font.split(text(row.hint()), span)) {
            if (line > top + 76) break;
            g.drawString(font, s, left, line, MUTED);
            line += 11;
        }
        center(g, notice.isEmpty() ? "回到列表后点击“保存”写入文件" : notice, end - 40, notice.isEmpty() ? MUTED : ALERT);
    }
}
