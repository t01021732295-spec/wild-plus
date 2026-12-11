package com.snolred.wildplus.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jspecify.annotations.Nullable;

/** 5.4 도박 블록 (주사위 돔 · 룰렛 · 슬롯 · 블랙잭 · 바카라): 몸체는 모델, 움직이는 부분은 CasinoRenderer 가 그림 */
public class CasinoBlock extends BigBlock implements EntityBlock {
    public final int game;

    public CasinoBlock(Properties p, int game, int lat0, int lat1, int height) {
        super(p, (sp, pos) -> com.snolred.wildplus.casino.Casino.open(sp, pos, game), lat0, lat1, 0, 0, height, null);
        this.game = game;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new CasinoBlockEntity(pos, state);
    }

    @Override
    protected RenderShape getRenderShape(BlockState state) {
        return RenderShape.MODEL;
    }
}
