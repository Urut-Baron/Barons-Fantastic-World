package com.baronwu.fantasticworld;

import com.baronwu.fantasticworld.VoyageProtocol.Cue;
import com.baronwu.fantasticworld.VoyageProtocol.Phase;
import net.minecraft.Util;
import net.minecraft.client.Camera;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.HitResult;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.network.PacketDistributor;

@EventBusSubscriber(modid=BaronsFantasticWorld.ID,value=Dist.CLIENT)
public final class VoyageScene {
    private static VoyageScene scene;
    private final long token;
    private final CameraType original;
    private final int vehicle;
    private final boolean hidden;
    private final long start=Util.getMillis();
    private long frame=start, whiteAt, arrivedAt, visibleAt;
    private float pull, glow, reveal;
    private boolean ready, acknowledged;
    private BlockPos shore;

    private VoyageScene(Minecraft mc,long token) {
        this.token=token;
        vehicle=mc.player.getRootVehicle().getId();
        original=mc.options.getCameraType();
        hidden=mc.options.hideGui;
        mc.options.hideGui=true;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
    }

    public static boolean active() { return scene!=null; }

    static void restore() {
        if(scene==null) return;
        var options=Minecraft.getInstance().options;
        options.setCameraType(scene.original);
        options.hideGui=scene.hidden;
        scene=null;
    }

    static void receive(Cue cue) {
        var mc=Minecraft.getInstance();
        if(cue.phase()==Phase.DEPART) {
            restore();
            if(!available(mc)) {
                reply(cue.token(),VoyageProtocol.ABORT);
                return;
            }
            scene=new VoyageScene(mc,cue.token());
            return;
        }
        if(scene==null || scene.token!=cue.token()) return;
        switch(cue.phase()) {
            case READY -> scene.ready=true;
            case CANCELLED -> restore();
            case ARRIVED -> {
                scene.arrivedAt=Util.getMillis();
                VoyageClient.justArrived();
                scene.shore=new BlockPos(cue.x(),cue.y(),cue.z());
            }
            default -> {}
        }
    }

    private static void reply(long token,int action) {
        if(Minecraft.getInstance().getConnection()!=null)
            PacketDistributor.sendToServer(new VoyageProtocol.Hold(token,action));
    }

    private static boolean available(Minecraft mc) {
        return mc.player!=null && mc.level!=null && mc.level.dimension()==Level.OVERWORLD
                && mc.player.isAlive() && mc.getCameraEntity()==mc.player
                && (scene==null || scene.vehicle==mc.player.getRootVehicle().getId()
                    || (scene.acknowledged && !mc.player.isPassenger()))
                && mc.screen==null && mc.getOverlay()==null;
    }

    @SubscribeEvent public static void tick(ClientTickEvent.Post e) {
        if(scene==null) return;
        var mc=Minecraft.getInstance();
        // 切换前允许退出；提交回执后仍可打开菜单，不能把玩家锁在白屏里。
        if(!available(mc) || mc.player.hurtTime>0 || Util.getMillis()-scene.start>125000
                || (scene.acknowledged && scene.shore==null && Util.getMillis()-scene.whiteAt>6000)) {
            if(scene.shore==null) reply(scene.token,VoyageProtocol.ABORT);
            restore();
        } else {
            mc.options.hideGui=true;
            mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        }
    }

    private static float ease(float value) {
        float t=Mth.clamp(value,0f,1f);
        return t*t*(3-2*t);
    }

    // 交给原版处理镜头与崖壁的碰撞，不改变玩家坐标、方向和输入。
    @SubscribeEvent public static void angle(ViewportEvent.ComputeCameraAngles e) {
        var s=scene;
        if(s==null) return;
        float pitch=e.getPitch();
        if(s.original.isMirrored()) {
            e.setYaw(e.getYaw()+180*(1-s.pull));
            pitch=-pitch;
        }
        e.setPitch(Mth.lerp(s.pull,pitch,9f));
    }

    @SubscribeEvent public static void distance(CalculateDetachedCameraDistanceEvent e) {
        var s=scene;
        if(s==null) return;
        boolean boat=e.getCamera().getEntity().isPassenger();
        float initial=s.original.isFirstPerson() ? (boat?2.65f:2.1f) : e.getDistance();
        e.setDistance(Mth.lerp(s.pull,initial,boat?5.6f:4.35f));
    }

    public static Vec3 shoulder(Camera cam,Entity subject,float partial) {
        Vec3 eye=subject.getEyePosition(partial);
        Vec3 back=cam.getPosition();
        double length=back.distanceTo(eye);
        // 随后退距离调整横移量，使人物停在左侧三分线，正前方留给地平线。
        Vec3 off=new Vec3(cam.getLeftVector()).scale(-length*.39)
                .add(new Vec3(cam.getUpVector()).scale(length*.105));
        Vec3 target=back.add(off);
        var hit=subject.level().clip(new ClipContext(eye,target,ClipContext.Block.VISUAL,ClipContext.Fluid.NONE,subject));
        if(hit.getType()==HitResult.Type.MISS) return target;
        return eye.add(target.subtract(eye).normalize().scale(Math.max(0,eye.distanceTo(hit.getLocation())-.22)));
    }

    @SubscribeEvent public static void obstruction(RenderPlayerEvent.Pre e) {
        if(scene==null) return;
        var mc=Minecraft.getInstance();
        if(e.getEntity()!=mc.player) return;
        // 紧贴方块时原版避障会把镜头推回头部，不能让皮肤内侧盖住整屏。
        var cam=mc.gameRenderer.getMainCamera();
        if(cam.getPosition().distanceToSqr(mc.player.getEyePosition(e.getPartialTick()))<0.81)
            e.setCanceled(true);
    }

    private boolean surfaceVisible(Minecraft mc) {
        for(int dx=-1;dx<=1;dx++) for(int dz=-1;dz<=1;dz++) {
            if(mc.level.getChunkSource().getChunkNow((shore.getX()>>4)+dx,(shore.getZ()>>4)+dz)==null) return false;
        }
        return mc.player.getRootVehicle().getId()==vehicle && mc.levelRenderer.isSectionCompiled(shore);
    }

    @SubscribeEvent(priority=EventPriority.LOWEST)
    public static void overlay(RenderGuiEvent.Post e) {
        if(scene!=null) scene.draw(Minecraft.getInstance(),e);
    }

    private void draw(Minecraft mc,RenderGuiEvent.Post event) {
        long now=Util.getMillis();
        // 卡顿不应跳过整个发光过程。用实际绘出的帧推进，暂停期间不积累动画时间。
        float dt=Math.clamp(now-frame,0L,100L)/1000f;
        frame=now;
        if(shore==null) {
            pull=ease((now-start)/2600f);
            if(ready && now-start>=2150) glow=Math.min(1,glow+dt/1.75f);
        } else {
            // 服务端区块就绪不代表客户端已经画出海面。替换渲染器无法报告网格状态时限时淡出。
            if(visibleAt==0 && now-arrivedAt>=350 && (now-arrivedAt>=4000 || surfaceVisible(mc))) visibleAt=now;
            if(visibleAt!=0) {
                reveal=Math.min(1,reveal+dt/1.65f);
                pull=1-ease((now-visibleAt-500)/2250f);
                if(pull<=0 && reveal>=1) { restore(); return; }
            }
        }
        var gui=event.getGuiGraphics();
        if(glow>=1 && reveal==0) {
            gui.fill(0,0,gui.guiWidth(),gui.guiHeight(),0xffffffff);
            gui.flush();
            // 至少提交过一整帧白色，再允许服务端改变位置。
            if(whiteAt==0) whiteAt=now;
            else if(!acknowledged && now-whiteAt>=90) {
                acknowledged=true;
                reply(token,VoyageProtocol.COVERED);
            }
        } else if(glow>0 && reveal<1) {
            HorizonLight.draw(gui,glow,reveal);
        }
    }
}
