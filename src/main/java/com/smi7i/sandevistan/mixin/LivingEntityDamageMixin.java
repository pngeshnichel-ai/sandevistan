package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.SandevistanManager;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Пока работает Сандевистан (и во время приступа), любой урон по игроку — падение, огонь, мобы, взрывы —
 * в DAMAGE_DIVISOR (2.5) раза меньше. Урон, пробивающий любую защиту (пустота, /kill), не трогаем.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDamageMixin {
    @ModifyVariable(method = "hurtServer", at = @At("HEAD"), argsOnly = true)
    private float sandevistan$reduceDamage(float amount, ServerLevel level, DamageSource source, float originalAmount) {
        // Кат-сцена «Последнего боя»: пилот неуязвим (кроме пустоты и /kill).
        if ((Object) this instanceof ServerPlayer cut && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && (com.smi7i.sandevistan.mech.MechShowdown.inCutscene(cut) || com.smi7i.sandevistan.mech.MechMeteor.isHidden(cut))) {
            return 0.0F;
        }
        if ((Object) this instanceof ServerPlayer dying && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && com.smi7i.sandevistan.mech.MechDeath.isDying(dying)) {
            return 0.0F; // идёт кат-сцена гибели в костюме
        }
        // «Нанопокрытие» (Кожа): отклонение/уничтожение летящих снарядов (15% пассивно, 100% на 1.5с после рывка/Lunge)
        if ((Object) this instanceof ServerPlayer deflectPlayer
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && source.getDirectEntity() instanceof net.minecraft.world.entity.projectile.Projectile proj
                && com.smi7i.sandevistan.SkinImplantServer.tryDeflectProjectile(deflectPlayer, proj)) {
            return 0.0F;
        }
        float result = amount;
        if ((Object) this instanceof ServerPlayer player
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && SandevistanManager.isDamageReduced(player)) {
            result /= SandevistanManager.DAMAGE_DIVISOR;
        }
        // Костюм — тяжёлая броня: урон ≈ в 4.5 раза меньше (кроме иссушения — так умирает пилот без жизнеобеспечения).
        if ((Object) this instanceof ServerPlayer pilot && com.smi7i.sandevistan.ModAttachments.hasMech(pilot)
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && !source.is(net.minecraft.world.damagesource.DamageTypes.WITHER)) {
            result *= com.smi7i.sandevistan.mech.MechManager.MECH_DAMAGE_TAKEN;
        }
        // Укреплённые лодыжки: гасят первые 4 ед. урона от падения (~6 блоков) и режут остальной вдвое
        if ((Object) this instanceof ServerPlayer legsPlayer
                && source.is(DamageTypeTags.IS_FALL)
                && com.smi7i.sandevistan.FortifiedAnklesServer.hasFortifiedAnkles(legsPlayer)) {
            result = Math.max(0.0F, (result - 4.0F) * 0.5F);
        }
        // Перк Реакции «Кошачья грация» (2 ранга): -40% / -75% урона от падения и 100% отмена на 2/2 при зажатом Shift
        if ((Object) this instanceof ServerPlayer catPlayer
                && source.is(DamageTypeTags.IS_FALL)) {
            if (catPlayer.isShiftKeyDown() && com.smi7i.sandevistan.PerkManager.hasCatGraceShiftNegate(catPlayer)) {
                return 0.0F;
            }
            result *= com.smi7i.sandevistan.PerkManager.catGraceFallDamageMult(catPlayer);
        }
        // Перк Реакции «Акробат»: отмена урона от падения при зажатом Shift в момент приземления
        if ((Object) this instanceof ServerPlayer acrobatPlayer
                && source.is(DamageTypeTags.IS_FALL)
                && acrobatPlayer.isShiftKeyDown()
                && com.smi7i.sandevistan.PerkManager.hasAcrobatFallNegate(acrobatPlayer)) {
            return 0.0F;
        }
        // Перк Силы «Свинцовый желудок»: урон от отравления и падения снижен на 30%
        if ((Object) this instanceof ServerPlayer stomachPlayer
                && com.smi7i.sandevistan.PerkManager.hasLeadStomach(stomachPlayer)
                && (source.is(DamageTypeTags.IS_FALL)
                || ((source.is(net.minecraft.world.damagesource.DamageTypes.MAGIC) || source.is(DamageTypeTags.WITCH_RESISTANT_TO))
                && stomachPlayer.hasEffect(net.minecraft.world.effect.MobEffects.POISON)))) {
            result *= 0.70F;
        }
        // Перк Силы «Закалённый корпус» (объединён): -85% урона от собственных взрывов (для тактического рокет-джампа PLS!)
        if ((Object) this instanceof ServerPlayer blastPlayer
                && source.is(DamageTypeTags.IS_EXPLOSION)
                && source.getEntity() == blastPlayer
                && com.smi7i.sandevistan.PerkManager.hasHardenedFrame(blastPlayer)) {
            result *= 0.15F;
        }
        // Бонусные статы тиров киберимплантов: сопротивление взрывам и урону в ближнем бою
        if ((Object) this instanceof ServerPlayer tierPlayer && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (source.is(DamageTypeTags.IS_EXPLOSION)) {
                float blastRes = com.smi7i.sandevistan.CyberwareUpgradeManager.totalBlastResistance(tierPlayer);
                if (blastRes > 0.0F) result *= (1.0F - blastRes);
            } else if (source.getDirectEntity() instanceof LivingEntity) {
                float meleeRes = com.smi7i.sandevistan.CyberwareUpgradeManager.totalMeleeResistance(tierPlayer);
                if (meleeRes > 0.0F) result *= (1.0F - meleeRes);
            }
            // «Компенсатор памяти» (Скелет): +10%..30% сопротивления электричеству/ЭМИ
            result = com.smi7i.sandevistan.SkeletonImplantServer.applyIncomingDamageModifiers(tierPlayer, source, result);
        }
        // Перк Реакции «Уклонение в рывке»: -35% входящего урона во время и сразу после рывка
        if ((Object) this instanceof ServerPlayer dashPlayer
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)
                && com.smi7i.sandevistan.PerkManager.isDashMitigationActive(dashPlayer)) {
            result *= 0.65F;
        }
        // Физические Руки гориллы: пробитие брони (компенсируем часть защиты цели при рукопашном ударе)
        if (source.getEntity() instanceof ServerPlayer attacker
                && com.smi7i.sandevistan.GorillaArmsServer.isArmorPiercing(attacker)) {
            int armor = ((LivingEntity) (Object) this).getArmorValue();
            if (armor > 0) {
                result += armor * 0.28F;
            }
        }
        // Оптика «Кироси» («Оракул» +10% по приоритетной цели, «Василиск» +20% шанс крита в ближнем бою)
        // и перки («Рефлексы самурая» +10%/+20% крит клинками, ярость «Бегущего по краю» +25% крит)
        if (source.getEntity() instanceof ServerPlayer meleeAttacker) {
            result = com.smi7i.sandevistan.KiroshiServer.modifyMeleeDamage(
                    meleeAttacker, (LivingEntity) (Object) this, source, result);
            if (source.getDirectEntity() == meleeAttacker) {
                result = com.smi7i.sandevistan.KatanaServer.modifyKatanaDamage(
                        meleeAttacker, (LivingEntity) (Object) this, result);
                result = com.smi7i.sandevistan.SkeletonImplantServer.modifyMeleeAttackDamage(meleeAttacker, result);
                result = com.smi7i.sandevistan.PerkManager.modifyMeleeCritDamage(
                        meleeAttacker, (LivingEntity) (Object) this, result);
            }
        }
        // ИИ-чип «Капри»: пассивка «Перехват» при падении HP ниже 20% спасает носителя и отбрасывает врагов
        if ((Object) this instanceof ServerPlayer capriPlayer
                && !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            if (com.smi7i.sandevistan.CyberdeckServer.tryCapriIntercept(capriPlayer, result)) {
                return 0.0F;
            }
            if (source.is(DamageTypeTags.IS_FALL) && result >= 4.0F) {
                com.smi7i.sandevistan.CapriEventsServer.onFallDamage(capriPlayer, result);
            }
            // «Компенсатор памяти» (Скелет): при получении урона срезает активные КД на 15%..35%
            if (result > 0.2F) {
                com.smi7i.sandevistan.SkeletonImplantServer.onPlayerDamaged(capriPlayer, result);
            }
        }
        return result;
    }
}
