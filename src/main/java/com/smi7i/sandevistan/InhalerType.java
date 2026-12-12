package com.smi7i.sandevistan;

import net.minecraft.ChatFormatting;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Боевые лечебные ингаляторы Cyberpunk 2077 для быстрого слота [X] или ручного применения:
 * - Максдок (MaxDoc) T1/T2/T3: мгновенное восстановление 6 / 10 / 14 HP (3 / 5 / 7 сердец);
 * - Отскок (Bounce Back) T1/T2/T3: мгновенно 2 / 4 / 6 HP + Регенерация II/III на 6 / 8 / 10 сек.
 */
public enum InhalerType {
    MAXDOC_T1("maxdoc_t1", true, 1, 6.0F, 0, -1, ChatFormatting.GRAY, 0x39E86B),
    MAXDOC_T2("maxdoc_t2", true, 2, 10.0F, 0, -1, ChatFormatting.GREEN, 0x2CE8F5),
    MAXDOC_T3("maxdoc_t3", true, 3, 14.0F, 0, -1, ChatFormatting.AQUA, 0xFFD43B),

    BOUNCE_BACK_T1("bounce_back_t1", false, 1, 2.0F, 120, 1, ChatFormatting.GRAY, 0xFF6B8A),
    BOUNCE_BACK_T2("bounce_back_t2", false, 2, 4.0F, 160, 1, ChatFormatting.GREEN, 0xFF3E78),
    BOUNCE_BACK_T3("bounce_back_t3", false, 3, 6.0F, 200, 2, ChatFormatting.AQUA, 0xFF2858);

    public final String itemId;
    public final boolean maxDoc;
    public final int tier;
    public final float instantHeal;
    public final int regenTicks;
    public final int regenAmplifier; // 1 = Regeneration II, 2 = Regeneration III
    public final ChatFormatting color;
    public final int hudColor;

    InhalerType(String itemId, boolean maxDoc, int tier, float instantHeal,
                int regenTicks, int regenAmplifier, ChatFormatting color, int hudColor) {
        this.itemId = itemId;
        this.maxDoc = maxDoc;
        this.tier = tier;
        this.instantHeal = instantHeal;
        this.regenTicks = regenTicks;
        this.regenAmplifier = regenAmplifier;
        this.color = color;
        this.hudColor = hudColor;
    }

    @Nullable
    public static InhalerType fromStack(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.getItem() instanceof InhalerItem item) {
            return item.getType();
        }
        return null;
    }
}
