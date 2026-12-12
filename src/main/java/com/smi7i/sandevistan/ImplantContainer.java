package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

public class ImplantContainer implements Container {
    private final Player player;

    public ImplantContainer(Player player) {
        this.player = player;
    }

    public Player getPlayer() {
        return player;
    }

    private AttachmentType<ItemStack> attachmentFor(int slot) {
        return switch (slot) {
            case 1 -> ModAttachments.HEAD_IMPLANT;
            case 2 -> ModAttachments.ARMS_IMPLANT;
            case 3 -> ModAttachments.LEGS_IMPLANT;
            case 4 -> ModAttachments.SKIN_IMPLANT;
            case 5 -> ModAttachments.SKELETON_IMPLANT;
            default -> ModAttachments.IMPLANT;
        };
    }

    @Override
    public int getContainerSize() {
        return 6;
    }

    @Override
    public boolean isEmpty() {
        for (int i = 0; i < 6; i++) {
            if (!getItem(i).isEmpty()) return false;
        }
        return true;
    }

    @Override
    public ItemStack getItem(int slot) {
        return player.getAttachedOrCreate(attachmentFor(slot));
    }

    @Override
    public ItemStack removeItem(int slot, int amount) {
        ItemStack stack = getItem(slot);
        if (stack.isEmpty()) return ItemStack.EMPTY;
        ItemStack result = stack.split(amount);
        setItem(slot, stack);
        return result;
    }

    @Override
    public ItemStack removeItemNoUpdate(int slot) {
        ItemStack stack = getItem(slot);
        setItem(slot, ItemStack.EMPTY);
        return stack;
    }

    @Override
    public void setItem(int slot, ItemStack stack) {
        player.setAttached(attachmentFor(slot), stack);
    }

    @Override
    public void setChanged() {
    }

    @Override
    public boolean stillValid(Player p) {
        return true;
    }

    @Override
    public void clearContent() {
        for (int i = 0; i < 6; i++) {
            setItem(i, ItemStack.EMPTY);
        }
    }
}