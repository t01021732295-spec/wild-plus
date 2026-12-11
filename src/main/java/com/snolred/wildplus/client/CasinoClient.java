package com.snolred.wildplus.client;

import com.snolred.wildplus.casino.CasinoNet;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** 5.4 카지노 (클라이언트): 블록별 마지막 모션 · 내 화면 상태 */
public final class CasinoClient {
    private CasinoClient() {}

    public static final class A {
        public int game;
        public int[] data;
        public long start;
    }

    private static final Map<BlockPos, A> ANIMS = new HashMap<>();
    public static CasinoNet.State state;

    public static void anim(CasinoNet.Anim p) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (ANIMS.size() > 128) ANIMS.clear();
        A a = new A();
        a.game = p.game();
        a.data = p.data();
        a.start = mc.level.getGameTime();
        ANIMS.put(p.pos().immutable(), a);
    }

    public static A get(BlockPos pos) {
        return ANIMS.get(pos);
    }

    public static void state(CasinoNet.State s) {
        state = s;
    }
}
