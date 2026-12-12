package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriEmotion;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Полноценный киберпанк-терминал связи с ИИ «Капри» (открывается по клавише H):
 * - Внизу: поле ввода нового сообщения (EditBox) с гарантированным фокусом и ярким текстом 0xFF55FFCC;
 * - Над полем ввода: полупрозрачная панель истории диалога (~340–370 x 160–186 px) на последние 30 сообщений
 *   от игрока («ВЫ») и Капри («CAPRI») с переносом строк (Font.split) и прокруткой колёсиком мыши;
 * - Справа от окна истории: живой спрайт Капри (capri-idle-thinking.png во время ожидания ответа,
 *   липсинк и текущая эмоция при получении ответа);
 * - Enter отправляет сообщение и ОСТАВЛЯЕТ окно открытым для непрерывного диалога;
 * - Esc (или клик вне терминала) закрывает окно, а ответ продолжает показываться в HUD-плашке поверх игры.
 */
public final class CapriPromptScreen extends Screen {
    private static final int INPUT_TEXT_COLOR = 0xFF55FFCC;
    private static final int CYAN = 0x2CE8F5;
    private static final int INPUT_H = 30;
    private static final int GAP_Y = 6;
    private static final int LINE_H = 8;
    private static final float MSG_SCALE = 0.68F;

    private record RenderedLine(FormattedCharSequence seq, int rgb, int extraGapAfter) {}

    private EditBox input;
    private @Nullable CompletableFuture<String> screenshotFuture;

    // Геометрия терминала и бокового спрайта Капри
    private int termX0;
    private int histY0;
    private int termW;
    private int histH;
    private int inputY0;
    private int spriteSize;
    private int spriteX0;
    private int spriteY0;

    // Прокрутка истории (в пикселях от нижнего края: 0 = самый низ / свежие сообщения)
    private int scrollFromBottom = 0;
    private int maxScrollPx = 0;
    private long lastSeenHistoryVersion = -1L;
    private boolean lastSeenThinking = false;

    public CapriPromptScreen() {
        this(null);
    }

    public CapriPromptScreen(@Nullable CompletableFuture<String> screenshotFuture) {
        super(Component.translatable("capri.sandevistan.prompt.title"));
        this.screenshotFuture = screenshotFuture;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    protected void init() {
        this.spriteSize = Mth.clamp(Math.min(112, this.width / 5), 76, 112);
        this.termW = Mth.clamp(this.width - this.spriteSize - 34, 240, 368);
        this.histH = Mth.clamp(this.height - INPUT_H - GAP_Y - 46, 118, 184);

        int totalW = this.termW + 8 + this.spriteSize;
        int totalH = this.histH + GAP_Y + INPUT_H;

        this.termX0 = Math.max(10, (this.width - totalW) / 2);
        this.histY0 = Math.max(14, (this.height - totalH) / 2 + 8);
        this.inputY0 = this.histY0 + this.histH + GAP_Y;
        this.spriteX0 = this.termX0 + this.termW + 8;
        this.spriteY0 = this.histY0 + Math.max(0, (this.histH - this.spriteSize) / 2);

        String prevValue = this.input != null ? this.input.getValue() : "";
        this.input = new EditBox(this.font, termX0 + 8, inputY0 + 15, termW - 16, 12,
                Component.translatable("capri.sandevistan.prompt.title"));
        this.input.setMaxLength(260);
        this.input.setBordered(false);
        this.input.setTextColor(INPUT_TEXT_COLOR);
        this.input.setTextColorUneditable(INPUT_TEXT_COLOR);
        this.input.setEditable(true);
        this.input.setFocused(true);
        this.input.setValue(prevValue);
        this.input.setHint(Component.translatable("capri.sandevistan.prompt.hint"));

        this.addRenderableWidget(this.input);
        this.setInitialFocus(this.input);
        this.setFocused(this.input);

        this.lastSeenHistoryVersion = CapriAiBrain.getHistoryVersion();
        this.lastSeenThinking = CapriDialogueManager.isThinking();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        int key = event.key();
        // Обрабатываем Enter СТРОГО до super.keyPressed(...) и НЕ закрываем терминал, чтобы вести живой диалог
        if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
            submitMessage();
            return true;
        }
        if (key == GLFW.GLFW_KEY_ESCAPE) {
            this.onClose();
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_UP) {
            this.scrollFromBottom = Mth.clamp(this.scrollFromBottom + 48, 0, this.maxScrollPx);
            return true;
        }
        if (key == GLFW.GLFW_KEY_PAGE_DOWN) {
            this.scrollFromBottom = Mth.clamp(this.scrollFromBottom - 48, 0, this.maxScrollPx);
            return true;
        }
        if (this.input != null && !this.input.isFocused()) {
            this.setFocused(this.input);
            this.input.setFocused(true);
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        if (mouseX >= termX0 && mouseX <= termX0 + termW
                && mouseY >= histY0 && mouseY <= histY0 + histH) {
            int delta = (int) Math.round(scrollY * 22.0);
            this.scrollFromBottom = Mth.clamp(this.scrollFromBottom + delta, 0, this.maxScrollPx);
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        boolean handled = super.mouseClicked(event, doubleClick);
        double mx = event.x();
        double my = event.y();
        boolean insideTerminal = mx >= termX0 && mx <= termX0 + termW
                && my >= histY0 && my <= inputY0 + INPUT_H;
        boolean insideSprite = mx >= spriteX0 && mx <= spriteX0 + spriteSize
                && my >= spriteY0 && my <= spriteY0 + spriteSize + 14;
        if (!handled && !insideTerminal && !insideSprite) {
            this.onClose();
            return true;
        }
        if (this.input != null) {
            this.setFocused(this.input);
            this.input.setFocused(true);
        }
        return handled;
    }

    private void submitMessage() {
        String text = this.input != null ? this.input.getValue().trim() : "";
        if (text.isEmpty()) return;

        // Первый вопрос из терминала получает свежий кадр экрана, снятый до открытия окна
        CompletableFuture<String> shot = this.screenshotFuture;
        this.screenshotFuture = null;

        this.input.setValue("");
        this.setFocused(this.input);
        this.input.setFocused(true);
        this.scrollFromBottom = 0;

        CapriDialogueManager.askCapri(text, shot);
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        // Намеренно пусто: лёгкая прозрачность мира сохраняется, все панели рисуются вручную до EditBox
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 83);

        // Авто-прокрутка вниз при поступлении нового ответа или старте SYNCING
        long curVer = CapriAiBrain.getHistoryVersion();
        boolean curThinking = CapriDialogueManager.isThinking();
        if (curVer != lastSeenHistoryVersion || (curThinking && !lastSeenThinking)) {
            this.scrollFromBottom = 0;
            this.lastSeenHistoryVersion = curVer;
            this.lastSeenThinking = curThinking;
        }

        // 1. Сначала рисуем панель истории, рамку поля ввода и спрайт Капри справа
        drawHistoryPanel(g, now, flick);
        drawInputFrame(g, flick);
        drawCapriPortrait(g, now, flick);

        // 2. Только ПОСЛЕ фона вызываем super.extractRenderState(...), чтобы EditBox и буквы были поверх!
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawHistoryPanel(GuiGraphicsExtractor g, long now, float flick) {
        int x0 = termX0;
        int y0 = histY0;
        int x1 = x0 + termW;
        int y1 = y0 + histH;

        HoloUi.glow(g, x0, y0, x1, y1, CapriDialogueManager.MAGENTA, 0.18F * flick, 4);
        g.fillGradient(x0, y0, x1, y1, 0xCC180614, 0xD808040C);

        // Тонкие киберпанк-сканлайны
        int scanCol = HoloUi.argb(0.07F * flick, CapriDialogueManager.MAGENTA);
        for (int sy = y0 + 16; sy < y1 - 2; sy += 3) {
            g.fill(x0 + 1, sy, x1 - 1, sy + 1, scanCol);
        }

        int border = HoloUi.argb(0.86F * flick, CapriDialogueManager.MAGENTA);
        int green = HoloUi.argb(0.96F * flick, CapriDialogueManager.NEON_GREEN);
        g.fill(x0, y0, x1, y0 + 1, border);
        g.fill(x0, y1 - 1, x1, y1, border);
        g.fill(x0, y0, x0 + 1, y1, border);
        g.fill(x1 - 1, y0, x1, y1, border);
        g.fill(x0, y0, x0 + 3, y1, HoloUi.argb(0.92F * flick, CapriDialogueManager.MAGENTA));
        g.fill(x0, y0, x0 + 3, y0 + 16, green);
        g.fill(x1 - 12, y0, x1, y0 + 2, green);
        g.fill(x1 - 12, y1 - 2, x1, y1, green);

        // Заголовок терминала
        List<CapriAiBrain.ChatEntry> history = CapriAiBrain.getChatHistory();
        drawScaledText(g, "CAPRI // BLACKWALL LINK", x0 + 8, y0 + 4, CapriDialogueManager.NEON_GREEN, 0.96F * flick, 0.66F);

        String meta = Component.translatable("capri.sandevistan.prompt.meta", history.size()).getString();
        int metaW = Math.round(this.font.width(meta) * 0.56F);
        drawScaledText(g, meta, x1 - metaW - 7, y0 + 5, 0xC89EB2, 0.88F * flick, 0.56F);

        g.fill(x0 + 6, y0 + 14, x1 - 6, y0 + 15, HoloUi.argb(0.45F * flick, CapriDialogueManager.MAGENTA));
        g.fill(x0 + 6, y0 + 14, x0 + 46, y0 + 15, HoloUi.argb(0.92F * flick, CapriDialogueManager.NEON_GREEN));

        // Область ленты сообщений с обрезкой (scissor) и прокруткой
        int viewX0 = x0 + 7;
        int viewY0 = y0 + 18;
        int viewX1 = x1 - 10;
        int viewY1 = y1 - 5;
        int viewW = Math.max(60, viewX1 - viewX0);
        int viewH = Math.max(24, viewY1 - viewY0);
        int wrapPx = Math.max(60, Math.round((viewW - 4) / MSG_SCALE));

        List<RenderedLine> lines = buildWrappedHistory(history, wrapPx, now);
        int contentH = 0;
        for (RenderedLine rl : lines) {
            contentH += LINE_H + rl.extraGapAfter;
        }
        this.maxScrollPx = Math.max(0, contentH - viewH);
        this.scrollFromBottom = Mth.clamp(this.scrollFromBottom, 0, this.maxScrollPx);

        int drawY = (contentH <= viewH)
                ? viewY0
                : (viewY1 - contentH + this.scrollFromBottom);

        g.enableScissor(viewX0, viewY0, viewX1, viewY1);
        try {
            int curY = drawY;
            for (RenderedLine rl : lines) {
                if (curY + LINE_H >= viewY0 && curY <= viewY1) {
                    int argb = HoloUi.argb(0.98F * flick, rl.rgb);
                    g.pose().pushMatrix();
                    g.pose().translate(viewX0 + 1, curY);
                    g.pose().scale(MSG_SCALE, MSG_SCALE);
                    g.text(this.font, rl.seq, 0, 0, argb, false);
                    g.pose().popMatrix();
                }
                curY += LINE_H + rl.extraGapAfter;
            }
        } finally {
            g.disableScissor();
        }

        // Тонкий неоновый скроллбар справа, если история переполняет окно
        if (this.maxScrollPx > 0) {
            int barX0 = x1 - 6;
            int barX1 = x1 - 4;
            g.fill(barX0, viewY0, barX1, viewY1, 0x55180A18);
            int thumbH = Math.max(14, Math.round((float) viewH * viewH / Math.max(1, contentH)));
            float scrollRatio = 1.0F - (float) this.scrollFromBottom / (float) this.maxScrollPx;
            int thumbY0 = viewY0 + Math.round((viewH - thumbH) * scrollRatio);
            g.fill(barX0, thumbY0, barX1, thumbY0 + thumbH, HoloUi.argb(0.90F * flick, CYAN));
        }
    }

    private List<RenderedLine> buildWrappedHistory(List<CapriAiBrain.ChatEntry> history, int wrapPx, long now) {
        List<RenderedLine> out = new ArrayList<>();
        if (history.isEmpty() && !CapriDialogueManager.isThinking()) {
            for (FormattedCharSequence s : this.font.split(Component.translatable("capri.sandevistan.prompt.welcome"), wrapPx)) {
                out.add(new RenderedLine(s, 0x9E8FA4, 0));
            }
            return out;
        }

        String youLabel = Component.translatable("capri.sandevistan.prompt.you").getString();
        for (CapriAiBrain.ChatEntry entry : history) {
            String speaker = entry.fromPlayer() ? youLabel : "CAPRI";
            int headerCol = entry.fromPlayer() ? CYAN : CapriDialogueManager.NEON_GREEN;
            int bodyCol = entry.fromPlayer() ? 0xD2FFF4 : 0xFFF0F7;

            String full = speaker + " > " + entry.text();
            List<FormattedCharSequence> wrapped = this.font.split(Component.literal(full), wrapPx);
            for (int i = 0; i < wrapped.size(); i++) {
                int col = (i == 0 && entry.fromPlayer()) ? headerCol : bodyCol;
                if (i == 0 && !entry.fromPlayer()) {
                    col = entry.emotion() == CapriEmotion.GLITCH ? 0xFF6A94 : 0xFFEAF4;
                }
                int gap = (i == wrapped.size() - 1) ? 4 : 0;
                out.add(new RenderedLine(wrapped.get(i), col, gap));
            }
        }

        if (CapriDialogueManager.isThinking()) {
            int dots = (int) ((now / 280L) % 4L);
            String sync = "CAPRI > " + Component.translatable("capri.sandevistan.syncing").getString() + ".".repeat(dots);
            int pulseCol = ((now / 260L) % 2L == 0L) ? CapriDialogueManager.NEON_GREEN : CapriDialogueManager.MAGENTA;
            for (FormattedCharSequence s : this.font.split(Component.literal(sync), wrapPx)) {
                out.add(new RenderedLine(s, pulseCol, 2));
            }
        }
        return out;
    }

    private void drawInputFrame(GuiGraphicsExtractor g, float flick) {
        int x0 = termX0;
        int y0 = inputY0;
        int x1 = x0 + termW;
        int y1 = y0 + INPUT_H;

        HoloUi.glow(g, x0, y0, x1, y1, CapriDialogueManager.MAGENTA, 0.20F * flick, 3);
        g.fillGradient(x0, y0, x1, y1, 0xE01A0614, 0xEA0A050E);

        int border = HoloUi.argb(0.90F * flick, CapriDialogueManager.MAGENTA);
        int green = HoloUi.argb(0.96F * flick, CapriDialogueManager.NEON_GREEN);
        g.fill(x0, y0, x1, y0 + 1, border);
        g.fill(x0, y1 - 1, x1, y1, border);
        g.fill(x0, y0, x0 + 1, y1, border);
        g.fill(x1 - 1, y0, x1, y1, border);
        g.fill(x0, y0, x0 + 3, y1, green);
        g.fill(x1 - 8, y0, x1, y0 + 2, green);
        g.fill(x1 - 8, y1 - 2, x1, y1, green);

        String hdr = Component.translatable("capri.sandevistan.prompt.header").getString();
        drawScaledText(g, hdr, x0 + 7, y0 + 3, CapriDialogueManager.NEON_GREEN, 0.96F * flick, 0.56F);

        String enterHint = Component.translatable("capri.sandevistan.prompt.send_hint").getString();
        int hw = Math.round(this.font.width(enterHint) * 0.52F);
        drawScaledText(g, enterHint, x1 - hw - 6, y0 + 3, CYAN, 0.85F * flick, 0.52F);

        g.fill(x0 + 5, y0 + 10, x1 - 5, y0 + 11, HoloUi.argb(0.45F, CapriDialogueManager.MAGENTA));
        g.fill(x0 + 5, y0 + 12, x1 - 5, y1 - 3, 0xB807030A);
    }

    private void drawCapriPortrait(GuiGraphicsExtractor g, long now, float flick) {
        Identifier tex = CapriDialogueManager.selectTerminalSprite(now);
        boolean thinking = CapriDialogueManager.isThinking();
        CapriEmotion emo = CapriDialogueManager.getCurrentEmotion();
        boolean glitch = !thinking && (emo == CapriEmotion.GLITCH || ClientSandevistanState.psychosis());

        int bob = Math.round(Mth.sin(now * 0.0028F) * 2.5F);
        int dx = spriteX0;
        int dy = spriteY0 + bob;

        if (glitch) {
            int shift = ((now / 55L) % 2L == 0L) ? 3 : -3;
            blitSprite(g, tex, dx + shift, dy, spriteSize, HoloUi.argb(0.42F * flick, CapriDialogueManager.MAGENTA));
            blitSprite(g, tex, dx - shift, dy, spriteSize, HoloUi.argb(0.36F * flick, CapriDialogueManager.NEON_GREEN));
        }
        blitSprite(g, tex, dx, dy, spriteSize, HoloUi.argb(0.97F * flick, 0xFFFFFF));

        // Компактный статус под спрайтом Капри
        String tag = thinking ? "SYNCING // NET" : ("LINK // " + emo.tag);
        int tagCol = thinking
                ? (((now / 260L) % 2L == 0L) ? CapriDialogueManager.NEON_GREEN : CapriDialogueManager.MAGENTA)
                : CapriDialogueManager.NEON_GREEN;
        int tw = Math.round(this.font.width(tag) * 0.54F) + 8;
        int tx = dx + (spriteSize - tw) / 2;
        int ty = spriteY0 + spriteSize + 2;
        g.fill(tx, ty, tx + tw, ty + 9, 0xC80A050E);
        g.fill(tx, ty, tx + tw, ty + 1, HoloUi.argb(0.85F * flick, CapriDialogueManager.MAGENTA));
        drawScaledText(g, tag, tx + 4, ty + 2, tagCol, 0.95F * flick, 0.54F);
    }

    private static void blitSprite(GuiGraphicsExtractor g, Identifier tex, int x, int y, int size, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F,
                size, size, CapriSprites.TEX_W, CapriSprites.TEX_H,
                CapriSprites.TEX_W, CapriSprites.TEX_H, argb);
    }

    private void drawScaledText(GuiGraphicsExtractor g, String text, int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, this.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    @Override
    public void onClose() {
        this.screenshotFuture = null;
        if (this.minecraft != null) {
            this.minecraft.gui.setScreen(null);
        }
    }
}
