package com.snolred.wildplus.casino;

import com.snolred.wildplus.WildPlus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** 5.4 카지노 통신: 베팅(손님 → 서버) · 모션(서버 → 근처 모두) · 화면 상태(서버 → 손님) */
public final class CasinoNet {
    private CasinoNet() {}

    /** 손님 → 서버: game 0 = 설정(bet 1 공개/비공개 바꾸기) */
    public record Play(int game, int bet, int param, long amount) implements CustomPacketPayload {
        public static final Type<Play> TYPE = new Type<>(WildPlus.id("casino_play"));
        public static final StreamCodec<FriendlyByteBuf, Play> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.game);
            b.writeVarInt(p.bet);
            b.writeVarInt(p.param);
            b.writeVarLong(p.amount);
        }, b -> new Play(b.readVarInt(), b.readVarInt(), b.readVarInt(), b.readVarLong()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 서버 → 근처: 이 블록에서 이 결과로 굴러라 */
    public record Anim(BlockPos pos, int game, int[] data) implements CustomPacketPayload {
        public static final Type<Anim> TYPE = new Type<>(WildPlus.id("casino_anim"));
        public static final StreamCodec<FriendlyByteBuf, Anim> CODEC = StreamCodec.of((b, p) -> {
            b.writeBlockPos(p.pos);
            b.writeVarInt(p.game);
            b.writeVarIntArray(p.data);
        }, b -> new Anim(b.readBlockPos(), b.readVarInt(), b.readVarIntArray()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    /** 서버 → 손님: phase 0 대기 · 1 돌아가는 중 · 2 결과 · 3 블랙잭 고르는 중 */
    public record State(int game, int phase, long cash, boolean priv, String line, String rank, int[] data) implements CustomPacketPayload {
        public static final Type<State> TYPE = new Type<>(WildPlus.id("casino_state"));
        public static final StreamCodec<FriendlyByteBuf, State> CODEC = StreamCodec.of((b, p) -> {
            b.writeVarInt(p.game);
            b.writeVarInt(p.phase);
            b.writeVarLong(p.cash);
            b.writeBoolean(p.priv);
            b.writeUtf(p.line, 512);
            b.writeUtf(p.rank, 512);
            b.writeVarIntArray(p.data);
        }, b -> new State(b.readVarInt(), b.readVarInt(), b.readVarLong(), b.readBoolean(), b.readUtf(512), b.readUtf(512), b.readVarIntArray()));

        @Override
        public Type<? extends CustomPacketPayload> type() {
            return TYPE;
        }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var r = event.registrar("1").optional();
        r.playToServer(Play.TYPE, Play.CODEC, (p, c) -> {
            if (c.player() instanceof ServerPlayer sp) Casino.handle(sp, p);
        });
        r.playToClient(Anim.TYPE, Anim.CODEC, (p, c) -> ClientBridge.anim(p));
        r.playToClient(State.TYPE, State.CODEC, (p, c) -> ClientBridge.state(p));
    }

    static final class ClientBridge {
        static void anim(Anim p) {
            com.snolred.wildplus.client.CasinoClient.anim(p);
        }

        static void state(State p) {
            com.snolred.wildplus.client.CasinoClient.state(p);
        }
    }
}
