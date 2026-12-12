package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.CyberwareTier;
import com.smi7i.sandevistan.CyberwareUpgradeData;
import com.smi7i.sandevistan.CyberwareUpgradeHelper;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.ModBlocks;
import java.util.List;
import java.util.Locale;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.CustomData;

/**
 * Единый киберпанк-тултип для всех киберимплантов:
 * - Заголовок ранга («УРОВЕНЬ 1..5++» или «УРОВЕНЬ 5++ / КУЛЬТОВОЕ»);
 * - Подпись «Киберимпланты» и динамическая нагрузка киберпсихоза для текущего уровня;
 * - Бонусные характеристики (+Здоровье, +% Сопротивление взрывам, +% Урон/Сопротивление ближнего боя);
 * - Строка «Посетите рипера, чтобы улучшить импланты.» (только если canUpgrade() == true —
 *   НЕ выводится для культовых имплантов, Капри и Ур. 5++).
 */
public final class CyberwareTooltipClient {
    private CyberwareTooltipClient() {}

    public static void init() {
        ItemTooltipCallback.EVENT.register(CyberwareTooltipClient::appendCyberwareTooltip);
    }

    private static void appendCyberwareTooltip(ItemStack stack, Item.TooltipContext context,
                                               TooltipFlag flag, List<Component> lines) {
        if (stack.isEmpty() || lines.isEmpty()) return;

        // Тултип запечатанного «Кейса Арасаки»
        if (stack.is(ModBlocks.ARASAKA_CASE_ITEM)) {
            CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
            int tier = custom != null ? custom.copyTag().getIntOr("arasaka_loot_tier", 0) : 0;
            lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.corp").withStyle(ChatFormatting.RED));
            if (tier >= 3) {
                lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.endgame").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
                lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.endgame_hint").withStyle(ChatFormatting.AQUA));
            } else if (tier > 0) {
                lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.sealed", tier == 2 ? "3–4" : "1–2").withStyle(ChatFormatting.YELLOW));
                lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.sealed_hint").withStyle(ChatFormatting.GRAY));
            } else {
                lines.add(Component.translatable("tooltip.sandevistan.arasaka_case.empty").withStyle(ChatFormatting.GRAY));
            }
            return;
        }

        if (!ImplantSlot.isAnyImplant(stack)) return;

        Player player = Minecraft.getInstance().player;

        // Уникальный ИИ-чип Капри: без тиров, фиксированная нагрузка 44
        if (CyberwareUpgradeHelper.isCapri(stack)) {
            int insertAt = 1;
            lines.add(insertAt++, Component.translatable("tooltip.sandevistan.capri_unique_header")
                    .withStyle(ChatFormatting.LIGHT_PURPLE, ChatFormatting.BOLD));
            lines.add(insertAt++, Component.translatable("tooltip.sandevistan.category").withStyle(ChatFormatting.RED));
            lines.add(insertAt, Component.translatable("tooltip.sandevistan.capri_capacity_fixed", 44)
                    .withStyle(ChatFormatting.GOLD));
            return;
        }

        CyberwareUpgradeData data = CyberwareUpgradeHelper.getData(stack);
        if (data == null) return;

        CyberwareTier tier = data.tier();
        boolean iconic = data.iconic();

        // 1. Заголовок уровня сразу под названием предмета (как на скриншоте Cyberpunk 2077)
        int insertAt = 1;
        if (iconic) {
            lines.add(insertAt++, Component.translatable("tooltip.sandevistan.tier_iconic", tier.displayName())
                    .withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        } else {
            lines.add(insertAt++, tier.displayName().copy()
                    .withStyle(tier.chatColor, ChatFormatting.BOLD));
        }
        lines.add(insertAt++, Component.translatable("tooltip.sandevistan.category").withStyle(ChatFormatting.RED));

        // 2. Динамическая нагрузка киберпсихоза для текущего уровня (с учётом перков игрока)
        int rawCap = CyberwareCapacity.weightOf(stack);
        int effCap = player != null ? CyberwareCapacity.weightOf(player, stack) : rawCap;
        int iconicPenalty = CyberwareUpgradeHelper.iconicCapacityPenalty(stack);
        Component capComp;
        if (effCap != rawCap) {
            capComp = Component.translatable("tooltip.sandevistan.capacity_base", effCap, rawCap);
        } else if (iconicPenalty > 0) {
            capComp = Component.translatable("tooltip.sandevistan.capacity_iconic", effCap, iconicPenalty);
        } else {
            capComp = Component.translatable("tooltip.sandevistan.capacity_mult", effCap, String.format(Locale.ROOT, "%.2f", tier.capacityMult));
        }
        lines.add(insertAt++, capComp.copy().withStyle(ChatFormatting.GOLD));

        // 3. Множитель базовых характеристик от ранга
        int powerPct = Math.round(CyberwareUpgradeHelper.statMultiplier(stack) * 100.0F);
        lines.add(insertAt, Component.translatable("tooltip.sandevistan.chrome_efficiency", powerPct)
                .withStyle(iconic ? ChatFormatting.YELLOW : tier.chatColor));

        // 4. Бонусные характеристики (бирюзовые строки внизу тултипа)
        if (data.bonusHealth() > 0.05F) {
            lines.add(Component.translatable("tooltip.sandevistan.bonus.health", String.format(Locale.ROOT, "%.1f", data.bonusHealth()))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (data.bonusBlastRes() > 0.05F) {
            lines.add(Component.translatable("tooltip.sandevistan.bonus.blast_res", String.format(Locale.ROOT, "%.1f", data.bonusBlastRes()))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (data.bonusMeleeDmg() > 0.05F) {
            lines.add(Component.translatable("tooltip.sandevistan.bonus.melee_dmg", String.format(Locale.ROOT, "%.1f", data.bonusMeleeDmg()))
                    .withStyle(ChatFormatting.AQUA));
        }
        if (data.bonusMeleeRes() > 0.05F) {
            lines.add(Component.translatable("tooltip.sandevistan.bonus.melee_res", String.format(Locale.ROOT, "%.1f", data.bonusMeleeRes()))
                    .withStyle(ChatFormatting.AQUA));
        }

        // 5. Подсказка о Рипере — ТОЛЬКО если имплант можно улучшить (не культовый, не Капри, не 5++)
        if (CyberwareUpgradeHelper.canUpgrade(stack)) {
            lines.add(Component.translatable("tooltip.sandevistan.visit_ripper")
                    .withStyle(ChatFormatting.RED));
        }
    }
}
