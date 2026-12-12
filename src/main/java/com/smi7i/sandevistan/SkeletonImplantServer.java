package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Серверная логика имплантов слота «Скелет» (Skeleton):
 * - RAM_RECOUP (Компенсатор памяти): при получении урона сокращает активные КД способностей/скриптов на 15%..35%
 *   (внутренний КД срабатывания 1с), восстанавливает часть RAM и даёт +10%..30% сопротивления электричеству/ЭМИ;
 * - DENSE_MARROW (Высокоплотный костный мозг): +10%..25% скорости атаки, +15%..35% урона в ближнем бою,
 *   но +15% доп. расхода голода/выносливости за каждый удар;
 * - EPIMORPHIC_SKELETON (Эпиморфный скелет): +4..12 HP, +2..6 брони и +30%..80% сопротивления отбрасыванию.
 */
public final class SkeletonImplantServer {
    private static final Identifier DENSE_SPEED_ID = Identifier.fromNamespaceAndPath("sandevistan", "skeleton_dense_marrow_speed");
    private static final Identifier EPI_HP_ID = Identifier.fromNamespaceAndPath("sandevistan", "skeleton_epimorphic_hp");
    private static final Identifier EPI_ARMOR_ID = Identifier.fromNamespaceAndPath("sandevistan", "skeleton_epimorphic_armor");
    private static final Identifier EPI_KB_ID = Identifier.fromNamespaceAndPath("sandevistan", "skeleton_epimorphic_kb");

    private static final long RAM_RECOUP_ICD_TICKS = 20L; // 1.0с защита от DoT-спама
    private static final Map<UUID, Long> LAST_RAM_RECOUP_TICK = new HashMap<>();

    private SkeletonImplantServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(SkeletonImplantServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                LAST_RAM_RECOUP_TICK.remove(handler.player.getUUID()));
    }

    @Nullable
    public static SkeletonImplantType getType(@Nullable Player player) {
        if (player == null) return null;
        return SkeletonImplantType.fromStack(player.getAttachedOrCreate(ModAttachments.SKELETON_IMPLANT));
    }

    public static ItemStack getStack(@Nullable Player player) {
        if (player == null) return ItemStack.EMPTY;
        return player.getAttachedOrCreate(ModAttachments.SKELETON_IMPLANT);
    }

    public static CyberwareTier getTier(@Nullable Player player) {
        return CyberwareUpgradeHelper.getTier(getStack(player));
    }

    /** Снижает электрический / ЭМИ урон при экипированном «Компенсаторе памяти». */
    public static float applyIncomingDamageModifiers(ServerPlayer player, DamageSource source, float amount) {
        if (amount <= 0.0F || ModAttachments.hasMech(player)) return amount;
        if (getType(player) != SkeletonImplantType.RAM_RECOUP) return amount;

        boolean electricOrEmp = source.is(DamageTypeTags.IS_LIGHTNING)
                || source.is(DamageTypes.LIGHTNING_BOLT)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.INDIRECT_MAGIC)
                || (source.getDirectEntity() instanceof PlsProjectileEntity proj && proj.getVariant() == PlsVariant.ELECTRIC);
        if (electricOrEmp) {
            float res = SkeletonImplantType.ramRecoupElectricRes(getTier(player));
            return amount * (1.0F - res);
        }
        return amount;
    }

    /**
     * Вызывается при получении урона игроком: «Компенсатор памяти» срезает активные кулдауны
     * способностей (Сандевистан, PLS, выпад Клинков, загрузка скриптов Кибердеки + возврат RAM) на 15%..35%.
     */
    public static void onPlayerDamaged(ServerPlayer player, float finalAmount) {
        if (finalAmount <= 0.2F || ModAttachments.hasMech(player)) return;
        if (getType(player) != SkeletonImplantType.RAM_RECOUP) return;

        long now = player.level().getGameTime();
        Long last = LAST_RAM_RECOUP_TICK.get(player.getUUID());
        if (last != null && now - last < RAM_RECOUP_ICD_TICKS) return;

        float frac = SkeletonImplantType.ramRecoupCooldownTrim(getTier(player));
        boolean proc = false;
        proc |= SandevistanManager.reduceCooldownByFraction(player, frac);
        proc |= PlsServer.reduceCooldownByFraction(player, frac);
        proc |= MantisBladesServer.reduceLungeCooldownByFraction(player, frac);
        proc |= CyberdeckServer.onRamRecoupDamage(player, frac);

        if (proc) {
            LAST_RAM_RECOUP_TICK.put(player.getUUID(), now);
            ServerLevel level = player.level();
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    player.getX(), player.getY() + 1.0, player.getZ(),
                    8, 0.30, 0.35, 0.30, 0.08);
            level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                    SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.32F, 1.85F);
        }
    }

    /**
     * «Высокоплотный костный мозг»: +15%..35% к урону в ближнем бою и +15% доп. расхода голода/выносливости
     * при каждом прямом ударе.
     */
    public static float modifyMeleeAttackDamage(ServerPlayer attacker, float amount) {
        if (amount <= 0.0F || ModAttachments.hasMech(attacker)) return amount;
        if (getType(attacker) != SkeletonImplantType.DENSE_MARROW) return amount;

        float bonus = SkeletonImplantType.denseMarrowMeleeDamageBonus(getTier(attacker));
        if (!attacker.getAbilities().instabuild) {
            attacker.causeFoodExhaustion(SkeletonImplantType.DENSE_MARROW_EXHAUSTION_EXTRA);
        }
        return amount * (1.0F + bonus);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            refreshPlayer(player);
        }
    }

    public static void refreshPlayer(ServerPlayer player) {
        SkeletonImplantType type = getType(player);
        boolean active = type != null && !ModAttachments.hasMech(player);
        CyberwareTier tier = active ? getTier(player) : null;

        boolean dense = active && type == SkeletonImplantType.DENSE_MARROW;
        boolean epi = active && type == SkeletonImplantType.EPIMORPHIC_SKELETON;

        setModifier(player.getAttribute(Attributes.ATTACK_SPEED), DENSE_SPEED_ID,
                dense ? SkeletonImplantType.denseMarrowAttackSpeedBonus(tier) : 0.0,
                AttributeModifier.Operation.ADD_MULTIPLIED_BASE, dense);

        setModifier(player.getAttribute(Attributes.MAX_HEALTH), EPI_HP_ID,
                epi ? SkeletonImplantType.epimorphicHealthBonus(tier) : 0.0,
                AttributeModifier.Operation.ADD_VALUE, epi);
        setModifier(player.getAttribute(Attributes.ARMOR), EPI_ARMOR_ID,
                epi ? SkeletonImplantType.epimorphicArmorBonus(tier) : 0.0,
                AttributeModifier.Operation.ADD_VALUE, epi);
        setModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), EPI_KB_ID,
                epi ? SkeletonImplantType.epimorphicKnockbackRes(tier) : 0.0,
                AttributeModifier.Operation.ADD_VALUE, epi);

        if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    private static void setModifier(@Nullable AttributeInstance attr, Identifier id, double amount,
                                    AttributeModifier.Operation op, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on && amount > 1.0E-4) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-4 || existing.operation() != op) {
                if (existing != null) attr.removeModifier(id);
                attr.addTransientModifier(new AttributeModifier(id, amount, op));
            }
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }
}
