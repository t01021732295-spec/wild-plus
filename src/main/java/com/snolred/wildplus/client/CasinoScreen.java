package com.snolred.wildplus.client;

import com.snolred.wildplus.casino.Casino;
import com.snolred.wildplus.casino.CasinoNet;
import com.snolred.wildplus.menu.CasinoMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * 5.4 카지노 베팅 창: 화면 아래쪽에 작게 → 위에서 진짜 블록이 굴러가는 게 보임 (배경 흐림 없음).
 * 베팅 고르기 · 숫자 고르기(◀ ▶) · 판돈 직접 입력(예: 470,503) + 칩 · 돌리기 · 결과 줄 · 공개/비공개 · 오늘의 큰손.
 */
public class CasinoScreen extends AbstractContainerScreen<CasinoMenu> {
    private static final int W = 430, H = 178;
    private static final int PAPER = 0xFFFBF7EC, INK = 0xFF2E2620, SOFT = 0xFF7A6E62, GOLD = 0xFFC9A54A, FELT = 0xFF1E6E42;

    private static int game = Casino.DICE, bet, param = 7;
    private static String amountText = "10000";
    private EditBox amount;
    private final List<UiButton> betButtons = new ArrayList<>();
    private UiButton playBtn, privBtn;

    /** 게임별 베팅: {이름, 배당, 숫자 범위 시작, 끝} (범위 -1 = 숫자 없음) */
    private static String[][] bets(int g) {
        return switch (g) {
            case Casino.DICE -> new String[][]{{"소 4~10", "×2", "-1", "-1"}, {"대 11~17", "×2", "-1", "-1"}, {"홀", "×2", "-1", "-1"}, {"짝", "×2", "-1", "-1"},
                    {"합계 맞히기", "×7~61", "4", "17"}, {"숫자 하나", "×2~4", "1", "6"}, {"아무 트리플", "×31", "-1", "-1"}, {"그 숫자 트리플", "×181", "1", "6"}};
            case Casino.ROULETTE -> new String[][]{{"빨강", "×2", "-1", "-1"}, {"검정", "×2", "-1", "-1"}, {"홀", "×2", "-1", "-1"}, {"짝", "×2", "-1", "-1"},
                    {"1~18", "×2", "-1", "-1"}, {"19~36", "×2", "-1", "-1"}, {"12구간", "×3", "0", "2"}, {"세로줄", "×3", "0", "2"}, {"숫자 하나", "×36", "0", "36"}};
            case Casino.SLOTS -> new String[][]{{"레버 당기기", "최대 ×100", "-1", "-1"}};
            case Casino.BACCARAT -> new String[][]{{"플레이어", "×2", "-1", "-1"}, {"뱅커", "×1.95", "-1", "-1"}, {"타이", "×9", "-1", "-1"}};
            case Casino.COIN -> new String[][]{{"앞", "×1.95", "-1", "-1"}, {"뒤", "×1.95", "-1", "-1"}};
            default -> new String[0][];
        };
    }

    public CasinoScreen(CasinoMenu menu, Inventory inv, Component title) {
        super(menu, inv, title, W, H);
        if (menu.table != Casino.ALL) game = menu.table;
        if (game == Casino.ALL) game = Casino.DICE;
    }

    private int[] range() {
        String[][] b = bets(game);
        if (bet >= b.length) return new int[]{-1, -1};
        return new int[]{Integer.parseInt(b[bet][2]), Integer.parseInt(b[bet][3])};
    }

    private CasinoNet.State st() {
        return CasinoClient.state;
    }

    private boolean bjActive() {
        return st() != null && st().phase() == 3;
    }

    private long amountValue() {
        String d = amount == null ? amountText.replaceAll("[^0-9]", "") : amount.getValue().replaceAll("[^0-9]", "");
        if (d.isEmpty()) return 0;
        try {
            return Math.min(Long.parseLong(d.length() > 12 ? d.substring(0, 12) : d), 999_999_999_999L);
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void setAmount(long v) {
        v = Math.max(0, Math.min(Casino.MAX_BET, v));
        amountText = String.format("%,d", v);
        if (amount != null) amount.setValue(amountText);
    }

    private void send(int g, int b, int p, long amt) {
        ClientPacketDistributor.sendToServer(new CasinoNet.Play(g, b, p, amt));
    }

    @Override
    protected void init() {
        super.init();
        this.topPos = this.height - H - 4;
        int x = leftPos, y = topPos;
        betButtons.clear();
        // 게임 고르기 (예전 카지노 테이블만)
        if (menu.table == Casino.ALL) {
            int[] gs = {Casino.DICE, Casino.ROULETTE, Casino.SLOTS, Casino.BLACKJACK, Casino.BACCARAT, Casino.COIN};
            for (int i = 0; i < gs.length; i++) {
                final int g = gs[i];
                addRenderableWidget(UiButton.of(x + 8 + i * 60, y + 22, 56, 14, Casino.NAMES[g], g == game ? UiButton.RED : UiButton.WHITE, () -> {
                    game = g;
                    bet = 0;
                    rebuildWidgets();
                }));
            }
        }
        int by = y + (menu.table == Casino.ALL ? 40 : 26);
        // 베팅 버튼
        if (game == Casino.BLACKJACK) {
            addRenderableWidget(UiButton.of(x + 8, by + 4, 96, 22, "히트 (한 장 더)", UiButton.BLUE, () -> send(Casino.BLACKJACK, 1, 0, 0)));
            addRenderableWidget(UiButton.of(x + 108, by + 4, 96, 22, "스탠드 (그만)", UiButton.ORANGE, () -> send(Casino.BLACKJACK, 2, 0, 0)));
            addRenderableWidget(UiButton.of(x + 208, by + 4, 96, 22, "더블 (2배 · 1장)", UiButton.TEAL, () -> send(Casino.BLACKJACK, 3, 0, 0)));
        } else {
            String[][] b = bets(game);
            for (int i = 0; i < b.length; i++) {
                final int k = i;
                int col = i % 5, row = i / 5;
                UiButton btn = UiButton.of(x + 8 + col * 62, by + row * 24, 58, 21, b[i][0], i == bet ? UiButton.RED : UiButton.WHITE, () -> {
                    bet = k;
                    int[] r = range();
                    if (r[0] >= 0) param = Math.max(r[0], Math.min(r[1], param));
                    rebuildWidgets();
                });
                betButtons.add(addRenderableWidget(btn));
            }
        }
        // 숫자 고르기
        int[] r = range();
        if (game != Casino.BLACKJACK && r[0] >= 0) {
            addRenderableWidget(UiButton.of(x + 324, by + 2, 18, 18, "◀", UiButton.WHITE, () -> param = param <= range()[0] ? range()[1] : param - 1));
            addRenderableWidget(UiButton.of(x + 404, by + 2, 18, 18, "▶", UiButton.WHITE, () -> param = param >= range()[1] ? range()[0] : param + 1));
        }
        // 판돈: 직접 입력 + 칩
        int ay = y + H - 52;
        amount = addRenderableWidget(new EditBox(this.font, x + 48, ay + 2, 104, 16, Component.literal("판돈")));
        amount.setMaxLength(14);
        amount.setFilter(s -> s.matches("[0-9,]*"));
        amount.setValue(amountText);
        amount.setResponder(s -> amountText = s);
        String[] chips = {"+1천", "+1만", "+10만", "+100만"};
        long[] add = {1_000, 10_000, 100_000, 1_000_000};
        UiButton.Style[] cs = {UiButton.chip(0xFFF2F2F2, 0xFF1E2430), UiButton.chip(0xFFD02A2A, 0xFFFFFFFF), UiButton.chip(0xFF2A5FD0, 0xFFFFFFFF),
                UiButton.chip(0xFF1E1E22, 0xFFFFDE85)};
        for (int i = 0; i < 4; i++) {
            final long v = add[i];
            addRenderableWidget(UiButton.of(x + 158 + i * 44, ay, 41, 20, chips[i], cs[i], () -> setAmount(amountValue() + v)));
        }
        addRenderableWidget(UiButton.of(x + 336, ay, 26, 20, "×2", UiButton.WHITE, () -> setAmount(amountValue() * 2)));
        addRenderableWidget(UiButton.of(x + 364, ay, 26, 20, "½", UiButton.WHITE, () -> setAmount(amountValue() / 2)));
        addRenderableWidget(UiButton.of(x + 392, ay, 30, 20, "지움", UiButton.WHITE, () -> setAmount(0)));
        // 돌리기
        String label = switch (game) {
            case Casino.DICE -> "🎲 주사위 굴리기";
            case Casino.ROULETTE -> "🎡 룰렛 돌리기";
            case Casino.SLOTS -> "🎰 레버 당기기";
            case Casino.BLACKJACK -> "🃏 카드 받기 (딜)";
            case Casino.BACCARAT -> "🃏 카드 돌리기";
            default -> "🪙 동전 던지기";
        };
        playBtn = addRenderableWidget(UiButton.of(x + 8, y + H - 28, 200, 22, label, UiButton.GREEN, () -> {
            int[] rr = range();
            send(game, game == Casino.BLACKJACK ? 0 : bet, rr[0] >= 0 ? param : 0, amountValue());
        }));
        privBtn = addRenderableWidget(UiButton.of(x + W - 70, y + 4, 62, 14, "공개", UiButton.WHITE, () -> send(0, 1, 0, 0)));
    }

    @Override
    public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        if (amount != null && amount.isFocused() && !event.isEscape()) {
            amount.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double dx, double dy) {
        int[] r = range();
        if (game != Casino.BLACKJACK && r[0] >= 0 && mx >= leftPos + 320 && my < topPos + 70) {
            param = dy > 0 ? (param >= r[1] ? r[0] : param + 1) : (param <= r[0] ? r[1] : param - 1);
            return true;
        }
        return super.mouseScrolled(mx, my, dx, dy);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        CasinoNet.State s = st();
        boolean busy = s != null && s.phase() == 1;
        if (playBtn != null) playBtn.active = !busy && !(game == Casino.BLACKJACK && bjActive());
        if (privBtn != null && s != null) privBtn.setMessage(Component.literal(s.priv() ? "🔒 비공개" : "📢 공개"));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // 흐림 없음: 위에 진짜 블록이 보이게
        int x = leftPos, y = topPos;
        UiKit.round(g, x - 1, y - 1, W + 2, H + 2, 8, 0xFF8A6A2A);
        UiKit.round(g, x, y, W, H, 8, PAPER);
        UiKit.round(g, x, y, W, 20, 8, FELT);
        g.fill(x, y + 12, x + W, y + 20, FELT);
        UiKit.round(g, x + 46, y + H - 51, 108, 20, 3, 0xFFE8DFCC);
        UiKit.round(g, x + 214, y + H - 28, W - 222, 22, 4, 0xFF1A1A20);
        int[] r = range();
        if (game != Casino.BLACKJACK && r[0] >= 0) {
            int by = y + (menu.table == Casino.ALL ? 40 : 26);
            UiKit.round(g, x + 344, by + 1, 58, 20, 3, 0xFF1A1A20);
        }
    }

    private String paramLabel() {
        if (game == Casino.ROULETTE && bet == 6) return new String[]{"1~12", "13~24", "25~36"}[Math.max(0, Math.min(2, param))];
        if (game == Casino.ROULETTE && bet == 7) return (param + 1) + "번째 줄";
        if (game == Casino.ROULETTE && bet == 8) return param + (param == 0 ? " 초록" : Casino.isRed(param) ? " 빨강" : " 검정");
        if (game == Casino.DICE && bet == 4) return "합 " + param;
        return String.valueOf(param);
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        CasinoNet.State s = st();
        UiKit.bold(g, "🎰 " + Casino.NAMES[menu.table == Casino.ALL ? Casino.ALL : game] + (menu.table == Casino.ALL ? " · " + Casino.NAMES[game] : ""), 8, 6, 0xFFFFF4D0);
        if (s != null) UiKit.right(g, String.format("내 돈 %,d동", s.cash()), W - 76, 6, 0xFFFFDE85);
        int by = (menu.table == Casino.ALL ? 40 : 26);
        String[][] b = bets(game);
        int[] r = range();
        if (game != Casino.BLACKJACK && r[0] >= 0) UiKit.center(g, paramLabel(), 373, by + 7, 0xFFFFDE85);
        if (game != Casino.BLACKJACK && bet < b.length) UiKit.text(g, "고른 베팅: " + b[bet][0] + (r[0] >= 0 ? " " + paramLabel() : "") + "  " + b[bet][1], 324, by + 30, SOFT);
        if (game == Casino.BLACKJACK && s != null && s.game() == Casino.BLACKJACK && s.data().length > 4) {
            int[] d = s.data();
            int n = d[3];
            List<Integer> me = new ArrayList<>();
            for (int i = 0; i < n; i++) me.add(d[4 + i]);
            int nd = d[4 + n];
            String dealer = nd > 0 ? cardName(d[5 + n]) + (nd > 1 ? (d[6 + n] < 0 ? " · ?" : " · " + cardName(d[6 + n])) : "") : "";
            StringBuilder sb = new StringBuilder();
            for (int c : me) sb.append(cardName(c)).append(' ');
            UiKit.text(g, "내 카드: " + sb + "(" + Casino.bjTotal(me) + ")", 8, by + 32, INK);
            UiKit.text(g, "딜러: " + dealer, 220, by + 32, SOFT);
        }
        UiKit.text(g, "판돈", 10, H - 46, INK);
        UiKit.text(g, String.format("%,d ~ %,d동 · 직접 입력", Casino.MIN_BET, Casino.MAX_BET), 158, H - 60, SOFT);
        if (s != null) {
            String line = s.phase() == 1 ? "⏳ 결과가 나오는 중… (블록을 보세요)" : s.phase() == 3 ? "🃏 히트 · 스탠드 · 더블 중에 골라 주세요" : s.line().isEmpty() ? "베팅을 고르고 판돈을 넣어 주세요" : s.line();
            int c = s.line().contains("적중") || s.line().contains("+") ? 0xFFFFD84A : s.line().contains("꽝") ? 0xFFFF8A8A : 0xFFE6E6EE;
            UiKit.text(g, line, 220, H - 21, s.phase() == 1 || s.phase() == 3 ? 0xFF9AD8FF : c);
            UiKit.right(g, s.rank(), W - 8, H - 72, 0xFF9A7A2A);
        }
    }

    private static String cardName(int c) {
        if (c < 0) return "?";
        return Casino.SUIT[c / 13] + Casino.RANK[c % 13];
    }
}
