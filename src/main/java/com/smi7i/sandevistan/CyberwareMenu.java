package com.smi7i.sandevistan;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Контейнер-меню Кибердеки (CyberwareMenu):
 * - Слоты 0..3: 4 слота киберимплантов (BACK, HEAD, ARMS, LEGS) поверх ImplantContainer / ModAttachments;
 * - Слоты 4..30: 27 ячеек основного инвентаря игрока;
 * - Слоты 31..39: 9 ячеек хотбара игрока.
 */
public class CyberwareMenu extends AbstractContainerMenu {
    public static final MenuType<CyberwareMenu> TYPE = Registry.register(
            BuiltInRegistries.MENU,
            Sandevistan.id("cyberware"),
            new MenuType<>(CyberwareMenu::new, FeatureFlags.VANILLA_SET)
    );

    public static final int SCREEN_WIDTH = 344;
    public static final int SCREEN_HEIGHT = 228;

    // Координаты 6 слотов имплантов (симметричная раскладка 3 слева + 3 справа) вокруг 3D-модели персонажа
    public static final int ARMS_X = 94;
    public static final int ARMS_Y = 30;
    public static final int BACK_X = 94;
    public static final int BACK_Y = 68;
    public static final int SKELETON_X = 94;
    public static final int SKELETON_Y = 106;
    public static final int HEAD_X = 244;
    public static final int HEAD_Y = 30;
    public static final int SKIN_X = 244;
    public static final int SKIN_Y = 68;
    public static final int LEGS_X = 244;
    public static final int LEGS_Y = 106;
    // Быстрый слот расходников [X] справа от нижнего ряда слотов
    public static final int CONSUMABLE_X = 276;
    public static final int CONSUMABLE_Y = 106;

    // Координаты блока инвентаря 9x3 + хотбара 9x1 внизу экрана
    public static final int INV_X = 92;
    public static final int INV_Y = 148;
    public static final int HOTBAR_Y = 206;

    public static final int IMPLANT_START = 0;
    public static final int IMPLANT_END = 6; // 0=BACK, 1=HEAD, 2=ARMS, 3=LEGS, 4=SKIN, 5=SKELETON
    public static final int CONSUMABLE_SLOT_INDEX = 6;
    public static final int INV_START = 7;
    public static final int INV_END = 34;
    public static final int HOTBAR_START = 34;
    public static final int HOTBAR_END = 43;

    private final ImplantContainer implants;
    private final QuickConsumableContainer consumables;

    public CyberwareMenu(int containerId, Inventory playerInventory) {
        super(TYPE, containerId);
        this.implants = new ImplantContainer(playerInventory.player);
        this.consumables = new QuickConsumableContainer(playerInventory.player);

        // Порядок 0..5 соответствует ImplantSlot.Kind: BACK(0), HEAD(1), ARMS(2), LEGS(3), SKIN(4), SKELETON(5)
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.BACK, BACK_X, BACK_Y));
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.HEAD, HEAD_X, HEAD_Y));
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.ARMS, ARMS_X, ARMS_Y));
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.LEGS, LEGS_X, LEGS_Y));
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.SKIN, SKIN_X, SKIN_Y));
        this.addSlot(new ImplantSlot(implants, ImplantSlot.Kind.SKELETON, SKELETON_X, SKELETON_Y));
        // Слот 6: Быстрый слот расходников [X]
        this.addSlot(new QuickConsumableSlot(consumables, CONSUMABLE_X, CONSUMABLE_Y));

        // 27 слотов основного инвентаря (3 ряда по 9)
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                this.addSlot(new Slot(playerInventory, col + row * 9 + 9, INV_X + col * 18, INV_Y + row * 18));
            }
        }

        // 9 слотов хотбара
        for (int col = 0; col < 9; col++) {
            this.addSlot(new Slot(playerInventory, col, INV_X + col * 18, HOTBAR_Y));
        }
    }

    public static void init() {
        // Триггерим статическую регистрацию MenuType
    }

    public static void openFor(ServerPlayer player) {
        if (player.isSpectator() || !player.isAlive()) return;
        player.openMenu(new SimpleMenuProvider(
                (syncId, inv, p) -> new CyberwareMenu(syncId, inv),
                Component.translatable("screen.sandevistan.cyberware")
        ));
    }

    public static int slotX(ImplantSlot.Kind kind) {
        return switch (kind) {
            case BACK -> BACK_X;
            case HEAD -> HEAD_X;
            case ARMS -> ARMS_X;
            case LEGS -> LEGS_X;
            case SKIN -> SKIN_X;
            case SKELETON -> SKELETON_X;
        };
    }

    public static int slotY(ImplantSlot.Kind kind) {
        return switch (kind) {
            case BACK -> BACK_Y;
            case HEAD -> HEAD_Y;
            case ARMS -> ARMS_Y;
            case LEGS -> LEGS_Y;
            case SKIN -> SKIN_Y;
            case SKELETON -> SKELETON_Y;
        };
    }

    @Override
    public boolean stillValid(Player player) {
        return player.isAlive();
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = this.slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;

        ItemStack stack = slot.getItem();
        ItemStack original = stack.copy();

        if (index < INV_START) {
            // Из слота импланта или быстрого слота расходников -> в инвентарь / хотбар
            if (!this.moveItemStackTo(stack, INV_START, HOTBAR_END, true)) {
                return ItemStack.EMPTY;
            }
        } else {
            // Из инвентаря: быстрые расходники (ингаляторы / иммуноблокатор) -> в быстрый слот [X]
            if (QuickConsumableSlot.isQuickConsumable(stack)) {
                if (this.moveItemStackTo(stack, CONSUMABLE_SLOT_INDEX, CONSUMABLE_SLOT_INDEX + 1, false)) {
                    // перенесено успешно
                } else if (index < INV_END) {
                    if (!this.moveItemStackTo(stack, HOTBAR_START, HOTBAR_END, false)) return ItemStack.EMPTY;
                } else if (!this.moveItemStackTo(stack, INV_START, INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            } else {
                // Если предмет подходит под один из 6 слотов имплантов и не превышает лимит нагрузки
                int targetImplant = targetLocalSlotFor(stack);
                if (targetImplant >= 0 && !this.slots.get(targetImplant).hasItem()
                        && CyberwareCapacity.canEquipInSlot(player, ImplantSlot.Kind.values()[targetImplant], stack)) {
                    if (!this.moveItemStackTo(stack, targetImplant, targetImplant + 1, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (index < INV_END) {
                    if (!this.moveItemStackTo(stack, HOTBAR_START, HOTBAR_END, false)) {
                        return ItemStack.EMPTY;
                    }
                } else if (!this.moveItemStackTo(stack, INV_START, INV_END, false)) {
                    return ItemStack.EMPTY;
                }
            }
        }

        if (stack.isEmpty()) {
            slot.setByPlayer(ItemStack.EMPTY, original);
        } else {
            slot.setChanged();
        }
        if (stack.getCount() == original.getCount()) {
            return ItemStack.EMPTY;
        }
        slot.onTake(player, stack);
        return original;
    }

    private static int targetLocalSlotFor(ItemStack stack) {
        if (stack.is(ImplantSlot.IMPLANTS)) return 0;          // BACK
        if (stack.is(ImplantSlot.HEAD_IMPLANTS)) return 1;     // HEAD
        if (stack.is(ImplantSlot.ARMS_IMPLANTS)) return 2;     // ARMS
        if (stack.is(ImplantSlot.LEGS_IMPLANTS)) return 3;     // LEGS
        if (stack.is(ImplantSlot.SKIN_IMPLANTS)) return 4;     // SKIN
        if (stack.is(ImplantSlot.SKELETON_IMPLANTS)) return 5; // SKELETON
        return -1;
    }
}
