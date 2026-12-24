package com.baronwu.fantasticworld;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public final class VoyageClient {
    private static boolean released;
    static final KeyMapping KEY = new KeyMapping("key.barons_fantastic_world.voyage",
            KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K,
            "key.categories.barons_fantastic_world") {
        @Override public void setDown(boolean down) {
            super.setDown(down);
            // 即使松开和重新按下同在一帧，也不能拼接两段进度。
            if(!down) released=true;
        }
    };
    @EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
    public static final class Registration {
        @SubscribeEvent public static void register(RegisterKeyMappingsEvent e) {
            e.register(KEY);
            VoyageProtocol.onCue=VoyageScene::receive;
        }
    }

    // 避免在两次 tick 之间松开又按下前进键时沿用先前进度。
    @SubscribeEvent public static void key(InputEvent.Key e) {
        if(e.getAction()==GLFW.GLFW_RELEASE && Minecraft.getInstance().options.keyUp.matches(e.getKey(),e.getScanCode())) released=true;
    }
    @SubscribeEvent public static void mouse(InputEvent.MouseButton.Post e) {
        if(e.getAction()==GLFW.GLFW_RELEASE && Minecraft.getInstance().options.keyUp.matchesMouse(e.getButton())) released=true;
    }

    private static long token;
    private static int ticks, age;
    private static boolean armed;
    private static long quietUntil;
    static void justArrived() {
        // 落点正好也在反向触发区，给玩家留出看清新场景的时间。主动按键仍可立即返航。
        quietUntil=net.minecraft.Util.getMillis()+10000;
    }
    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
        ValleyWeather.clear();
        VoyageScene.restore();
        quietUntil=0;
        VoyageProtocol.current=null;
        token=0;
        ticks=0;
        armed=false;
    }
    private static boolean ready(Minecraft mc) {
        return mc.player!=null && mc.player.isAlive() && mc.level.dimension()==Level.OVERWORLD
                && mc.screen==null && mc.getOverlay()==null && mc.isWindowActive() && !mc.options.hideGui;
    }
    private static void send(int action) {
        PacketDistributor.sendToServer(new VoyageProtocol.Hold(token,action));
    }
    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        var mc=Minecraft.getInstance();
        var p=VoyageProtocol.current;
        boolean up=released;
        released=false;
        if(p==null || mc.getConnection()==null) { token=0; ticks=0; armed=false; return; }
        if(token!=p.token()) {
            token=p.token();
            age=ticks=0;
            armed=false;
        }
        age++;
        if(p.confirmed()) { ticks=0; armed=false; return; }
        boolean active=ready(mc);
        var forward=mc.options.keyUp;
        if(!active || !KEY.isDown() || !forward.isDown() || up || KEY.same(forward)) {
            if(ticks>0 && ticks<VoyageProtocol.HOLD_TICKS) send(VoyageProtocol.CANCEL);
            ticks=0;
            armed=active && (!KEY.isDown() || (armed && !forward.isDown()));
            return;
        }
        if(!armed) return;
        if(++ticks==1) send(VoyageProtocol.START);
        if(ticks==VoyageProtocol.HOLD_TICKS) {
            send(VoyageProtocol.FINISH);
            armed=false;
        }
    }
    @SubscribeEvent public static void render(RenderGuiEvent.Post e) {
        var mc=Minecraft.getInstance();
        var p=VoyageProtocol.current;
        if(VoyageScene.active() || p==null || token!=p.token() || !ready(mc)) return;
        var edge=Component.translatable("voyage.bfw."+p.edge());
        Component text;
        if(p.confirmed()) {
            text=Component.translatable(p.guidanceOnly()?"voyage.bfw.guide":"voyage.bfw.confirmed",edge,p.distance());
        } else {
            if(ticks==0 && !KEY.isDown() && (net.minecraft.Util.getMillis()<quietUntil
                    || (age>160 && p.distance()>512))) return;
            var forward=mc.options.keyUp;
            text=KEY.isUnbound() || forward.isUnbound() || KEY.same(forward) ? Component.translatable("voyage.bfw.unbound") :
                    Component.translatable(p.guidanceOnly()?"voyage.bfw.aboard":"voyage.bfw.prompt",
                            forward.getTranslatedKeyMessage(),KEY.getTranslatedKeyMessage(),edge);
        }
        var g=e.getGuiGraphics();
        int x=g.guiWidth()/2,y=Math.max(g.guiHeight()/2+16,g.guiHeight()-98),w=Math.max(72,mc.font.width(text)/2+6);
        g.fill(x-w,y-4,x+w,y+13,0xb50b1c28);
        g.drawCenteredString(mc.font,text,x,y,0xfff6f9ff);
        if(!p.confirmed()) {
            g.fill(x-w,y+11,x+w,y+13,0xff365469);
            g.fill(x-w,y+11,x-w+2*w*ticks/VoyageProtocol.HOLD_TICKS,y+13,0xff70dfda);
        }
    }
    private VoyageClient() {}
}
