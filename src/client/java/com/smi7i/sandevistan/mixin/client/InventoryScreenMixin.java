package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.client.HoloUi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Отрисовка компактной кнопки «КИБЕРДЕКА» в правом верхнем углу обычного инвентаря.
 * Клик по кнопке перехватывается в AbstractContainerScreenMixin (т.к. InventoryScreen наследует mouseClicked).
 */
@Mixin(InventoryScreen.class)
public abstract class InventoryScreenMixin {
    @Unique private static final int BTN_W = 60;
    @Unique private static final int BTN_H = 14;

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void sandevistan$drawCyberwareButton(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        int bx = acc.sandevistan$getLeftPos() + 176 - BTN_W;
        int by = acc.sandevistan$getTopPos() - BTN_H - 3;
        boolean hovered = mouseX >= bx && mouseX < bx + BTN_W && mouseY >= by && mouseY < by + BTN_H;
        int accent = hovered ? 0x2CE8F5 : 0xD82B3E;

        HoloUi.glow(g, bx, by, bx + BTN_W, by + BTN_H, accent, hovered ? 0.24F : 0.12F, 2);
        g.fill(bx, by, bx + BTN_W, by + BTN_H, hovered ? 0xE8101C24 : 0xDC12090F);
        g.fill(bx, by, bx + BTN_W, by + 1, HoloUi.argb(0.90F, accent));
        g.fill(bx, by + BTN_H - 1, bx + BTN_W - 3, by + BTN_H, HoloUi.argb(0.70F, accent));
        g.fill(bx, by, bx + 2, by + BTN_H, HoloUi.argb(0.95F, accent));
        g.fill(bx + BTN_W - 1, by, bx + BTN_W, by + BTN_H - 3, HoloUi.argb(0.70F, accent));

        Minecraft mc = Minecraft.getInstance();
        String label = net.minecraft.network.chat.Component.translatable("ui.sandevistan.button.cyberware").getString();
        float scale = 0.72F;
        int tw = Math.round(mc.font.width(label) * scale);
        g.pose().pushMatrix();
        g.pose().translate(bx + (BTN_W - tw) * 0.5F + 1.0F, by + 4.0F);
        g.pose().scale(scale, scale);
        HoloUi.text(g, mc.font, label, 0, 0, hovered ? 0x2CE8F5 : 0xFFE6EA, 0.95F);
        g.pose().popMatrix();
    }
}
