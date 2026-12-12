package com.smi7i.sandevistan.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.NativeImage;
import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.Sandevistan;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import org.jetbrains.annotations.Nullable;

/**
 * Гибридный «мозг» ИИ-чипа «Капри» с реальным зрением (OpenAI Vision API) и клиентской телеметрией:
 * 1. Захват кадра экрана (Screenshot.takeScreenshot) строго до открытия CapriPromptScreen,
 *    фоновое сжатие до ширины 640px (JPEG 0.7) в Base64 Data URI и гарантированное освобождение NativeImage;
 * 2. Подробная телеметрия: HP, голод, RAM, киберпсихоз, предметы в руках, биом, Y, погода,
 *    время суток, цель под прицелом и список существ в радиусе 16 блоков;
 * 3. Мультимодальный запрос OpenAI-формата (model, messages, max_tokens=800, temperature=0.85)
 *    с цепочкой резервных Vision-моделей и чистым офлайн-фоллбэком.
 */
public final class CapriAiBrain {
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(8))
            .build();
    private static final Random R = new Random();
    private static volatile long activeRequestSeq = 0L;

    private static final int VISION_TARGET_WIDTH = 640;
    private static final float VISION_JPEG_QUALITY = 0.7F;
    private static final double TELEMETRY_ENTITY_RADIUS = 16.0;
    private static final int TELEMETRY_MAX_ENTITIES = 8;

    private static final int MAX_UI_HISTORY = 30;
    private static final int MAX_LLM_MEMORY_MESSAGES = 12;

    private static final List<String> FALLBACK_MODELS = List.of(
            "gemini-flash-lite-latest",
            "gemini-3.8-flash",
            "gemma-4-31b-it"
    );

    private static final Pattern LOCATE_TAG_PATTERN =
            Pattern.compile("\\[\\[LOCATE:([^\\]]+)\\]\\]", Pattern.CASE_INSENSITIVE);

    private static final Object HISTORY_LOCK = new Object();
    private static final List<ChatEntry> CHAT_HISTORY = new ArrayList<>();
    private static final List<MemoryMsg> LLM_MEMORY = new ArrayList<>();
    private static volatile long historyVersion = 0L;

    public record ChatEntry(boolean fromPlayer, String text, CapriEmotion emotion, long timestampMs) {}

    private record MemoryMsg(String role, String content) {}

    public record LocateCommand(String category, String target) {}

    public record Reply(String text, CapriEmotion emotion, @Nullable LocateCommand locateCommand) {
        public Reply(String text, CapriEmotion emotion) {
            this(text, emotion, null);
        }
    }

    public record LlmResult(Reply reply, int httpStatus, String errorTag, String rawDetail, long latencyMs, String usedModel) {
        public boolean ok() {
            return reply != null && !reply.text().isBlank();
        }
    }

    private record PlayerContext(
            float hp,
            float maxHp,
            int hunger,
            float ram,
            int maxRam,
            int loadPct,
            int maxCapPct,
            int psychosisStage,
            boolean inPsychosis,
            String implantsList,
            String mainHand,
            String offHand,
            String dimensionName,
            String biomeName,
            int posY,
            String weather,
            String timeOfDay,
            String crosshairTarget,
            String nearbyEntities,
            int nearbyHostiles,
            boolean russian
    ) {
        static PlayerContext capture(Minecraft mc) {
            LocalPlayer p = mc.player;
            boolean ru = isRussianLocale(mc);
            if (p == null || mc.level == null) {
                return new PlayerContext(
                        20, 20, 20, 0, 0, 0, 100, 0, false,
                        ru ? "нет" : "none",
                        ru ? "пусто" : "empty",
                        ru ? "пусто" : "empty",
                        ru ? "Верхний мир" : "Overworld",
                        ru ? "неизвестно" : "unknown",
                        64,
                        ru ? "ясно" : "clear",
                        ru ? "день" : "day",
                        ru ? "ничего" : "nothing",
                        ru ? "рядом никого нет" : "nobody nearby",
                        0, ru
                );
            }

            List<String> implants = new ArrayList<>();
            for (ImplantSlot.Kind k : ImplantSlot.Kind.values()) {
                ItemStack st = CyberwareCapacity.getSlotItem(p, k);
                if (!st.isEmpty()) {
                    implants.add(st.getHoverName().getString());
                }
            }
            String implStr = implants.isEmpty() ? (ru ? "нет" : "none") : String.join(", ", implants);

            CyberdeckTier deckTier = CyberdeckServer.getTier(p);
            int maxRam = deckTier != null ? CyberdeckServer.maxRam(p, deckTier) : 0;
            float curRam = deckTier != null ? CyberdeckClient.getRam(1.0F) : 0.0F;

            String mainHand = formatHandItem(p.getMainHandItem(), ru);
            String offHand = formatHandItem(p.getOffhandItem(), ru);

            Level level = p.level();
            ResourceKey<Level> dim = level.dimension();
            String dimStr;
            if (dim.equals(Level.NETHER)) dimStr = ru ? "Незер" : "The Nether";
            else if (dim.equals(Level.END)) dimStr = ru ? "Энд" : "The End";
            else dimStr = ru ? "Верхний мир" : "Overworld";

            BlockPos pos = p.blockPosition();
            int posY = pos.getY();
            String biomeName = resolveBiomeName(level, pos, ru);

            String weather;
            if (level.isThundering()) weather = ru ? "гроза" : "thunderstorm";
            else if (level.isRaining()) weather = ru ? "дождь" : "rain";
            else weather = ru ? "ясно" : "clear";

            long dayTicks = level.getOverworldClockTime() % 24000L;
            String tod;
            if (dayTicks < 1000L) tod = ru ? "рассвет" : "dawn";
            else if (dayTicks < 12000L) tod = ru ? "день" : "day";
            else if (dayTicks < 13500L) tod = ru ? "закат" : "dusk";
            else tod = ru ? "ночь" : "night";

            String crosshair = resolveCrosshairTarget(mc, p, level, ru);

            AABB area16 = p.getBoundingBox().inflate(TELEMETRY_ENTITY_RADIUS);
            List<LivingEntity> around = level.getEntitiesOfClass(LivingEntity.class, area16,
                    e -> e != p && e.isAlive() && !e.isSpectator());
            around.sort(Comparator.comparingDouble(e -> e.distanceToSqr(p)));

            int hostiles = 0;
            List<String> entityTags = new ArrayList<>();
            for (LivingEntity e : around) {
                double dist = p.distanceTo(e);
                if (e instanceof Enemy && dist <= 12.5) {
                    hostiles++;
                }
                if (entityTags.size() < TELEMETRY_MAX_ENTITIES) {
                    String unit = ru ? " м" : "m";
                    entityTags.add(e.getDisplayName().getString() + " (" + Math.max(1, Math.round(dist)) + unit + ")");
                }
            }
            String nearbyStr = entityTags.isEmpty()
                    ? (ru ? "рядом никого нет" : "nobody nearby")
                    : String.join(", ", entityTags);

            return new PlayerContext(
                    p.getHealth(),
                    p.getMaxHealth(),
                    p.getFoodData().getFoodLevel(),
                    curRam,
                    maxRam,
                    CyberwareCapacity.totalLoad(p),
                    CyberwareCapacity.maxCapacity(p),
                    ClientSandevistanState.streak,
                    ClientSandevistanState.psychosis(),
                    implStr,
                    mainHand,
                    offHand,
                    dimStr,
                    biomeName,
                    posY,
                    weather,
                    tod,
                    crosshair,
                    nearbyStr,
                    hostiles,
                    ru
            );
        }

        private static String formatHandItem(ItemStack stack, boolean ru) {
            if (stack == null || stack.isEmpty()) {
                return ru ? "пусто" : "empty";
            }
            String name = stack.getHoverName().getString();
            return stack.getCount() > 1 ? (name + " x" + stack.getCount()) : name;
        }

        private static String resolveBiomeName(Level level, BlockPos pos, boolean ru) {
            try {
                return level.getBiome(pos).unwrapKey()
                        .map(key -> {
                            Identifier id = key.identifier();
                            String tKey = "biome." + id.getNamespace() + "." + id.getPath();
                            String translated = Component.translatable(tKey).getString();
                            return translated.equals(tKey) ? id.getPath().replace('_', ' ') : translated;
                        })
                        .orElse(ru ? "неизвестно" : "unknown");
            } catch (Exception ignored) {
                return ru ? "неизвестно" : "unknown";
            }
        }

        private static String resolveCrosshairTarget(Minecraft mc, LocalPlayer p, Level level, boolean ru) {
            String unit = ru ? " м" : "m";
            Entity picked = mc.crosshairPickEntity;
            if (picked == null && mc.hitResult instanceof EntityHitResult ehr) {
                picked = ehr.getEntity();
            }
            if (picked != null && picked != p) {
                long dist = Math.max(1, Math.round(p.distanceTo(picked)));
                if (picked instanceof LivingEntity le) {
                    return String.format(Locale.ROOT, "%s (%d%s, HP %.0f/%.0f)",
                            picked.getDisplayName().getString(), dist, unit, le.getHealth(), le.getMaxHealth());
                }
                return picked.getDisplayName().getString() + " (" + dist + unit + ")";
            }
            if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                BlockState state = level.getBlockState(bhr.getBlockPos());
                long dist = Math.max(1, Math.round(Math.sqrt(p.distanceToSqr(bhr.getLocation()))));
                return state.getBlock().getName().getString() + " (" + dist + unit + ")";
            }
            return ru ? "воздух/небо" : "air/sky";
        }

        String toTelemetrySummary() {
            String ramStr = maxRam > 0 ? String.format(Locale.ROOT, "%.0f/%d", ram, maxRam) : "0/0";
            if (russian) {
                return String.format(Locale.ROOT,
                        "HP %.0f/%.0f | Голод %d/20 | RAM %s | Киберпсихоз %d/3%s | В руке: %s (левая: %s) | Измерение: %s, Биом: %s, Y=%d | Погода: %s, %s | В прицеле: %s | Существа (16 м): %s",
                        hp, maxHp, hunger, ramStr, psychosisStage, inPsychosis ? " [АКТИВЕН]" : "",
                        mainHand, offHand, dimensionName, biomeName, posY, weather, timeOfDay,
                        crosshairTarget, nearbyEntities);
            }
            return String.format(Locale.ROOT,
                    "HP %.0f/%.0f | Hunger %d/20 | RAM %s | Cyberpsychosis %d/3%s | MainHand: %s (OffHand: %s) | Dim: %s, Biome: %s, Y=%d | Weather: %s, %s | Crosshair: %s | Nearby (16m): %s",
                    hp, maxHp, hunger, ramStr, psychosisStage, inPsychosis ? " [ACTIVE]" : "",
                    mainHand, offHand, dimensionName, biomeName, posY, weather, timeOfDay,
                    crosshairTarget, nearbyEntities);
        }
    }

    private CapriAiBrain() {}

    /** Возвращает снимок последних сообщений переписки (до 30) для терминала CapriPromptScreen. */
    public static List<ChatEntry> getChatHistory() {
        synchronized (HISTORY_LOCK) {
            return List.copyOf(CHAT_HISTORY);
        }
    }

    /** Монотонно растущий счётчик изменений истории (для авто-прокрутки терминала вниз). */
    public static long getHistoryVersion() {
        return historyVersion;
    }

    /** Очищает кратковременную память диалога ИИ и ленту терминала (/capri clear или выход из мира). */
    public static void clearHistory() {
        synchronized (HISTORY_LOCK) {
            CHAT_HISTORY.clear();
            LLM_MEMORY.clear();
            historyVersion++;
        }
    }

    /** Добавляет системную/навигационную реплику Капри в ленту истории (например, найденные координаты). */
    public static void recordAssistantMessage(String text, CapriEmotion emotion) {
        if (text == null || text.isBlank()) return;
        synchronized (HISTORY_LOCK) {
            appendChatEntryLocked(false, text.trim(), emotion != null ? emotion : CapriEmotion.SMIRK);
        }
    }

    private static void recordPlayerTurn(String question) {
        synchronized (HISTORY_LOCK) {
            appendChatEntryLocked(true, question, CapriEmotion.SMIRK);
            appendMemoryLocked("user", question);
        }
    }

    private static void recordAssistantTurn(String text, CapriEmotion emotion) {
        if (text == null || text.isBlank()) return;
        String clean = text.trim();
        synchronized (HISTORY_LOCK) {
            appendChatEntryLocked(false, clean, emotion != null ? emotion : CapriEmotion.SMIRK);
            appendMemoryLocked("assistant", clean);
        }
    }

    private static List<MemoryMsg> snapshotLlmMemory() {
        synchronized (HISTORY_LOCK) {
            return List.copyOf(LLM_MEMORY);
        }
    }

    private static void appendChatEntryLocked(boolean fromPlayer, String text, CapriEmotion emotion) {
        CHAT_HISTORY.add(new ChatEntry(fromPlayer, text, emotion, System.currentTimeMillis()));
        while (CHAT_HISTORY.size() > MAX_UI_HISTORY) {
            CHAT_HISTORY.remove(0);
        }
        historyVersion++;
    }

    private static void appendMemoryLocked(String role, String content) {
        LLM_MEMORY.add(new MemoryMsg(role, content));
        while (LLM_MEMORY.size() > MAX_LLM_MEMORY_MESSAGES) {
            LLM_MEMORY.remove(0);
        }
    }

    /**
     * Захватывает текущий кадр игрового рендера (вызывать СТРОГО до mc.gui.setScreen(...)),
     * сжимает его в фоновом потоке до ширины 640px (JPEG, качество 0.7) в Base64 Data URI
     * и гарантированно закрывает NativeImage без утечек памяти.
     */
    public static CompletableFuture<String> captureScreenAsync(Minecraft mc) {
        CompletableFuture<String> future = new CompletableFuture<>();
        if (mc == null || mc.gameRenderer == null) {
            future.complete(null);
            return future;
        }
        try {
            RenderTarget rt = mc.gameRenderer.mainRenderTarget();
            if (rt == null || rt.getColorTexture() == null) {
                future.complete(null);
                return future;
            }
            Screenshot.takeScreenshot(rt, nativeImage -> {
                if (nativeImage == null) {
                    future.complete(null);
                    return;
                }
                try {
                    CompletableFuture.runAsync(() -> {
                        try (NativeImage img = nativeImage) {
                            future.complete(encodeNativeImageToJpegDataUri(img));
                        } catch (Throwable t) {
                            Sandevistan.LOGGER.warn("Capri vision screenshot encoding failed: {}", t.toString());
                            future.complete(null);
                        }
                    });
                } catch (Throwable submitError) {
                    // Гарантированное закрытие NativeImage, даже если пул потоков отклонил задачу
                    nativeImage.close();
                    Sandevistan.LOGGER.warn("Capri vision async dispatch failed: {}", submitError.toString());
                    future.complete(null);
                }
            });
        } catch (Throwable t) {
            Sandevistan.LOGGER.warn("Capri vision screenshot capture failed: {}", t.toString());
            future.complete(null);
        }
        return future;
    }

    @Nullable
    private static String encodeNativeImageToJpegDataUri(NativeImage img) throws Exception {
        int srcW = img.getWidth();
        int srcH = img.getHeight();
        if (srcW <= 0 || srcH <= 0) {
            return null;
        }

        int[] argbPixels = img.getPixels();
        BufferedImage full = new BufferedImage(srcW, srcH, BufferedImage.TYPE_INT_RGB);
        full.setRGB(0, 0, srcW, srcH, argbPixels, 0, srcW);

        BufferedImage output;
        if (srcW > VISION_TARGET_WIDTH) {
            int dstW = VISION_TARGET_WIDTH;
            int dstH = Math.max(1, (int) Math.round((double) srcH * dstW / srcW));
            BufferedImage scaled = new BufferedImage(dstW, dstH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2d = scaled.createGraphics();
            try {
                g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
                g2d.drawImage(full, 0, 0, dstW, dstH, null);
            } finally {
                g2d.dispose();
            }
            output = scaled;
        } else {
            output = full;
        }

        Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpeg");
        if (!writers.hasNext()) {
            return null;
        }
        ImageWriter writer = writers.next();
        ByteArrayOutputStream baos = new ByteArrayOutputStream(32768);
        try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
            writer.setOutput(ios);
            ImageWriteParam param = writer.getDefaultWriteParam();
            if (param.canWriteCompressed()) {
                param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                param.setCompressionQuality(VISION_JPEG_QUALITY);
            }
            writer.write(null, new IIOImage(output, null, null), param);
        } finally {
            writer.dispose();
        }

        String b64 = Base64.getEncoder().encodeToString(baos.toByteArray());
        return "data:image/jpeg;base64," + b64;
    }

    public static boolean isRussianLocale(Minecraft mc) {
        try {
            String code = mc.getLanguageManager().getSelected();
            return code != null && code.toLowerCase(Locale.ROOT).startsWith("ru");
        } catch (Exception ignored) {
            return true;
        }
    }

    /** Нормализует базовый URL OpenRouter / Ollama: если введён .../v1 без /chat/completions, дописывает путь. */
    public static String normalizeEndpointUrl(String rawUrl) {
        if (rawUrl == null) return "";
        String url = rawUrl.trim();
        if (url.endsWith("/v1")) return url + "/chat/completions";
        if (url.endsWith("/v1/")) return url + "chat/completions";
        return url;
    }

    /** Задать Капри вопрос без скриншота (из чата @капри или /capri ask). */
    public static void ask(String rawQuestion) {
        ask(rawQuestion, null);
    }

    /** Главная точка входа: задать Капри любой вопрос (с опциональным скриншотом экрана при вызове по клавише H). */
    public static void ask(String rawQuestion, @Nullable CompletableFuture<String> screenshotFuture) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) {
            CapriDialogueManager.showConfigNotice(
                    Component.translatable("capri.sandevistan.need_chip").getString(),
                    CapriEmotion.SHOCK);
            return;
        }
        String question = rawQuestion == null ? "" : rawQuestion.trim();
        if (question.isEmpty()) return;

        PlayerContext ctx = PlayerContext.capture(mc);
        CapriConfig cfg = CapriConfig.get();
        long reqId = ++activeRequestSeq;

        // Снимаем историю ДО записи текущего вопроса, чтобы не дублировать его в messages
        List<MemoryMsg> priorMemory = snapshotLlmMemory();
        recordPlayerTurn(question);

        CapriDialogueManager.beginThinking();

        if (!cfg.shouldUseLlm()) {
            CompletableFuture.runAsync(() -> {
                try {
                    Thread.sleep(280L);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                Reply reply = answerOffline(question, ctx);
                mc.execute(() -> {
                    if (reqId == activeRequestSeq) {
                        recordAssistantTurn(reply.text(), reply.emotion());
                        CapriDialogueManager.showDialogReply(reply.text(), reply.emotion());
                        if (reply.locateCommand() != null) {
                            CapriWaypointClient.executeLocateCommand(reply.locateCommand());
                        }
                    }
                });
            });
            return;
        }

        // Асинхронный запрос к OpenAI-compatible Vision LLM API с памятью диалога и чистым офлайн-фоллбэком
        CompletableFuture.supplyAsync(() -> {
                    String screenshotDataUri = awaitScreenshotSafe(screenshotFuture);
                    return queryLlm(cfg, question, ctx, screenshotDataUri, priorMemory);
                })
                .thenAccept(result -> mc.execute(() -> {
                    if (reqId != activeRequestSeq) return;
                    if (result.ok()) {
                        Reply reply = result.reply();
                        recordAssistantTurn(reply.text(), reply.emotion());
                        CapriDialogueManager.showDialogReply(reply.text(), reply.emotion());
                        if (reply.locateCommand() != null) {
                            CapriWaypointClient.executeLocateCommand(reply.locateCommand());
                        }
                    } else {
                        Reply offline = answerOffline(question, ctx);
                        recordAssistantTurn(offline.text(), offline.emotion());
                        CapriDialogueManager.showDialogReply(offline.text(), offline.emotion());
                        if (offline.locateCommand() != null) {
                            CapriWaypointClient.executeLocateCommand(offline.locateCommand());
                        }
                    }
                }));
    }

    @Nullable
    private static String awaitScreenshotSafe(@Nullable CompletableFuture<String> screenshotFuture) {
        if (screenshotFuture == null) return null;
        try {
            return screenshotFuture.get(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            Sandevistan.LOGGER.warn("Capri vision screenshot wait timed out/failed: {}", e.toString());
            return null;
        }
    }

    /** Диагностика подключения для клиентской команды /capri test. */
    public static void runDiagnosticTest(Consumer<String> chatOut) {
        Minecraft mc = Minecraft.getInstance();
        CapriConfig cfg = CapriConfig.get();
        String endpoint = normalizeEndpointUrl(cfg.apiUrl);
        String keyPreview = maskApiKey(cfg.apiKey);
        boolean ru = isRussianLocale(mc);

        chatOut.accept("§d[CAPRI TEST]§r URL: §b" + endpoint);
        chatOut.accept("§d[CAPRI TEST]§r Model: §a" + cfg.model + " §7| Key: §e" + keyPreview
                + " §7| Mode: " + (cfg.shouldUseLlm() ? "§aLLM" : "§6OFFLINE"));

        if (!cfg.shouldUseLlm()) {
            chatOut.accept(ru
                    ? "§e[CAPRI TEST] API не активирован (используй /capri config url и /capri config key). Работает офлайн-режим."
                    : "§e[CAPRI TEST] API is not configured (use /capri config url and /capri config key). Running offline mode.");
            return;
        }

        PlayerContext ctx = PlayerContext.capture(mc);
        chatOut.accept(ru ? "§7[CAPRI TEST] Отправляю тестовый запрос..." : "§7[CAPRI TEST] Sending diagnostic ping...");

        CompletableFuture.supplyAsync(() -> queryLlm(cfg, ru ? "Пинг! Ответь коротко." : "Ping! Reply briefly.", ctx, null, List.of()))
                .thenAccept(res -> mc.execute(() -> {
                    if (res.ok()) {
                        chatOut.accept(String.format(Locale.ROOT,
                                "§a[CAPRI TEST OK] HTTP %d (%s, %d ms) -> §f[%s] %s",
                                res.httpStatus(), res.usedModel(), res.latencyMs(), res.reply().emotion().tag, res.reply().text()));
                        if (CyberdeckServer.hasCapri(mc.player)) {
                            CapriDialogueManager.showDialogReply(res.reply().text(), res.reply().emotion());
                        }
                    } else {
                        chatOut.accept(String.format(Locale.ROOT,
                                "§c[CAPRI TEST FAIL] %s (%d ms) §7%s",
                                res.errorTag(), res.latencyMs(), trimForChat(res.rawDetail())));
                    }
                }));
    }

    public static String maskApiKey(String key) {
        if (key == null || key.isBlank()) return "<none>";
        String k = key.trim();
        if (k.length() <= 8) return k + "***";
        return k.substring(0, 8) + "***";
    }

    private static String trimForChat(String s) {
        if (s == null || s.isBlank()) return "";
        String clean = s.replace('\n', ' ').replace('\r', ' ').trim();
        return clean.length() > 160 ? clean.substring(0, 157) + "..." : clean;
    }

    private static LlmResult queryLlm(CapriConfig cfg, String question, PlayerContext ctx,
                                      @Nullable String screenshotDataUri, List<MemoryMsg> priorMemory) {
        String endpoint = normalizeEndpointUrl(cfg.apiUrl);
        List<String> candidates = new ArrayList<>(1 + FALLBACK_MODELS.size());
        if (cfg.model != null && !cfg.model.isBlank()) {
            candidates.add(cfg.model.trim());
        }
        for (String fb : FALLBACK_MODELS) {
            if (!candidates.contains(fb)) {
                candidates.add(fb);
            }
        }

        LlmResult lastResult = null;
        for (int i = 0; i < candidates.size(); i++) {
            String modelName = candidates.get(i);
            lastResult = querySingleModel(cfg, endpoint, modelName, question, ctx, screenshotDataUri, priorMemory);
            if (lastResult.ok()) {
                return lastResult;
            }
            int status = lastResult.httpStatus();
            boolean retryable = status == 503 || status == 429 || status == 400;
            if (!retryable) {
                return lastResult;
            }
            if (i + 1 < candidates.size()) {
                Sandevistan.LOGGER.warn("Capri LLM HTTP {} on model '{}', switching to fallback '{}'...",
                        status, modelName, candidates.get(i + 1));
            }
        }
        return lastResult != null
                ? lastResult
                : new LlmResult(null, -1, ctx.russian ? "[ОШИБКА СЕТИ API]" : "[API NETWORK ERROR]", "No models available", 0L, "");
    }

    private static LlmResult querySingleModel(CapriConfig cfg, String endpoint, String modelName,
                                              String question, PlayerContext ctx,
                                              @Nullable String screenshotDataUri, List<MemoryMsg> priorMemory) {
        long t0 = System.currentTimeMillis();
        boolean hasImage = screenshotDataUri != null && !screenshotDataUri.isBlank();
        try {
            String sysPrompt = buildSystemPrompt(ctx, hasImage);
            String telemetryPrefix = ctx.russian ? "[ТЕЛЕМЕТРИЯ ЭКРАНА: " : "[SCREEN TELEMETRY: ";
            String userText = question + "\n" + telemetryPrefix + ctx.toTelemetrySummary() + "]";

            // Строго стандартный OpenAI-формат: только model, messages, max_tokens (1000), temperature (0.85)
            JsonObject root = new JsonObject();
            root.addProperty("model", modelName);

            JsonArray messages = new JsonArray();
            JsonObject sys = new JsonObject();
            sys.addProperty("role", "system");
            sys.addProperty("content", sysPrompt);
            messages.add(sys);

            // Кратковременная память диалога (до 12 последних реплик переписки user/assistant)
            if (priorMemory != null && !priorMemory.isEmpty()) {
                for (MemoryMsg mem : priorMemory) {
                    JsonObject histObj = new JsonObject();
                    histObj.addProperty("role", mem.role());
                    histObj.addProperty("content", mem.content());
                    messages.add(histObj);
                }
            }

            JsonObject usr = new JsonObject();
            usr.addProperty("role", "user");
            if (hasImage) {
                JsonArray contentParts = new JsonArray();

                JsonObject textPart = new JsonObject();
                textPart.addProperty("type", "text");
                textPart.addProperty("text", userText);
                contentParts.add(textPart);

                JsonObject imagePart = new JsonObject();
                imagePart.addProperty("type", "image_url");
                JsonObject imageUrlObj = new JsonObject();
                imageUrlObj.addProperty("url", screenshotDataUri);
                imagePart.add("image_url", imageUrlObj);
                contentParts.add(imagePart);

                usr.add("content", contentParts);
            } else {
                usr.addProperty("content", userText);
            }
            messages.add(usr);
            root.add("messages", messages);

            root.addProperty("max_tokens", 1000);
            root.addProperty("temperature", 0.85);

            String requestBody = root.toString();

            int timeoutSec = Math.max(hasImage ? 15 : 4, cfg.timeoutSeconds);
            HttpRequest.Builder req = HttpRequest.newBuilder()
                    .uri(URI.create(endpoint))
                    .timeout(Duration.ofSeconds(timeoutSec))
                    .header("Content-Type", "application/json; charset=utf-8")
                    .header("HTTP-Referer", "https://github.com/sandevistan-mod")
                    .header("X-Title", "Sandevistan Mod")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBody, StandardCharsets.UTF_8));

            if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
                req.header("Authorization", "Bearer " + cfg.apiKey.trim());
            }

            HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            long elapsed = System.currentTimeMillis() - t0;
            int status = resp.statusCode();
            String body = resp.body() == null ? "" : resp.body();

            if (status < 200 || status >= 300) {
                Sandevistan.LOGGER.warn("Capri LLM HTTP {} from {} (model={}, vision={}): {}",
                        status, endpoint, modelName, hasImage, body);
                String tag = formatHttpErrorTag(status, ctx.russian);
                return new LlmResult(null, status, tag, extractApiErrorMessage(body), elapsed, modelName);
            }

            JsonObject parsed = JsonParser.parseString(body).getAsJsonObject();
            if (parsed.has("error") && !parsed.get("error").isJsonNull()) {
                String errMsg = parsed.get("error").toString();
                Sandevistan.LOGGER.warn("Capri LLM JSON error payload from {} (model={}): {}", endpoint, modelName, errMsg);
                String tag = ctx.russian ? "[ОШИБКА API — проверь модель/ключ]" : "[API ERROR — check model/key]";
                return new LlmResult(null, status, tag, errMsg, elapsed, modelName);
            }

            JsonArray choices = parsed.getAsJsonArray("choices");
            if (choices == null || choices.isEmpty()) {
                Sandevistan.LOGGER.warn("Capri LLM empty choices array (model={}): {}", modelName, body);
                String tag = ctx.russian ? "[ОШИБКА API — пустой ответ]" : "[API ERROR — empty response]";
                return new LlmResult(null, status, tag, body, elapsed, modelName);
            }

            JsonObject first = choices.get(0).getAsJsonObject();
            JsonObject msg = first.has("message") && first.get("message").isJsonObject()
                    ? first.getAsJsonObject("message")
                    : null;
            if (msg == null || !msg.has("content") || msg.get("content").isJsonNull()) {
                Sandevistan.LOGGER.warn("Capri LLM missing message.content (model={}): {}", modelName, body);
                String tag = ctx.russian ? "[ОШИБКА API — пустой текст]" : "[API ERROR — no content]";
                return new LlmResult(null, status, tag, body, elapsed, modelName);
            }

            String content = msg.get("content").getAsString().trim();
            LocateCommand locateCmd = extractLocateCommand(content);
            CapriEmotion emo = CapriEmotion.parseLeadingTag(content);
            String withoutTag = LOCATE_TAG_PATTERN.matcher(CapriEmotion.stripLeadingTag(content)).replaceAll("");
            String clean = withoutTag
                    .replace('\n', ' ')
                    .replace("**", "")
                    .replace("*", "")
                    .replaceAll("\\s{2,}", " ")
                    .trim();
            if (clean.isEmpty() && locateCmd != null) {
                if ("clear".equals(locateCmd.category())) {
                    clean = ctx.russian ? "Снимаю AR-метку, партнёр!" : "Clearing the AR pin, partner!";
                } else {
                    clean = ctx.russian ? "Взламываю карту сектора, секунду, чумба..." : "Hacking the sector map, one sec, choom...";
                }
            }
            if (clean.length() > 1200) {
                clean = clean.substring(0, 1197).trim() + "…";
            }
            return new LlmResult(new Reply(clean, emo != null ? emo : CapriEmotion.SMIRK, locateCmd),
                    status, "", "", elapsed, modelName);
        } catch (Exception e) {
            long elapsed = System.currentTimeMillis() - t0;
            Sandevistan.LOGGER.warn("Capri LLM request failed for {} (model={}, vision={}): {}",
                    endpoint, modelName, hasImage, e.toString());
            String tag = ctx.russian ? "[ОШИБКА СЕТИ API]" : "[API NETWORK ERROR]";
            return new LlmResult(null, -1, tag, e.getClass().getSimpleName() + ": " + e.getMessage(), elapsed, modelName);
        }
    }

    private static String formatHttpErrorTag(int status, boolean ru) {
        if (ru) {
            return switch (status) {
                case 401 -> "[ОШИБКА API 401 — неверный ключ]";
                case 402 -> "[ОШИБКА API 402 — лимит/баланс]";
                case 404 -> "[ОШИБКА API 404 — модель не найдена / проверь Privacy]";
                case 429 -> "[ОШИБКА API 429 — лимит запросов]";
                default -> "[ОШИБКА API " + status + "]";
            };
        }
        return switch (status) {
            case 401 -> "[API ERROR 401 — invalid key]";
            case 402 -> "[API ERROR 402 — quota/credits]";
            case 404 -> "[API ERROR 404 — model not found / check Privacy]";
            case 429 -> "[API ERROR 429 — rate limited]";
            default -> "[API ERROR " + status + "]";
        };
    }

    private static String extractApiErrorMessage(String body) {
        if (body == null || body.isBlank()) return "";
        try {
            JsonElement el = JsonParser.parseString(body);
            if (el.isJsonObject()) {
                JsonObject obj = el.getAsJsonObject();
                if (obj.has("error")) {
                    JsonElement err = obj.get("error");
                    if (err.isJsonObject() && err.getAsJsonObject().has("message")) {
                        return err.getAsJsonObject().get("message").getAsString();
                    }
                    return err.toString();
                }
            }
        } catch (Exception ignored) {
            // Возвращаем сырой фрагмент ответа ниже
        }
        return body;
    }

    private static String buildSystemPrompt(PlayerContext ctx, boolean hasVisionImage) {
        String langRule = ctx.russian
                ? "Отвечай строго на русском языке, без markdown-разметки (без звёздочек, решёток и списков). "
                  + "На короткие игровые реплики, статус и быстрые шутки отвечай лаконично (1–2 яркие фразы). "
                  + "Но если игрок задаёт вопрос на обсуждение, просит что-то объяснить или спрашивает про персонажей, лор, корпорации или события — отвечай развёрнуто, живо и содержательно (3–6 предложений с конкретными деталями)."
                : "Reply strictly in English without markdown formatting (no asterisks, headers, or bullet lists). "
                  + "Keep quick in-game reactions and status banter punchy (1-2 sentences), "
                  + "but when the player asks for an explanation, discussion, or lore about characters, corporations, or Night City, reply thoroughly and engagingly (3-6 rich sentences with real details).";
        String loreRule = "PERSONA & CYBERPUNK LORE EXPERTISE: You are Capri, a brilliant, cheeky, slightly chaotic rogue netrunner AI from beyond the Blackwall "
                + "(Cyberpunk: Edgerunners 2 style) living inside the player's cyberdeck in Minecraft. "
                + "You have deep, accurate encyclopedic knowledge of the Cyberpunk 2077 and Cyberpunk: Edgerunners universe: "
                + "characters (David Martinez, Lucy, Rebecca, Maine, Kiwi, Dorio, Falco, Adam Smasher, Johnny Silverhand, V, Songbird / Сойка, Solomon Reed, Alt Cunningham, Rogue, Panam, Judy, Takemura), "
                + "megacorporations (Arasaka, Militech, Kang Tao, NetWatch), cyberware, netrunning, the Blackwall, and Night City history/events. "
                + "Discuss them passionately with accurate lore facts while staying in your sharp, playful Blackwall AI voice. "
                + "Use the conversation history to follow multi-turn threads and pronoun follow-ups naturally.";
        String visionRule = hasVisionImage
                ? "You are wired directly into the player's optic nerve and Kiroshi optics, receiving both a live first-person screen frame and live telemetry. "
                  + "When asked what you see, who is in front of the player, what they are holding, or about the surroundings, answer in first person strictly grounded in the attached screenshot and [SCREEN TELEMETRY] / [ТЕЛЕМЕТРИЯ ЭКРАНА]. "
                  + "NEVER invent or hallucinate mobs, doors, buildings, items, or details that are not visibly present in the frame or listed in telemetry."
                : "You are wired directly into the player's optic nerve and Kiroshi optics, receiving live telemetry in [SCREEN TELEMETRY] / [ТЕЛЕМЕТРИЯ ЭКРАНА]. "
                  + "Answer questions about the player's state, held items, target, and surroundings in first person strictly from the provided telemetry without inventing absent mobs, doors, or objects.";
        String locateRule = "NAVIGATION & LOCATOR TAGS: If the player asks to find/locate any structure, dungeon, building, or biome in the world, "
                + "reply in character (saying you are hacking/scanning the sector map — NEVER invent fake coordinates!) and append EXACTLY ONE service tag at the very end: "
                + "For structures use [[LOCATE:structure:<type>]] where <type> is one of: "
                + "village, pillager_outpost, ancient_city, stronghold, fortress, bastion_remnant, end_city, monument, mansion, trial_chambers, ruined_portal, shipwreck, jungle_pyramid, desert_pyramid. "
                + "For biomes use [[LOCATE:biome:<biome_id>]] (e.g. cherry_grove, pale_garden, deep_dark, mushroom_fields, badlands, jungle, desert, snowy_plains, lush_caves, swamp, mangrove_swamp, dark_forest, ice_spikes). "
                + "For nearby local X-ray radar scans of ores, chests, spawners, redstone, or mobs around the player, use [[LOCATE:scan:<target>]] (e.g. diamond, debris, ores, chest, spawner, redstone, hostile, creeper). "
                + "If the player asks to remove/cancel the waypoint or route ('убери метку', 'отмени маршрут', 'clear waypoint'), append [[LOCATE:clear]]. "
                + "Do NOT include any [[LOCATE:...]] tag unless the player explicitly asks to locate a place or clear a waypoint.";
        return loreRule + " "
                + visionRule + " "
                + locateRule + " "
                + "Call the player 'партнёр', 'чумба' or 'хороший мальчик' (in Russian) / 'partner', 'choom' or 'good boy' (in English). "
                + "Start EVERY response with exactly one emotion tag from: [SMIRK], [WINK], [EXCITED], [STEALTH], [SKEPTICAL], [SAD], [SHOCK], [GLITCH]. "
                + langRule + " "
                + String.format(Locale.ROOT,
                "Installed implants: [%s]. CyberwareLoad: %d%%/%d%%.",
                ctx.implantsList, ctx.loadPct, ctx.maxCapPct);
    }

    @Nullable
    private static LocateCommand extractLocateCommand(String content) {
        if (content == null || content.isEmpty()) return null;
        Matcher m = LOCATE_TAG_PATTERN.matcher(content);
        if (!m.find()) return null;
        String payload = m.group(1).trim().toLowerCase(Locale.ROOT);
        if (payload.equals("clear")) {
            return new LocateCommand("clear", "");
        }
        int colon = payload.indexOf(':');
        if (colon <= 0 || colon >= payload.length() - 1) return null;
        String cat = payload.substring(0, colon).trim();
        String target = payload.substring(colon + 1).trim();
        if ((cat.equals("structure") || cat.equals("biome") || cat.equals("scan")) && !target.isEmpty()) {
            return new LocateCommand(cat, target);
        }
        return null;
    }

    // ==================== УМНЫЙ ОФЛАЙН-РЕЖИМ (фоллбэк без API-ключа или при ошибке сети) ====================

    public static Reply answerOffline(String question, PlayerContext ctx) {
        String q = question.toLowerCase(Locale.ROOT);

        Reply offlineLocate = detectOfflineLocate(q, ctx.russian);
        if (offlineLocate != null) {
            return offlineLocate;
        }

        if (containsAny(q, "в руке", "держу", "оружие в рук", "in my hand", "holding")) {
            String msg = ctx.russian
                    ? "В правой руке — " + ctx.mainHand + ", в левой — " + ctx.offHand + ". Выглядит боеготово, чумба!"
                    : "Main hand: " + ctx.mainHand + ", off-hand: " + ctx.offHand + ". Ready to roll, choom!";
            return new Reply(msg, CapriEmotion.WINK);
        }

        if (containsAny(q, "что видишь", "кто передо", "что передо", "в прицел", "на кого смотр", "вокруг",
                "what do you see", "who is in front", "in front of me", "around me", "crosshair")) {
            String msg = ctx.russian
                    ? "По оптике Кироси: в прицеле " + ctx.crosshairTarget + ". Вокруг: " + ctx.nearbyEntities + "."
                    : "Kiroshi feed: crosshair on " + ctx.crosshairTarget + ". Nearby: " + ctx.nearbyEntities + ".";
            return new Reply(msg, ctx.nearbyHostiles > 0 ? CapriEmotion.EXCITED : CapriEmotion.STEALTH);
        }

        if (containsAny(q, "где я", "где мы", "биом", "погода", "высота", "where am i", "biome", "weather")) {
            String msg = ctx.russian
                    ? ctx.dimensionName + ", биом «" + ctx.biomeName + "», Y=" + ctx.posY + ". На улице " + ctx.weather + ", " + ctx.timeOfDay + "."
                    : ctx.dimensionName + ", " + ctx.biomeName + " at Y=" + ctx.posY + ". Weather: " + ctx.weather + ", " + ctx.timeOfDay + ".";
            return new Reply(msg, CapriEmotion.SMIRK);
        }

        if (containsAny(q, "как я", "хп", "здоров", "статус", "нагрузк", "опасн", "враг", "рядом", "голод", "жив",
                "how am i", "hp", "health", "status", "load", "capacity", "danger", "enem", "near", "hunger")) {
            return buildStatusReply(ctx);
        }

        if (containsAny(q, "сандевист", "слоумо", "время", "дэвид", "sandevist", "slowmo", "david")) {
            return new Reply(tr("capri.sandevistan.offline.mech.sandevistan"), CapriEmotion.SMIRK);
        }
        if (containsAny(q, "иммуноблок", "укол", "шприц", "лекарств", "immunoblock", "syringe")) {
            return new Reply(tr("capri.sandevistan.offline.mech.immunoblocker"), CapriEmotion.WINK);
        }
        if (containsAny(q, "киберпсихоз", "психоз", "дефраг", "cyberpsychos", "psychos", "defrag")) {
            return new Reply(tr("capri.sandevistan.offline.mech.psychosis", ctx.psychosisStage),
                    ctx.psychosisStage >= 2 ? CapriEmotion.GLITCH : CapriEmotion.SMIRK);
        }
        if (containsAny(q, "черный заслон", "чёрный заслон", "blackwall", "капри", "capri", "перехват", "intercept", "кто ты", "who are you")) {
            return new Reply(tr("capri.sandevistan.offline.mech.blackwall"), CapriEmotion.GLITCH);
        }
        if (containsAny(q, "монострун", "хлыст", "monowire", "whip")) {
            return new Reply(tr("capri.sandevistan.offline.mech.monowire"), CapriEmotion.EXCITED);
        }
        if (containsAny(q, "клинк", "богомол", "mantis", "lunge")) {
            return new Reply(tr("capri.sandevistan.offline.mech.mantis"), CapriEmotion.EXCITED);
        }
        if (containsAny(q, "горилл", "руки", "кулак", "gorilla", "slam")) {
            return new Reply(tr("capri.sandevistan.offline.mech.gorilla"), CapriEmotion.SMIRK);
        }
        if (containsAny(q, "навык", "перк", "прокач", "репутац", "очк", "perk", "skill", "cred", "level")) {
            return new Reply(tr("capri.sandevistan.offline.mech.perks"), CapriEmotion.WINK);
        }
        if (containsAny(q, "кироси", "оптик", "сканер", "зум", "kiroshi", "optic", "scan")) {
            return new Reply(tr("capri.sandevistan.offline.mech.kiroshi"), CapriEmotion.STEALTH);
        }
        if (containsAny(q, "кожа", "брон", "панцир", "нанопокрыт", "сетк", "skin", "armor", "carapace", "nano")) {
            return new Reply(tr("capri.sandevistan.offline.mech.skin"), CapriEmotion.SMIRK);
        }
        if (containsAny(q, "мех", "костюм", "экзо", "mech", "suit")) {
            return new Reply(tr("capri.sandevistan.offline.mech.mech"), CapriEmotion.EXCITED);
        }

        if (containsAny(q, "стоит ли", "да или нет", "идти", "драться", "напаст", "рискн", "атаков",
                "should i", "yes or no", "fight", "attack", "risk", "go in")) {
            return buildChoiceReply(ctx);
        }

        if (containsAny(q, "привет", "хай", "здаров", "прив", "хей", "йоу", "добр", "hello", "hi", "hey", "yo")) {
            int idx = 1 + R.nextInt(4);
            return new Reply(tr("capri.sandevistan.offline.greet." + idx),
                    idx % 2 == 0 ? CapriEmotion.WINK : CapriEmotion.SMIRK);
        }

        int idx = 1 + R.nextInt(16);
        CapriEmotion emo = switch (idx % 5) {
            case 0 -> CapriEmotion.WINK;
            case 1 -> CapriEmotion.EXCITED;
            case 2 -> CapriEmotion.SMIRK;
            case 3 -> CapriEmotion.SKEPTICAL;
            default -> CapriEmotion.GLITCH;
        };
        return new Reply(tr("capri.sandevistan.offline.generic." + idx), emo);
    }

    private static Reply buildStatusReply(PlayerContext ctx) {
        if (ctx.inPsychosis || ctx.psychosisStage >= 2) {
            return new Reply(tr("capri.sandevistan.offline.status.psychosis",
                    ctx.psychosisStage, ctx.loadPct, ctx.maxCapPct), CapriEmotion.GLITCH);
        }
        if (ctx.hp < ctx.maxHp * 0.35F) {
            return new Reply(tr("capri.sandevistan.offline.status.low_hp",
                    Math.round(ctx.hp), Math.round(ctx.maxHp), ctx.nearbyHostiles), CapriEmotion.SHOCK);
        }
        if (ctx.nearbyHostiles >= 3) {
            return new Reply(tr("capri.sandevistan.offline.status.crowd",
                    ctx.nearbyHostiles, Math.round(ctx.hp), Math.round(ctx.maxHp)), CapriEmotion.EXCITED);
        }
        if (ctx.hunger <= 6) {
            return new Reply(tr("capri.sandevistan.offline.status.hungry",
                    ctx.hunger, ctx.loadPct, ctx.maxCapPct), CapriEmotion.SAD);
        }
        return new Reply(tr("capri.sandevistan.offline.status.good",
                Math.round(ctx.hp), Math.round(ctx.maxHp), ctx.loadPct, ctx.maxCapPct, ctx.nearbyHostiles),
                CapriEmotion.SMIRK);
    }

    private static Reply buildChoiceReply(PlayerContext ctx) {
        if (ctx.hp < ctx.maxHp * 0.35F || ctx.psychosisStage >= 2) {
            return new Reply(tr("capri.sandevistan.offline.choice.caution",
                    Math.round(ctx.hp), Math.round(ctx.maxHp), ctx.psychosisStage), CapriEmotion.SHOCK);
        }
        if (ctx.nearbyHostiles > 0) {
            return new Reply(tr("capri.sandevistan.offline.choice.fight", ctx.nearbyHostiles), CapriEmotion.EXCITED);
        }
        int idx = 1 + R.nextInt(3);
        return new Reply(tr("capri.sandevistan.offline.choice.dare." + idx), CapriEmotion.WINK);
    }

    @Nullable
    private static Reply detectOfflineLocate(String q, boolean ru) {
        if (containsAny(q, "убери метк", "сними метк", "удали метк", "отмени маршрут", "сбрось метк",
                "clear waypoint", "remove marker", "cancel route", "clear marker")) {
            return new Reply(
                    ru ? "Снимаю AR-метку с твоей оптики, партнёр~" : "Clearing the AR waypoint from your optics, partner~",
                    CapriEmotion.WINK,
                    new LocateCommand("clear", ""));
        }
        boolean asksLocate = containsAny(q, "где ", "найди", "найти", "поищи", "просканир", "сканир", "куда идти", "маршрут",
                "метку на", "где ближайш", "find ", "locate ", "scan ", "where is", "where's", "nearest ");
        if (!asksLocate) return null;

        LocateCommand cmd = null;
        if (containsAny(q, "алмаз", "diamond")) cmd = new LocateCommand("scan", "diamond");
        else if (containsAny(q, "обломк", "незерит", "debris", "netherite")) cmd = new LocateCommand("scan", "debris");
        else if (containsAny(q, "сундук", "лут", "бочк", "chest", "loot")) cmd = new LocateCommand("scan", "chest");
        else if (containsAny(q, "спавнер", "спаун", "spawner")) cmd = new LocateCommand("scan", "spawner");
        else if (containsAny(q, "руд", "ore", "ores")) cmd = new LocateCommand("scan", "ores");
        else if (containsAny(q, "редстоун", "динамит", "тнт", "ловушк", "redstone", "tnt")) cmd = new LocateCommand("scan", "redstone");
        else if (containsAny(q, "деревн", "village")) cmd = new LocateCommand("structure", "village");
        else if (containsAny(q, "аванпост", "разбойник", "outpost", "pillager")) cmd = new LocateCommand("structure", "pillager_outpost");
        else if (containsAny(q, "древн", "варден", "ancient city", "ancient_city")) cmd = new LocateCommand("structure", "ancient_city");
        else if (containsAny(q, "адск", "незерск", "крепость незер", "nether fortress", "fortress")) cmd = new LocateCommand("structure", "fortress");
        else if (containsAny(q, "бастион", "пиглин", "bastion")) cmd = new LocateCommand("structure", "bastion_remnant");
        else if (containsAny(q, "город энд", "end city", "end_city")) cmd = new LocateCommand("structure", "end_city");
        else if (containsAny(q, "подводн", "монумент", "океанич", "monument")) cmd = new LocateCommand("structure", "monument");
        else if (containsAny(q, "особняк", "mansion")) cmd = new LocateCommand("structure", "mansion");
        else if (containsAny(q, "дворец испыт", "испытан", "trial chamber", "trial_chambers")) cmd = new LocateCommand("structure", "trial_chambers");
        else if (containsAny(q, "разрушенн", "руинирован", "ruined portal", "ruined_portal")) cmd = new LocateCommand("structure", "ruined_portal");
        else if (containsAny(q, "корабл", "shipwreck")) cmd = new LocateCommand("structure", "shipwreck");
        else if (containsAny(q, "храм в джунгл", "джунглев", "jungle pyramid", "jungle temple")) cmd = new LocateCommand("structure", "jungle_pyramid");
        else if (containsAny(q, "пирамид", "desert pyramid", "desert temple")) cmd = new LocateCommand("structure", "desert_pyramid");
        else if (containsAny(q, "крепост", "портал в энд", "stronghold")) cmd = new LocateCommand("structure", "stronghold");
        else if (containsAny(q, "вишн", "сакур", "cherry")) cmd = new LocateCommand("biome", "cherry_grove");
        else if (containsAny(q, "бледн", "pale garden", "pale_garden")) cmd = new LocateCommand("biome", "pale_garden");
        else if (containsAny(q, "тёмные глубин", "темные глубин", "deep dark", "deep_dark")) cmd = new LocateCommand("biome", "deep_dark");
        else if (containsAny(q, "грибн", "mushroom")) cmd = new LocateCommand("biome", "mushroom_fields");
        else if (containsAny(q, "пустош", "меса", "badlands", "mesa")) cmd = new LocateCommand("biome", "badlands");
        else if (containsAny(q, "джунгл", "jungle")) cmd = new LocateCommand("biome", "jungle");
        else if (containsAny(q, "пустын", "desert")) cmd = new LocateCommand("biome", "desert");
        else if (containsAny(q, "снежн", "заснеж", "snowy")) cmd = new LocateCommand("biome", "snowy_plains");

        if (cmd == null) return null;
        return new Reply(
                ru ? "Взламываю карту сектора... Секунду, партнёр, щас выведу AR-метку на твою оптику!"
                        : "Hacking the sector map... One sec, partner, pushing an AR pin to your optics!",
                CapriEmotion.STEALTH,
                cmd);
    }

    private static boolean containsAny(String text, String... tokens) {
        for (String t : tokens) {
            if (text.contains(t)) return true;
        }
        return false;
    }

    private static String tr(String key, Object... args) {
        return Component.translatable(key, args).getString();
    }

    /**
     * Лёгкий асинхронный запрос к LLM для важных реактивных событий наблюдателя Капри:
     * короткий системный промпт («1 саркастичная киберпанк-фраза до 15 слов»), без скриншота,
     * без истории чата и с гарантированным откатом на офлайн-фразу при ошибке/таймауте.
     */
    public static void askAmbientQuipAsync(String eventContextRu, String eventContextEn,
                                           Consumer<String> onSuccess, Runnable onFallback) {
        CapriConfig cfg = CapriConfig.get();
        if (!cfg.shouldUseLlm()) {
            onFallback.run();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        boolean ru = isRussianLocale(mc);
        String endpoint = normalizeEndpointUrl(cfg.apiUrl);
        String modelName = (cfg.model != null && !cfg.model.isBlank()) ? cfg.model.trim() : "llama3.2";
        String sysPrompt = ru
                ? "Ты — дерзкий ИИ-чип Капри из Cyberpunk. Ответь ОДНОЙ короткой саркастичной киберпанк-фразой на русском (строго до 15 слов), без кавычек, смайлов и служебных тегов."
                : "You are Capri, a witty cyberpunk AI chip. Reply with ONE short sarcastic cyberpunk line in English (strictly under 15 words), no quotes, emojis, or tags.";
        String userMsg = ru ? eventContextRu : eventContextEn;

        CompletableFuture.supplyAsync(() -> {
            try {
                JsonObject root = new JsonObject();
                root.addProperty("model", modelName);
                JsonArray messages = new JsonArray();

                JsonObject sys = new JsonObject();
                sys.addProperty("role", "system");
                sys.addProperty("content", sysPrompt);
                messages.add(sys);

                JsonObject usr = new JsonObject();
                usr.addProperty("role", "user");
                usr.addProperty("content", userMsg);
                messages.add(usr);

                root.add("messages", messages);
                root.addProperty("max_tokens", 64);
                root.addProperty("temperature", 0.90);

                HttpRequest.Builder req = HttpRequest.newBuilder()
                        .uri(URI.create(endpoint))
                        .timeout(Duration.ofSeconds(Math.min(6, Math.max(3, cfg.timeoutSeconds))))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .header("HTTP-Referer", "https://github.com/sandevistan-mod")
                        .header("X-Title", "SandevCraft Capri Live")
                        .POST(HttpRequest.BodyPublishers.ofString(root.toString(), StandardCharsets.UTF_8));
                if (cfg.apiKey != null && !cfg.apiKey.isBlank()) {
                    req.header("Authorization", "Bearer " + cfg.apiKey.trim());
                }

                HttpResponse<String> resp = HTTP.send(req.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                if (resp.statusCode() < 200 || resp.statusCode() >= 300) return null;

                JsonObject parsed = JsonParser.parseString(resp.body()).getAsJsonObject();
                JsonArray choices = parsed.getAsJsonArray("choices");
                if (choices == null || choices.isEmpty()) return null;
                JsonObject msg = choices.get(0).getAsJsonObject().getAsJsonObject("message");
                if (msg == null || !msg.has("content") || msg.get("content").isJsonNull()) return null;

                String raw = CapriEmotion.stripLeadingTag(msg.get("content").getAsString());
                String clean = LOCATE_TAG_PATTERN.matcher(raw).replaceAll("")
                        .replace('\n', ' ')
                        .replace('\r', ' ')
                        .replace("\"", "")
                        .replace("**", "")
                        .replace("*", "")
                        .replaceAll("\\s{2,}", " ")
                        .trim();
                if (clean.isEmpty()) return null;
                if (clean.length() > 120) {
                    clean = clean.substring(0, 117).trim() + "…";
                }
                return clean;
            } catch (Exception ignored) {
                return null;
            }
        }).thenAccept(line -> mc.execute(() -> {
            if (line != null && !line.isBlank()) {
                onSuccess.accept(line);
            } else {
                onFallback.run();
            }
        }));
    }
}
