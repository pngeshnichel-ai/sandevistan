package com.smi7i.sandevistan.client;

import java.util.List;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Приветственное меню SandevCraft в голографическом стиле Arasaka OS:
 * - Открывается один раз за запуск игры в главном меню (TitleScreen), если hideWelcomeGuide == false;
 * - Также доступно вручную по кнопке [?] в главном меню / меню киберимплантов или по команде /sandevcraft guide;
 * - 6 горизонтальных слайдов с плавной lerp-анимацией перелистывания вбок;
 * - На 6-м слайде кнопка «Как подключить API» открывает пошаговую инструкцию с командами чата /capri
 *   для Ollama, Google Gemini и DeepSeek / OpenRouter и кнопками «Копировать».
 */
public final class SandevWelcomeScreen extends Screen {
    private static final int SLIDE_COUNT = 6;

    private static final int CRIMSON = 0xD82B3E;
    private static final int CYAN = 0x2CE8F5;
    private static final int AMBER = 0xF5C838;
    private static final int NEON_GREEN = 0x28F278;
    private static final int MAGENTA = 0xF50E48;

    private static final int WIN_W = 416;
    private static final int WIN_H = 248;

    private static final int MODAL_W = 392;
    private static final int MODAL_H = 224;
    private static final int COPY_BTN_W = 64;
    private static final int COPY_BTN_H = 14;

    private static final Identifier[] SLIDE_TEXTURES = new Identifier[SLIDE_COUNT];
    private static final Identifier[] PLACEHOLDER_ICONS = {
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/sandevistan_icon.png"),
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/sandevistan_david_icon.png"),
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/immunoblocker.png"),
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/item_component_tier5.png"),
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/kiroshi_basilisk.png"),
            Identifier.fromNamespaceAndPath("sandevistan", "textures/item/caprichipicon.png")
    };
    static {
        for (int i = 0; i < SLIDE_COUNT; i++) {
            SLIDE_TEXTURES[i] = Identifier.fromNamespaceAndPath("sandevistan", "textures/gui/guide/slide_" + (i + 1) + ".png");
        }
    }

    /** Показывать авто-гид строго 1 раз за запуск клиента (не открывать снова при выходе из мира в главное меню). */
    private static boolean shownThisLaunch = false;
    /** Ждём завершения стартового LoadingOverlay (пока привяжутся DataComponents и ресурсы). */
    private static boolean waitingOverlayFinish = false;

    private final @Nullable Screen parent;

    private int leftPos;
    private int topPos;

    private int currentSlide = 0;
    private float slideOffset = 0.0F;
    private long lastRenderMs = 0L;

    private final boolean[] texturePresent = new boolean[SLIDE_COUNT];
    private boolean texturesChecked = false;

    // Модальное окно настройки API Капри через чат-команды /capri
    private boolean apiModalOpen = false;
    private int apiTab = 0; // 0 = Ollama, 1 = Google Gemini, 2 = DeepSeek / OpenRouter
    private int copiedRow = -1;
    private long copiedUntilMs = 0L;

    public SandevWelcomeScreen() {
        this(null);
    }

    public SandevWelcomeScreen(@Nullable Screen parent) {
        super(Component.translatable("screen.sandevistan.welcome.title"));
        this.parent = parent;
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!(screen instanceof TitleScreen titleScreen)) return;

            // Аккуратная кнопка [?] в правом верхнем углу главного меню для ручного открытия гида
            Button guideBtn = Button.builder(
                            Component.literal("?"),
                            btn -> client.gui.setScreen(new SandevWelcomeScreen(titleScreen)))
                    .bounds(scaledWidth - 26, 6, 20, 20)
                    .tooltip(Tooltip.create(Component.translatable("ui.sandevistan.welcome.open_tooltip")))
                    .build();
            Screens.getWidgets(screen).add(guideBtn);

            if (!shownThisLaunch) {
                SandevistanConfig.load();
                if (SandevistanConfig.get().hideWelcomeGuide) {
                    shownThisLaunch = true;
                } else if (client.gui.overlay() == null) {
                    shownThisLaunch = true;
                    client.execute(() -> {
                        if (client.gui.screen() instanceof TitleScreen cur && client.gui.overlay() == null) {
                            client.gui.setScreen(new SandevWelcomeScreen(cur));
                        }
                    });
                } else {
                    // Во время стартового LoadingOverlay компоненты предметов ещё не привязаны — ждём его закрытия
                    waitingOverlayFinish = true;
                }
            }
        });

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (!waitingOverlayFinish || shownThisLaunch) return;
            if (mc.gui.overlay() != null) return;
            waitingOverlayFinish = false;
            shownThisLaunch = true;
            SandevistanConfig.load();
            if (!SandevistanConfig.get().hideWelcomeGuide && mc.gui.screen() instanceof TitleScreen cur) {
                mc.gui.setScreen(new SandevWelcomeScreen(cur));
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("sandevcraft")
                        .then(ClientCommands.literal("guide")
                                .executes(ctx -> {
                                    Minecraft mc = Minecraft.getInstance();
                                    mc.execute(() -> mc.gui.setScreen(new SandevWelcomeScreen(null)));
                                    return 1;
                                }))));
    }

    @Override
    protected void init() {
        super.init();
        this.leftPos = (this.width - WIN_W) / 2;
        this.topPos = (this.height - WIN_H) / 2;
        if (!texturesChecked && this.minecraft != null) {
            texturesChecked = true;
            var rm = this.minecraft.getResourceManager();
            for (int i = 0; i < SLIDE_COUNT; i++) {
                texturePresent[i] = rm.getResource(SLIDE_TEXTURES[i]).isPresent();
            }
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        // Слайды 1..5 строго блокируют закрытие по ESC
        return !apiModalOpen && currentSlide == SLIDE_COUNT - 1;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        if (apiModalOpen) {
            if (key == GLFW.GLFW_KEY_ESCAPE) {
                apiModalOpen = false;
                playClick(1.15F);
                return true;
            }
            if (key == GLFW.GLFW_KEY_LEFT) {
                switchApiTab((apiTab + 2) % 3);
                return true;
            }
            if (key == GLFW.GLFW_KEY_RIGHT) {
                switchApiTab((apiTab + 1) % 3);
                return true;
            }
            return true;
        }

        if (key == GLFW.GLFW_KEY_RIGHT || key == GLFW.GLFW_KEY_D) {
            if (currentSlide < SLIDE_COUNT - 1) {
                currentSlide++;
                playClick(1.30F);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_LEFT || key == GLFW.GLFW_KEY_A) {
            if (currentSlide > 0) {
                currentSlide--;
                playClick(1.12F);
            }
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            if (currentSlide == SLIDE_COUNT - 1) {
                closeThisSession();
            }
            return true;
        }
        return super.keyPressed(event);
    }

    private void switchApiTab(int newTab) {
        if (this.apiTab != newTab) {
            this.apiTab = newTab;
            this.copiedRow = -1;
            playClick(1.30F);
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != 0) {
            return super.mouseClicked(event, doubleClick);
        }
        double mx = event.x();
        double my = event.y();

        if (apiModalOpen) {
            return handleApiModalClick(mx, my);
        }

        int x0 = this.leftPos;
        int y0 = this.topPos;
        int x1 = x0 + WIN_W;
        int y1 = y0 + WIN_H;

        // Кнопка «Как подключить API» на 6-м слайде
        if (currentSlide == SLIDE_COUNT - 1 && Math.abs(slideOffset - (SLIDE_COUNT - 1)) < 0.35F) {
            int btnX = x0 + 216;
            int btnY = y0 + 184;
            int btnW = 182;
            int btnH = 22;
            if (hit(mx, my, btnX, btnY, btnW, btnH)) {
                apiModalOpen = true;
                copiedRow = -1;
                playClick(1.42F);
                return true;
            }
        }

        // Нижняя панель навигации
        int navY = y1 - 28;
        int btnH = 18;

        int backX = x0 + 12;
        int backW = 78;
        if (currentSlide > 0 && hit(mx, my, backX, navY, backW, btnH)) {
            currentSlide--;
            playClick(1.12F);
            return true;
        }

        // Кликабельные точки ● ○ ○ ○ ○ ○
        int dotsCenterX = currentSlide == SLIDE_COUNT - 1 ? (x0 + 150) : (x0 + WIN_W / 2);
        int dotStep = 14;
        int dotsStartX = dotsCenterX - ((SLIDE_COUNT - 1) * dotStep) / 2;
        int dotY = navY + btnH / 2;
        for (int i = 0; i < SLIDE_COUNT; i++) {
            int dx = dotsStartX + i * dotStep;
            if (mx >= dx - 5 && mx <= dx + 5 && my >= dotY - 6 && my <= dotY + 6) {
                if (currentSlide != i) {
                    currentSlide = i;
                    playClick(1.24F);
                }
                return true;
            }
        }

        if (currentSlide < SLIDE_COUNT - 1) {
            int nextW = 86;
            int nextX = x1 - nextW - 12;
            if (hit(mx, my, nextX, navY, nextW, btnH)) {
                currentSlide++;
                playClick(1.30F);
                return true;
            }
        } else {
            int hideW = 122;
            int hideX = x1 - hideW - 10;
            int closeW = 68;
            int closeX = hideX - closeW - 6;

            if (hit(mx, my, closeX, navY, closeW, btnH)) {
                closeThisSession();
                return true;
            }
            if (hit(mx, my, hideX, navY, hideW, btnH)) {
                dontShowAgainAndClose();
                return true;
            }
        }

        return super.mouseClicked(event, doubleClick);
    }

    private boolean handleApiModalClick(double mx, double my) {
        int mx0 = (this.width - MODAL_W) / 2;
        int my0 = (this.height - MODAL_H) / 2;
        int mx1 = mx0 + MODAL_W;
        int my1 = my0 + MODAL_H;

        // Крестик закрытия [X]
        if (hit(mx, my, mx1 - 20, my0 + 4, 15, 14)) {
            apiModalOpen = false;
            playClick(1.10F);
            return true;
        }

        // 3 вкладки провайдеров
        int tabY = my0 + 25;
        int tabH = 18;
        int tabW = (MODAL_W - 24 - 8) / 3;
        for (int i = 0; i < 3; i++) {
            int tx = mx0 + 12 + i * (tabW + 4);
            if (hit(mx, my, tx, tabY, tabW, tabH)) {
                switchApiTab(i);
                return true;
            }
        }

        // 4 кнопки «Копировать» напротив команд /capri
        String providerKey = providerKey(apiTab);
        int bodyX = mx0 + 12;
        int bodyY = my0 + 48;
        int bodyW = MODAL_W - 24;
        int rowStep = 34;
        for (int step = 0; step < 4; step++) {
            int ry = bodyY + 4 + step * rowStep;
            int cmdY = ry + 13;
            int copyX = bodyX + bodyW - 6 - COPY_BTN_W;
            if (hit(mx, my, copyX, cmdY, COPY_BTN_W, COPY_BTN_H)) {
                String cmd = commandForStep(providerKey, step + 1);
                if (this.minecraft != null) {
                    this.minecraft.keyboardHandler.setClipboard(cmd);
                }
                copiedRow = step;
                copiedUntilMs = System.currentTimeMillis() + 2000L;
                playClick(1.48F);
                return true;
            }
        }

        // Кнопка «Назад»
        int backW = 94;
        int backX = mx1 - backW - 12;
        int btnY = my1 - 25;
        int btnH = 18;
        if (hit(mx, my, backX, btnY, backW, btnH)) {
            apiModalOpen = false;
            playClick(1.15F);
            return true;
        }

        return true;
    }

    private void closeThisSession() {
        playClick(1.18F);
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    private void dontShowAgainAndClose() {
        SandevistanConfig.get().hideWelcomeGuide = true;
        SandevistanConfig.save();
        playClick(1.36F);
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(this.parent);
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Затемнение рисуется в extractRenderState
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        float dt = lastRenderMs == 0L ? 0.016F : Math.min(0.1F, (now - lastRenderMs) / 1000.0F);
        lastRenderMs = now;

        float diff = currentSlide - slideOffset;
        if (Math.abs(diff) < 0.0015F) {
            slideOffset = currentSlide;
        } else {
            slideOffset += diff * Math.min(1.0F, dt * 11.0F);
        }

        float flick = HoloUi.flicker(now, 37);

        g.fillGradient(0, 0, this.width, this.height, 0xD212060E, 0xE205040A);

        int x0 = this.leftPos;
        int y0 = this.topPos;
        int x1 = x0 + WIN_W;
        int y1 = y0 + WIN_H;

        HoloUi.glow(g, x0, y0, x1, y1, CRIMSON, 0.16F * flick, 4);
        g.fillGradient(x0, y0, x1, y1, 0xF2150912, 0xF508060E);

        int gridCol = HoloUi.argb(0.055F, CRIMSON);
        for (int gx = x0 + 18; gx < x1; gx += 18) {
            g.fill(gx, y0 + 22, gx + 1, y1 - 34, gridCol);
        }
        for (int gy = y0 + 28; gy < y1 - 34; gy += 18) {
            g.fill(x0 + 2, gy, x1 - 2, gy + 1, gridCol);
        }

        drawBorder(g, x0, y0, x1, y1, HoloUi.argb(0.75F * flick, CRIMSON));
        int cornerCol = HoloUi.argb(0.95F * flick, CYAN);
        g.fill(x0, y0, x0 + 14, y0 + 2, cornerCol);
        g.fill(x0, y0, x0 + 2, y0 + 14, cornerCol);
        g.fill(x1 - 14, y1 - 2, x1, y1, cornerCol);
        g.fill(x1 - 2, y1 - 14, x1, y1, cornerCol);

        // Верхняя шапка
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 21, 0xD81A0812);
        g.fill(x0 + 1, y0 + 21, x1 - 1, y0 + 22, HoloUi.argb(0.75F, CRIMSON));
        g.fill(x0 + 1, y0 + 21, x0 + 92, y0 + 22, HoloUi.argb(0.92F, CYAN));

        String headerTitle = Component.translatable("ui.sandevistan.welcome.header").getString();
        drawScaledText(g, headerTitle, x0 + 10, y0 + 7, CYAN, 0.96F * flick, 0.78F);

        String pageCounter = String.format("%02d / %02d", currentSlide + 1, SLIDE_COUNT);
        int pcW = Math.round(this.font.width(pageCounter) * 0.72F);
        drawScaledText(g, pageCounter, x1 - pcW - 12, y0 + 7, AMBER, 0.92F * flick, 0.72F);

        if (currentSlide < SLIDE_COUNT - 1) {
            String lockHint = Component.translatable("ui.sandevistan.welcome.lock_hint").getString();
            int lw = Math.round(this.font.width(lockHint) * 0.56F);
            drawScaledText(g, lockHint, x1 - pcW - lw - 24, y0 + 8, 0x9E606C, 0.82F, 0.56F);
        }

        // Viewport слайдов с горизонтальной прокруткой (Scissor)
        int viewX0 = x0 + 6;
        int viewY0 = y0 + 25;
        int viewX1 = x1 - 6;
        int viewY1 = y1 - 35;
        int slideW = viewX1 - viewX0;

        g.enableScissor(viewX0, viewY0, viewX1, viewY1);
        try {
            for (int i = 0; i < SLIDE_COUNT; i++) {
                float rel = i - slideOffset;
                if (rel < -1.15F || rel > 1.15F) continue;
                int sx = viewX0 + Math.round(rel * slideW);
                drawSlide(g, i, sx, viewY0, slideW, viewY1 - viewY0, mouseX, mouseY, now, flick);
            }
        } finally {
            g.disableScissor();
        }

        // Нижняя панель навигации
        g.fill(x0 + 1, y1 - 34, x1 - 1, y1 - 33, HoloUi.argb(0.50F, CRIMSON));
        g.fill(x0 + 1, y1 - 33, x1 - 1, y1 - 1, 0xC80D060E);

        int navY = y1 - 28;
        int btnH = 18;

        int backX = x0 + 12;
        int backW = 78;
        boolean backEnabled = currentSlide > 0;
        boolean backHover = !apiModalOpen && backEnabled && hit(mouseX, mouseY, backX, navY, backW, btnH);
        drawCyberButton(g, backX, navY, backW, btnH,
                Component.translatable("ui.sandevistan.welcome.btn.back").getString(),
                backEnabled ? CYAN : 0x4A545C, backHover, backEnabled, flick);

        int dotsCenterX = currentSlide == SLIDE_COUNT - 1 ? (x0 + 150) : (x0 + WIN_W / 2);
        int dotStep = 14;
        int dotsStartX = dotsCenterX - ((SLIDE_COUNT - 1) * dotStep) / 2;
        int dotY = navY + btnH / 2;
        for (int i = 0; i < SLIDE_COUNT; i++) {
            int dx = dotsStartX + i * dotStep;
            boolean active = i == currentSlide;
            boolean hovered = !apiModalOpen && mouseX >= dx - 5 && mouseX <= dx + 5 && mouseY >= dotY - 6 && mouseY <= dotY + 6;
            if (active) {
                g.fill(dx - 4, dotY - 4, dx + 4, dotY + 4, HoloUi.argb(0.28F * flick, CYAN));
                g.fill(dx - 3, dotY - 3, dx + 3, dotY + 3, HoloUi.argb(0.98F * flick, CYAN));
            } else {
                int col = hovered ? AMBER : 0x5E6874;
                drawBorder(g, dx - 3, dotY - 3, dx + 3, dotY + 3, HoloUi.argb(0.92F, col));
                if (i < currentSlide) {
                    g.fill(dx - 1, dotY - 1, dx + 1, dotY + 1, HoloUi.argb(0.75F, CRIMSON));
                }
            }
        }

        if (currentSlide < SLIDE_COUNT - 1) {
            int nextW = 86;
            int nextX = x1 - nextW - 12;
            boolean nextHover = !apiModalOpen && hit(mouseX, mouseY, nextX, navY, nextW, btnH);
            drawCyberButton(g, nextX, navY, nextW, btnH,
                    Component.translatable("ui.sandevistan.welcome.btn.next").getString(),
                    CYAN, nextHover, true, flick);
        } else {
            int hideW = 122;
            int hideX = x1 - hideW - 10;
            int closeW = 68;
            int closeX = hideX - closeW - 6;

            boolean closeHover = !apiModalOpen && hit(mouseX, mouseY, closeX, navY, closeW, btnH);
            boolean hideHover = !apiModalOpen && hit(mouseX, mouseY, hideX, navY, hideW, btnH);

            drawCyberButton(g, closeX, navY, closeW, btnH,
                    Component.translatable("ui.sandevistan.welcome.btn.close").getString(),
                    AMBER, closeHover, true, flick);
            drawCyberButton(g, hideX, navY, hideW, btnH,
                    Component.translatable("ui.sandevistan.welcome.btn.dont_show").getString(),
                    NEON_GREEN, hideHover, true, flick);
        }

        if (apiModalOpen) {
            renderApiModal(g, mouseX, mouseY, now, flick);
        }
    }

    private void drawSlide(GuiGraphicsExtractor g, int idx, int sx, int sy, int sw, int sh,
                           int mouseX, int mouseY, long now, float flick) {
        int imgX = sx + 8;
        int imgY = sy + 8;
        int imgW = 190;
        int imgH = sh - 16;

        int accent = slideAccentColor(idx);
        HoloUi.glow(g, imgX, imgY, imgX + imgW, imgY + imgH, accent, 0.14F * flick, 3);
        g.fillGradient(imgX, imgY, imgX + imgW, imgY + imgH, 0xE60B0D16, 0xEC06080E);

        if (texturePresent[idx]) {
            g.blit(RenderPipelines.GUI_TEXTURED, SLIDE_TEXTURES[idx],
                    imgX + 2, imgY + 2, 0.0F, 0.0F,
                    imgW - 4, imgH - 4, imgW - 4, imgH - 4,
                    imgW - 4, imgH - 4, HoloUi.argb(0.98F * flick, 0xFFFFFF));
        } else {
            drawSlidePlaceholder(g, idx, imgX + 2, imgY + 2, imgW - 4, imgH - 4, accent, now, flick);
        }

        drawBorder(g, imgX, imgY, imgX + imgW, imgY + imgH, HoloUi.argb(0.85F * flick, accent));
        g.fill(imgX, imgY, imgX + 10, imgY + 2, HoloUi.argb(0.98F, CYAN));
        g.fill(imgX + imgW - 10, imgY + imgH - 2, imgX + imgW, imgY + imgH, HoloUi.argb(0.98F, CYAN));

        int txtX = sx + 210;
        int txtY = sy + 10;
        int txtW = sw - 220;

        String tag = Component.translatable("ui.sandevistan.welcome.slide." + (idx + 1) + ".tag").getString();
        drawScaledText(g, tag, txtX, txtY, accent, 0.90F * flick, 0.60F);

        String title = Component.translatable("ui.sandevistan.welcome.slide." + (idx + 1) + ".title").getString();
        List<FormattedCharSequence> titleLines = this.font.split(Component.literal(title), Math.round(txtW / 0.92F));
        int cy = txtY + 11;
        for (int i = 0; i < Math.min(2, titleLines.size()); i++) {
            g.pose().pushMatrix();
            g.pose().translate(txtX, cy);
            g.pose().scale(0.92F, 0.92F);
            g.text(this.font, titleLines.get(i), 0, 0, HoloUi.argb(0.98F * flick, 0xF4FAFF), false);
            g.pose().popMatrix();
            cy += 11;
        }

        g.fill(txtX, cy + 2, txtX + txtW, cy + 3, HoloUi.argb(0.45F, accent));
        g.fill(txtX, cy + 2, txtX + 38, cy + 3, HoloUi.argb(0.95F, CYAN));
        cy += 9;

        float bodyScale = 0.68F;
        int wrapW = Math.round(txtW / bodyScale);
        int maxBottom = (idx == SLIDE_COUNT - 1) ? (sy + sh - 34) : (sy + sh - 8);
        for (int p = 1; p <= 3; p++) {
            String body = Component.translatable("ui.sandevistan.welcome.slide." + (idx + 1) + ".p" + p).getString();
            List<FormattedCharSequence> lines = this.font.split(Component.literal(body), wrapW);
            for (FormattedCharSequence line : lines) {
                if (cy + 8 > maxBottom) break;
                g.pose().pushMatrix();
                g.pose().translate(txtX, cy);
                g.pose().scale(bodyScale, bodyScale);
                g.text(this.font, line, 0, 0, HoloUi.argb(0.94F, p == 3 ? 0x9EEAF6 : 0xDCE6EE), false);
                g.pose().popMatrix();
                cy += 8;
            }
            cy += 5;
        }

        if (idx == SLIDE_COUNT - 1) {
            int btnX = sx + 210;
            int btnY = sy + sh - 29;
            int btnW = txtW;
            int btnH = 22;
            boolean hover = !apiModalOpen && idx == currentSlide && hit(mouseX, mouseY, btnX, btnY, btnW, btnH);
            drawCyberButton(g, btnX, btnY, btnW, btnH,
                    Component.translatable("ui.sandevistan.welcome.btn.api_setup").getString(),
                    MAGENTA, hover, true, flick);
        }
    }

    private void drawSlidePlaceholder(GuiGraphicsExtractor g, int idx, int x, int y, int w, int h,
                                      int accent, long now, float flick) {
        for (int gy = y + 4; gy < y + h - 2; gy += 4) {
            g.fill(x, gy, x + w, gy + 1, HoloUi.argb(0.06F, accent));
        }
        int sweepY = y + (int) ((now / 32L) % Math.max(1, h));
        g.fill(x, sweepY, x + w, sweepY + 2, HoloUi.argb(0.18F * flick, CYAN));

        int cx = x + w / 2;
        int cy = y + h / 2 - 10;

        int r = 34;
        drawBorder(g, cx - r, cy - r, cx + r, cy + r, HoloUi.argb(0.45F * flick, accent));
        drawBorder(g, cx - r + 5, cy - r + 5, cx + r - 5, cy + r - 5, HoloUi.argb(0.32F * flick, CYAN));

        // Рисуем текстуру иконки напрямую (без создания ItemStack — безопасно в главном меню до загрузки мира!)
        Identifier iconTex = PLACEHOLDER_ICONS[Mth.clamp(idx, 0, PLACEHOLDER_ICONS.length - 1)];
        float pulse = 1.0F + 0.06F * Mth.sin(now * 0.004F + idx);
        int iconSize = Math.round(36.0F * pulse);
        g.blit(RenderPipelines.GUI_TEXTURED, iconTex,
                cx - iconSize / 2, cy - iconSize / 2,
                0.0F, 0.0F, iconSize, iconSize, iconSize, iconSize, iconSize, iconSize,
                HoloUi.argb(0.96F * flick, 0xFFFFFF));

        for (int b = 0; b < 5; b++) {
            int bw = 12 + ((b * 9 + idx * 7) % 24);
            g.fill(x + 8, y + 12 + b * 6, x + 8 + bw, y + 14 + b * 6, HoloUi.argb(0.35F, accent));
            g.fill(x + w - 8 - bw, y + h - 36 + b * 5, x + w - 8, y + h - 34 + b * 5, HoloUi.argb(0.30F, CYAN));
        }

        String caption = Component.translatable("ui.sandevistan.welcome.slide." + (idx + 1) + ".visual").getString();
        drawCenteredScaledText(g, caption, cx, cy + r + 10, CYAN, 0.90F * flick, 0.66F);

        String pathHint = "textures/gui/guide/slide_" + (idx + 1) + ".png";
        drawCenteredScaledText(g, pathHint, cx, y + h - 12, 0x5C707E, 0.80F, 0.50F);
    }

    private void renderApiModal(GuiGraphicsExtractor g, int mouseX, int mouseY, long now, float flick) {
        g.fill(0, 0, this.width, this.height, 0xB8040308);

        int mx0 = (this.width - MODAL_W) / 2;
        int my0 = (this.height - MODAL_H) / 2;
        int mx1 = mx0 + MODAL_W;
        int my1 = my0 + MODAL_H;

        HoloUi.glow(g, mx0, my0, mx1, my1, MAGENTA, 0.22F * flick, 5);
        g.fillGradient(mx0, my0, mx1, my1, 0xF6160714, 0xF809050E);
        drawBorder(g, mx0, my0, mx1, my1, HoloUi.argb(0.92F * flick, MAGENTA));
        g.fill(mx0, my0, mx0 + 14, my0 + 2, HoloUi.argb(0.98F, NEON_GREEN));
        g.fill(mx1 - 14, my1 - 2, mx1, my1, HoloUi.argb(0.98F, NEON_GREEN));

        // Заголовок
        g.fill(mx0 + 1, my0 + 1, mx1 - 1, my0 + 20, 0xDC200818);
        g.fill(mx0 + 1, my0 + 20, mx1 - 1, my0 + 21, HoloUi.argb(0.75F, MAGENTA));
        drawScaledText(g, Component.translatable("ui.sandevistan.welcome.api.title").getString(),
                mx0 + 12, my0 + 6, NEON_GREEN, 0.98F * flick, 0.78F);

        boolean xHover = hit(mouseX, mouseY, mx1 - 20, my0 + 4, 15, 14);
        drawCyberButton(g, mx1 - 20, my0 + 4, 15, 14, "X", CRIMSON, xHover, true, flick);

        // 3 вкладки провайдеров
        int tabY = my0 + 25;
        int tabH = 18;
        int tabW = (MODAL_W - 24 - 8) / 3;
        String[] tabKeys = {
                "ui.sandevistan.welcome.api.tab.ollama",
                "ui.sandevistan.welcome.api.tab.gemini",
                "ui.sandevistan.welcome.api.tab.deepseek"
        };
        for (int i = 0; i < 3; i++) {
            int tx = mx0 + 12 + i * (tabW + 4);
            boolean active = i == apiTab;
            boolean hover = hit(mouseX, mouseY, tx, tabY, tabW, tabH);
            int col = active ? CYAN : (hover ? AMBER : 0x7A5468);
            g.fill(tx, tabY, tx + tabW, tabY + tabH, active ? 0xD80E222A : (hover ? 0xC81C0E18 : 0xB0100710));
            drawBorder(g, tx, tabY, tx + tabW, tabY + tabH, HoloUi.argb(active ? 0.96F : 0.60F, col));
            if (active) {
                g.fill(tx + 1, tabY + tabH - 2, tx + tabW - 1, tabY + tabH, HoloUi.argb(0.98F, CYAN));
            }
            drawFittedCenteredText(g, Component.translatable(tabKeys[i]).getString(),
                    tx + 3, tabY + 5, tabW - 6, 0.64F, active ? CYAN : 0xD2C4CE, 0.95F);
        }

        // Пошаговые команды /capri с кнопками «Копировать»
        String providerKey = providerKey(apiTab);
        int bodyX = mx0 + 12;
        int bodyY = my0 + 48;
        int bodyW = MODAL_W - 24;
        int bodyH = MODAL_H - 78;

        g.fill(bodyX, bodyY, bodyX + bodyW, bodyY + bodyH, 0xA807050C);
        drawBorder(g, bodyX, bodyY, bodyX + bodyW, bodyY + bodyH, HoloUi.argb(0.42F, CYAN));

        int rowStep = 34;
        for (int step = 0; step < 4; step++) {
            int ry = bodyY + 4 + step * rowStep;
            int rx0 = bodyX + 5;
            int rx1 = bodyX + bodyW - 5;
            g.fill(rx0, ry, rx1, ry + 30, 0x900C0B16);
            g.fill(rx0, ry, rx0 + 2, ry + 30, HoloUi.argb(0.82F, step == 3 ? NEON_GREEN : CYAN));

            String desc = Component.translatable("ui.sandevistan.welcome.api." + providerKey + ".cmd_desc" + (step + 1)).getString();
            drawFittedText(g, desc, rx0 + 6, ry + 3, bodyW - 22, 0.64F, 0xE6F2F8, 0.96F);

            String cmd = commandForStep(providerKey, step + 1);
            int cmdY = ry + 13;
            int copyX = bodyX + bodyW - 6 - COPY_BTN_W;
            int cmdW = copyX - (rx0 + 6) - 6;

            g.fill(rx0 + 6, cmdY, rx0 + 6 + cmdW, cmdY + COPY_BTN_H, 0xDA081018);
            drawBorder(g, rx0 + 6, cmdY, rx0 + 6 + cmdW, cmdY + COPY_BTN_H, HoloUi.argb(0.32F, CYAN));
            drawFittedText(g, cmd, rx0 + 10, cmdY + 4, cmdW - 8, 0.60F, step == 3 ? NEON_GREEN : AMBER, 0.98F);

            boolean isCopied = copiedRow == step && now < copiedUntilMs;
            boolean copyHover = hit(mouseX, mouseY, copyX, cmdY, COPY_BTN_W, COPY_BTN_H);
            String copyLabel = Component.translatable(isCopied
                    ? "ui.sandevistan.welcome.api.copied"
                    : "ui.sandevistan.welcome.api.copy").getString();
            int copyAccent = isCopied ? NEON_GREEN : CYAN;
            drawCyberButton(g, copyX, cmdY, COPY_BTN_W, COPY_BTN_H, copyLabel, copyAccent, copyHover, true, flick);
        }

        // Нижняя подсказка и кнопка «Назад»
        int btnY = my1 - 25;
        int btnH = 18;
        String hint = Component.translatable("ui.sandevistan.welcome.api.chat_hint").getString();
        drawFittedText(g, hint, mx0 + 14, btnY + 5, MODAL_W - 124, 0.58F, 0x9BC8D8, 0.90F);

        int backW = 94;
        int backX = mx1 - backW - 12;
        boolean backHover = hit(mouseX, mouseY, backX, btnY, backW, btnH);
        drawCyberButton(g, backX, btnY, backW, btnH,
                Component.translatable("ui.sandevistan.welcome.api.back").getString(),
                CYAN, backHover, true, flick);
    }

    private static String providerKey(int tab) {
        return switch (tab) {
            case 0 -> "ollama";
            case 1 -> "gemini";
            default -> "deepseek";
        };
    }

    private static String commandForStep(String providerKey, int step) {
        if (step == 4) return "/capri test";
        return switch (providerKey) {
            case "ollama" -> switch (step) {
                case 1 -> "/capri url http://localhost:11434/v1/chat/completions";
                case 2 -> "/capri model llama3.2";
                default -> "/capri key none";
            };
            case "gemini" -> switch (step) {
                case 1 -> "/capri url https://generativelanguage.googleapis.com/v1beta/openai/chat/completions";
                case 2 -> "/capri model gemini-2.5-flash";
                default -> "/capri key YOUR_GEMINI_API_KEY";
            };
            default -> switch (step) {
                case 1 -> "/capri url https://api.deepseek.com/v1/chat/completions";
                case 2 -> "/capri model deepseek-chat";
                default -> "/capri key YOUR_API_KEY";
            };
        };
    }

    private static int slideAccentColor(int idx) {
        return switch (idx) {
            case 0 -> CYAN;
            case 1 -> AMBER;
            case 2 -> CRIMSON;
            case 3 -> NEON_GREEN;
            case 4 -> 0xFF6B35;
            default -> MAGENTA;
        };
    }

    private void drawCyberButton(GuiGraphicsExtractor g, int x, int y, int w, int h,
                                 String label, int accent, boolean hover, boolean enabled, float flick) {
        int bgTop = hover && enabled ? HoloUi.argb(0.40F, accent) : 0xD0120B16;
        int bgBot = hover && enabled ? HoloUi.argb(0.22F, accent) : 0xDC08060E;
        g.fillGradient(x, y, x + w, y + h, bgTop, bgBot);
        drawBorder(g, x, y, x + w, y + h, HoloUi.argb((enabled ? (hover ? 0.98F : 0.72F) : 0.30F) * flick, accent));
        g.fill(x, y, x + 3, y + h, HoloUi.argb(enabled ? 0.95F : 0.30F, accent));

        int textCol = !enabled ? 0x606A74 : (hover ? 0xFFFFFF : accent);
        drawFittedCenteredText(g, label, x + 4, y + (h - 6) / 2, w - 8, 0.66F, textCol, enabled ? 0.96F : 0.55F);
    }

    private void drawFittedText(GuiGraphicsExtractor g, String text, int x, int y, int maxW,
                                float maxScale, int rgb, float alpha) {
        int rawW = Math.max(1, this.font.width(text));
        float scale = Math.min(maxScale, maxW / (float) rawW);
        int yOff = Math.round((maxScale - scale) * 3.5F);
        drawScaledText(g, text, x, y + yOff, rgb, alpha, scale);
    }

    private void drawFittedCenteredText(GuiGraphicsExtractor g, String text, int x, int y, int maxW,
                                        float maxScale, int rgb, float alpha) {
        int rawW = Math.max(1, this.font.width(text));
        float scale = Math.min(maxScale, maxW / (float) rawW);
        int drawnW = Math.round(rawW * scale);
        int yOff = Math.round((maxScale - scale) * 3.5F);
        drawScaledText(g, text, x + Math.max(0, (maxW - drawnW) / 2), y + yOff, rgb, alpha, scale);
    }

    private void drawCenteredScaledText(GuiGraphicsExtractor g, String text, int cx, int y,
                                        int rgb, float alpha, float scale) {
        int w = Math.round(this.font.width(text) * scale);
        drawScaledText(g, text, cx - w / 2, y, rgb, alpha, scale);
    }

    private void drawScaledText(GuiGraphicsExtractor g, String text, int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private static void drawBorder(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0, x0 + 1, y1, col);
        g.fill(x1 - 1, y0, x1, y1, col);
    }

    private static boolean hit(double mx, double my, int x, int y, int w, int h) {
        return mx >= x && mx < x + w && my >= y && my < y + h;
    }

    private void playClick(float pitch) {
        if (this.minecraft != null) {
            this.minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), pitch, 0.35F));
        }
    }
}
