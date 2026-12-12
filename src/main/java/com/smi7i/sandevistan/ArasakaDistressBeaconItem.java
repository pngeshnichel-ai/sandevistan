package com.smi7i.sandevistan;

import com.smi7i.sandevistan.mob.AdamSmasherEntity;
import com.smi7i.sandevistan.mob.ModEntities;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * «Маяк бедствия Арасаки» (Arasaka Distress Beacon) — предмет призыва финального босса Адама Смэшера.
 */
public class ArasakaDistressBeaconItem extends Item {
    private static final DustParticleOptions RED_BEAM = new DustParticleOptions(0xFF1428, 1.8F);

    public ArasakaDistressBeaconItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide()) {
            return InteractionResult.SUCCESS;
        }
        if (!(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResult.PASS;
        }

        // Проверяем, нет ли уже активного Адама Смэшера поблизости
        AABB check = sp.getBoundingBox().inflate(64.0);
        if (!sl.getEntitiesOfClass(AdamSmasherEntity.class, check, AdamSmasherEntity::isAlive).isEmpty()) {
            sp.sendSystemMessage(
                    Component.translatable("message.sandevistan.smasher_already_active").withStyle(ChatFormatting.RED));
            return InteractionResult.FAIL;
        }

        // Выбираем точку высадки в 8 блоках перед игроком
        Vec3 look = sp.getLookAngle();
        Vec3 horiz = new Vec3(look.x, 0.0, look.z);
        if (horiz.lengthSqr() < 1.0E-4) horiz = new Vec3(0.0, 0.0, 1.0);
        horiz = horiz.normalize();

        double tx = sp.getX() + horiz.x * 8.5;
        double tz = sp.getZ() + horiz.z * 8.5;
        int bx = (int) Math.floor(tx);
        int bz = (int) Math.floor(tz);
        int surfaceY = sl.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz);
        double ty = (Math.abs(surfaceY - sp.getY()) <= 10) ? surfaceY : sp.getY();

        AdamSmasherEntity smasher = ModEntities.ADAM_SMASHER.create(sl, EntitySpawnReason.SPAWN_ITEM_USE);
        if (smasher == null) {
            return InteractionResult.FAIL;
        }
        smasher.snapTo(tx, ty + 0.25, tz, sp.getYRot() + 180.0F, 0.0F);
        smasher.setPersistenceRequired();
        smasher.setTarget(sp);
        sl.addFreshEntity(smasher);

        // Эффект орбитального сигнала бедствия и приземления Смэшера
        for (int y = 0; y < 14; y++) {
            sl.sendParticles(RED_BEAM, tx, ty + y * 0.75, tz, 6, 0.45, 0.25, 0.45, 0.02);
        }
        sl.sendParticles(ParticleTypes.EXPLOSION_EMITTER, tx, ty + 1.0, tz, 1, 0, 0, 0, 0);
        sl.sendParticles(ParticleTypes.ELECTRIC_SPARK, tx, ty + 1.5, tz, 48, 1.5, 1.2, 1.5, 0.22);
        sl.playSound(null, tx, ty + 1.5, tz, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.5F, 0.62F);
        sl.playSound(null, tx, ty + 1.5, tz, SoundEvents.BEACON_ACTIVATE, SoundSource.HOSTILE, 1.2F, 0.55F);
        sl.playSound(null, tx, ty + 1.5, tz, ModSounds.BOOM_PUNCH, SoundSource.HOSTILE, 1.4F, 0.65F);

        List<ServerPlayer> nearby = sl.getEntitiesOfClass(ServerPlayer.class, new AABB(new BlockPos(bx, (int) ty, bz)).inflate(56.0));
        Component warn = Component.translatable("message.sandevistan.smasher_summoned")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD);
        for (ServerPlayer p : nearby) {
            p.sendSystemMessage(warn);
        }

        if (!sp.getAbilities().instabuild) {
            stack.shrink(1);
        }
        sp.getCooldowns().addCooldown(stack, 100);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        tooltip.accept(Component.translatable("item.sandevistan.arasaka_distress_beacon.corp")
                .withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD));
        tooltip.accept(Component.translatable("item.sandevistan.arasaka_distress_beacon.desc")
                .withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable("item.sandevistan.arasaka_distress_beacon.hint")
                .withStyle(ChatFormatting.RED));
    }
}
