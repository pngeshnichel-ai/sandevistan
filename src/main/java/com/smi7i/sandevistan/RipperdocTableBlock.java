package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * «Станция рипердока» — блок-верстак для улучшения тиров киберимплантов (Ур. 1 -> Ур. 5++)
 * с помощью Компонентов предметов Ур. 1–5.
 */
public class RipperdocTableBlock extends Block {
    public RipperdocTableBlock(Properties properties) {
        super(properties);
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hitResult) {
        if (!level.isClientSide() && player instanceof ServerPlayer sp && !sp.isSpectator()) {
            ServerPlayNetworking.send(sp, new OpenRipperdocPayload());
        }
        return InteractionResult.SUCCESS;
    }
}
