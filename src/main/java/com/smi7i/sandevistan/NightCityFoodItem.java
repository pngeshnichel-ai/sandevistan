package com.smi7i.sandevistan;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.level.Level;

/**
 * Уличная еда и напитки Найт-Сити:
 * - «Никола»: +2 сытости, Скорость I на 15с;
 * - «Брозеф»: +3 сытости, Сопротивление I на 20с (2 банки подряд за 25с -> лёгкая Тошнота на 5с);
 * - «Настоящая вода»: +2 сытости, тушит огонь и снимает Отравление/Слабость/Тошноту/Замедление;
 * - «Изибиф»: +6 сытости, высокое насыщение;
 * - «Скоп-бургер»: +8 сытости + короткий прилив скорости/выносливости;
 * - «Рамен из Найт-Сити»: +10 сытости + согревающая Регенерация I на 5с.
 */
public class NightCityFoodItem extends Item {
    private static final long BROSEPH_WINDOW_TICKS = 500L; // 25 секунд
    private static final Map<UUID, Long> LAST_BROSEPH_TICK = new ConcurrentHashMap<>();

    private final NightCityFoodType type;

    public NightCityFoodItem(NightCityFoodType type, Properties properties) {
        super(configureProperties(type, properties));
        this.type = type;
    }

    private static Properties configureProperties(NightCityFoodType type, Properties base) {
        FoodProperties.Builder food = new FoodProperties.Builder()
                .nutrition(type.nutrition)
                .saturationModifier(type.saturationModifier);
        if (type.drink) {
            food.alwaysEdible();
        }
        Consumable consumable = type.drink
                ? Consumables.defaultDrink().consumeSeconds(0.85F).build()
                : Consumables.defaultFood().consumeSeconds(1.35F).build();
        return base.stacksTo(type.drink ? 16 : 32).food(food.build(), consumable);
    }

    public NightCityFoodType getFoodType() {
        return type;
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        ItemStack result = super.finishUsingItem(stack, level, entity);
        if (!level.isClientSide() && entity != null) {
            applyEffects(level, entity);
        }
        return result;
    }

    private void applyEffects(Level level, LivingEntity entity) {
        switch (this.type) {
            case NICOLA -> entity.addEffect(new MobEffectInstance(MobEffects.SPEED, 300, 0, false, true, true));
            case BROSEPH -> {
                entity.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 400, 0, false, true, true));
                long nowTick = level.getGameTime();
                Long prev = LAST_BROSEPH_TICK.put(entity.getUUID(), nowTick);
                if (prev != null && (nowTick - prev) <= BROSEPH_WINDOW_TICKS) {
                    entity.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 100, 0, false, true, true));
                }
            }
            case REAL_WATER -> {
                entity.clearFire();
                entity.removeEffect(MobEffects.POISON);
                entity.removeEffect(MobEffects.WEAKNESS);
                entity.removeEffect(MobEffects.NAUSEA);
                entity.removeEffect(MobEffects.SLOWNESS);
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.SPLASH,
                            entity.getX(), entity.getY() + 1.1, entity.getZ(),
                            10, 0.30, 0.25, 0.30, 0.05);
                }
            }
            case EEZYBEEF -> {
                // Высокое насыщение уже встроено в FoodProperties (saturationModifier = 0.90)
            }
            case SCOP_BURGER -> entity.addEffect(new MobEffectInstance(MobEffects.SPEED, 160, 0, false, true, true));
            case NIGHT_CITY_RAMEN -> {
                entity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 100, 0, false, true, true));
                if (level instanceof ServerLevel sl) {
                    sl.sendParticles(ParticleTypes.HEART,
                            entity.getX(), entity.getY() + 1.35, entity.getZ(),
                            4, 0.25, 0.20, 0.25, 0.02);
                }
            }
        }
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, TooltipDisplay display,
                                Consumer<Component> tooltip, TooltipFlag flag) {
        String key = "item.sandevistan." + type.itemId;
        tooltip.accept(Component.translatable(type.drink ? "item.sandevistan.food.drink_tag" : "item.sandevistan.food.synth_tag")
                .withStyle(type.color, ChatFormatting.BOLD));
        tooltip.accept(Component.translatable(key + ".desc").withStyle(ChatFormatting.GRAY));
        tooltip.accept(Component.translatable(key + ".effect").withStyle(ChatFormatting.AQUA));
    }
}
