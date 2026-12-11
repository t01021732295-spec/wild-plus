package com.snolred.wildplus.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.snolred.wildplus.block.CasinoBlock;
import com.snolred.wildplus.block.CasinoBlockEntity;
import com.snolred.wildplus.casino.Casino;
import com.snolred.wildplus.registry.ModItems41;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

/**
 * 5.4 도박 블록의 움직이는 부분: 서버가 보낸 결과(CasinoClient)대로 굴러가다 정확히 그 결과에서 멈춤.
 * 좌표는 모델 픽셀 (정면 = 북쪽 z=0, 본체 칸 x 0~16, 두 칸짜리는 x 0~32).
 */
public class CasinoRenderer implements BlockEntityRenderer<CasinoBlockEntity, CasinoRenderer.State> {
    private final ItemModelResolver items;
    /** 룰렛 돌림판 번호 순서 (그림과 같음) */
    public static final int[] WHEEL = {0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26};

    public CasinoRenderer(BlockEntityRendererProvider.Context ctx) {
        this.items = ctx.itemModelResolver();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    /** 그릴 것 하나: 아이템 · 위치(픽셀) · 회전 · 크기 */
    private record Draw(ItemStackRenderState item, float x, float y, float z, Quaternionf q, float sx, float sy, float sz) {}

    private void add(State st, CasinoBlockEntity be, Item it, float x, float y, float z, Quaternionf q, float s) {
        add(st, be, it, x, y, z, q, s, s, s);
    }

    private void add(State st, CasinoBlockEntity be, Item it, float x, float y, float z, Quaternionf q, float sx, float sy, float sz) {
        ItemStackRenderState r = new ItemStackRenderState();
        items.updateForTopItem(r, new ItemStack(it), ItemDisplayContext.FIXED, be.getLevel(), null, (int) be.getBlockPos().asLong());
        st.draws.add(new Draw(r, x, y, z, q, sx, sy, sz));
    }

    private static float clamp(float v) {
        return Math.max(0F, Math.min(1F, v));
    }

    @Override
    public void extractRenderState(CasinoBlockEntity be, State st, float partial, Vec3 cam, ModelFeatureRenderer.@Nullable CrumblingOverlay crumbling) {
        BlockEntityRenderer.super.extractRenderState(be, st, partial, cam, crumbling);
        st.draws.clear();
        st.facing = be.getBlockState().getValue(HorizontalDirectionalBlock.FACING);
        if (!(be.getBlockState().getBlock() instanceof CasinoBlock cb) || be.getLevel() == null) return;
        CasinoClient.A a = CasinoClient.get(be.getBlockPos());
        float t = a == null ? 9999F : (be.getLevel().getGameTime() - a.start) + partial;
        int[] d = a == null ? null : a.data;
        switch (cb.game) {
            case Casino.DICE -> dice(be, st, d, t);
            case Casino.ROULETTE -> roulette(be, st, d, t);
            case Casino.SLOTS -> slots(be, st, d, t);
            case Casino.BLACKJACK -> blackjack(be, st, d, t);
            case Casino.BACCARAT -> baccarat(be, st, d, t);
            default -> {}
        }
    }

    // ───────── 주사위 (돔 안 3개) ─────────
    private static Quaternionf faceUp(int v) {
        // 주사위 모델: 위 1 · 아래 6 · 북 2 · 남 5 · 동 3 · 서 4
        return switch (v) {
            case 2 -> Axis.XP.rotationDegrees(90);
            case 5 -> Axis.XP.rotationDegrees(-90);
            case 3 -> Axis.ZP.rotationDegrees(90);
            case 4 -> Axis.ZP.rotationDegrees(-90);
            case 6 -> Axis.XP.rotationDegrees(180);
            default -> new Quaternionf();
        };
    }

    private void dice(CasinoBlockEntity be, State st, int[] d, float t) {
        int[] v = d != null && d.length >= 4 ? d : new int[]{6, 3, 5, 30};
        float u = clamp(t / 62F), k = (1 - u) * (1 - u);
        float[][] spot = {{-2.5F, -2.0F}, {2.5F, -1.7F}, {0F, 2.7F}};
        for (int i = 0; i < 3; i++) {
            float x = 8 + spot[i][0] + (float) Math.sin(t * 0.9 + i) * (1 - u) * 1.6F;
            float z = 8 - spot[i][1] + (float) Math.cos(t * 0.7 + i * 2) * (1 - u) * 1.6F;
            float y = 12.6F + 1.5F + Math.abs((float) Math.sin(u * Math.PI * 5 + i)) * (1 - u) * 5F;
            Quaternionf q = Axis.YP.rotationDegrees(v[3] + i * 40 + k * 900 * (i + 1));
            q.mul(Axis.XP.rotationDegrees(k * 1080 * (1 + 0.3F * i)));
            q.mul(Axis.ZP.rotationDegrees(k * 720));
            q.mul(faceUp(v[i]));
            add(st, be, ModItems41.DIE.get(), x, y, z, q, 3F / 16F);
        }
    }

    // ───────── 룰렛 (돌림판 + 구슬) ─────────
    private void roulette(CasinoBlockEntity be, State st, int[] d, float t) {
        int n = d != null && d.length >= 2 ? d[0] : 0;
        float phase0 = d != null && d.length >= 2 ? d[1] : 0;
        float u = clamp(t / 110F);
        float phi = phase0 + 900F * (1 - (1 - u) * (1 - u));
        float cx = 8F, cz = 8F, top = 11.4F;
        add(st, be, ModItems41.WHEEL.get(), cx, top + 0.45F, cz, Axis.YP.rotationDegrees(phi), 14F / 16F);
        int idx = 0;
        for (int i = 0; i < WHEEL.length; i++) if (WHEEL[i] == n) idx = i;
        float pocket = (idx + 0.5F) * 360F / 37F;
        float phi1 = phase0 + 900F;
        float theta, r;
        if (u < 0.9F) {
            theta = pocket - phi1 + 1500F * (1 - u) * (1 - u);
            r = u < 0.72F ? 6.4F : 6.4F - (u - 0.72F) / 0.18F * 1.4F + Math.abs((float) Math.sin(u * 70)) * 0.5F;
        } else {
            theta = pocket - phi;
            r = 5.0F;
        }
        if (d == null && t > 9000) return; // 처음엔 구슬 없음
        double rad = Math.toRadians(theta);
        add(st, be, ModItems41.BALL.get(), cx + (float) Math.cos(rad) * r, top + 1.4F, cz + (float) Math.sin(rad) * r, new Quaternionf(), 0.28F);
    }

    // ───────── 슬롯 (릴 3개 + 레버) ─────────
    private void slots(CasinoBlockEntity be, State st, int[] d, float t) {
        int[] v = d != null && d.length >= 3 ? d : new int[]{3, 1, 4};
        float[] xs = {4F, 8F, 12F}, ys = {21.2F, 19.0F, 16.8F};
        for (int i = 0; i < 3; i++) {
            float stop = 30 + 14 * i;
            int idx = v[i];
            if (t < stop) idx = Math.floorMod(v[i] + (int) Math.ceil((stop - t) * 1.2F), 5);
            for (int row = 0; row < 3; row++) {
                int sym = Math.floorMod(idx + 1 - row, 5);
                float s = row == 1 ? 2.3F : 1.9F;
                add(st, be, ModItems41.SYM[sym].get(), xs[i], ys[row], 1.9F, new Quaternionf(), s / 16F);
            }
        }
        // 레버: 처음 6틱에 당기고 8틱 동안 돌아옴
        float ang = t < 6 ? t / 6F * 70F : t < 14 ? (14 - t) / 8F * 70F : 0F;
        Quaternionf q = Axis.XP.rotationDegrees(-ang);
        float s = 0.75F, lift = 8F * s;
        // 받침(15.6, 18, 8.2) 에서 돌림 → 아이템 가운데는 받침 위로 lift 픽셀
        float y = 18F + lift * (float) Math.cos(Math.toRadians(ang)), z = 8.2F - lift * (float) Math.sin(Math.toRadians(ang));
        add(st, be, ModItems41.LEVER.get(), 15.6F, y, z, q, s);
    }

    // ───────── 카드 ─────────
    private static final float CARD = 0.31F;

    /** 카드 한 장: 카드 상자에서 날아와(6틱) 내려앉고 뒤집힘(3틱). appear < 0 이면 처음부터 놓여 있음 */
    private void card(CasinoBlockEntity be, State st, int c, float tx, float tz, float appear, float t, float shoeX, float shoeZ) {
        float y = 11.75F;
        Quaternionf flat = Axis.XP.rotationDegrees(90);
        if (appear < 0 || t >= appear + 9) {
            add(st, be, c < 0 ? ModItems41.CARD_BACK.get() : ModItems41.CARD[c].get(), tx, y, tz, flat, CARD);
            return;
        }
        if (t < appear) return;
        float f = (t - appear) / 6F;
        if (f < 1) {
            float x = shoeX + (tx - shoeX) * f, z = shoeZ + (tz - shoeZ) * f;
            float yy = 15F + (y - 15F) * f + (float) Math.sin(f * Math.PI) * 2F;
            add(st, be, ModItems41.CARD_BACK.get(), x, yy, z, Axis.YP.rotationDegrees(f * 360F).mul(flat), CARD);
            return;
        }
        float g = clamp((t - appear - 6) / 3F);
        float w = (float) Math.abs(Math.cos(g * Math.PI));
        Item it = c < 0 || g < 0.5F ? ModItems41.CARD_BACK.get() : ModItems41.CARD[c].get();
        add(st, be, it, tx, y + 0.2F, tz, flat, CARD * Math.max(0.05F, w), CARD, CARD);
    }

    private void blackjack(CasinoBlockEntity be, State st, int[] d, float t) {
        if (d == null || d.length < 5) return;
        int fromMe = d[0], fromDealer = d[1], reveal = d[2];
        int nMe = d[3];
        int[] me = new int[nMe];
        System.arraycopy(d, 4, me, 0, nMe);
        int nD = d[4 + nMe];
        int[] dl = new int[nD];
        System.arraycopy(d, 5 + nMe, dl, 0, nD);
        float shoeX = 27F, shoeZ = 10.5F;
        // 이번에 새로 날아올 순서
        List<int[]> order = new ArrayList<>(); // {0=나 1=딜러, 번호}
        if (fromMe == 0 && fromDealer == 0) {
            for (int i = 0; i < Math.max(nMe, nD); i++) {
                if (i < nMe && i < 2) order.add(new int[]{0, i});
                if (i < nD && i < 2) order.add(new int[]{1, i});
            }
            for (int i = 2; i < nMe; i++) order.add(new int[]{0, i});
            for (int i = 2; i < nD; i++) order.add(new int[]{1, i});
        } else {
            for (int i = fromMe; i < nMe; i++) order.add(new int[]{0, i});
            if (reveal == 1 && nD > 1) order.add(new int[]{1, 1});
            for (int i = Math.max(2, fromDealer); i < nD; i++) order.add(new int[]{1, i});
        }
        for (int i = 0; i < nMe; i++) card(be, st, me[i], 15F + i * 3.6F, 5.0F, slot(order, 0, i) * 10F, t, shoeX, shoeZ);
        for (int i = 0; i < nD; i++) card(be, st, dl[i], 13.5F + i * 3.6F, 10.5F, slot(order, 1, i) * 10F, t, shoeX, shoeZ);
    }

    /** 순서 안에 있으면 그 자리(0,1,2..), 없으면 -1 (이미 놓인 카드) */
    private static int slot(List<int[]> order, int who, int i) {
        for (int k = 0; k < order.size(); k++) if (order.get(k)[0] == who && order.get(k)[1] == i) return k;
        return -1;
    }

    private void baccarat(CasinoBlockEntity be, State st, int[] d, float t) {
        if (d == null || d.length < 2) return;
        int np = d[0];
        int nb = d[1 + np];
        float shoeX = 27F, shoeZ = 10.5F;
        for (int i = 0; i < np; i++) {
            int k = i < 2 ? i * 2 : 4;
            card(be, st, d[1 + i], 7F + i * 3.4F, 8F, k * 14F, t, shoeX, shoeZ);
        }
        for (int i = 0; i < nb; i++) {
            int k = i < 2 ? i * 2 + 1 : (np > 2 ? 5 : 4);
            card(be, st, d[2 + np + i], 21F + i * 3.4F, 8F, k * 14F, t, shoeX, shoeZ);
        }
    }

    @Override
    public void submit(State st, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        pose.pushPose();
        pose.translate(0.5F, 0.5F, 0.5F);
        pose.rotate(Axis.YP.rotationDegrees(180.0F - st.facing.toYRot()));
        pose.translate(-0.5F, -0.5F, -0.5F);
        for (Draw dr : st.draws) {
            if (dr.item().isEmpty()) continue;
            pose.pushPose();
            pose.translate(dr.x() / 16F, dr.y() / 16F, dr.z() / 16F);
            pose.rotate(dr.q());
            pose.scale(dr.sx(), dr.sy(), dr.sz());
            dr.item().submit(pose, collector, st.lightCoords, OverlayTexture.NO_OVERLAY, 0);
            pose.popPose();
        }
        pose.popPose();
    }

    @Override
    public AABB getRenderBoundingBox(CasinoBlockEntity be) {
        return new AABB(be.getBlockPos()).inflate(1.5, 0, 1.5).expandTowards(0, 1.5, 0);
    }

    public static final class State extends BlockEntityRenderState {
        Direction facing = Direction.NORTH;
        final List<Draw> draws = new ArrayList<>();
    }
}
