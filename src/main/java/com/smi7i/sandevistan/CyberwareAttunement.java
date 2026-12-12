package com.smi7i.sandevistan;

import java.util.Locale;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

/**
 * Привязка киберимплантов к 5 характеристикам персонажа («Ориентация на характеристику» в стиле Cyberpunk 2077 2.0):
 * каждое вложенное очко в соответствующую ветку древа навыков даёт небольшой пассивный бонус надетому импланту.
 */
public enum CyberwareAttunement {
    BODY(PerkBranch.BODY, "attunement.sandevistan.body.title", "attunement.sandevistan.body.desc", 0.5F, false),
    REFLEX(PerkBranch.REFLEX, "attunement.sandevistan.reflex.title", "attunement.sandevistan.reflex.desc", 1.5F, true),
    TECH(PerkBranch.TECH, "attunement.sandevistan.tech.title", "attunement.sandevistan.tech.desc", 1.0F, true),
    INTELLIGENCE(PerkBranch.INTELLIGENCE, "attunement.sandevistan.intelligence.title", "attunement.sandevistan.intelligence.desc", 2.0F, true),
    COOL(PerkBranch.COOL, "attunement.sandevistan.cool.title", "attunement.sandevistan.cool.desc", 1.5F, true);

    public final PerkBranch branch;
    public final String titleKey;
    public final String descKey;
    public final float perPoint;
    public final boolean percent;

    CyberwareAttunement(PerkBranch branch, String titleKey, String descKey, float perPoint, boolean percent) {
        this.branch = branch;
        this.titleKey = titleKey;
        this.descKey = descKey;
        this.perPoint = perPoint;
        this.percent = percent;
    }

    public String localizedTitle() {
        return Component.translatable(this.titleKey).getString();
    }

    public String localizedDesc() {
        return Component.translatable(this.descKey).getString();
    }

    public float currentBonus(@Nullable Player player) {
        if (player == null) return 0.0F;
        int pts = PerkManager.get(player).pointsInBranch(this.branch);
        return pts * this.perPoint;
    }

    public String formattedCurrentBonus(@Nullable Player player) {
        float val = currentBonus(player);
        boolean whole = Math.abs(val - Math.round(val)) < 0.05F;
        String num = whole ? String.valueOf(Math.round(val)) : String.format(Locale.ROOT, "%.1f", val);
        return "+" + num + (percent ? "%" : "");
    }

    @Nullable
    public static CyberwareAttunement of(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty() || !ImplantSlot.isAnyImplant(stack)) return null;

        // Операционная система (Спина)
        if (stack.is(ModItems.SANDEVISTAN) || stack.is(ModItems.SANDEVISTAN_DAVID)) {
            return REFLEX;
        }
        if (CyberdeckTier.fromStack(stack) != null) {
            return INTELLIGENCE;
        }

        // Оптика (Голова)
        KiroshiType kiroshi = KiroshiType.fromStack(stack);
        if (kiroshi != null) {
            return kiroshi == KiroshiType.SENTRY ? INTELLIGENCE : COOL;
        }

        // Руки
        if (MantisVariant.fromStack(stack) != null) return REFLEX;
        if (GorillaVariant.fromStack(stack) != null) return BODY;
        if (MonowireVariant.fromStack(stack) != null) return INTELLIGENCE;
        if (PlsVariant.fromStack(stack) != null) return TECH;

        // Кожа
        SkinImplantType skin = SkinImplantType.fromStack(stack);
        if (skin != null) {
            return switch (skin) {
                case CARAPACE -> BODY;
                case NANO_PLATING -> TECH;
                case COGNITIVE_MESH -> INTELLIGENCE;
            };
        }

        // Скелет
        SkeletonImplantType skel = SkeletonImplantType.fromStack(stack);
        if (skel != null) {
            return switch (skel) {
                case RAM_RECOUP -> INTELLIGENCE;
                case DENSE_MARROW -> REFLEX;
                case EPIMORPHIC_SKELETON -> BODY;
            };
        }

        // Ноги
        if (stack.is(ModItems.FORTIFIED_ANKLES)) return BODY;
        if (stack.is(ModItems.LEEROY_LIGAMENT_SYSTEM)) return REFLEX;

        return TECH;
    }
}
