"""5.4 카지노 개편 (data_v54): 도박 블록 5종 모델 · 움직이는 부분 아이템(주사위 · 돌림판 · 구슬 · 레버 · 슬롯 그림 · 카드 53장) · 이름 · 조합법.
도안: casino_design_v54.py (움직이지 않는 부분 = *_static)."""
import json
import math

from PIL import Image, ImageDraw, ImageFont

import casino_design_v54 as C
import kitchen_models
from data_v2 import ASSETS, DATA, MC, i, merge_tag, self_loot, shaped, write
from data_v18 import simple

BLOCKS = {  # 이름: (도안, lat0, lat1, dep0, dep1, 높이, 한국어, 영어, 설명)
    "casino_dice": (C.dice_static, 0, 0, 0, 0, 1, "주사위 돔", "Sic Bo Dome", "식보: 주사위 3개 · 대/소 · 홀/짝 · 합계 · 숫자 · 트리플\n돔 안에서 주사위가 실제로 굴러 결과에서 멈춤"),
    "casino_roulette": (C.roulette_static, 0, 1, 0, 0, 1, "룰렛 테이블", "Roulette Table", "유럽식 0~36 · 색 · 홀짝 · 구간 · 12구간 · 숫자 하나 36배\n돌림판이 돌고 구슬이 나온 번호 칸에 들어감"),
    "casino_slots": (C.slot_static, 0, 0, 0, 0, 2, "슬롯머신", "Slot Machine", "레버를 당기면 릴 3개가 돌다가 하나씩 멈춤\n같은 그림 3개: 체리 5 · 레몬 8 · 종 20 · 7 50 · 다이아 100배"),
    "casino_blackjack": (C.blackjack_static, 0, 1, 0, 0, 1, "블랙잭 테이블", "Blackjack Table", "21에 가깝게 · 히트 · 스탠드 · 더블\n카드가 테이블 위로 한 장씩 날아와 뒤집힘"),
    "casino_baccarat": (C.baccarat_static, 0, 1, 0, 0, 1, "바카라 테이블", "Baccarat Table", "플레이어 2배 · 뱅커 1.95배 · 타이 9배\n카드 규칙대로 3번째 카드까지 테이블에 딜링"),
}
RANKS = ["A", "2", "3", "4", "5", "6", "7", "8", "9", "10", "J", "Q", "K"]
SUITS = ["♠", "♥", "♦", "♣"]
F = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
FS = "/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf"


def font(path, size):
    try:
        return ImageFont.truetype(path, size)
    except OSError:
        return ImageFont.truetype(F, size)


def tex(name, img):
    img.save(ASSETS / f"textures/item/{name}.png")


def item_model(name, model):
    write(ASSETS / f"models/item/{name}.json", model)
    write(ASSETS / f"items/{name}.json", {"model": {"type": "minecraft:model", "model": f"wildplus:item/{name}"}})


FIXED = {"fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [1, 1, 1]},
         "gui": {"rotation": [30, 45, 0], "translation": [0, 0, 0], "scale": [0.6, 0.6, 0.6]}}


def die_faces():
    for n in range(1, 7):
        im = Image.new("RGBA", (16, 16), (246, 244, 238, 255))
        d = ImageDraw.Draw(im)
        d.rectangle((0, 0, 15, 15), outline=(214, 210, 200, 255))
        col = (200, 30, 40, 255) if n == 1 else (24, 24, 28, 255)
        for (cu, cv) in C.PIPS[n]:
            x, y = 3 + cu * 4, 3 + cv * 4
            d.rectangle((x, y, x + 2, y + 2), fill=col)
        tex(f"casino_die_{n}", im)
    # 위 1 · 아래 6 · 북 2 · 남 5 · 동 3 · 서 4 (렌더러가 나온 숫자가 위로 오게 돌림)
    faces = {"up": 1, "down": 6, "north": 2, "south": 5, "east": 3, "west": 4}
    item_model("casino_die", {"textures": {"particle": "wildplus:item/casino_die_1", **{f: f"wildplus:item/casino_die_{n}" for f, n in faces.items()}},
                              "elements": [{"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"uv": [0, 0, 16, 16], "texture": f"#{f}"} for f in faces}}],
                              "display": FIXED})


def wheel():
    S = 128
    im = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    px = im.load()
    paint = C.wheel_top(0.0, None)
    for u in range(S):
        for v in range(S):
            c = paint("top", u, v, S, S)
            if c is not None:
                px[u, v] = tuple(int(t) for t in c[:3]) + (255,)
    tex("casino_wheel", im)
    side = Image.new("RGBA", (16, 16), C.WOOD3 + (255,))
    tex("casino_wheel_side", side)
    item_model("casino_wheel", {"textures": {"particle": "wildplus:item/casino_wheel_side", "top": "wildplus:item/casino_wheel", "side": "wildplus:item/casino_wheel_side"},
                                "elements": [{"from": [0, 7.5, 0], "to": [16, 8.5, 16], "faces": {
                                    "up": {"uv": [0, 0, 16, 16], "texture": "#top"}, "down": {"uv": [0, 0, 16, 16], "texture": "#side"},
                                    **{f: {"uv": [0, 0, 16, 1], "texture": "#side"} for f in ("north", "south", "east", "west")}}},
                                    {"from": [7, 8.5, 7], "to": [9, 10.5, 9], "faces": {f: {"uv": [0, 0, 2, 2], "texture": "#gold"} for f in ("up", "north", "south", "east", "west")}},
                                    {"from": [5, 9.5, 7.5], "to": [11, 10.2, 8.5], "faces": {f: {"uv": [0, 0, 2, 2], "texture": "#gold"} for f in ("up", "down", "north", "south", "east", "west")}}],
                                "display": FIXED})
    m = json.loads((ASSETS / "models/item/casino_wheel.json").read_text())
    m["textures"]["gold"] = "wildplus:item/casino_gold"
    write(ASSETS / "models/item/casino_wheel.json", m)
    tex("casino_gold", Image.new("RGBA", (16, 16), C.GOLD + (255,)))


def ball_lever():
    tex("casino_ball", Image.new("RGBA", (16, 16), (250, 250, 250, 255)))
    item_model("casino_ball", {"textures": {"particle": "wildplus:item/casino_ball", "a": "wildplus:item/casino_ball"},
                               "elements": [{"from": [6, 6, 6], "to": [10, 10, 10], "faces": {f: {"uv": [0, 0, 4, 4], "texture": "#a"} for f in ("up", "down", "north", "south", "east", "west")}}],
                               "display": FIXED})
    tex("casino_chrome", Image.new("RGBA", (16, 16), C.CHROME + (255,)))
    tex("casino_red", Image.new("RGBA", (16, 16), C.RED + (255,)))
    six = ("up", "down", "north", "south", "east", "west")
    item_model("casino_lever", {"textures": {"particle": "wildplus:item/casino_chrome", "c": "wildplus:item/casino_chrome", "r": "wildplus:item/casino_red"},
                                "elements": [{"from": [7.5, 0, 7.5], "to": [8.5, 12, 8.5], "faces": {f: {"uv": [0, 0, 1, 12], "texture": "#c"} for f in six}},
                                             {"from": [6.5, 12, 6.5], "to": [9.5, 15, 9.5], "faces": {f: {"uv": [0, 0, 3, 3], "texture": "#r"} for f in six}}],
                                "display": FIXED})


def symbols():
    for s in range(5):
        im = Image.new("RGBA", (16, 16), (250, 248, 240, 255))
        px = im.load()
        for u in range(16):
            for v in range(16):
                c = C.sym_pixel(s, u / 2, v / 2)
                if c:
                    px[u, v] = c + (255,)
        tex(f"casino_sym_{s}", im)
        simple(f"casino_sym_{s}")


def cards():
    fr, fs = font(FS, 11), font(FS, 13)
    for c in range(52):
        rank, suit = c % 13, c // 13
        col = (200, 30, 40, 255) if suit in (1, 2) else (20, 20, 26, 255)
        im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
        d = ImageDraw.Draw(im)
        d.rounded_rectangle((5, 1, 26, 30), 3, fill=(250, 250, 246, 255), outline=(150, 150, 150, 255))
        d.text((7, 1), RANKS[rank], font=fr, fill=col)
        d.text((16, 22), SUITS[suit], font=fs, fill=col, anchor="mm")
        tex(f"casino_card_{c}", im)
        simple(f"casino_card_{c}")
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    d.rounded_rectangle((5, 1, 26, 30), 3, fill=(36, 70, 170, 255), outline=(230, 230, 240, 255))
    for k in range(4, 30, 4):
        d.line((6, k, 25, k), fill=(60, 100, 200, 255))
    d.rectangle((12, 11, 19, 20), outline=(220, 190, 80, 255))
    tex("casino_card_back", im)
    simple("casino_card_back")


KO = {"container.wildplus.casino2": "카지노", "item.wildplus.casino_die": "주사위", "item.wildplus.casino_wheel": "룰렛 돌림판", "item.wildplus.casino_ball": "룰렛 구슬",
      "item.wildplus.casino_lever": "슬롯 레버", "item.wildplus.casino_card_back": "카드"}
EN = {"item.wildplus.casino_die": "Die", "item.wildplus.casino_wheel": "Roulette Wheel", "item.wildplus.casino_ball": "Roulette Ball", "item.wildplus.casino_lever": "Slot Lever"}

RECIPES = {
    "casino_dice": shaped(["GGG", "GDG", "PPP"], {"G": "minecraft:glass", "D": "minecraft:bone_block", "P": "#minecraft:planks"}, i("casino_dice"), category="misc"),
    "casino_roulette": shaped(["GWG", "PCP"], {"G": "minecraft:gold_ingot", "W": "minecraft:compass", "P": "#minecraft:planks", "C": "minecraft:green_wool"}, i("casino_roulette"), category="misc"),
    "casino_slots": shaped(["GRG", "IDI", "IRI"], {"G": "minecraft:gold_ingot", "R": "minecraft:redstone", "I": "minecraft:iron_ingot", "D": "minecraft:diamond"}, i("casino_slots"), category="misc"),
    "casino_blackjack": shaped(["PBP", "WCW"], {"P": "minecraft:paper", "B": "minecraft:book", "W": "#minecraft:planks", "C": "minecraft:green_wool"}, i("casino_blackjack"), category="misc"),
    "casino_baccarat": shaped(["PBP", "WCW"], {"P": "minecraft:paper", "B": "minecraft:book", "W": "#minecraft:planks", "C": "minecraft:blue_wool"}, i("casino_baccarat"), category="misc"),
}


def build(lang_ko, lang_en):
    ko, en = {}, {}
    for n, (fn, l0, l1, d0, d1, h, k, e, tip) in BLOCKS.items():
        kitchen_models.export(n, fn, l0, l1, d0, d1, h)
        ko[f"block.wildplus.{n}"], en[f"block.wildplus.{n}"] = k, e
        ko[f"tooltip.wildplus.{n}"] = tip
        write(DATA / f"loot_table/blocks/{n}.json", self_loot(n))
        write(DATA / f"recipe/{n}.json", RECIPES[n])
    merge_tag(MC / "tags/block/mineable/axe.json", [i(n) for n in ("casino_dice", "casino_roulette", "casino_blackjack", "casino_baccarat")])
    merge_tag(MC / "tags/block/mineable/pickaxe.json", [i("casino_slots")])
    die_faces()
    wheel()
    ball_lever()
    symbols()
    cards()
    write(ASSETS / "lang/ko_kr.json", {**lang_ko, **ko, **KO})
    write(ASSETS / "lang/en_us.json", {**lang_en, **en, **EN})


if __name__ == "__main__":
    build(json.loads((ASSETS / "lang/ko_kr.json").read_text()), json.loads((ASSETS / "lang/en_us.json").read_text()))
    print("ok v54")
