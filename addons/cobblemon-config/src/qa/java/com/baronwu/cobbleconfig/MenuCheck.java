package com.baronwu.cobbleconfig;

import com.cobblemon.mod.common.Cobblemon;
import java.nio.file.*;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import static com.baronwu.cobbleconfig.ConfigFile.Kind;

/**
 * 1.0.0 仅供独立开发客户端，点击实际按钮并验证写回结果。正常发行包没有此类。
 * 测试专用 run-qa 目录必须显式提供运行标记，避免改动玩家的文件。
 */
@EventBusSubscriber(modid = "cobbleconfig", value = Dist.CLIENT)
public final class MenuCheck {
    private static int phase;
    private static final Path FLAG = Path.of("desk-check.mode");
    private static void require(boolean ok, String tag) { if (!ok) throw new AssertionError(tag); }
    private static Button find(String key) {
        var screen = Minecraft.getInstance().screen;
        return screen.children().stream().filter(c -> c instanceof Button b && b.visible
                && b.getMessage().getString().contains(key)).map(Button.class::cast).findFirst().orElseThrow(() ->
                new AssertionError("missing " + key + " on " + screen.getTitle().getString() + " " +
                        screen.children().stream().filter(b -> b instanceof Button).map(b -> ((Button)b).getMessage().getString()).toList()));
    }
    private static void click(String key) {
        var b = find(key);
        require(b.active, "disabled " + key);
        b.onPress();
    }
    private static void activate() {
        if (Minecraft.getInstance().screen instanceof net.minecraft.client.gui.screens.ConfirmScreen)
            click("启用并打开");
        var s = Minecraft.getInstance().screen;
        if (s instanceof DeskScreen home) throw new AssertionError("open failed " + home.notice);
        require(s instanceof Editor, "open editor " + s.getClass());
    }
    private static void input(String value) {
        Minecraft.getInstance().screen.children().stream().filter(EditBox.class::isInstance)
                .map(EditBox.class::cast).findFirst().orElseThrow().setValue(value);
    }
    private static void pass(String what) throws Exception {
        System.out.println("DESK_UI PASS " + what);
        Files.writeString(Path.of("desk-pass.txt"), what);
        phase = -1;
        Minecraft.getInstance().stop();
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (phase < 0 || mc.getOverlay() != null || mc.screen == null) return;
        if (phase == 0 && (!(mc.screen instanceof TitleScreen) || !Files.isRegularFile(FLAG))) return;
        try {
            if (phase == 2 && CobbleConfig.enabled() && !Catalog.ready()) return;
            switch (phase++) {
                case 0 -> {
                    var mod = ModList.get().getModContainerById("cobbleconfig").orElseThrow();
                    require(IConfigScreenFactory.getForMod(mod.getModInfo()).isPresent(), "factory");
                    click(MenuButton.LABEL);
                    require(mc.screen instanceof DeskScreen, "hub");
                    System.out.println("DESK_UI open " + mc.screen.width + "x" + mc.screen.height);
                }
                case 2 -> {
                    if (!CobbleConfig.enabled()) {
                        require(!find("常规设置").active, "missing dependency");
                        pass("missing Cobblemon");
                        return;
                    }
                    System.out.println("DESK_UI catalog " + Catalog.names().size() + " / " + Catalog.biomes().size());
                    require(Catalog.names().size() >= 1016, "catalog");
                    if (Files.readString(FLAG).strip().equals("restart")) {
                        require(Cobblemon.INSTANCE.getConfig().getShinyRate() == 1379, "restart shinyRate");
                        require(CobbleConfig.rules.rate("minecraft:snowy_slopes", "vulpix", "alola") == 37, "rules reload");
                        require(Cobblemon.INSTANCE.getConfig().getExportStarterConfig(), "starter on");
                        require(Cobblemon.INSTANCE.getConfig().getExportSpawnConfig(), "spawner on");
                        require(com.cobblemon.mod.common.api.spawning.BestSpawner.INSTANCE.getConfig()
                                .getWorldBuckets().get("rare") == 1.75f, "spawner reloaded");
                        click("BFW 群系补充");
                        require(mc.screen.getClass().getName().endsWith("CobblemonScreen"), "BFW bridge");
                        pass("restart + BFW");
                        return;
                    }
                    require(!find("BFW 群系补充").active, "standalone");
                    click("常规设置"); activate();
                    input("shinyRate");
                    click("异色概率");
                }
                case 4 -> {
                    input("-1");
                    click("应用到草稿");
                    require(mc.screen instanceof EditValue, "invalid rate accepted");
                    input("1379");
                    click("应用到草稿");
                    click("保存");
                    var f = CobbleConfig.config(Kind.MAIN);
                    require(f.hasBackup() && f.open().get("shinyRate").getAsFloat() == 1379, "write main");
                    click("返回");
                    click("生成权重"); activate();
                    input("worldBuckets.rare");
                    click("稀有");
                    input("1.75");
                    click("应用到草稿");
                    click("保存");
                    require(CobbleConfig.config(Kind.POOL).open().getAsJsonObject("worldBuckets").get("rare")
                            .getAsDouble() == 1.75, "weight");
                    click("返回");
                    click("初始伙伴"); activate();
                    click("使用本文件");
                    input("Kanto #1");
                    click("1");
                }
                case 6 -> {
                    input("vulpix alolan level=10");
                    click("应用到草稿");
                    click("保存");
                    var json = CobbleConfig.config(Kind.START).open();
                    require(json.get("useConfigStarters").getAsBoolean()
                            && json.getAsJsonArray("starters").get(0).getAsJsonObject().getAsJsonArray("pokemon")
                            .get(0).getAsString().equals("vulpix alolan level=10"), "starter");
                    click("返回");
                    click("物种与形态"); activate();
                    click("全部群系");
                    input("minecraft:snowy_slopes");
                    click("使用 ID");
                    input("六尾");
                    click("阿罗拉");
                    input("101");
                    click("应用到草稿");
                    require(mc.screen instanceof EditValue, "invalid species rate accepted");
                    input("37");
                    click("应用到草稿");
                    click("保存");
                }
                case 8 -> {
                    require(CobbleConfig.rules.rate("minecraft:snowy_slopes", "vulpix", "alola") == 37, "live");
                    require(CobbleConfig.rules.rate("minecraft:snowy_slopes", "vulpix", "normal") == 100, "normal");
                    input("tauros");
                    for (String s : List.of("水澜种", "火炽种", "斗战种")) find(s);
                    pass("title + main + weights + starters + regional rules");
                }
            }
        } catch (Throwable e) {
            System.out.println("DESK_UI FAIL phase=" + phase + " " + e);
            e.printStackTrace();
            phase = -1;
            mc.stop();
        }
    }
}
