package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.client.CyberwareDeferredTooltip;
import com.smi7i.sandevistan.client.CyberwareTooltipCard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Позволяет отрисовывать кастомную карточку киберимпланта Cyberpunk 2077 на верхнем слое
 * отложенного тултипа (deferredTooltip -> extractDeferredElements -> nextStratum),
 * а также перехватывает прямые вызовы setTooltipForNextFrame(Font, ItemStack, int, int).
 */
@Mixin(GuiGraphicsExtractor.class)
public abstract class GuiGraphicsExtractorMixin implements CyberwareDeferredTooltip {
    @Shadow @Final private Minecraft minecraft;
    @Shadow @Nullable private Runnable deferredTooltip;

    @Override
    public void sandevistan$setCyberwareTooltip(ItemStack stack, boolean equipped, int mouseX, int mouseY) {
        if (stack == null || stack.isEmpty()) return;
        ItemStack snapshot = stack.copy();
        GuiGraphicsExtractor self = (GuiGraphicsExtractor) (Object) this;
        this.deferredTooltip = () -> CyberwareTooltipCard.render(self, this.minecraft.font, snapshot, equipped, mouseX, mouseY);
    }

    @Inject(
            method = "setTooltipForNextFrame(Lnet/minecraft/client/gui/Font;Lnet/minecraft/world/item/ItemStack;II)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void sandevistan$interceptDirectItemTooltip(Font font, ItemStack stack, int mouseX, int mouseY, CallbackInfo ci) {
        if (stack != null && !stack.isEmpty() && ImplantSlot.isAnyImplant(stack)) {
            boolean equipped = sandevistan$isReferenceEquipped(this.minecraft.player, stack);
            sandevistan$setCyberwareTooltip(stack, equipped, mouseX, mouseY);
            ci.cancel();
        }
    }

    @Unique
    private static boolean sandevistan$isReferenceEquipped(@Nullable Player player, ItemStack stack) {
        if (player == null) return false;
        for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
            if (CyberwareCapacity.getSlotItem(player, kind) == stack) {
                return true;
            }
        }
        return false;
    }
}
