package com.baronwu.fantasticworld;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import java.io.IOException;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public final class HorizonLight {
    private static ShaderInstance shader;
    @SubscribeEvent public static void reload(RegisterShadersEvent event) {
        shader=null;
        var id=ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,"horizon_light");
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),id,DefaultVertexFormat.POSITION),s -> shader=s);
        } catch(IOException ex) {
            com.mojang.logging.LogUtils.getLogger().warn("Cannot load horizon light, using a plain fade",ex);
        }
    }

    // 在最终画面上混合，不读取光影包的深度或颜色附件。
    static void draw(GuiGraphics gui,float glow,float reveal) {
        if(shader==null) {
            int alpha=Math.round(255*(glow-reveal));
            gui.fill(0,0,gui.guiWidth(),gui.guiHeight(),alpha<<24|0xffffff);
            return;
        }
        gui.flush();
        var previous=RenderSystem.getShader();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        try {
            RenderSystem.setShader(()->shader);
            shader.safeGetUniform("Transition").set(glow,reveal,gui.guiWidth()/(float)gui.guiHeight());
            var b=Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,DefaultVertexFormat.POSITION);
            b.addVertex(-1,-1,0);
            b.addVertex(1,-1,0);
            b.addVertex(1,1,0);
            b.addVertex(-1,1,0);
            BufferUploader.drawWithShader(b.buildOrThrow());
        } finally {
            RenderSystem.setShader(()->previous);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }
    private HorizonLight() {}
}
