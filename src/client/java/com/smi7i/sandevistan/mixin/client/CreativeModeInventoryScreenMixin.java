package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.ModCreativeCategory;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.OpenCyberwarePayload;
import com.smi7i.sandevistan.client.CyberpunkCreativeUi;
import com.smi7i.sandevistan.client.HoloUi;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * - Компактная кнопка «ИМПЛАНТЫ» на вкладке инвентаря и на фирменной вкладке мода в творческом режиме;
 * - Полное оформление вкладки мода (фон, сетка слотов, скроллбар, заголовок и ярлык вкладки) в стиле Cyberpunk 2077.
 */
@Mixin(value = CreativeModeInventoryScreen.class, priority = 1100)
public abstract class CreativeModeInventoryScreenMixin {
    @Shadow private float scrollOffs;

    @Shadow private boolean canScroll() { return false; }

    @Shadow private int getTabX(CreativeModeTab tab) { return 0; }

    @Unique private static final int BTN_W = 60;
    @Unique private static final int BTN_H = 14;

    @Unique
    private boolean sandevistan$isCyberwareTabOpen() {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        return CyberpunkCreativeUi.isCyberwareTab(self.getSelectedTab());
    }

    @Unique
    private boolean sandevistan$showCyberwareButton() {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        return self.isInventoryOpen() || sandevistan$isCyberwareTabOpen();
    }

    @Unique
    private int sandevistan$btnX() {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        return acc.sandevistan$getLeftPos() + 195 - BTN_W;
    }

    @Unique
    private int sandevistan$btnY() {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        return acc.sandevistan$getTopPos() - BTN_H - 30;
    }

    /**
     * Заменяет стандартную серую текстуру окна и скроллбар на киберпанк-панель
     * ровно перед тем, как поверх окна нарисуется активный ярлык вкладки.
     */
    @Inject(
            method = "extractBackground",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/client/gui/screens/inventory/CreativeModeInventoryScreen;extractTabButton(Lnet/minecraft/client/gui/GuiGraphicsExtractor;IILnet/minecraft/world/item/CreativeModeTab;)V",
                    ordinal = 1
            )
    )
    private void sandevistan$drawCyberpunkBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        if (!sandevistan$isCyberwareTabOpen()) return;
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        CyberpunkCreativeUi.drawCreativeWindow(
                g, self, acc.sandevistan$getLeftPos(), acc.sandevistan$getTopPos(),
                mouseX, mouseY, this.scrollOffs, this.canScroll()
        );
    }

    /** Отменяет стандартный тёмно-серый заголовок вкладки — наш неоновый заголовок рисуется в drawCreativeWindow. */
    @Inject(method = "extractLabels", at = @At("HEAD"), cancellable = true)
    private void sandevistan$hideVanillaLabelOnCyberTab(GuiGraphicsExtractor g, int xm, int ym, CallbackInfo ci) {
        if (sandevistan$isCyberwareTabOpen()) {
            ci.cancel();
        }
    }

    /** Стилизует сам ярлык вкладки мода в верхнем/нижнем ряду вкладок креатива. */
    @Inject(method = "extractTabButton", at = @At("HEAD"), cancellable = true)
    private void sandevistan$drawCyberTabButton(GuiGraphicsExtractor g, int mouseX, int mouseY, CreativeModeTab tab, CallbackInfo ci) {
        if (!CyberpunkCreativeUi.isCyberwareTab(tab)) return;
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        // Уважаем постраничное отображение Fabric API
        if (!self.getTabsOnPage(self.getCurrentPage()).contains(tab)) return;

        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        boolean selected = self.getSelectedTab() == tab;
        boolean isTop = tab.row() == CreativeModeTab.Row.TOP;
        int x = acc.sandevistan$getLeftPos() + this.getTabX(tab);
        int y = acc.sandevistan$getTopPos() - (isTop ? 28 : -(136 - 4));
        CyberpunkCreativeUi.drawCyberTabButton(g, tab, selected, x, y, isTop, mouseX, mouseY);
        ci.cancel();
    }

    /** При выборе нашей вкладки применяем фильтр текущей внутренней подвкладки (не затрагивая поиск и другие вкладки). */
    @Inject(method = "selectTab", at = @At("TAIL"))
    private void sandevistan$filterItemsOnSelectTab(CreativeModeTab tab, CallbackInfo ci) {
        if (CyberpunkCreativeUi.isCyberwareTab(tab)) {
            sandevistan$applySubTabFilter();
        }
    }

    @Unique
    private void sandevistan$applySubTabFilter() {
        CreativeModeInventoryScreen self = (CreativeModeInventoryScreen) (Object) this;
        var menu = self.getMenu();
        menu.items.clear();
        for (ItemStack stack : ModItems.CYBERWARE_TAB.getDisplayItems()) {
            if (CyberpunkCreativeUi.matchesActiveCategory(stack)) {
                menu.items.add(stack);
            }
        }
        this.scrollOffs = 0.0F;
        menu.scrollTo(0.0F);
    }

    @Inject(method = "extractBackground", at = @At("TAIL"))
    private void sandevistan$drawCyberwareButton(GuiGraphicsExtractor g, int mouseX, int mouseY, float a, CallbackInfo ci) {
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
        if (sandevistan$isCyberwareTabOpen()) {
            CyberpunkCreativeUi.drawSubTabButtons(g, acc.sandevistan$getLeftPos(), acc.sandevistan$getTopPos(), mouseX, mouseY);
        }
        if (!sandevistan$showCyberwareButton()) return;
        int bx = sandevistan$btnX();
        int by = sandevistan$btnY();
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

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void sandevistan$clickCyberwareButton(MouseButtonEvent event, boolean doubleClick,
                                                  CallbackInfoReturnable<Boolean> cir) {
        if (event.button() != 0) return;

        // 1. Клик по одной из 3 боковых подвкладок («Киберимпланты» / «Edgerunners» / «Другое»)
        if (sandevistan$isCyberwareTabOpen()) {
            AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) (Object) this;
            ModCreativeCategory hit = CyberpunkCreativeUi.hitTestSubTab(
                    acc.sandevistan$getLeftPos(), acc.sandevistan$getTopPos(), event.x(), event.y());
            if (hit != null) {
                if (hit != CyberpunkCreativeUi.getActiveCategory()) {
                    CyberpunkCreativeUi.setActiveCategory(hit);
                    sandevistan$applySubTabFilter();
                    Minecraft mc = Minecraft.getInstance();
                    if (mc.player != null) {
                        mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 1.38F);
                    }
                }
                cir.setReturnValue(true);
                return;
            }
        }

        // 2. Клик по кнопке «ИМПЛАНТЫ»
        if (!sandevistan$showCyberwareButton()) return;
        int bx = sandevistan$btnX();
        int by = sandevistan$btnY();
        if (event.x() >= bx && event.x() < bx + BTN_W && event.y() >= by && event.y() < by + BTN_H) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 1.35F);
            }
            ClientPlayNetworking.send(new OpenCyberwarePayload());
            cir.setReturnValue(true);
        }
    }
}
