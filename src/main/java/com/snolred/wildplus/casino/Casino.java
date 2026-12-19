package com.snolred.wildplus.casino;

import com.snolred.wildplus.content.ContentData;
import com.snolred.wildplus.economy.Coins;
import com.snolred.wildplus.economy.Honor;
import com.snolred.wildplus.economy.Tax;
import com.snolred.wildplus.economy.WildData;
import com.snolred.wildplus.menu.CasinoMenu;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * 5.4 카지노: 결과는 서버가 먼저 정하고 → 근처 모두에게 모션(Anim) → 모션이 멈추는 순간 돈 지급 · 결과 표시.
 * 주사위(식보 3개) · 룰렛(유럽식) · 슬롯 · 블랙잭 · 바카라 · 동전.
 * 판돈은 직접 입력(100 ~ 10,000,000동) · 통장 먼저 → 동전. 이긴 돈(순이익)엔 소득세.
 * 한 판 순이익 10만동 이상이면 채팅 공개 (비공개면 "익명의 손님") · 오늘의 큰손 순위.
 */
public final class Casino {
    private Casino() {}

    public static final int ALL = 0, DICE = 1, ROULETTE = 2, SLOTS = 3, BLACKJACK = 4, BACCARAT = 5, COIN = 6;
    public static final String[] NAMES = {"카지노", "주사위", "룰렛", "슬롯머신", "블랙잭", "바카라", "동전"};
    public static final long MIN_BET = 100, MAX_BET = 10_000_000, ANNOUNCE = 100_000;
    public static final int[] REDS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36};
    public static final String[] SYM = {"체리", "레몬", "종", "7", "◆"};
    private static final int[] SYM_W = {40, 30, 15, 10, 5}, SYM_X = {5, 8, 20, 50, 100};
    /** 식보 합계 맞히기 배당 (돌려받는 배수) */
    private static final int[] SUM_X = {0, 0, 0, 0, 61, 31, 18, 13, 9, 7, 7, 7, 7, 9, 13, 18, 31, 61};
    public static final String[] RANK = {"A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"};
    public static final String[] SUIT = {"♠", "♥", "♦", "♣"};

    private static final class Session {
        BlockPos pos = BlockPos.ZERO;
        int table;
        long busyUntil;
        // 블랙잭
        boolean bj;
        long bjBet;
        final List<Integer> me = new ArrayList<>(), dealer = new ArrayList<>();
        int[] last = new int[0];
        String line = "";
        int lastGame;
    }

    private record Pending(UUID who, long due, int game, long bet, long gross, String what, int[] data) {}

    private static final Map<UUID, Session> S = new HashMap<>();
    private static final List<Pending> PENDING = new ArrayList<>();

    private static Session ses(ServerPlayer p) {
        return S.computeIfAbsent(p.getUUID(), k -> new Session());
    }

    public static boolean isRed(int n) {
        for (int r : REDS) if (r == n) return true;
        return false;
    }

    // ───────── 열기 · 상태 ─────────
    public static void open(ServerPlayer p, BlockPos pos, int table) {
        Session s = ses(p);
        s.pos = pos.immutable();
        s.table = table;
        CasinoMenu.open(p, pos, table);
        sendState(p, s.bj ? 3 : 0);
    }

    private static long cash(ServerPlayer p) {
        return WildData.get(p.level().getServer()).balance(p.getUUID()) + Coins.totalValue(p);
    }

    private static boolean isPrivate(MinecraftServer s, UUID id) {
        return ContentData.get(s).player("casino", id).getBooleanOr("private", false);
    }

    private static void sendState(ServerPlayer p, int phase) {
        Session s = ses(p);
        int game = s.table == ALL ? s.lastGame : s.table;
        int[] data = s.bj ? bjData(s, 0, 0, false) : s.last;
        PacketDistributor.sendToPlayer(p, new CasinoNet.State(s.bj ? BLACKJACK : game, phase, cash(p), isPrivate(p.level().getServer(), p.getUUID()),
                s.line, rankLine(p.level().getServer()), data));
    }

    private static void msg(ServerPlayer p, String m, ChatFormatting c) {
        p.sendOverlayMessage(Component.literal(m).withStyle(c));
    }

    // ───────── 베팅 받기 ─────────
    public static void handle(ServerPlayer p, CasinoNet.Play pl) {
        if (!(p.containerMenu instanceof CasinoMenu cm)) return;
        Session s = ses(p);
        MinecraftServer server = p.level().getServer();
        if (pl.game() == 0) { // 설정: 공개/비공개
            CompoundTag t = ContentData.get(server).player("casino", p.getUUID());
            t.putBoolean("private", !t.getBooleanOr("private", false));
            ContentData.get(server).dirty();
            msg(p, t.getBooleanOr("private", false) ? "🔒 비공개: 큰 당첨도 '익명의 손님'으로 알려요" : "📢 공개: 큰 당첨을 내 이름으로 알려요", ChatFormatting.YELLOW);
            sendState(p, s.bj ? 3 : 0);
            return;
        }
        int game = pl.game();
        if (cm.table != ALL && cm.table != game) return;
        if (game < DICE || game > COIN) return;
        long now = server.getTickCount();
        if (now < s.busyUntil) {
            msg(p, "아직 결과가 나오는 중이에요", ChatFormatting.GRAY);
            return;
        }
        s.pos = cm.pos == null ? p.blockPosition() : cm.pos;
        s.lastGame = game;
        if (game == BLACKJACK) {
            blackjack(p, s, pl.bet(), pl.amount());
            return;
        }
        long bet = pl.amount();
        if (bet < MIN_BET || bet > MAX_BET) {
            msg(p, String.format("판돈은 %,d ~ %,d동", MIN_BET, MAX_BET), ChatFormatting.RED);
            return;
        }
        if (!Honor.pay(p, bet)) {
            msg(p, String.format("돈이 모자라요 (%,d동)", bet), ChatFormatting.RED);
            return;
        }
        RandomSource r = p.getRandom();
        int b = pl.bet(), q = pl.param();
        long gross = 0;
        String what;
        int[] data;
        int dur;
        switch (game) {
            case DICE -> {
                int d1 = 1 + r.nextInt(6), d2 = 1 + r.nextInt(6), d3 = 1 + r.nextInt(6), sum = d1 + d2 + d3;
                boolean triple = d1 == d2 && d2 == d3;
                int cnt = (d1 == q ? 1 : 0) + (d2 == q ? 1 : 0) + (d3 == q ? 1 : 0);
                gross = switch (b) {
                    case 0 -> !triple && sum <= 10 ? bet * 2 : 0;           // 소
                    case 1 -> !triple && sum >= 11 ? bet * 2 : 0;           // 대
                    case 2 -> !triple && sum % 2 == 1 ? bet * 2 : 0;        // 홀
                    case 3 -> !triple && sum % 2 == 0 ? bet * 2 : 0;        // 짝
                    case 4 -> q >= 4 && q <= 17 && sum == q ? bet * SUM_X[q] : 0;
                    case 5 -> cnt > 0 ? bet * (1 + cnt) : 0;                 // 숫자 하나 (나온 개수만큼)
                    case 6 -> triple ? bet * 31 : 0;                         // 아무 트리플
                    default -> triple && d1 == q ? bet * 181 : 0;            // 그 숫자 트리플
                };
                what = String.format("주사위 %d·%d·%d (합 %d)", d1, d2, d3, sum);
                data = new int[]{d1, d2, d3, r.nextInt(360)};
                dur = 70;
            }
            case ROULETTE -> {
                int n = r.nextInt(37);
                boolean red = isRed(n);
                gross = switch (b) {
                    case 0 -> n > 0 && red ? bet * 2 : 0;
                    case 1 -> n > 0 && !red ? bet * 2 : 0;
                    case 2 -> n > 0 && n % 2 == 1 ? bet * 2 : 0;
                    case 3 -> n > 0 && n % 2 == 0 ? bet * 2 : 0;
                    case 4 -> n >= 1 && n <= 18 ? bet * 2 : 0;
                    case 5 -> n >= 19 ? bet * 2 : 0;
                    case 6 -> n > 0 && (n - 1) / 12 == q ? bet * 3 : 0;      // 12구간
                    case 7 -> n > 0 && (n - 1) % 3 == q ? bet * 3 : 0;       // 세로줄
                    default -> n == q ? bet * 36 : 0;                         // 숫자 하나
                };
                what = String.format("룰렛 %d번(%s)", n, n == 0 ? "초록" : red ? "빨강" : "검정");
                data = new int[]{n, r.nextInt(360)};
                dur = 120;
            }
            case SLOTS -> {
                int a = spin(r), c = spin(r), d = spin(r);
                if (a == c && c == d) gross = bet * SYM_X[a];
                else if (a == c || c == d || a == d) gross = bet / 2;
                what = String.format("슬롯 %s·%s·%s", SYM[a], SYM[c], SYM[d]);
                data = new int[]{a, c, d};
                dur = 72;
            }
            case BACCARAT -> {
                List<Integer> pc = new ArrayList<>(), bc = new ArrayList<>();
                pc.add(card(r));
                bc.add(card(r));
                pc.add(card(r));
                bc.add(card(r));
                int pv = bacc(pc), bv = bacc(bc);
                if (pv < 8 && bv < 8) {
                    int third = -1;
                    if (pv <= 5) {
                        int c3 = card(r);
                        pc.add(c3);
                        third = bv(c3);
                    }
                    pv = bacc(pc);
                    boolean draw;
                    if (third < 0) draw = bv <= 5;
                    else draw = bv <= 2 || bv == 3 && third != 8 || bv == 4 && third >= 2 && third <= 7 || bv == 5 && third >= 4 && third <= 7
                            || bv == 6 && (third == 6 || third == 7);
                    if (draw) bc.add(card(r));
                    bv = bacc(bc);
                }
                int win = pv > bv ? 0 : bv > pv ? 1 : 2;
                gross = b == win ? (b == 0 ? bet * 2 : b == 1 ? bet * 195 / 100 : bet * 9) : (win == 2 && b != 2 ? bet : 0);
                what = String.format("바카라 플레이어 %d : 뱅커 %d (%s)", pv, bv, win == 0 ? "플레이어 승" : win == 1 ? "뱅커 승" : "타이");
                List<Integer> dl = new ArrayList<>();
                dl.add(pc.size());
                dl.addAll(pc);
                dl.add(bc.size());
                dl.addAll(bc);
                data = dl.stream().mapToInt(Integer::intValue).toArray();
                dur = 14 * (pc.size() + bc.size()) + 25;
            }
            default -> { // 동전
                int side = r.nextInt(2);
                gross = side == b ? bet * 195 / 100 : 0;
                what = "동전 " + (side == 0 ? "앞" : "뒤");
                data = new int[]{side};
                dur = 40;
            }
        }
        s.busyUntil = now + dur;
        s.last = data;
        s.line = "";
        anim(p, s.pos, game, data);
        PENDING.add(new Pending(p.getUUID(), now + dur, game, bet, gross, what, data));
        sendState(p, 1);
    }

    private static int spin(RandomSource r) {
        int roll = r.nextInt(100);
        for (int i = 0; i < SYM_W.length; i++) {
            roll -= SYM_W[i];
            if (roll < 0) return i;
        }
        return 0;
    }

    private static int card(RandomSource r) {
        return r.nextInt(52);
    }

    /** 바카라 점수: 10 · J · Q · K = 0 */
    private static int bv(int c) {
        int rk = c % 13 + 1;
        return rk >= 10 ? 0 : rk;
    }

    private static int bacc(List<Integer> cs) {
        int t = 0;
        for (int c : cs) t += bv(c);
        return t % 10;
    }

    /** 블랙잭 점수 (A 는 11 또는 1) */
    public static int bjTotal(List<Integer> cs) {
        int t = 0, aces = 0;
        for (int c : cs) {
            int rk = c % 13 + 1;
            if (rk == 1) {
                aces++;
                t += 11;
            } else t += Math.min(10, rk);
        }
        while (t > 21 && aces-- > 0) t -= 10;
        return t;
    }

    private static void anim(ServerPlayer p, BlockPos pos, int game, int[] data) {
        CasinoNet.Anim a = new CasinoNet.Anim(pos, game, data);
        for (ServerPlayer q : ((ServerLevel) p.level()).players())
            if (q.blockPosition().closerThan(pos, 48)) PacketDistributor.sendToPlayer(q, a);
    }

    // ───────── 블랙잭 (0 딜 · 1 히트 · 2 스탠드 · 3 더블) ─────────
    private static int[] bjData(Session s, int fromMe, int fromDealer, boolean reveal) {
        int[] d = new int[5 + s.me.size() + s.dealer.size()];
        int k = 0;
        d[k++] = fromMe;
        d[k++] = fromDealer;
        d[k++] = reveal ? 1 : 0;
        d[k++] = s.me.size();
        for (int c : s.me) d[k++] = c;
        d[k++] = s.dealer.size();
        for (int i = 0; i < s.dealer.size(); i++) d[k++] = (i == 1 && !reveal && s.bj) ? -1 : s.dealer.get(i);
        return d;
    }

    private static void blackjack(ServerPlayer p, Session s, int act, long amount) {
        MinecraftServer server = p.level().getServer();
        long now = server.getTickCount();
        RandomSource r = p.getRandom();
        if (act == 0) {
            if (s.bj) return;
            if (amount < MIN_BET || amount > MAX_BET) {
                msg(p, String.format("판돈은 %,d ~ %,d동", MIN_BET, MAX_BET), ChatFormatting.RED);
                return;
            }
            if (!Honor.pay(p, amount)) {
                msg(p, String.format("돈이 모자라요 (%,d동)", amount), ChatFormatting.RED);
                return;
            }
            s.bj = true;
            s.bjBet = amount;
            s.me.clear();
            s.dealer.clear();
            s.me.add(card(r));
            s.dealer.add(card(r));
            s.me.add(card(r));
            s.dealer.add(card(r));
            s.line = "";
            s.busyUntil = now + 36;
            if (bjTotal(s.me) == 21) {
                bjResolve(p, s, 36, 0, 0);
                return;
            }
            anim(p, s.pos, BLACKJACK, bjData(s, 0, 0, false));
            sendState(p, 3);
            return;
        }
        if (!s.bj) return;
        if (act == 3) {
            if (s.me.size() != 2) return;
            if (!Honor.pay(p, s.bjBet)) {
                msg(p, "더블할 돈이 모자라요", ChatFormatting.RED);
                return;
            }
            s.bjBet *= 2;
        }
        if (act == 1 || act == 3) {
            int from = s.me.size();
            s.me.add(card(r));
            s.busyUntil = now + 12;
            if (bjTotal(s.me) >= 21 || act == 3) {
                bjResolve(p, s, 12, from, 1);
                return;
            }
            anim(p, s.pos, BLACKJACK, bjData(s, from, s.dealer.size(), false));
            sendState(p, 3);
            return;
        }
        if (act == 2) bjResolve(p, s, 0, s.me.size(), 1);
    }

    /** 딜러 카드를 뒤집고 17 이상까지 뽑은 뒤 정산 · fromMe/fromDealerAnim = 이번에 새로 날아올 카드 번호부터 */
    private static void bjResolve(ServerPlayer p, Session s, int delay, int fromMe, int fromDealerAnim) {
        long now = p.level().getServer().getTickCount();
        RandomSource r = p.getRandom();
        int me = bjTotal(s.me);
        boolean meBj = me == 21 && s.me.size() == 2;
        int fromDealer = s.dealer.size();
        if (me <= 21 && !meBj) while (bjTotal(s.dealer) < 17) s.dealer.add(card(r));
        int dl = bjTotal(s.dealer);
        boolean dlBj = dl == 21 && s.dealer.size() == 2;
        long bet = s.bjBet, gross;
        String res;
        if (me > 21) {
            gross = 0;
            res = "버스트";
        } else if (meBj && !dlBj) {
            gross = bet * 5 / 2;
            res = "블랙잭!";
        } else if (dlBj && !meBj) {
            gross = 0;
            res = "딜러 블랙잭";
        } else if (dl > 21 || me > dl) {
            gross = bet * 2;
            res = dl > 21 ? "딜러 버스트" : "승리";
        } else if (me == dl) {
            gross = bet;
            res = "무승부";
        } else {
            gross = 0;
            res = "패배";
        }
        int[] data = bjData(s, fromMe, fromDealerAnim, true);
        // 뒤집기 + 딜러가 더 뽑은 카드만큼 시간
        int dur = delay + 16 + 12 * Math.max(0, s.dealer.size() - fromDealer);
        s.bj = false;
        s.last = data;
        s.busyUntil = now + dur;
        anim(p, s.pos, BLACKJACK, data);
        PENDING.add(new Pending(p.getUUID(), now + dur, BLACKJACK, bet, gross, String.format("블랙잭 %d : 딜러 %d (%s)", me, dl, res), data));
        sendState(p, 1);
    }

    // ───────── 정산 (모션이 멈춘 뒤) ─────────
    @SubscribeEvent
    public static void onTick(ServerTickEvent.Post e) {
        if (PENDING.isEmpty()) return;
        MinecraftServer server = e.getServer();
        long now = server.getTickCount();
        for (Iterator<Pending> it = PENDING.iterator(); it.hasNext(); ) {
            Pending pd = it.next();
            if (now < pd.due()) continue;
            it.remove();
            settle(server, pd);
        }
    }

    private static void settle(MinecraftServer server, Pending pd) {
        long gross = pd.gross();
        long profit = gross - pd.bet();
        if (profit > 0) gross = pd.bet() + Tax.collect(server, pd.who(), profit, false);
        WildData wd = WildData.get(server);
        if (gross > 0) {
            wd.addBalance(pd.who(), gross);
            wd.setDirty();
        }
        long net = gross - pd.bet();
        String name = wd.names.getOrDefault(pd.who(), "손님");
        rankAdd(server, pd.who(), name, net);
        ServerPlayer p = server.getPlayerList().getPlayer(pd.who());
        String line = pd.what() + " → " + (net > 0 ? String.format("적중! +%,d동 (세후)", net) : net == 0 ? "본전" : gross > 0
                ? String.format("일부 돌려받음 %,d동", net) : String.format("꽝 -%,d동", pd.bet()));
        if (p != null) {
            Session s = ses(p);
            s.line = line;
            s.last = pd.data();
            p.level().playSound(null, p.blockPosition(), net > 0 ? SoundEvents.PLAYER_LEVELUP : net == 0 ? SoundEvents.NOTE_BLOCK_PLING.value()
                    : SoundEvents.VILLAGER_NO, SoundSource.PLAYERS, 0.7F, net > 0 ? 1.3F : 1.0F);
            p.sendSystemMessage(Component.literal("🎰 " + line).withStyle(net > 0 ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            if (p.containerMenu instanceof CasinoMenu) sendState(p, 2);
        }
        if (net >= ANNOUNCE) {
            String who = isPrivate(server, pd.who()) ? "익명의 손님" : name + " 님";
            server.getPlayerList().broadcastSystemMessage(Component.literal(String.format("[카지노] %s이 %s에서 +%,d동!", who, pd.what(), net))
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD), false);
        }
    }

    // ───────── 시험 (/wildplus uitest casino | casinoui) ─────────
    public static void debug(ServerPlayer p, boolean ui) {
        net.minecraft.core.Direction d = p.getDirection(), right = d.getClockWise();
        BlockPos base = p.blockPosition().relative(d, 7);
        // 시험장: 앞쪽을 비우고 바닥 깔기 (지형에 가리지 않게)
        for (int f = 1; f <= 9; f++)
            for (int w = -9; w <= 9; w++)
                for (int h = -1; h <= 5; h++) {
                    BlockPos q = p.blockPosition().relative(d, f).relative(right, w).above(h);
                    p.level().setBlock(q, (h == -1 ? net.minecraft.world.level.block.Blocks.POLISHED_ANDESITE : net.minecraft.world.level.block.Blocks.AIR).defaultBlockState(), 3);
                }
        net.minecraft.world.level.block.Block[] bs = {com.snolred.wildplus.registry.ModBlocks24.DICE.get(), com.snolred.wildplus.registry.ModBlocks24.ROULETTE.get(),
                com.snolred.wildplus.registry.ModBlocks24.SLOTS.get(), com.snolred.wildplus.registry.ModBlocks24.BLACKJACK.get(), com.snolred.wildplus.registry.ModBlocks24.BACCARAT.get()};
        int[][] data = {{6, 3, 5, 30}, {17, 40}, {3, 3, 3}, {0, 0, 1, 2, 0, 37, 3, 12, 19, 4}, {2, 8, 20, 2, 4, 30}};
        int[] games = {DICE, ROULETTE, SLOTS, BLACKJACK, BACCARAT};
        for (int i = 0; i < bs.length; i++) {
            BlockPos at = base.relative(right, -7 + i * 3);
            for (BlockPos q : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 2, 1))) p.level().setBlock(q, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            p.level().setBlock(at, bs[i].defaultBlockState().setValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING, d.getOpposite()), 3);
            anim(p, at, games[i], data[i]);
            if (ui && games[i] == ROULETTE) open(p, at, ROULETTE);
        }
    }

    // ───────── 오늘의 큰손 ─────────
    private static long day(MinecraftServer s) {
        return s.overworld().getOverworldClockTime() / 24000L;
    }

    private static CompoundTag rank(MinecraftServer s) {
        CompoundTag t = ContentData.get(s).section("casino_rank");
        if (t.getLongOr("day", -1) != day(s)) {
            for (String k : new ArrayList<>(t.keySet())) t.remove(k);
            t.putLong("day", day(s));
        }
        return t;
    }

    private static void rankAdd(MinecraftServer s, UUID id, String name, long net) {
        CompoundTag t = rank(s);
        CompoundTag e = t.getCompoundOrEmpty(id.toString());
        e.putLong("net", e.getLongOr("net", 0) + net);
        e.putString("name", name);
        t.put(id.toString(), e);
        ContentData.get(s).dirty();
    }

    private static String rankLine(MinecraftServer s) {
        CompoundTag t = rank(s);
        List<String[]> rows = new ArrayList<>();
        for (String k : t.keySet()) {
            if (k.equals("day")) continue;
            CompoundTag e = t.getCompoundOrEmpty(k);
            long net = e.getLongOr("net", 0);
            if (net <= 0) continue;
            String nm = isPrivate(s, UUID.fromString(k)) ? "익명" : e.getStringOr("name", "?");
            rows.add(new String[]{nm, String.valueOf(net)});
        }
        rows.sort((a, b) -> Long.compare(Long.parseLong(b[1]), Long.parseLong(a[1])));
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(3, rows.size()); i++)
            sb.append(i > 0 ? " · " : "").append(i + 1).append("위 ").append(rows.get(i)[0]).append(' ').append(short_(Long.parseLong(rows.get(i)[1])));
        return sb.length() == 0 ? "오늘의 큰손: 아직 없음" : "오늘의 큰손: " + sb;
    }

    private static String short_(long v) {
        return v >= 1_000_000 ? String.format("+%.1fM", v / 1e6) : v >= 1000 ? String.format("+%.0fK", v / 1e3) : "+" + v;
    }

    @SubscribeEvent
    public static void onCommands(RegisterCommandsEvent e) {
        e.getDispatcher().register(net.minecraft.commands.Commands.literal("casino")
                .then(net.minecraft.commands.Commands.literal("공개").executes(c -> setPrivate(c.getSource(), false)))
                .then(net.minecraft.commands.Commands.literal("비공개").executes(c -> setPrivate(c.getSource(), true)))
                .then(net.minecraft.commands.Commands.literal("순위").executes(c -> {
                    c.getSource().sendSystemMessage(Component.literal("🎰 " + rankLine(c.getSource().getServer())).withStyle(ChatFormatting.GOLD));
                    return 1;
                })));
    }

    private static int setPrivate(net.minecraft.commands.CommandSourceStack src, boolean v) {
        if (!(src.getEntity() instanceof ServerPlayer p)) return 0;
        ContentData.get(src.getServer()).player("casino", p.getUUID()).putBoolean("private", v);
        ContentData.get(src.getServer()).dirty();
        p.sendSystemMessage(Component.literal(v ? "🔒 카지노 비공개: 큰 당첨도 '익명의 손님'으로 알려요" : "📢 카지노 공개: 큰 당첨을 내 이름으로 알려요").withStyle(ChatFormatting.YELLOW));
        return 1;
    }
}
