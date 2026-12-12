package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.CyberwareMenu;
import com.smi7i.sandevistan.FortifiedAnklesServer;
import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.LeeroyLigamentServer;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.SkeletonImplantServer;
import com.smi7i.sandevistan.SkeletonImplantType;
import com.smi7i.sandevistan.SkinImplantServer;
import com.smi7i.sandevistan.SkinImplantType;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Экран управления киберимплантами в стиле меню Cyberware из Cyberpunk 2077 2.0:
 * - Тёмный полупрозрачный красно-обсидиановый фон с неоновой сеткой;
 * - Крупная 3D-модель игрока в центре со всеми надетыми 3D-имплантами (следит за курсором + вращение 360° мышью);
 * - 4 голографических слота вокруг тела (Руки, ОС/Спина, Оптика/Голова, Ноги) с выносками к частям тела;
 * - Слева вертикальная красно-оранжевая шкала Киберпсихоза / нейронагрузки;
 * - Справа вертикальная бирюзовая шкала Брони и сводка активных бонусов;
 * - Внизу стилизованный инвентарь и хотбар игрока.
 */
public class CyberwareScreen extends AbstractContainerScreen<CyberwareMenu> {
    // Фирменная палитра Cyberpunk 2077 2.0 Cyberware
    private static final int CYAN = 0x2CE8F5;
    private static final int CRIMSON = 0xD82B3E;
    private static final int AMBER = 0xF0B020;
    private static final int RED_HOT = 0xFF3538;
    private static final int BG_DARK = 0x0A070F;
    private static final int SLOT_BG = 0x0C131A;

    // Область 3D-модели персонажа в центре (относительно leftPos/topPos)
    private static final int PREVIEW_X0 = 122;
    private static final int PREVIEW_Y0 = 24;
    private static final int PREVIEW_X1 = 222;
    private static final int PREVIEW_Y1 = 136;

    private float modelYawOffset = 0.0F;
    private boolean draggingModel = false;
    private double lastDragX = 0.0;
    private long limitWarningUntilMs = 0L;
    private int limitWarningProjected = 0;

    private boolean skillsTab = false;
    private final PerkTreeView perkTreeView = new PerkTreeView();
    private int[] savedSlotX;
    private int[] savedSlotY;

    public CyberwareScreen(CyberwareMenu menu, Inventory playerInventory, Component title) {
        super(menu, playerInventory, title, CyberwareMenu.SCREEN_WIDTH, CyberwareMenu.SCREEN_HEIGHT);
        this.inventoryLabelX = -9999;
        this.titleLabelX = -9999;
    }

    @Override
    protected void init() {
        super.init();
        int count = this.menu.slots.size();
        this.savedSlotX = new int[count];
        this.savedSlotY = new int[count];
        for (int i = 0; i < count; i++) {
            this.savedSlotX[i] = this.menu.slots.get(i).x;
            this.savedSlotY[i] = this.menu.slots.get(i).y;
        }
        applyTabSlotVisibility();
    }

    @Override
    public void removed() {
        setSkillsTab(false);
        super.removed();
    }

    private void setSkillsTab(boolean openSkills) {
        if (this.skillsTab == openSkills) return;
        this.skillsTab = openSkills;
        this.draggingModel = false;
        applyTabSlotVisibility();
    }

    private void applyTabSlotVisibility() {
        if (savedSlotX == null) return;
        for (int i = 0; i < this.menu.slots.size() && i < savedSlotX.length; i++) {
            com.smi7i.sandevistan.mixin.client.SlotAccessor acc =
                    (com.smi7i.sandevistan.mixin.client.SlotAccessor) (Object) this.menu.slots.get(i);
            if (skillsTab) {
                acc.sandevistan$setX(-9999);
                acc.sandevistan$setY(-9999);
            } else {
                acc.sandevistan$setX(savedSlotX[i]);
                acc.sandevistan$setY(savedSlotY[i]);
            }
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor graphics, int mouseX, int mouseY) {
        // Все заголовки рисуются в фирменном киберпанк-стиле внутри extractBackground
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (SandevistanInputClient.OPEN_CYBERWARE != null
                && SandevistanInputClient.OPEN_CYBERWARE.matches(event)) {
            this.onClose();
            return true;
        }
        if (skillsTab && perkTreeView.keyPressed(event, this.imageHeight)) {
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        double mx = event.x();
        double my = event.y();

        // Верхняя панель навигации: вкладки [ КИБЕРИМПЛАНТЫ ] и [ НАВЫКИ ] + кнопка [?] гида
        if (event.button() == 0 && my >= this.topPos + 1 && my <= this.topPos + 17) {
            int guideX = this.leftPos + this.imageWidth - 20;
            if (mx >= guideX && mx <= guideX + 14 && my >= this.topPos + 2 && my <= this.topPos + 16) {
                playClick(1.35F);
                Minecraft.getInstance().gui.setScreen(new SandevWelcomeScreen(this));
                return true;
            }
            int hcx = this.leftPos + this.imageWidth / 2;
            if (mx >= hcx - 88 && mx <= hcx - 2) {
                setSkillsTab(false);
                playClick(1.25F);
                return true;
            }
            if (mx >= hcx + 4 && mx <= hcx + 76) {
                setSkillsTab(true);
                playClick(1.38F);
                return true;
            }
        }

        if (skillsTab) {
            perkTreeView.mouseClicked(event, this.leftPos, this.topPos, this.imageWidth, this.imageHeight);
            return true;
        }

        if (isInsidePreview(mx, my)) {
            if (event.button() == 0) {
                if (doubleClick) {
                    modelYawOffset = 0.0F;
                    playClick(1.4F);
                } else {
                    draggingModel = true;
                    lastDragX = mx;
                }
                return true;
            } else if (event.button() == 1) {
                modelYawOffset = 0.0F;
                playClick(1.2F);
                return true;
            }
        }
        // Предупреждение, если игрок пытается положить в слот имплант, превышающий лимит нагрузки
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && event.button() == 0) {
            ItemStack carried = this.menu.getCarried();
            if (!carried.isEmpty() && ImplantSlot.isAnyImplant(carried)) {
                int maxCap = CyberwareCapacity.maxCapacity(mc.player);
                for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
                    int sx = this.leftPos + CyberwareMenu.slotX(kind) - 1;
                    int sy = this.topPos + CyberwareMenu.slotY(kind) - 1;
                    if (mx >= sx && mx < sx + 18 && my >= sy && my < sy + 18 && carried.is(kind.tag)) {
                        int proj = CyberwareCapacity.projectedLoad(mc.player, kind, carried);
                        if (proj > maxCap) {
                            limitWarningUntilMs = System.currentTimeMillis() + 2600L;
                            limitWarningProjected = proj;
                            mc.player.playSound(ModSounds.QUICKHACK_FAIL, 0.70F, 0.80F);
                            return true;
                        }
                    }
                }
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (skillsTab && perkTreeView.mouseScrolled(mouseX, mouseY, scrollY,
                this.leftPos, this.topPos, this.imageWidth, this.imageHeight)) {
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dragX, double dragY) {
        if (skillsTab && perkTreeView.mouseDragged(event, this.imageHeight)) {
            return true;
        }
        if (draggingModel && event.button() == 0) {
            double dx = event.x() - lastDragX;
            lastDragX = event.x();
            modelYawOffset = (modelYawOffset + (float) (dx * 1.65)) % 360.0F;
            return true;
        }
        return super.mouseDragged(event, dragX, dragY);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        if (skillsTab && perkTreeView.mouseReleased(event)) {
            return true;
        }
        if (draggingModel && event.button() == 0) {
            draggingModel = false;
            return true;
        }
        return super.mouseReleased(event);
    }

    private boolean isInsidePreview(double mx, double my) {
        return mx >= this.leftPos + PREVIEW_X0 && mx <= this.leftPos + PREVIEW_X1
                && my >= this.topPos + PREVIEW_Y0 && my <= this.topPos + PREVIEW_Y1;
    }

    private void playClick(float pitch) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, pitch);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 19);

        // Полноэкранная тёмно-бордовая виньетка
        g.fillGradient(0, 0, this.width, this.height, 0xCC16080E, 0xD806050A);

        int x0 = this.leftPos;
        int y0 = this.topPos;
        int x1 = x0 + this.imageWidth;
        int y1 = y0 + this.imageHeight;

        // Главный корпус терминала Кибердеки
        HoloUi.glow(g, x0, y0, x1, y1, CRIMSON, 0.14F * flick, 4);
        g.fillGradient(x0, y0, x1, y1, 0xEC160A11, 0xF0090710);

        // Тонкая неоновая сетка на фоне
        int gridCol = HoloUi.argb(0.06F, CRIMSON);
        for (int gx = x0 + 16; gx < x1; gx += 16) {
            g.fill(gx, y0 + 18, gx + 1, y1 - 2, gridCol);
        }
        for (int gy = y0 + 24; gy < y1; gy += 16) {
            g.fill(x0 + 2, gy, x1 - 2, gy + 1, gridCol);
        }

        // Внешняя рамка и скошенные угловые акценты
        int borderCol = HoloUi.argb(0.55F * flick, CRIMSON);
        g.fill(x0, y0, x1, y0 + 1, borderCol);
        g.fill(x0, y1 - 1, x1, y1, borderCol);
        g.fill(x0, y0, x0 + 1, y1, borderCol);
        g.fill(x1 - 1, y0, x1, y1, borderCol);
        // Яркие бирюзовые уголки
        int corner = HoloUi.argb(0.95F * flick, CYAN);
        g.fill(x0, y0, x0 + 10, y0 + 2, corner);
        g.fill(x0, y0, x0 + 2, y0 + 10, corner);
        g.fill(x1 - 10, y1 - 2, x1, y1, corner);
        g.fill(x1 - 2, y1 - 10, x1, y1, corner);

        // ===== Верхняя панель навигации: [ КИБЕРИМПЛАНТЫ ] и [ НАВЫКИ ] =====
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 17, 0xD012070C);
        g.fill(x0 + 1, y0 + 17, x1 - 1, y0 + 18, HoloUi.argb(0.65F, CRIMSON));
        int hcx = x0 + this.imageWidth / 2;

        String tabCyber = Component.translatable("ui.sandevistan.tab.cyberware").getString();
        String tabSkills = Component.translatable("ui.sandevistan.tab.skills").getString();
        int cyberW = Math.round(this.font.width(tabCyber) * 0.78F);
        int skillsW = Math.round(this.font.width(tabSkills) * 0.78F);
        int cyberX = hcx - 45 - cyberW / 2;
        int skillsX = hcx + 40 - skillsW / 2;

        drawSmallText(g, tabCyber, cyberX, y0 + 5, !skillsTab ? CYAN : 0x9C4452, !skillsTab ? flick : 0.80F, 0.78F);
        drawSmallText(g, tabSkills, skillsX, y0 + 5, skillsTab ? CYAN : 0x9C4452, skillsTab ? flick : 0.80F, 0.78F);
        if (!skillsTab) {
            g.fill(hcx - 86, y0 + 16, hcx - 4, y0 + 18, HoloUi.argb(0.95F, CYAN));
        } else {
            g.fill(hcx + 6, y0 + 16, hcx + 74, y0 + 18, HoloUi.argb(0.95F, CYAN));
        }
        // Золотой индикатор свободных очков навыков рядом со вкладкой «НАВЫКИ»
        Minecraft mcTop = Minecraft.getInstance();
        int freePts = com.smi7i.sandevistan.PerkManager.get(mcTop.player).perkPoints();
        if (freePts > 0) {
            String badge = "+" + freePts;
            drawSmallText(g, badge, skillsX + skillsW + 3, y0 + 5, AMBER, 0.96F * flick, 0.62F);
        }

        // Боковые тех-метки в шапке + кнопка [?] приветственного гида
        drawSmallText(g, "ARASAKA OS // v2.6", x0 + 8, y0 + 6, CRIMSON, 0.72F, 0.66F);
        String closeHint = "[" + HoloUi.key(SandevistanInputClient.OPEN_CYBERWARE) + " / ESC]";
        int guideX = x1 - 20;
        int guideY = y0 + 3;
        boolean guideHover = mouseX >= guideX && mouseX <= guideX + 14 && mouseY >= guideY && mouseY <= guideY + 12;
        g.fill(guideX, guideY, guideX + 14, guideY + 12, guideHover ? 0xE0142C36 : 0xB80E161E);
        int gCol = HoloUi.argb(guideHover ? 0.98F : 0.72F, guideHover ? AMBER : CYAN);
        g.fill(guideX, guideY, guideX + 14, guideY + 1, gCol);
        g.fill(guideX, guideY + 11, guideX + 14, guideY + 12, gCol);
        g.fill(guideX, guideY, guideX + 1, guideY + 12, gCol);
        g.fill(guideX + 13, guideY, guideX + 14, guideY + 12, gCol);
        drawSmallText(g, "?", guideX + 5, guideY + 3, guideHover ? AMBER : CYAN, 0.98F * flick, 0.72F);
        drawSmallText(g, closeHint, guideX - Math.round(this.font.width(closeHint) * 0.68F) - 6, y0 + 6, CYAN, 0.72F, 0.68F);

        // Если активна вкладка «НАВЫКИ» — рисуем общее древо 5 характеристик персонажа
        if (skillsTab) {
            perkTreeView.render(g, this.font, x0, y0, this.imageWidth, this.imageHeight, mouseX, mouseY, now, flick);
            return;
        }

        // ===== Центральный голографический пьедестал и 3D-модель игрока =====
        drawCenterPreview(g, x0, y0, mouseX, mouseY, now, flick);

        // ===== Линии-выноски и 6 слотов имплантов вокруг тела (3 слева + 3 справа) =====
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.ARMS, Component.translatable("ui.sandevistan.slot.arms").getString(), x0 + 150, y0 + 62, 12, true, now, flick);
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.BACK, Component.translatable("ui.sandevistan.slot.os").getString(), x0 + 168, y0 + 52, 20, true, now, flick);
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.SKELETON, Component.translatable("ui.sandevistan.slot.skeleton").getString(), x0 + 166, y0 + 84, 16, true, now, flick);
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.HEAD, Component.translatable("ui.sandevistan.slot.optics_head").getString(), x0 + 184, y0 + 44, 18, false, now, flick);
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.SKIN, Component.translatable("ui.sandevistan.slot.skin").getString(), x0 + 178, y0 + 74, 24, false, now, flick);
        drawImplantSlotCard(g, x0, y0, ImplantSlot.Kind.LEGS, Component.translatable("ui.sandevistan.slot.legs").getString(), x0 + 184, y0 + 112, 18, false, now, flick);
        drawConsumableSlotCard(g, x0, y0, now, flick);

        // Камео Капри: если надет cyberdeck_capri, сажаем capri-sit-edge.png прямо на верхнюю рамку слота ОС!
        if (com.smi7i.sandevistan.CyberdeckServer.hasCapri(Minecraft.getInstance().player)) {
            drawCapriSittingOnOsSlot(g, x0, y0, now, flick);
        }

        // ===== Левая вертикальная шкала «НАГРУЗКА» (Cyberware Capacity 0..100%) =====
        drawLeftLoadBar(g, x0 + 10, y0 + 24, 110, now, flick);

        // ===== Правая вертикальная шкала «БРОНЯ» =====
        drawRightArmorBar(g, x1 - 36, y0 + 24, 110, flick);

        // ===== Нижний блок: инвентарь 9x3 + хотбар 9x1 и две боковые сводки =====
        drawBottomInventory(g, x0, y0, flick);
        drawNeuralStatusBox(g, x0 + 8, y0 + 146, 78, 76, flick);
        drawBonusesBox(g, x0 + 258, y0 + 146, 78, 76, flick);

        // Предупреждение о превышении лимита нагрузки (>100%) при попытке установить имплант
        drawCapacityLimitWarning(g, x0, y0, now, flick);
    }

    private void drawCenterPreview(GuiGraphicsExtractor g, int x0, int y0, int mouseX, int mouseY, long now, float flick) {
        int px0 = x0 + PREVIEW_X0;
        int py0 = y0 + PREVIEW_Y0;
        int px1 = x0 + PREVIEW_X1;
        int py1 = y0 + PREVIEW_Y1;
        int pcx = (px0 + px1) / 2;

        // Тёмный голографический фон за персонажем + красное/бирюзовое свечение по центру
        g.fillGradient(px0, py0, px1, py1, 0x701A0810, 0x90070B12);
        HoloUi.scanlines(g, px0, py0, px1, py1, CYAN, 0.65F * flick);

        // Голографический пьедестал под ногами
        g.fill(px0 + 14, py1 - 12, px1 - 14, py1 - 11, HoloUi.argb(0.55F * flick, CYAN));
        g.fill(px0 + 24, py1 - 9, px1 - 24, py1 - 8, HoloUi.argb(0.30F * flick, CRIMSON));

        // 3D-модель игрока (следит за курсором + вращение мышью на 360°)
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            renderRotatablePlayer(g, px0, py0, px1, py1 - 12, 46, 0.06F, mouseX, mouseY, mc.player, modelYawOffset);
        }

        // Подсказка вращения 360°
        String rotHint = String.format("◄ 360° (%d°) ►", Math.round(((modelYawOffset % 360.0F) + 360.0F) % 360.0F));
        int rw = Math.round(this.font.width(rotHint) * 0.62F);
        drawSmallText(g, rotHint, pcx - rw / 2, py1 - 7, draggingModel ? CYAN : 0x7AA8B8, 0.85F, 0.62F);
    }

    /** Камео Капри в CyberwareScreen: capri-sit-edge.png сидит на верхней рамке слота «Операционная система». */
    private void drawCapriSittingOnOsSlot(GuiGraphicsExtractor g, int x0, int y0, long now, float flick) {
        int slotCenterX = x0 + CyberwareMenu.slotX(ImplantSlot.Kind.BACK) + 8;
        int cardTopY = y0 + CyberwareMenu.slotY(ImplantSlot.Kind.BACK) - 3;
        int size = 46;
        int hx = slotCenterX - size / 2;
        // В capri-sit-edge.png ладони и бёдра сидящей Капри лежат на ~63% высоты сверху — сажаем точно на край рамки!
        int hy = cardTopY - Math.round(size * 0.63F);

        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, CapriSprites.SIT_EDGE,
                hx, hy, 0.0F, 0.0F, size, size, CapriSprites.TEX_W, CapriSprites.TEX_H,
                CapriSprites.TEX_W, CapriSprites.TEX_H, HoloUi.argb(0.96F * flick, 0xFFFFFF));
    }

    /**
     * Отрисовка 3D-модели игрока с пользовательским углом вращения yawOffset (360°) и слежением за курсором.
     * Использует живой AvatarRenderState, поэтому Сандевистан на спине, Клинки Богомола и Руки Гориллы видны сразу.
     */
    private static void renderRotatablePlayer(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1,
                                              int size, float yOffset, float mouseX, float mouseY,
                                              LivingEntity entity, float yawOffset) {
        float cx = (x0 + x1) * 0.5F;
        float cy = (y0 + y1) * 0.5F;
        float xAngle = (float) Math.atan((cx - mouseX) / 40.0F);
        float yAngle = (float) Math.atan((cy - mouseY) / 40.0F);

        Quaternionf pose = new Quaternionf().rotateZ(Mth.PI);
        Quaternionf camRot = new Quaternionf().rotateX(yAngle * 18.0F * Mth.DEG_TO_RAD);
        pose.mul(camRot);

        EntityRenderDispatcher dispatcher = Minecraft.getInstance().getEntityRenderDispatcher();
        EntityRenderState state = dispatcher.extractEntity(entity, 1.0F);
        state.lightCoords = 15728880;
        if (state instanceof LivingEntityRenderState living) {
            living.bodyRot = 180.0F + yawOffset + xAngle * 18.0F;
            living.yRot = xAngle * 18.0F;
            living.xRot = -yAngle * 18.0F;
            living.boundingBoxWidth /= living.scale;
            living.boundingBoxHeight /= living.scale;
            living.scale = 1.0F;
        }

        Vector3f trans = new Vector3f(0.0F, entity.getBbHeight() / 2.0F + yOffset, 0.0F);
        g.entity(state, size / entity.getScale(), trans, pose, camRot.conjugate(), x0, y0, x1, y1);
    }

    /** Карточка одного из 4 слотов имплантов с подписью, скошенными углами и выноской к части тела. */
    private void drawImplantSlotCard(GuiGraphicsExtractor g, int x0, int y0, ImplantSlot.Kind kind, String title,
                                     int anchorX, int anchorY, int elbowOffset, boolean leftSide, long now, float flick) {
        int sx = x0 + CyberwareMenu.slotX(kind) - 1;
        int sy = y0 + CyberwareMenu.slotY(kind) - 1;
        int sw = 18;
        int sh = 18;
        boolean filled = this.menu.getSlot(kind.containerIndex).hasItem();

        // Тонкая угловатая линия-выноска от слота к соответствующей части тела персонажа
        int lineStartX = leftSide ? (sx + sw + 2) : (sx - 2);
        int lineStartY = sy + sh / 2;
        int elbowX = leftSide ? (sx + sw + elbowOffset) : (sx - elbowOffset);
        int lineCol = HoloUi.argb((filled ? 0.65F : 0.30F) * flick, filled ? AMBER : CYAN);

        drawHLine(g, lineStartX, elbowX, lineStartY, lineCol);
        drawVLine(g, elbowX, lineStartY, anchorY, lineCol);
        drawHLine(g, elbowX, anchorX, anchorY, lineCol);
        // Точка-узел на теле персонажа
        g.fill(anchorX - 2, anchorY - 2, anchorX + 2, anchorY + 2, HoloUi.argb(0.95F * flick, CYAN));
        g.fill(anchorX - 1, anchorY - 1, anchorX + 1, anchorY + 1, 0xFFFFFFFF);

        // Заголовок категории в стиле Cyberpunk 2077 (защищён от наложения на левую шкалу НАГРУЗКА)
        float labelScale = title.length() > 14 ? 0.52F : 0.60F;
        int tw = Math.round(this.font.width(title) * labelScale);
        int lx = leftSide ? Math.max(x0 + 56, sx + sw + 8 - tw) : sx;
        int ly = sy - 9;
        // Маленький бирюзовый индикатор перед заголовком, если слот занят
        if (filled) {
            g.fill(lx - 4, ly + 2, lx - 2, ly + 4, HoloUi.argb(flick, CYAN));
        }
        drawSmallText(g, title, lx, ly, CRIMSON, 0.95F * flick, labelScale);

        // Фирменная рамка слота (тёмный фон, янтарная левая полоска при заполнении, бирюзовый скошенный угол)
        int cardX0 = sx - 3;
        int cardY0 = sy - 2;
        int cardX1 = sx + sw + 3;
        int cardY1 = sy + sh + 2;
        int accent = filled ? AMBER : CYAN;

        HoloUi.glow(g, cardX0, cardY0, cardX1, cardY1, accent, (filled ? 0.16F : 0.08F) * flick, 2);
        g.fill(cardX0, cardY0, cardX1, cardY1, HoloUi.argb(0.82F, SLOT_BG));
        // Левая яркая полоска ранга (как в Cyberpunk 2077 2.0)
        g.fill(cardX0, cardY0, cardX0 + 2, cardY1, HoloUi.argb(filled ? 0.95F : 0.45F, accent));
        // Тонкий контур
        int frame = HoloUi.argb(filled ? 0.72F : 0.42F, filled ? AMBER : CYAN);
        g.fill(cardX0, cardY0, cardX1, cardY0 + 1, frame);
        g.fill(cardX0, cardY1 - 1, cardX1 - 4, cardY1, frame);
        g.fill(cardX1 - 1, cardY0, cardX1, cardY1 - 4, frame);
        // Скошенный правый нижний бирюзовый уголок
        int cutCol = HoloUi.argb(0.92F * flick, CYAN);
        for (int i = 0; i < 4; i++) {
            g.fill(cardX1 - 1 - i, cardY1 - 4 + i, cardX1 - i, cardY1 - 3 + i, cutCol);
        }

        // Внутренняя ячейка 18x18 (силуэт пустого слота через ImplantSlotUi)
        if (!filled) {
            ImplantSlotUi.draw(g, sx, sy, kind, false, now);
        } else {
            g.fill(sx, sy, sx + sw, sy + sh, 0x45121B22);
        }
    }

    /** Карточка быстрого слота расходников [X] (ингаляторы Максдок / Отскок и Иммуноблокатор). */
    private void drawConsumableSlotCard(GuiGraphicsExtractor g, int x0, int y0, long now, float flick) {
        int sx = x0 + CyberwareMenu.CONSUMABLE_X - 1;
        int sy = y0 + CyberwareMenu.CONSUMABLE_Y - 1;
        int sw = 18;
        int sh = 18;
        boolean filled = this.menu.getSlot(CyberwareMenu.CONSUMABLE_SLOT_INDEX).hasItem();

        String keyStr = HoloUi.key(SandevistanInputClient.USE_CONSUMABLE);
        String label = "[" + keyStr + "]";
        int tw = Math.round(this.font.width(label) * 0.58F);
        int accent = filled ? 0x39FF6A : CYAN;
        drawSmallText(g, label, sx + (sw - tw) / 2, sy - 9, accent, 0.95F * flick, 0.58F);

        int cardX0 = sx - 3;
        int cardY0 = sy - 2;
        int cardX1 = sx + sw + 3;
        int cardY1 = sy + sh + 2;
        HoloUi.glow(g, cardX0, cardY0, cardX1, cardY1, accent, (filled ? 0.16F : 0.08F) * flick, 2);
        g.fill(cardX0, cardY0, cardX1, cardY1, HoloUi.argb(0.84F, SLOT_BG));
        g.fill(cardX0, cardY0, cardX0 + 2, cardY1, HoloUi.argb(filled ? 0.95F : 0.50F, accent));
        int frame = HoloUi.argb(filled ? 0.78F : 0.45F, accent);
        g.fill(cardX0, cardY0, cardX1, cardY0 + 1, frame);
        g.fill(cardX0, cardY1 - 1, cardX1, cardY1, frame);
        g.fill(cardX1 - 1, cardY0, cardX1, cardY1, frame);

        if (!filled) {
            // Силуэт мед-креста ингалятора внутри пустого слота
            g.fill(sx, sy, sx + sw, sy + sh, 0x660B1519);
            int cross = HoloUi.argb(0.42F * flick, 0x39FF6A);
            g.fill(sx + 7, sy + 4, sx + 11, sy + 14, cross);
            g.fill(sx + 4, sy + 7, sx + 14, sy + 11, cross);
        } else {
            g.fill(sx, sy, sx + sw, sy + sh, 0x4512201A);
        }
    }

    /** Левая вертикальная сегментированная шкала «НАГРУЗКА» (Cyberware Capacity 0..maxCapacity%). */
    private void drawLeftLoadBar(GuiGraphicsExtractor g, int x, int y, int height, long now, float flick) {
        Minecraft mc = Minecraft.getInstance();
        int load = CyberwareCapacity.totalLoad(mc.player);
        int maxCap = CyberwareCapacity.maxCapacity(mc.player);
        boolean overloaded = load >= CyberwareCapacity.OVERLOAD_THRESHOLD;
        int previewProj = computeOverLimitPreview(mc.player);
        boolean overLimit = previewProj > maxCap || now < limitWarningUntilMs;

        int totalSegs = 25;
        int overloadSegs = Math.max(5, Math.round(((maxCap - CyberwareCapacity.OVERLOAD_THRESHOLD + 1) / (float) maxCap) * totalSegs));
        int loadSegs = Mth.clamp(Math.round((load / (float) maxCap) * totalSegs), 0, totalSegs);

        drawSmallText(g, Component.translatable("ui.sandevistan.capacity").getString(), x, y - 2, overLimit ? RED_HOT : AMBER, 0.90F, 0.56F);

        int barX = x + 6;
        int barW = 12;
        int segTop = y + 8;
        int segStep = 4;

        for (int i = 0; i < totalSegs; i++) {
            int sy = segTop + (totalSegs - 1 - i) * segStep;
            boolean inOverload = i >= (totalSegs - overloadSegs);
            boolean active = i < loadSegs;
            int col = inOverload ? RED_HOT : AMBER;
            int w = inOverload && active ? barW + 4 : barW;

            if (active) {
                g.fill(barX, sy, barX + w, sy + 2, HoloUi.argb(0.92F * flick, col));
            } else {
                g.fill(barX, sy, barX + barW, sy + 2, HoloUi.argb(0.22F, inOverload ? CRIMSON : AMBER));
            }
        }

        // Выноска с точным % нагрузки (краснеет в зоне перегрузки 81..100% и при превышении лимита)
        int indicatorY = segTop + (totalSegs - Math.max(1, loadSegs)) * segStep;
        String badge = load + "%";
        int bx = barX + barW + 4;
        int bw = Math.round(this.font.width(badge) * 0.62F) + 4;
        int badgeCol = (overLimit || overloaded) ? RED_HOT : AMBER;
        g.fill(bx, indicatorY - 2, bx + bw, indicatorY + 6, HoloUi.argb(0.92F, badgeCol));
        drawSmallText(g, badge, bx + 2, indicatorY, BG_DARK, 1.0F, 0.62F);
    }

    /** Проверяет, превысит ли лимит 100% предмет на курсоре или под курсором в инвентаре. */
    private int computeOverLimitPreview(Player player) {
        if (player == null) return 0;
        ItemStack candidate = this.menu.getCarried();
        if (candidate.isEmpty() && this.hoveredSlot != null && this.hoveredSlot.index >= CyberwareMenu.INV_START) {
            candidate = this.hoveredSlot.getItem();
        }
        if (candidate.isEmpty() || !ImplantSlot.isAnyImplant(candidate)) return 0;
        for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
            if (candidate.is(kind.tag)) {
                return CyberwareCapacity.projectedLoad(player, kind, candidate);
            }
        }
        return 0;
    }

    /** Красное предупреждение в интерфейсе, если выбранный имплант превышает лимит нагрузки игрока. */
    private void drawCapacityLimitWarning(GuiGraphicsExtractor g, int x0, int y0, long now, float flick) {
        Minecraft mc = Minecraft.getInstance();
        int maxCap = CyberwareCapacity.maxCapacity(mc.player);
        int proj = computeOverLimitPreview(mc.player);
        boolean active = proj > maxCap;
        if (!active && now < limitWarningUntilMs) {
            proj = limitWarningProjected;
            active = true;
        }
        if (!active) return;

        float blink = (now / 150) % 2 == 0 ? 1.0F : 0.72F;
        String msg = Component.translatable("ui.sandevistan.capacity_limit_warning", proj, maxCap).getString();
        int cx = x0 + this.imageWidth / 2;
        int wy = y0 + 135;
        int mw = Math.round(this.font.width(msg) * 0.62F) + 10;
        g.fill(cx - mw / 2, wy, cx + mw / 2, wy + 10, HoloUi.argb(0.90F * blink, 0x7A101A));
        g.fill(cx - mw / 2, wy, cx + mw / 2, wy + 1, HoloUi.argb(flick, RED_HOT));
        drawSmallText(g, msg, cx - Math.round(this.font.width(msg) * 0.62F) / 2, wy + 2, 0xFFF2F2, blink, 0.62F);
    }

    /** Правая вертикальная сегментированная бирюзовая шкала суммарной Брони (с учётом имплантов кожи и ног). */
    private void drawRightArmorBar(GuiGraphicsExtractor g, int x, int y, int height, float flick) {
        Minecraft mc = Minecraft.getInstance();
        int armor = mc.player != null ? mc.player.getArmorValue() : 0;
        boolean shieldOn = mc.player != null && ModAttachments.isCognitiveShieldActive(mc.player);
        int totalSegs = 24;
        int filledSegs = Mth.clamp(armor, 0, totalSegs);
        int barCol = shieldOn ? 0x39FF9A : CYAN;

        drawSmallText(g, Component.translatable("ui.sandevistan.armor").getString(), x + 2, y - 2, barCol, 0.92F, 0.58F);

        int barX = x + 12;
        int barW = 12;
        int segTop = y + 8;
        int segStep = 4;

        for (int i = 0; i < totalSegs; i++) {
            int sy = segTop + (totalSegs - 1 - i) * segStep;
            boolean active = i < filledSegs;
            if (active) {
                g.fill(barX, sy, barX + barW, sy + 2, HoloUi.argb(0.92F * flick, barCol));
            } else {
                g.fill(barX, sy, barX + barW, sy + 2, HoloUi.argb(0.20F, CYAN));
            }
        }

        // Бирюзовый бейдж суммарной брони слева от шкалы
        int indicatorY = segTop + (totalSegs - Math.max(1, filledSegs)) * segStep;
        String val = String.valueOf(armor);
        int vw = Math.round(this.font.width(val) * 0.68F) + 6;
        int bx = barX - vw - 3;
        g.fill(bx, indicatorY - 2, bx + vw, indicatorY + 6, HoloUi.argb(0.92F, barCol));
        drawSmallText(g, val, bx + 3, indicatorY, BG_DARK, 1.0F, 0.68F);
        if (shieldOn) {
            drawSmallText(g, Component.translatable("ui.sandevistan.shield_badge").getString(), bx - 2, indicatorY + 8, 0x39FF9A, 0.95F, 0.54F);
        }
    }

    /** Стилизованные ячейки инвентаря (9x3) и хотбара (9x1) внизу экрана. */
    private void drawBottomInventory(GuiGraphicsExtractor g, int x0, int y0, float flick) {
        int ix = x0 + CyberwareMenu.INV_X - 1;
        int iy = y0 + CyberwareMenu.INV_Y - 1;
        int hy = y0 + CyberwareMenu.HOTBAR_Y - 1;

        // Подложка блока инвентаря
        g.fill(ix - 3, iy - 3, ix + 9 * 18 + 3, hy + 18 + 3, 0xB0070B10);
        g.fill(ix - 3, iy - 3, ix + 9 * 18 + 3, iy - 2, HoloUi.argb(0.45F * flick, CYAN));

        // 27 слотов основного инвентаря
        for (int row = 0; row < 3; row++) {
            for (int col = 0; col < 9; col++) {
                drawInvCell(g, ix + col * 18, iy + row * 18, false);
            }
        }
        // 9 слотов хотбара
        for (int col = 0; col < 9; col++) {
            drawInvCell(g, ix + col * 18, hy, true);
        }
    }

    private static void drawInvCell(GuiGraphicsExtractor g, int x, int y, boolean hotbar) {
        g.fill(x, y, x + 17, y + 17, 0xC80B1218);
        int border = hotbar ? 0x702CE8F5 : 0x452AE0C0;
        g.fill(x, y, x + 17, y + 1, border);
        g.fill(x, y + 16, x + 17, y + 17, 0x351A2A34);
        g.fill(x, y, x + 1, y + 17, border);
        g.fill(x + 16, y, x + 17, y + 17, 0x351A2A34);
    }

    /** Левая нижняя карточка: сводка статуса нейросети и киберпсихоза. */
    private void drawNeuralStatusBox(GuiGraphicsExtractor g, int x, int y, int w, int h, float flick) {
        g.fill(x, y, x + w, y + h, 0xA80B0810);
        g.fill(x, y, x + w, y + 1, HoloUi.argb(0.60F, CRIMSON));
        g.fill(x, y, x + 2, y + h, HoloUi.argb(0.80F, CRIMSON));

        drawSmallText(g, Component.translatable("ui.sandevistan.neural_net").getString(), x + 5, y + 5, CRIMSON, 0.95F, 0.62F);

        int count = 0;
        for (int i = 0; i < CyberwareMenu.IMPLANT_END; i++) {
            if (this.menu.getSlot(i).hasItem()) count++;
        }
        Minecraft mc = Minecraft.getInstance();
        int load = CyberwareCapacity.totalLoad(mc.player);
        int maxCap = CyberwareCapacity.maxCapacity(mc.player);
        boolean overloaded = CyberwareCapacity.isOverloaded(mc.player);

        drawSmallText(g, Component.translatable("ui.sandevistan.neural.slots", count, ImplantSlot.Kind.values().length).getString(), x + 5, y + 17, CYAN, 0.90F, 0.58F);
        drawSmallText(g, Component.translatable("ui.sandevistan.neural.load", load, maxCap).getString(), x + 5, y + 27, overloaded ? RED_HOT : AMBER, 0.90F, 0.54F);
        drawSmallText(g, Component.translatable("ui.sandevistan.neural.psychosis", ClientSandevistanState.streak, 3).getString(), x + 5, y + 37,
                ClientSandevistanState.streak >= 2 ? RED_HOT : AMBER, 0.90F, 0.58F);

        String status = ClientSandevistanState.psychosis()
                ? Component.translatable("ui.sandevistan.status.os_fail").getString()
                : overloaded
                ? Component.translatable("ui.sandevistan.status.overload", Math.round((float) (CyberwareCapacity.overloadBonusOf(mc.player) * 100.0))).getString()
                : ClientSandevistanState.active
                ? Component.translatable("ui.sandevistan.status.active").getString()
                : Component.translatable("ui.sandevistan.status.normal").getString();
        int osCol = ClientSandevistanState.psychosis() ? RED_HOT
                : overloaded ? AMBER
                : ClientSandevistanState.active ? 0x39FF6A : 0x9AD8D0;
        drawSmallText(g, Component.translatable("ui.sandevistan.neural.status", status).getString(), x + 5, y + 47, osCol, 0.92F, 0.54F);

        drawSmallText(g, Component.translatable("ui.sandevistan.neural.shift_equip").getString(), x + 5, y + 62, 0x809AA8, 0.80F, 0.52F);
    }

    /** Правая нижняя карточка: краткая сводка активных бонусов от установленных имплантов. */
    private void drawBonusesBox(GuiGraphicsExtractor g, int x, int y, int w, int h, float flick) {
        g.fill(x, y, x + w, y + h, 0xA8070E14);
        g.fill(x, y, x + w, y + 1, HoloUi.argb(0.65F, CYAN));
        g.fill(x + w - 2, y, x + w, y + h, HoloUi.argb(0.80F, CYAN));

        drawSmallText(g, Component.translatable("ui.sandevistan.bonuses").getString(), x + 5, y + 5, CYAN, 0.95F, 0.62F);

        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        List<String> lines = new ArrayList<>();
        if (player != null) {
            ItemStack backStack = player.getAttachedOrCreate(ModAttachments.IMPLANT);
            CyberdeckTier deck = CyberdeckTier.fromStack(backStack);
            if (backStack.is(ModItems.SANDEVISTAN_DAVID)) {
                lines.add(Component.translatable("ui.sandevistan.bonus.david_nocd").getString());
                lines.add(Component.translatable("ui.sandevistan.bonus.david_slowmo").getString());
            } else if (backStack.is(ModItems.SANDEVISTAN)) {
                lines.add(Component.translatable("ui.sandevistan.bonus.sandy_slowmo").getString());
            } else if (deck != null) {
                int maxRam = com.smi7i.sandevistan.CyberdeckServer.maxRam(player, deck);
                lines.add(Component.translatable("ui.sandevistan.bonus.deck_ram", maxRam).getString());
                if (deck == CyberdeckTier.RIPPLER) {
                    lines.add(Component.translatable("ui.sandevistan.bonus.rippler").getString());
                } else if (deck == CyberdeckTier.CAPRI) {
                    lines.add(Component.translatable("ui.sandevistan.bonus.capri_bw").getString());
                    lines.add(Component.translatable("ui.sandevistan.bonus.capri_intercept").getString());
                }
            }
            com.smi7i.sandevistan.KiroshiType kiroshi = KiroshiClient.getEquippedType(player);
            if (kiroshi != null) {
                switch (kiroshi) {
                    case BASIC -> lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_basic").getString());
                    case SENTRY -> {
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_sentry_1").getString());
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_sentry_2").getString());
                    }
                    case ORACLE -> {
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_oracle_1").getString());
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_oracle_2").getString());
                    }
                    case BASILISK -> {
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_basilisk_1").getString());
                        lines.add(Component.translatable("ui.sandevistan.bonus.kiroshi_basilisk_2").getString());
                    }
                }
            }
            MantisVariant mantis = MantisBladesServer.getVariant(player);
            GorillaVariant gorilla = GorillaArmsServer.getVariant(player);
            MonowireVariant monowire = MonowireServer.getVariant(player);
            if (mantis != null) {
                lines.add(Component.translatable("ui.sandevistan.bonus.mantis_dmg", (int) mantis.damageBonus).getString());
                if (mantis == MantisVariant.THERMAL) lines.add(Component.translatable("ui.sandevistan.bonus.mantis_thermal").getString());
                else if (mantis == MantisVariant.ELECTRIC) lines.add(Component.translatable("ui.sandevistan.bonus.mantis_electric").getString());
                else lines.add(Component.translatable("ui.sandevistan.bonus.mantis_physical").getString());
            } else if (gorilla != null) {
                lines.add(Component.translatable("ui.sandevistan.bonus.gorilla_dmg", String.format("%.1f", gorilla.damageBonus)).getString());
                if (gorilla == GorillaVariant.THERMAL) lines.add(Component.translatable("ui.sandevistan.bonus.gorilla_thermal").getString());
                else if (gorilla == GorillaVariant.ELECTRIC) lines.add(Component.translatable("ui.sandevistan.bonus.gorilla_electric").getString());
                else lines.add(Component.translatable("ui.sandevistan.bonus.gorilla_physical").getString());
            } else if (monowire != null) {
                lines.add(Component.translatable("ui.sandevistan.bonus.monowire_whip").getString());
                if (monowire == MonowireVariant.THERMAL) lines.add(Component.translatable("ui.sandevistan.bonus.monowire_thermal").getString());
                else if (monowire == MonowireVariant.ELECTRIC) lines.add(Component.translatable("ui.sandevistan.bonus.monowire_electric").getString());
                else lines.add(Component.translatable("ui.sandevistan.bonus.monowire_physical").getString());
            } else {
                com.smi7i.sandevistan.PlsVariant pls = com.smi7i.sandevistan.PlsServer.getVariant(player);
                if (pls != null) {
                    lines.add("• PLS [" + HoloUi.key(PlsClient.FIRE_KEY) + "] " + pls.baseExplosionPower + "/" + pls.chargedExplosionPower + "f");
                    lines.add("• " + pls.localizedTag());
                }
            }
            if (FortifiedAnklesServer.hasFortifiedAnkles(player)) {
                lines.add(Component.translatable("ui.sandevistan.bonus.ankles").getString());
            } else if (LeeroyLigamentServer.hasLeeroyLigament(player)) {
                lines.add(Component.translatable("ui.sandevistan.bonus.leeroy").getString());
            }
            SkinImplantType skin = SkinImplantServer.getType(player);
            if (skin != null) {
                switch (skin) {
                    case COGNITIVE_MESH -> lines.add(Component.translatable(ModAttachments.isCognitiveShieldActive(player)
                            ? "ui.sandevistan.bonus.skin_cog_active" : "ui.sandevistan.bonus.skin_cog_idle").getString());
                    case CARAPACE -> lines.add(Component.translatable("ui.sandevistan.bonus.skin_carapace").getString());
                    case NANO_PLATING -> lines.add(Component.translatable("ui.sandevistan.bonus.skin_nano").getString());
                }
            }
            SkeletonImplantType skel = SkeletonImplantServer.getType(player);
            if (skel != null) {
                var skelTier = SkeletonImplantServer.getTier(player);
                switch (skel) {
                    case RAM_RECOUP -> lines.add(Component.translatable("ui.sandevistan.bonus.skel_ram_recoup",
                            Math.round(SkeletonImplantType.ramRecoupCooldownTrim(skelTier) * 100.0F)).getString());
                    case DENSE_MARROW -> lines.add(Component.translatable("ui.sandevistan.bonus.skel_dense_marrow",
                            Math.round(SkeletonImplantType.denseMarrowMeleeDamageBonus(skelTier) * 100.0F)).getString());
                    case EPIMORPHIC_SKELETON -> lines.add(Component.translatable("ui.sandevistan.bonus.skel_epimorphic",
                            Math.round((float) SkeletonImplantType.epimorphicHealthBonus(skelTier))).getString());
                }
            }
            if (CyberwareCapacity.isOverloaded(player)) {
                int pct = Math.round((float) (CyberwareCapacity.overloadBonusOf(player) * 100.0));
                lines.add(Component.translatable("ui.sandevistan.bonus.overload_dmg", pct).getString());
            }
        }

        if (lines.isEmpty()) {
            drawSmallText(g, Component.translatable("ui.sandevistan.no_active_1").getString(), x + 5, y + 20, 0x607884, 0.85F, 0.56F);
            drawSmallText(g, Component.translatable("ui.sandevistan.no_active_2").getString(), x + 5, y + 30, 0x607884, 0.85F, 0.56F);
        } else {
            int maxLines = Math.min(7, lines.size());
            for (int i = 0; i < maxLines; i++) {
                drawSmallText(g, lines.get(i), x + 4, y + 16 + i * 8, 0xBCEEF8, 0.90F, 0.52F);
            }
        }
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractRenderState(g, mouseX, mouseY, partialTick);
        this.extractTooltip(g, mouseX, mouseY);

        // Подсказка кнопки [?] приветственного гида в правом верхнем углу
        int guideX = this.leftPos + this.imageWidth - 20;
        int guideY = this.topPos + 3;
        if (mouseX >= guideX && mouseX <= guideX + 14 && mouseY >= guideY && mouseY <= guideY + 12) {
            g.setTooltipForNextFrame(this.font, Component.translatable("ui.sandevistan.welcome.open_tooltip")
                    .withStyle(net.minecraft.ChatFormatting.AQUA), mouseX, mouseY);
            return;
        }

        if (skillsTab) return;
        // Тултип пустого быстрого слота расходников [X]
        if (!this.menu.getSlot(CyberwareMenu.CONSUMABLE_SLOT_INDEX).hasItem()) {
            int cx = this.leftPos + CyberwareMenu.CONSUMABLE_X - 1;
            int cy = this.topPos + CyberwareMenu.CONSUMABLE_Y - 1;
            if (mouseX >= cx && mouseX < cx + 18 && mouseY >= cy && mouseY < cy + 18) {
                g.setTooltipForNextFrame(this.font, Component.translatable("slot.sandevistan.quick_consumable",
                        HoloUi.key(SandevistanInputClient.USE_CONSUMABLE))
                        .withStyle(net.minecraft.ChatFormatting.GREEN), mouseX, mouseY);
                return;
            }
        }
        // Тултип пустых слотов имплантов при наведении
        for (ImplantSlot.Kind kind : ImplantSlot.Kind.values()) {
            if (this.menu.getSlot(kind.containerIndex).hasItem()) continue;
            int sx = this.leftPos + CyberwareMenu.slotX(kind) - 1;
            int sy = this.topPos + CyberwareMenu.slotY(kind) - 1;
            if (mouseX >= sx && mouseX < sx + 18 && mouseY >= sy && mouseY < sy + 18) {
                g.setTooltipForNextFrame(this.font, kind.displayLabel().copy().withStyle(net.minecraft.ChatFormatting.AQUA), mouseX, mouseY);
                break;
            }
        }
    }

    private void drawSmallText(GuiGraphicsExtractor g, String text, int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private static void drawHLine(GuiGraphicsExtractor g, int xA, int xB, int y, int color) {
        g.fill(Math.min(xA, xB), y, Math.max(xA, xB) + 1, y + 1, color);
    }

    private static void drawVLine(GuiGraphicsExtractor g, int x, int yA, int yB, int color) {
        g.fill(x, Math.min(yA, yB), x + 1, Math.max(yA, yB) + 1, color);
    }
}
