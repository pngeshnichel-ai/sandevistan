package com.smi7i.sandevistan.client;

import net.minecraft.world.item.ItemStack;

/**
 * Duck-интерфейс для GuiGraphicsExtractor, позволяющий запланировать отрисовку
 * кастомной карточки киберимпланта на верхнем слое отложенных тултипов (deferredTooltip).
 */
public interface CyberwareDeferredTooltip {
    void sandevistan$setCyberwareTooltip(ItemStack stack, boolean equipped, int mouseX, int mouseY);
}
