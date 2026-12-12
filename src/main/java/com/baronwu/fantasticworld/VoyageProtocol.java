package com.baronwu.fantasticworld;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

final class VoyageProtocol {
    static final int HOLD_TICKS = 40;
    static final int START = 1, CANCEL = 2, FINISH = 3;
    // 独立服务器不应加载客户端的按键和界面类。
    static volatile Prompt current;
    record Prompt(long token, boolean aboard, String edge, boolean confirmed, int distance) implements CustomPacketPayload {
        static final Type<Prompt> TYPE = new Type<>(id("voyage_prompt"));
        static final StreamCodec<RegistryFriendlyByteBuf, Prompt> CODEC = StreamCodec.of(
                (b,p) -> { b.writeLong(p.token); b.writeBoolean(p.aboard); b.writeUtf(p.edge,8);
                    b.writeBoolean(p.confirmed); b.writeInt(p.distance); },
                b -> new Prompt(b.readLong(),b.readBoolean(),b.readUtf(8),b.readBoolean(),b.readInt()));
        public Type<Prompt> type() { return TYPE; }
    }

    // 客户端只回应当前航段，目标位置由服务器决定。
    record Hold(long token, int action) implements CustomPacketPayload {
        static final Type<Hold> TYPE = new Type<>(id("voyage_hold"));
        static final StreamCodec<RegistryFriendlyByteBuf, Hold> CODEC = StreamCodec.of(
                (b,p) -> { b.writeLong(p.token); b.writeByte(p.action); },
                b -> new Hold(b.readLong(),b.readByte()));
        public Type<Hold> type() { return TYPE; }
    }
    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(BaronsFantasticWorld.ID,path);
    }
    static void register(RegisterPayloadHandlersEvent event) {
        var registrar=event.registrar("1").optional();
        registrar.playToClient(Prompt.TYPE,Prompt.CODEC,(p,ctx) -> current=p.token==0 ? null : p);
        registrar.playToServer(Hold.TYPE,Hold.CODEC,(h,ctx) -> {
            if(ctx.player() instanceof ServerPlayer p) PlanetTravel.hold(p,h);
        });
    }
    private VoyageProtocol() {}
}
