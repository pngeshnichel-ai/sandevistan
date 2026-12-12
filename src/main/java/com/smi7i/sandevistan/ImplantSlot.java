package com.smi7i.sandevistan;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

public class ImplantSlot extends Slot {
    /** Номера слотов имплантов в меню инвентаря игрока (после 46 стандартных: 0..45). */
    public static final int MENU_INDEX = 46;      // Спина (Сандевистан / Кибердека)
    public static final int HEAD_MENU_INDEX = 47; // Голова
    public static final int ARMS_MENU_INDEX = 48; // Руки
    public static final int LEGS_MENU_INDEX = 49;     // Ноги
    public static final int SKIN_MENU_INDEX = 50;     // Кожа (подкожная броня)
    public static final int SKELETON_MENU_INDEX = 51; // Скелет

    public static final int FIRST_MENU_INDEX = MENU_INDEX;
    public static final int LAST_MENU_INDEX = SKELETON_MENU_INDEX;

    /** Базовая X-координата колонки имплантов слева от инвентаря выживания. */
    public static final int SURVIVAL_COL_X = -22;

    /** Места слотов на вкладке инвентаря в творческом режиме (справа от брони). */
    public static final int CREATIVE_X = 127;
    public static final int CREATIVE_Y = 20;

    public static final TagKey<Item> IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "implants"));
    public static final TagKey<Item> HEAD_IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "head_implants"));
    public static final TagKey<Item> ARMS_IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "arms_implants"));
    public static final TagKey<Item> LEGS_IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "legs_implants"));
    public static final TagKey<Item> SKIN_IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "skin_implants"));
    public static final TagKey<Item> SKELETON_IMPLANTS =
            TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath("sandevistan", "skeleton_implants"));

    /** Порядок констант строго соответствует индексам 0..5 в ImplantContainer / CyberwareMenu! */
    public enum Kind {
        BACK(0, MENU_INDEX, SURVIVAL_COL_X, 26, CREATIVE_X, CREATIVE_Y, IMPLANTS, "slot.sandevistan.implant.back"),
        HEAD(1, HEAD_MENU_INDEX, SURVIVAL_COL_X, 8, 147, 5, HEAD_IMPLANTS, "slot.sandevistan.implant.head"),
        ARMS(2, ARMS_MENU_INDEX, SURVIVAL_COL_X, 44, 147, 27, ARMS_IMPLANTS, "slot.sandevistan.implant.arms"),
        LEGS(3, LEGS_MENU_INDEX, SURVIVAL_COL_X, 62, 167, 20, LEGS_IMPLANTS, "slot.sandevistan.implant.legs"),
        SKIN(4, SKIN_MENU_INDEX, SURVIVAL_COL_X, 80, 167, 42, SKIN_IMPLANTS, "slot.sandevistan.implant.skin"),
        SKELETON(5, SKELETON_MENU_INDEX, SURVIVAL_COL_X, 98, 127, 42, SKELETON_IMPLANTS, "slot.sandevistan.implant.skeleton");

        public final int containerIndex;
        public final int menuIndex;
        public final int survivalX;
        public final int survivalY;
        public final int creativeX;
        public final int creativeY;
        public final TagKey<Item> tag;
        public final String labelKey;

        Kind(int containerIndex, int menuIndex, int survivalX, int survivalY,
             int creativeX, int creativeY, TagKey<Item> tag, String labelKey) {
            this.containerIndex = containerIndex;
            this.menuIndex = menuIndex;
            this.survivalX = survivalX;
            this.survivalY = survivalY;
            this.creativeX = creativeX;
            this.creativeY = creativeY;
            this.tag = tag;
            this.labelKey = labelKey;
        }

        public net.minecraft.network.chat.Component displayLabel() {
            return net.minecraft.network.chat.Component.translatable(this.labelKey);
        }
    }

    private final Kind kind;

    public ImplantSlot(Container container, Kind kind) {
        super(container, kind.containerIndex, kind.survivalX, kind.survivalY);
        this.kind = kind;
    }

    public ImplantSlot(Container container, Kind kind, int x, int y) {
        super(container, kind.containerIndex, x, y);
        this.kind = kind;
    }

    public ImplantSlot(Container container, int x, int y) {
        super(container, 0, x, y);
        this.kind = Kind.BACK;
    }

    public Kind getKind() {
        return kind;
    }

    /** Сдвигает колонку левее, если в инвентаре выживания открыта книга рецептов. */
    public static int survivalColumnX(int leftPos, int screenWidth) {
        boolean recipeBookOpen = leftPos > (screenWidth - 176) / 2 + 1;
        return recipeBookOpen ? -173 : SURVIVAL_COL_X;
    }

    public static boolean isImplant(ItemStack stack) {
        return stack.is(IMPLANTS);
    }

    public static boolean isAnyImplant(ItemStack stack) {
        return stack.is(IMPLANTS) || stack.is(HEAD_IMPLANTS) || stack.is(ARMS_IMPLANTS)
                || stack.is(LEGS_IMPLANTS) || stack.is(SKIN_IMPLANTS) || stack.is(SKELETON_IMPLANTS);
    }

    public static int targetMenuIndexFor(ItemStack stack) {
        if (stack.is(IMPLANTS)) return MENU_INDEX;
        if (stack.is(HEAD_IMPLANTS)) return HEAD_MENU_INDEX;
        if (stack.is(ARMS_IMPLANTS)) return ARMS_MENU_INDEX;
        if (stack.is(LEGS_IMPLANTS)) return LEGS_MENU_INDEX;
        if (stack.is(SKIN_IMPLANTS)) return SKIN_MENU_INDEX;
        if (stack.is(SKELETON_IMPLANTS)) return SKELETON_MENU_INDEX;
        return -1;
    }

    public static boolean isValidForMenuIndex(int menuIndex, ItemStack stack) {
        for (Kind k : Kind.values()) {
            if (k.menuIndex == menuIndex) {
                return stack.is(k.tag);
            }
        }
        return false;
    }

    @Override
    public boolean mayPlace(ItemStack stack) {
        if (!stack.is(kind.tag)) return false;
        if (this.container instanceof ImplantContainer ic) {
            return CyberwareCapacity.canEquipInSlot(ic.getPlayer(), kind, stack);
        }
        return true;
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }
}