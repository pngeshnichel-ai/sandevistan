package com.smi7i.sandevistan.mixin;

import com.smi7i.sandevistan.PerkManager;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Перки на LivingEntity:
 * - Сила «Свинцовый желудок»: +25% к сытости и насыщению от еды;
 * - Реакция «Соколиный глаз»: +30% к скорости натяжения луков и арбалетов;
 * - Интеллект «Алхимик Найт-Сити»: +40% длительности выпитых зелий и 25% шанс не потратить зелье;
 * - Хладнокровие «Призрак»: -50% к радиусу обнаружения мобами;
 * - Хладнокровие «Охотник за головами»: встроенный бонус Добычи (+1 доп. ролл лута с мобов).
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPerkMixin {
    @Shadow protected ItemStack useItem;
    @Shadow protected int useItemRemaining;

    @Shadow
    protected abstract void dropFromLootTable(ServerLevel level, DamageSource source, boolean causedByPlayer);

    @Unique private ItemStack sandevistan$alchemistPotion = ItemStack.EMPTY;
    @Unique private boolean sandevistan$extraLootRoll = false;

    @Inject(method = "getVisibilityPercent", at = @At("RETURN"), cancellable = true)
    private void sandevistan$ghostStealthVisibility(Entity lookingEntity, CallbackInfoReturnable<Double> cir) {
        if ((Object) this instanceof Player player) {
            float mult = PerkManager.mobDetectionMultiplier(player);
            if (mult < 0.99F) {
                cir.setReturnValue(cir.getReturnValue() * mult);
            }
        }
    }

    @Inject(method = "updatingUsingItem", at = @At("HEAD"))
    private void sandevistan$hawkeyeFastDraw(CallbackInfo ci) {
        if ((Object) this instanceof Player player && PerkManager.hasHawkeye(player)) {
            if ((this.useItem.getItem() instanceof BowItem || this.useItem.getItem() instanceof CrossbowItem)
                    && this.useItemRemaining > 1 && player.tickCount % 3 == 0) {
                this.useItemRemaining--;
            }
        }
    }

    @Inject(method = "completeUsingItem", at = @At("HEAD"))
    private void sandevistan$captureAlchemistPotion(CallbackInfo ci) {
        this.sandevistan$alchemistPotion = ItemStack.EMPTY;
        if ((Object) this instanceof ServerPlayer sp) {
            if (PerkManager.hasLeadStomach(sp)) {
                FoodProperties food = this.useItem.get(DataComponents.FOOD);
                if (food != null) {
                    int bonusNutr = Math.max(1, Math.round(food.nutrition() * 0.25F));
                    float bonusSat = food.saturation() * 0.25F;
                    sp.getFoodData().eat(bonusNutr, bonusSat);
                }
            }
            if (PerkManager.hasAlchemist(sp) && this.useItem.is(Items.POTION)) {
                this.sandevistan$alchemistPotion = this.useItem.copyWithCount(1);
            }
        }
    }

    @Inject(method = "completeUsingItem", at = @At("TAIL"))
    private void sandevistan$applyAlchemistPotionBonus(CallbackInfo ci) {
        if (this.sandevistan$alchemistPotion.isEmpty()) return;
        ItemStack potion = this.sandevistan$alchemistPotion;
        this.sandevistan$alchemistPotion = ItemStack.EMPTY;
        if (!((Object) this instanceof ServerPlayer sp)) return;

        // 1) +40% к длительности всех эффектов выпитого зелья
        PotionContents contents = potion.get(DataComponents.POTION_CONTENTS);
        if (contents != null) {
            contents.forEachEffect(inst -> {
                MobEffectInstance active = sp.getEffect(inst.getEffect());
                if (active != null && active.getDuration() > 2) {
                    int boostedDur = Math.round(active.getDuration() * 1.40F);
                    sp.addEffect(new MobEffectInstance(
                            active.getEffect(), boostedDur, active.getAmplifier(),
                            active.isAmbient(), active.isVisible(), active.showIcon()));
                }
            }, 1.0F);
        }

        // 2) 25% шанс не потратить зелье
        if (sp.getRandom().nextFloat() < 0.25F) {
            if (!sp.getInventory().add(potion)) {
                sp.drop(potion, false);
            }
        }
    }

    @Inject(method = "dropFromLootTable(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;Z)V",
            at = @At("TAIL"))
    private void sandevistan$bountyHunterExtraLoot(ServerLevel level, DamageSource source, boolean causedByPlayer, CallbackInfo ci) {
        if (this.sandevistan$extraLootRoll) return;
        if ((Object) this instanceof Player) return;
        if (source.getEntity() instanceof ServerPlayer killer && PerkManager.hasBountyHunter(killer)) {
            if (killer.getRandom().nextFloat() < 0.35F) {
                this.sandevistan$extraLootRoll = true;
                try {
                    this.dropFromLootTable(level, source, causedByPlayer);
                } finally {
                    this.sandevistan$extraLootRoll = false;
                }
            }
        }
    }
}
