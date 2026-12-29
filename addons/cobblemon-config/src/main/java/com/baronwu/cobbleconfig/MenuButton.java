package com.baronwu.cobbleconfig;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.*;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/**
 * 1.0.0 等机械动力等模组放好按钮，再在已有控件之外选位置。每次屏幕重建都重新测量。
 * 只操作主菜单和暂停菜单，不替换标题界面或强制安装菜单库。
 */
@EventBusSubscriber(modid = CobbleConfig.ID, value = Dist.CLIENT)
public final class MenuButton {
    static final String LABEL = "宝可梦配置";

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void init(ScreenEvent.Init.Post event) {
        var parent = event.getScreen();
        if (!(parent instanceof TitleScreen || parent instanceof PauseScreen)) return;
        var occupied = event.getListenersList().stream().filter(e -> e instanceof AbstractWidget w && w.visible)
                .map(e -> (AbstractWidget) e).toList();
        if (occupied.stream().anyMatch(w -> LABEL.equals(w.getMessage().getString()))) return;
        var mc = Minecraft.getInstance();
        int width = Math.max(84, mc.font.width(LABEL) + 18);
        for (int y = 6; y <= parent.height - 34; y += 22) {
            for (int x : new int[] {parent.width - width - 6, 6}) {
                boolean free = true;
                for (var w : occupied) {
                    if (x < w.getRight() + 2 && x + width + 2 > w.getX()
                            && y < w.getBottom() + 2 && y + 22 > w.getY()) {
                        free = false;
                        break;
                    }
                }
                if (!free) continue;
                var button = Button.builder(Component.literal(LABEL), b -> mc.setScreen(new DeskScreen(parent)))
                        .bounds(x, y, width, 20).build();
                button.setTooltip(Tooltip.create(Component.literal("方块宝可梦 · 生成、初始伙伴与配置备份")));
                event.addListener(button);
                return;
            }
        }
    }
}
