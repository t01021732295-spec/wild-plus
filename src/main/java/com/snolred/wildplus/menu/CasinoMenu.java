package com.snolred.wildplus.menu;

import com.snolred.wildplus.registry.ModMenus;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * 5.4 카지노 화면의 그릇: 어느 테이블(게임)인지와 위치만 들고 있음.
 * 베팅 · 결과는 casino.Casino 와 CasinoNet 으로 주고받음 (판돈 직접 입력 때문에).
 * table 0 = 예전 카지노 테이블 (모든 게임, 블록 모션 없음).
 */
public class CasinoMenu extends AbstractContainerMenu {
    public final int table;
    public final @Nullable BlockPos pos;

    public CasinoMenu(int id, Inventory inv, RegistryFriendlyByteBuf buf) {
        super(ModMenus.CASINO.get(), id);
        this.table = buf.readVarInt();
        this.pos = buf.readBlockPos();
    }

    private CasinoMenu(int id, int table, BlockPos pos) {
        super(ModMenus.CASINO.get(), id);
        this.table = table;
        this.pos = pos;
    }

    /** 예전 카지노 테이블 (모든 게임) */
    public static void open(ServerPlayer player, BlockPos pos) {
        com.snolred.wildplus.casino.Casino.open(player, pos, 0);
    }

    public static void open(ServerPlayer player, BlockPos pos, int table) {
        player.openMenu(new SimpleMenuProvider((id, inv, p) -> new CasinoMenu(id, table, pos), Component.translatable("container.wildplus.casino")), buf -> {
            buf.writeVarInt(table);
            buf.writeBlockPos(pos);
        });
    }

    @Override
    public ItemStack quickMoveStack(Player p, int index) {
        return ItemStack.EMPTY;
    }

    @Override
    public boolean stillValid(Player p) {
        return pos == null || p.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) < 100.0;
    }
}
