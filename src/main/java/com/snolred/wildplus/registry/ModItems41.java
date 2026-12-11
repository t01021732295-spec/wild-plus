package com.snolred.wildplus.registry;

import static com.snolred.wildplus.registry.ModItems.ITEMS;

import java.util.HashSet;
import java.util.Set;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.neoforged.neoforge.registries.DeferredItem;

/** 5.4 카지노: 블록 아이템 5종 + 렌더러가 쓰는 그림 아이템 (창작 탭에는 안 보임) */
public final class ModItems41 {
    private ModItems41() {}

    public static final DeferredItem<BlockItem> DICE = ITEMS.registerSimpleBlockItem("casino_dice", ModBlocks24.DICE);
    public static final DeferredItem<BlockItem> ROULETTE = ITEMS.registerSimpleBlockItem("casino_roulette", ModBlocks24.ROULETTE);
    public static final DeferredItem<BlockItem> SLOTS = ITEMS.registerSimpleBlockItem("casino_slots", ModBlocks24.SLOTS);
    public static final DeferredItem<BlockItem> BLACKJACK = ITEMS.registerSimpleBlockItem("casino_blackjack", ModBlocks24.BLACKJACK);
    public static final DeferredItem<BlockItem> BACCARAT = ITEMS.registerSimpleBlockItem("casino_baccarat", ModBlocks24.BACCARAT);

    public static final Set<String> HIDDEN = new HashSet<>();

    private static DeferredItem<Item> hidden(String name) {
        HIDDEN.add(name);
        return ITEMS.registerSimpleItem(name);
    }

    public static final DeferredItem<Item> DIE = hidden("casino_die");
    public static final DeferredItem<Item> WHEEL = hidden("casino_wheel");
    public static final DeferredItem<Item> BALL = hidden("casino_ball");
    public static final DeferredItem<Item> LEVER = hidden("casino_lever");
    @SuppressWarnings("unchecked")
    public static final DeferredItem<Item>[] SYM = new DeferredItem[5];
    @SuppressWarnings("unchecked")
    public static final DeferredItem<Item>[] CARD = new DeferredItem[52];
    public static final DeferredItem<Item> CARD_BACK = hidden("casino_card_back");

    static {
        for (int i = 0; i < 5; i++) SYM[i] = hidden("casino_sym_" + i);
        for (int i = 0; i < 52; i++) CARD[i] = hidden("casino_card_" + i);
    }

    public static void init() {}
}
