"""5.4 카지노 개편 도안: 진짜 같은 도박 블록 4종 + 결과와 똑같이 움직이는 모션 + 베팅 창 · 당첨 공개.
블록: 주사위 돔(식보, 주사위 3개) · 룰렛 휠(유럽식 0~36) · 슬롯머신(릴 3개 + 레버) · 블랙잭 테이블(카드 딜링).
모션: 서버가 결과를 먼저 정하고 → 근처 사람 모두에게 결과를 보냄 → 블록이 3~4초 굴러가다 그 결과에서 멈춤."""
import math
import sys

from PIL import Image, ImageDraw, ImageFont

from cosmetic_design import Box, mix, render, sheet, solid as S

R = math.radians
WOOD = (110, 66, 36); WOOD2 = (84, 48, 26); WOOD3 = (140, 88, 48)
FELT = (24, 110, 60); FELT2 = (18, 88, 48); GOLD = (232, 186, 70); GOLD2 = (180, 136, 40)
RED = (200, 30, 40); BLK = (26, 26, 30); WHITE = (244, 242, 236); IVORY = (236, 230, 214)
GLASS = (190, 230, 250); CHROME = (200, 206, 214); CHROME2 = (140, 148, 160)
F = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"


class M:
    def __init__(self):
        self.b = []

    def a(self, x, y, z, w, h, d, p, rot=None, res=1):
        bx = Box(x, y, z, w, h, d, p if callable(p) else S(p), rot=rot)
        bx.res = res
        self.b.append(bx)
        return bx


# ───────── 주사위 ─────────
PIPS = {1: [(1, 1)], 2: [(0, 0), (2, 2)], 3: [(0, 0), (1, 1), (2, 2)], 4: [(0, 0), (2, 0), (0, 2), (2, 2)],
        5: [(0, 0), (2, 0), (1, 1), (0, 2), (2, 2)], 6: [(0, 0), (2, 0), (0, 1), (2, 1), (0, 2), (2, 2)]}


def die_paint(top):
    """윗면 = 결과 숫자, 마주 보는 면 합 7"""
    side = {1: (2, 3), 2: (1, 3), 3: (1, 2), 4: (1, 5), 5: (1, 4), 6: (2, 4)}[top]
    faces = {"top": top, "bottom": 7 - top, "front": side[0], "back": 7 - side[0], "right": side[1], "left": 7 - side[1]}

    def f(face, u, v, W, H):
        n = faces[face]
        cell = W // 3
        cu, cv = u // cell, v // cell
        inner = (u % cell) in range(1, cell - 1) and (v % cell) in range(1, cell - 1) if cell >= 3 else (u % cell == cell // 2 and v % cell == cell // 2)
        if (cu, cv) in PIPS[n] and inner:
            return RED if n == 1 else BLK
        return WHITE if (u + v) % 7 else IVORY
    return f


def dice_table(tops=(6, 3, 5), rolling=0.0, knob=True):
    m = M()
    m.a(-6, 0, -6, 12, 2, 12, WOOD2)                     # 받침
    m.a(-4, 2, -4, 8, 8, 8, lambda f, u, v, W, H: WOOD3 if v % 3 == 0 else WOOD)
    m.a(-7, 10, -7, 14, 2, 14, lambda f, u, v, W, H: GOLD if f != "top" else WOOD3)
    m.a(-6, 12, -6, 12, 0.6, 12, lambda f, u, v, W, H: FELT if (u + v) % 5 else FELT2)
    # 유리 돔 (모서리만 보임)
    def glass(face, u, v, W, H):
        edge = u in (0, W - 1) or v in (0, W - 1 if face == "top" else H - 1)
        return GLASS if edge else None
    m.a(-5, 12.6, -5, 10, 8, 10, glass)
    if knob:
        m.a(-1, 20.6, -1, 2, 1, 2, GOLD)
    # 주사위 3개 (3칸, 9×9 해상도)
    spots = [(-4.0, -3.5), (1.0, -3.2), (-1.5, 1.2)]
    for i, (x, z) in enumerate(spots):
        y = 12.6 + (abs(math.sin(rolling * 3 + i)) * 4 if rolling else 0)
        rot = ("y", R(25 * i + rolling * 200), (x + 1.5, y + 1.5, z + 1.5)) if not rolling else ("x", R(rolling * 300 + i * 50), (x + 1.5, y + 1.5, z + 1.5))
        m.a(x, y, z, 3, 3, 3, die_paint(tops[i]), rot=rot, res=3)
    return m.b


# ───────── 룰렛 ─────────
WHEEL = [0, 32, 15, 19, 4, 21, 2, 25, 17, 34, 6, 27, 13, 36, 11, 30, 8, 23, 10, 5, 24, 16, 33, 1, 20, 14, 31, 9, 22, 18, 29, 7, 28, 12, 35, 3, 26]
REDS = {1, 3, 5, 7, 9, 12, 14, 16, 18, 19, 21, 23, 25, 27, 30, 32, 34, 36}


def pocket_color(n):
    return (20, 140, 70) if n == 0 else RED if n in REDS else BLK


def wheel_top(spin=0.0, ball=None):
    """윗면 극좌표 그림: 바깥 나무 테 · 번호 칸 37개 · 안쪽 원뿔 · 가운데 손잡이. ball = (각도, 반지름비율)"""
    def f(face, u, v, W, H):
        if face != "top":
            return WOOD2 if v % 2 else WOOD
        cx, cy = (W - 1) / 2, (H - 1) / 2
        dx, dy = u - cx, v - cy
        r = math.hypot(dx, dy) / (W / 2)
        a = (math.degrees(math.atan2(dy, dx)) + 360 - spin) % 360
        if ball:
            ba, br = ball
            bx, by = cx + math.cos(R(ba)) * br * W / 2, cy + math.sin(R(ba)) * br * W / 2
            if math.hypot(u - bx, v - by) < 2.4:
                return WHITE
        if r > 1.0:
            return None
        if r > 0.86:
            return WOOD3 if int(a / 6) % 2 else WOOD
        if r > 0.62:
            idx = int(a / (360 / 37)) % 37
            if r > 0.80:
                return GOLD if (a % (360 / 37)) < 1.2 else pocket_color(WHEEL[idx])
            return pocket_color(WHEEL[idx]) if (a % (360 / 37)) > 1.0 else CHROME
        if r > 0.18:
            return mix(WOOD3, GOLD2, (0.62 - r) / 0.44) if int(a / 45) % 2 else mix(WOOD, GOLD2, (0.62 - r) / 0.44)
        return GOLD if r > 0.08 else CHROME
    return f


def ball_at(n, spin):
    """번호 n 칸의 가운데 각도 (돌림판 회전 포함)"""
    idx = WHEEL.index(n)
    return (idx + 0.5) * (360 / 37) + spin


def roulette(spin=20.0, ball=None, chips=True):
    m = M()
    # 왼쪽 칸: 돌림판
    m.a(-15, 0, -7, 14, 9, 14, lambda f, u, v, W, H: WOOD3 if v in (0, H - 1) else WOOD2)
    m.a(-16, 9, -8, 16, 2, 16, WOOD)
    m.a(-15, 11, -7, 14, 1.2, 14, wheel_top(spin, ball), res=4)
    m.a(-8.6, 12.2, -0.6, 1.2, 2.4, 1.2, GOLD)            # 가운데 손잡이
    m.a(-10.6, 13.6, -0.6, 5.2, 0.8, 1.2, GOLD)
    # 오른쪽 칸: 베팅판 (녹색 천 · 번호 3×12)
    m.a(0, 0, -7, 15, 9, 14, lambda f, u, v, W, H: WOOD3 if v in (0, H - 1) else WOOD2)
    m.a(-0.5, 9, -8, 16.5, 2, 16, WOOD)

    def board(face, u, v, W, H):
        if face != "top":
            return FELT2
        if u < 2 or v < 2 or u >= W - 2 or v >= H - 2:
            return FELT
        cw, ch = (W - 4) / 13, (H - 4) / 4
        col, row = int((u - 2) / cw), int((v - 2) / ch)
        if (u - 2) % cw < 0.7 or (v - 2) % ch < 0.7:
            return WHITE
        if col == 0:
            return (20, 140, 70) if row < 3 else FELT
        if row == 3:
            return FELT2 if col % 2 else FELT
        n = (col - 1) * 3 + (2 - row) + 1
        return RED if n in REDS else BLK
    m.a(0.5, 11, -7, 14, 0.6, 14, board, res=4)
    if chips:
        for (x, z, c, k) in ((3, -2, RED, 3), (8, 2, (40, 90, 210), 5), (11, -4, GOLD, 2)):
            for i in range(k):
                m.a(x, 11.6 + i * 0.5, z, 1.6, 0.5, 1.6, c if i % 2 else WHITE)
    return m.b


# ───────── 슬롯머신 ─────────
SYM = ["체리", "레몬", "종", "7", "◆"]


def sym_pixel(s, u, v):
    """8×8 칸 그림"""
    x, y = u - 3.5, v - 3.5
    if s == 0:      # 체리 두 알 + 꼭지
        if (x + 1.5) ** 2 + (y - 1.5) ** 2 < 3 or (x - 1.8) ** 2 + (y - 1.2) ** 2 < 3:
            return RED
        if abs(x - y * 0.6) < 0.6 and y < 0:
            return (40, 140, 40)
    elif s == 1:    # 레몬
        if (x / 3.4) ** 2 + (y / 2.4) ** 2 < 1:
            return (250, 220, 40)
    elif s == 2:    # 종
        if y > 2.5 and abs(x) < 3.5 or (-3 < y <= 2.5 and abs(x) < 1.2 + (y + 3) * 0.4):
            return GOLD
        if y > 3.2 and abs(x) < 0.8:
            return GOLD2
    elif s == 3:    # 7
        if y < -2 and abs(x) < 3:
            return RED
        if -2 <= y and abs(x - (1.6 - (y + 2) * 0.45)) < 1.0:
            return RED
    else:           # 다이아
        if abs(x) + abs(y) < 3.6:
            return (90, 220, 240) if x + y < 0 else (40, 160, 210)
    return None


def slot_screen(reels, blur=(False, False, False)):
    """앞면 그림: 릴 3개 (가운데 줄이 결과) · 위아래는 다음/이전 그림 · 돌고 있으면 세로 줄무늬"""
    def f(face, u, v, W, H):
        if face != "front":
            return CHROME2
        reel = min(2, u // 16)
        lu = u % 16
        if lu < 2 or lu > 13:
            return CHROME if lu in (0, 15) else (40, 40, 48)
        if blur[reel]:
            return (230, 230, 236) if (v + reel * 5) % 6 < 3 else (200, 196, 210)
        row = v // 11
        s = (reels[reel] + row - 1) % 5
        c = sym_pixel(s, int((lu - 2) * 8 / 12), int((v % 11) * 8 / 11))
        base = (250, 248, 240) if row == 1 else (214, 212, 204)
        return c if c else base
    return f


def slot_machine(reels=(3, 3, 3), blur=(False, False, False), lever=0.0, lights=False):
    m = M()
    body = lambda f, u, v, W, H: (170, 20, 30) if (u + v) % 9 else (140, 14, 22)
    m.a(-7, 0, -6, 14, 10, 12, body)                       # 아래 몸통
    m.a(-6, 10, -6, 12, 2, 12, (40, 40, 48))                # 동전 받침
    m.a(-4, 10.4, 5.2, 8, 1.4, 1.2, GOLD)
    m.a(-7, 12, -6, 14, 14, 12, body)                       # 위 몸통
    m.a(-6, 15, 5.4, 12, 8, 0.8, slot_screen(reels, blur), res=4)
    m.a(-7, 26, -6, 14, 4, 12, lambda f, u, v, W, H: (255, 236, 120) if lights and (u + v) % 2 else GOLD if f == "front" and (u + v) % 3 else GOLD2)
    def sign(face, u, v, W, H):   # 위 간판 글씨 줄
        if face != "front":
            return (60, 20, 90)
        return (255, 240, 120) if lights and (u // 2 + v) % 3 == 0 else (120, 40, 170) if v % 3 else (200, 90, 240)
    m.a(-6, 30, -4, 12, 3, 9, sign, res=2)
    # 레버 (오른쪽, 당기면 앞으로 기울어짐)
    piv = (7.6, 18, 0)
    m.a(7, 16, -1, 1.6, 4, 2, CHROME2)
    m.a(7.5, 18, -0.5, 1, 9, 1, CHROME, rot=("x", R(-lever * 80), piv))
    m.a(7.0, 26.5, -1.0, 2, 2, 2, RED, rot=("x", R(-lever * 80), piv))
    # 버튼
    for i, c in enumerate((RED, (40, 200, 90), (250, 200, 40))):
        m.a(-5 + i * 4, 12, 5.6, 2, 0.8, 0.8, c)
    return m.b


# ───────── 블랙잭 ─────────
def card(rank, suit, face_up=True):
    red = suit in "♥♦"

    def f(face, u, v, W, H):
        if face != "top":
            return WHITE
        if not face_up:
            return (30, 60, 150) if (u + v) % 2 else (200, 40, 50)
        if u in (0, W - 1) or v in (0, H - 1):
            return (200, 200, 200)
        if (u, v) in ((1, 1), (2, 1), (1, 2), (W - 2, H - 2), (W - 3, H - 2), (W - 2, H - 3)):
            return RED if red else BLK
        if abs(u - W / 2 + 0.5) < 1.2 and abs(v - H / 2 + 0.5) < 1.6:
            return RED if red else BLK
        return WHITE
    return f


def blackjack(dealer=(("K", "♠", True), ("?", "♥", False)), me=(("A", "♦", True), ("Q", "♣", True)), shoe=True):
    m = M()
    m.a(-15, 0, -6, 30, 9, 12, lambda f, u, v, W, H: WOOD3 if v in (0, H - 1) else WOOD2)
    m.a(-16, 9, -7, 32, 2, 14, WOOD)

    def felt(face, u, v, W, H):
        if face != "top":
            return FELT2
        cx = (W - 1) / 2
        r = math.hypot((u - cx) / (W / 2), (v - 0) / (H * 0.95))
        if 0.82 < r < 0.86:
            return GOLD          # 반원 금줄
        if 0.6 < r < 0.62:
            return (220, 220, 200)
        return FELT if (u + v) % 6 else FELT2
    m.a(-15, 11, -6, 30, 0.6, 12, felt, res=2)
    # 딜러 카드 (뒤쪽), 내 카드 (앞쪽) — 카드 크기 3×4
    for i, (rk, su, up) in enumerate(dealer):
        m.a(-4 + i * 3.6, 11.6, -4.5, 3, 0.2, 4, card(rk, su, up), res=2)
    for i, (rk, su, up) in enumerate(me):
        m.a(-2.5 + i * 3.6, 11.6, 1.0, 3, 0.2, 4, card(rk, su, up), res=2, rot=("y", R(-6 + i * 8), (-1 + i * 3.6, 11.7, 3)))
    if shoe:   # 카드 상자
        m.a(9, 11.6, -5, 4, 3, 5, lambda f, u, v, W, H: (60, 20, 20) if f != "front" else (30, 60, 150))
        m.a(9.4, 14.6, -4.6, 3.2, 0.4, 4.2, WHITE)
    for (x, z, c, k) in ((-11, 2, RED, 4), (-8, 3, (40, 90, 210), 2), (6, 3, GOLD, 3)):
        for i in range(k):
            m.a(x, 11.6 + i * 0.5, z, 1.6, 0.5, 1.6, c if i % 2 else WHITE)
    return m.b


def shift(boxes, dx):
    for b in boxes:
        b.x0 += dx
        if b.rot:
            ax, ang, p = b.rot
            b.rot = (ax, ang, (p[0] + dx, p[1], p[2]))
    return boxes


# ───────── 게임용: 움직이지 않는 부분만 (움직이는 주사위 · 돌림판 · 구슬 · 릴 · 레버 · 카드는 렌더러가 그림) ─────────
def dice_static():
    return [b for b in dice_table() if not getattr(b, "res", 1) == 3]


def roulette_static():
    m = M()
    m.a(-15, 0, -7, 14, 9, 14, lambda f, u, v, W, H: WOOD3 if v in (0, H - 1) else WOOD2)
    m.a(-16, 9, -8, 16, 2, 16, WOOD)
    m.a(-15, 11, -7, 14, 0.4, 14, (30, 22, 16))                   # 돌림판이 앉는 바닥
    for x0, z0, w, d in ((-16, -8, 16, 1), (-16, 7, 16, 1), (-16, -8, 1, 16), (-1, -8, 1, 16)):
        m.a(x0, 11, z0, w, 1.6, d, WOOD3)                          # 테두리
    rest = roulette(chips=True)
    return m.b + [b for b in rest if b.x0 >= -0.6]


def slot_static():
    m = M()
    body = lambda f, u, v, W, H: (170, 20, 30) if (u + v) % 9 else (140, 14, 22)
    m.a(-7, 0, -6, 14, 10, 12, body)
    m.a(-6, 10, -6, 12, 2, 12, (40, 40, 48))
    m.a(-4, 10.4, 5.2, 8, 1.4, 1.2, GOLD)
    m.a(-7, 12, -6, 14, 14, 12, body)
    m.a(-6, 15, 5.4, 12, 8, 0.6, lambda f, u, v, W, H: (16, 16, 20) if f == "front" and (u % 4) else (60, 60, 70))   # 릴 창 (그림은 렌더러)
    m.a(-6.6, 14.4, 5.6, 13.2, 0.6, 0.8, GOLD)
    m.a(-6.6, 23, 5.6, 13.2, 0.6, 0.8, GOLD)
    m.a(-7, 26, -6, 14, 4, 12, lambda f, u, v, W, H: GOLD if f == "front" and (u + v) % 3 else GOLD2)
    def sign(face, u, v, W, H):
        if face != "front":
            return (60, 20, 90)
        return (255, 240, 120) if (u // 2 + v) % 5 == 0 else (120, 40, 170) if v % 3 else (200, 90, 240)
    m.a(-6, 30, -4, 12, 2, 9, sign)
    m.a(7, 16, -1, 0.01, 4, 2, CHROME2)          # 레버 받침 (얇게 → 좌우 대칭 유지)
    for i, c in enumerate((RED, (40, 200, 90), (250, 200, 40))):
        m.a(-5 + i * 4, 12, 5.6, 2, 0.8, 0.8, c)
    return m.b


def blackjack_static():
    return [b for b in blackjack(dealer=(), me=())]


def baccarat_static():
    m = M()
    m.a(-15, 0, -6, 30, 9, 12, lambda f, u, v, W, H: WOOD3 if v in (0, H - 1) else WOOD2)
    m.a(-16, 9, -7, 32, 2, 14, WOOD)

    def felt(face, u, v, W, H):
        if face != "top":
            return (16, 60, 110)
        cx = (W - 1) / 2
        if abs(u - cx) < 1 and 4 < v < H - 4:
            return GOLD
        if 3 <= v <= H - 4 and (abs(u - cx * 0.45) < W * 0.17 or abs(u - cx * 1.55) < W * 0.17):
            edge = abs(abs(u - cx * 0.45) - W * 0.17) < 1 if u < cx else abs(abs(u - cx * 1.55) - W * 0.17) < 1
            if edge or v in (3, H - 4):
                return (40, 120, 230) if u < cx else (220, 50, 50)
        if v >= H - 3 and abs(u - cx) < W * 0.12:
            return (40, 170, 90)
        return (22, 78, 140) if (u + v) % 6 else (18, 66, 120)
    m.a(-15, 11, -6, 30, 0.6, 12, felt)
    m.a(9, 11.6, -5, 4, 3, 5, lambda f, u, v, W, H: (60, 20, 20) if f != "front" else (30, 60, 150))
    m.a(9.4, 14.6, -4.6, 3.2, 0.4, 4.2, WHITE)
    for (x, z, c, k) in ((-12, 3, (40, 90, 210), 3), (12, 3, RED, 3)):
        for i in range(k):
            m.a(x, 11.6 + i * 0.5, z, 1.6, 0.5, 1.6, c if i % 2 else WHITE)
    m.a(-16, 0, -7, 0.01, 0.01, 0.01, WOOD)     # 좌우 대칭 (shoe 쪽) 맞춤
    return m.b


# ───────── 베팅 창 · 당첨 공개 (그림) ─────────
def ui_mock(path):
    W, H = 1180, 620
    im = Image.new("RGBA", (W, H), (70, 90, 70, 255))
    d = ImageDraw.Draw(im)
    f1, f2, f3 = ImageFont.truetype(F, 26), ImageFont.truetype(F, 17), ImageFont.truetype(F, 14)
    d.text((20, 14), "5.4 카지노 · 베팅 창 (화면 아래) + 당첨 공개", font=f1, fill=(255, 214, 110))
    # 화면 위쪽: 실제 블록이 보이는 자리
    d.rectangle((20, 60, W - 20, 330), fill=(36, 52, 46))
    d.text((W // 2, 195), "← 이 자리에 진짜 룰렛 블록이 보이고, 구슬이 돌다가 17번에 들어감 →", font=f2, fill=(200, 230, 210), anchor="mm")
    # 베팅 창
    d.rounded_rectangle((90, 340, W - 90, 590), 14, fill=(250, 246, 236), outline=(190, 150, 60), width=3)
    tabs = ["주사위", "룰렛", "슬롯", "블랙잭", "동전"]
    for i, t in enumerate(tabs):
        x = 110 + i * 120
        d.rounded_rectangle((x, 352, x + 110, 384), 8, fill=(200, 40, 50) if i == 1 else (230, 222, 205))
        d.text((x + 55, 368), t, font=f2, fill=(255, 255, 255) if i == 1 else (80, 70, 60), anchor="mm")
    d.text((110, 398), "베팅", font=f2, fill=(80, 70, 60))
    bets = [("빨강", (200, 40, 50), "2배"), ("검정", (30, 30, 34), "2배"), ("홀", (90, 90, 100), "2배"), ("짝", (90, 90, 100), "2배"),
            ("1~18", (40, 120, 80), "2배"), ("19~36", (40, 120, 80), "2배"), ("1st 12", (60, 90, 160), "3배"), ("숫자 하나", (180, 140, 30), "36배")]
    for i, (t, c, o) in enumerate(bets):
        x, y = 110 + (i % 4) * 150, 424 + (i // 4) * 50
        d.rounded_rectangle((x, y, x + 140, y + 42), 8, fill=c)
        d.text((x + 70, y + 14), t, font=f2, fill=(255, 255, 255), anchor="mm")
        d.text((x + 70, y + 32), o, font=f3, fill=(255, 236, 170), anchor="mm")
    d.text((740, 398), "판돈", font=f2, fill=(80, 70, 60))
    for i, c in enumerate(["1천", "1만", "10만", "100만"]):
        x = 740 + i * 82
        d.ellipse((x, 420, x + 64, 484), fill=[(220, 220, 220), (200, 40, 50), (40, 90, 210), (30, 30, 30)][i], outline=(255, 255, 255), width=4)
        d.text((x + 32, 452), c, font=f3, fill=(255, 255, 255) if i else (40, 40, 40), anchor="mm")
    d.text((740, 500), "건 돈 120,000동 · 남은 돈 3,481,000동", font=f2, fill=(60, 50, 40))
    d.rounded_rectangle((740, 530, 1000, 574), 10, fill=(30, 140, 70))
    d.text((870, 552), "돌리기", font=f1, fill=(255, 255, 255), anchor="mm")
    d.rounded_rectangle((1010, 530, 1080, 574), 10, fill=(230, 222, 205))
    d.text((1045, 545), "공개", font=f3, fill=(40, 120, 70), anchor="mm")
    d.text((1045, 562), "비공개", font=f3, fill=(150, 140, 130), anchor="mm")
    im.save(path)


def chat_mock(path):
    W, H = 1180, 300
    im = Image.new("RGBA", (W, H), (28, 30, 40, 255))
    d = ImageDraw.Draw(im)
    f1, f2 = ImageFont.truetype(F, 24), ImageFont.truetype(F, 18)
    d.text((20, 14), "당첨 공개 (채팅) · 비공개면 이름 대신 '익명의 손님'", font=f1, fill=(255, 214, 110))
    lines = [((255, 200, 60), "[카지노] 스놀레드 님이 룰렛 17번(빨강)에 적중! +4,200,000동"),
             ((255, 200, 60), "[카지노] 익명의 손님이 슬롯머신 7·7·7 잭팟! +5,000,000동   (비공개 켠 사람)"),
             ((160, 220, 255), "[카지노] 오늘의 큰손: 1위 스놀레드 +8.2M · 2위 jmc_0924 +1.1M · 3위 익명 +0.6M"),
             ((180, 186, 200), "· 공개 기준: 한 판 순이익 10만동 이상 (작은 당첨은 알림 없음) · /casino 공개|비공개 로도 바꿈"),
             ((180, 186, 200), "· 진 돈은 알리지 않음 · 비공개면 오늘의 큰손 순위에도 '익명'으로")]
    for i, (c, t) in enumerate(lines):
        d.rounded_rectangle((20, 64 + i * 44, W - 20, 100 + i * 44), 6, fill=(0, 0, 0, 160))
        d.text((32, 82 + i * 44), t, font=f2, fill=c, anchor="lm")
    im.save(path)


if __name__ == "__main__":
    out = sys.argv[1] if len(sys.argv) > 1 else "."
    BG = (34, 38, 50)
    V = lambda b, **k: render(b, size=(360, 420), bg=BG, **k)
    sheet("5.4 카지노 · 진짜 같은 도박 블록 4종", [
        ("주사위 돔 (식보 · 주사위 3개)", V(dice_table(), yaw=-30, pitch=30, scale=13)),
        ("룰렛 휠 + 베팅판 (2칸)", V(roulette(), yaw=-24, pitch=42, scale=9)),
        ("슬롯머신 (1×2칸 · 레버)", V(slot_machine((3, 1, 4)), yaw=-28, pitch=10, scale=9)),
        ("블랙잭 테이블 (2칸)", V(blackjack(), yaw=-18, pitch=44, scale=9))], f"{out}/casino_blocks.png",
        note="모두 실제 블록 모델 크기 그대로 (16 = 1칸) · 결과는 서버가 정하고 근처 사람 모두에게 같은 장면으로 보임")
    sp = 0
    sheet("5.4 카지노 · 결과와 똑같이 멈추는 모션 (예: 주사위 6·3·5 / 룰렛 17 / 슬롯 7·7·7)", [
        ("주사위: 돔이 흔들리며 구름", V(dice_table((2, 4, 1), rolling=0.7), yaw=-30, pitch=30, scale=13)),
        ("주사위: 6 · 3 · 5 로 멈춤 (위에서)", V(dice_table((6, 3, 5), knob=False), yaw=0, pitch=88, scale=24)),
        ("룰렛: 판은 돌고 구슬은 바깥을 돎", V(roulette(spin=80, ball=(200, 0.93), chips=False), yaw=-24, pitch=60, scale=9)),
        ("룰렛: 구슬이 17번(빨강) 칸에 쏙 (위에서)", render(shift(roulette(spin=140, ball=(ball_at(17, 140), 0.71), chips=False), 8), yaw=0, pitch=82, scale=21, size=(360, 420), bg=BG)),
        ("슬롯: 레버 당김 · 릴 3개 회전", V(slot_machine((0, 0, 0), (True, True, True), lever=1.0), yaw=-12, pitch=4, scale=13)),
        ("슬롯: 왼쪽부터 하나씩 멈춤", V(slot_machine((3, 3, 0), (False, False, True), lever=0.3), yaw=-12, pitch=4, scale=13)),
        ("슬롯: 7·7·7 잭팟 + 불빛", V(slot_machine((3, 3, 3), lights=True), yaw=-12, pitch=4, scale=13)),
        ("블랙잭: 카드가 한 장씩 날아와 뒤집힘", V(blackjack(dealer=(("K", "♠", True), ("7", "♥", True)), me=(("A", "♦", True), ("Q", "♣", True))), yaw=-18, pitch=50, scale=9)),
    ], f"{out}/casino_motion.png", note="베팅 창에 결과 숫자가 먼저 뜨지 않음 · 블록이 멈추는 순간 결과 · 돈 지급 (근처 구경꾼도 같은 장면)")
    ui_mock(f"{out}/casino_ui.png")
    chat_mock(f"{out}/casino_chat.png")
    print("ok")
