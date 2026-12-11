package com.snolred.wildplus.block;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/** 렌더러를 붙이기 위한 빈 블록 엔티티 (모션은 CasinoClient 가 위치별로 기억) */
public class CasinoBlockEntity extends BlockEntity {
    public CasinoBlockEntity(BlockPos pos, BlockState state) {
        super(com.snolred.wildplus.registry.ModBlockEntities.CASINO.get(), pos, state);
    }
}
