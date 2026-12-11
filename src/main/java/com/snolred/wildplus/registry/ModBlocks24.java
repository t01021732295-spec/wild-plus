package com.snolred.wildplus.registry;

import static com.snolred.wildplus.registry.ModBlocks.BLOCKS;

import com.snolred.wildplus.block.CasinoBlock;
import com.snolred.wildplus.casino.Casino;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.neoforge.registries.DeferredBlock;

/** 5.4 카지노 블록 5종 */
public final class ModBlocks24 {
    private ModBlocks24() {}

    private static BlockBehaviour.Properties wood() {
        return BlockBehaviour.Properties.ofFullCopy(Blocks.OAK_PLANKS).strength(2.5F, 1200.0F).noOcclusion().lightLevel(s -> 6);
    }

    public static final DeferredBlock<CasinoBlock> DICE = BLOCKS.registerBlock("casino_dice", p -> new CasinoBlock(p, Casino.DICE, 0, 0, 1), ModBlocks24::wood);
    public static final DeferredBlock<CasinoBlock> ROULETTE = BLOCKS.registerBlock("casino_roulette", p -> new CasinoBlock(p, Casino.ROULETTE, 0, 1, 1), ModBlocks24::wood);
    public static final DeferredBlock<CasinoBlock> SLOTS = BLOCKS.registerBlock("casino_slots", p -> new CasinoBlock(p, Casino.SLOTS, 0, 0, 2),
            () -> BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).strength(3.0F, 1200.0F).noOcclusion().lightLevel(s -> 9));
    public static final DeferredBlock<CasinoBlock> BLACKJACK = BLOCKS.registerBlock("casino_blackjack", p -> new CasinoBlock(p, Casino.BLACKJACK, 0, 1, 1), ModBlocks24::wood);
    public static final DeferredBlock<CasinoBlock> BACCARAT = BLOCKS.registerBlock("casino_baccarat", p -> new CasinoBlock(p, Casino.BACCARAT, 0, 1, 1), ModBlocks24::wood);

    public static void init() {}
}
