package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriCue;
import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CapriVoicePayload;
import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.ModSounds;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.jetbrains.annotations.Nullable;

/**
 * Единый клиентский менеджер голоса, диалогов и живого HUD-виджета ИИ-чипа «Капри» (спрайты CapriCore 1254x1254):
 * 1. Анти-спам и 100% защита от двойной озвучки (остановка прошлых каналов + 2.5с кулдаун + 1с дедупликация);
 * 2. 7-кадровая интро-анимация (~13.5 FPS) при установке чипа в слот ОС или входе в мир;
 * 3. Свободно парящий спрайт Капри в правой части экрана (~104x104 px с пропорциями 1:1) без квадратной рамки:
 *    - естественное моргание каждые 3.5с (wink_half -> wink_closed -> wink_half);
 *    - 4-кадровый липсинк рта при печати текста / озвучке;
 *    - контекстные позы: потолок при киберпсихозе/Shift, боевая стойка, скепсис, грусть при HP <30%,
 *      размышление при SYNCING // BLACKWALL..., сонливость/сон ночью и при AFK > 20с, посадка на край плашки!
 */
public final class CapriDialogueManager {
    public static final int MAGENTA = 0xF50E48;
    public static final int NEON_GREEN = 0x18F260;
    public static final int VIOLET = 0x9220FF;
    public static final int BG_DARK = 0x0A050E;

    public static final int SPRITE_SIZE = 104;
    public static final int HUD_MARGIN = 6;

    private static final long VOICE_MIN_INTERVAL_MS = 2500L;
    private static final long SAME_EVENT_DEDUP_MS = 1000L;
    private static final long INTRO_FRAME_MS = 74L; // ~13.5 FPS для 7 кадров интро
    private static final long INTRO_HOLD_LAST_MS = 240L;
    private static final long INTRO_TOTAL_MS = (CapriSprites.INTRO_FRAMES.length - 1) * INTRO_FRAME_MS + INTRO_HOLD_LAST_MS;

    private static CapriVoiceSound activeVoice = null;
    private static long lastVoiceStartMs = 0L;
    private static String lastEventKey = "";
    private static long lastEventMs = 0L;

    // Интро-анимация при надевании чипа / входе в мир
    private static boolean wasEquipped = false;
    private static long introStartedMs = 0L;

    // Состояние активной реплики / плашки
    private static boolean panelActive = false;
    private static boolean thinking = false;
    private static boolean currentIsVoiced = false;
    private static CapriEmotion speechEmotion = CapriEmotion.SMIRK;
    private static String speechText = "";
    private static long speechStartedMs = 0L;
    private static int speechAudioMs = 3500;
    private static int speechDisplayMs = 4600;
    private static float panelSlide = 0.0F;
    private static long lastRenderMs = 0L;

    // Отслеживание боя, урона и AFK (для сна)
    private static long lastCombatMs = 0L;
    private static long lastHurtMs = 0L;
    private static boolean nearbyHostile = false;
    private static double lastPlayerX = Double.NaN;
    private static double lastPlayerY = Double.NaN;
    private static double lastPlayerZ = Double.NaN;
    private static float lastPlayerYaw = Float.NaN;
    private static long lastActivityMs = 0L;

    // Анти-спам сканера
    private static long nextScanCueMs = 0L;
    private static long nextTargetCueMs = 0L;
    private static int lastMarkedTargetId = -1;

    private CapriDialogueManager() {}

    public static void init() {
        ClientPlayNetworking.registerGlobalReceiver(CapriVoicePayload.TYPE,
                (payload, context) -> handlePayload(payload));

        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("sandevistan", "capri_call_hud"),
                CapriDialogueManager::renderHud);

        ClientTickEvents.END_CLIENT_TICK.register(CapriDialogueManager::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
        CapriWaypointClient.init();
        CapriDesktopPet.init();
        CapriRadarClient.init();
        CapriContextObserver.init();
    }

    public static void reset() {
        stopCurrentVoice();
        wasEquipped = false;
        introStartedMs = 0L;
        panelActive = false;
        thinking = false;
        currentIsVoiced = false;
        speechText = "";
        panelSlide = 0.0F;
        lastVoiceStartMs = 0L;
        lastEventKey = "";
        lastEventMs = 0L;
        lastCombatMs = 0L;
        lastHurtMs = 0L;
        nearbyHostile = false;
        lastPlayerX = Double.NaN;
        lastActivityMs = 0L;
        nextScanCueMs = 0L;
        nextTargetCueMs = 0L;
        lastMarkedTargetId = -1;
        CapriHoloRenderer.clear();
        CapriWaypointClient.clear();
        CapriAiBrain.clearHistory();
        CapriDesktopPet.reset();
        CapriRadarClient.clear();
        CapriContextObserver.reset();
    }

    public static boolean isEquipped() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null && CyberdeckServer.hasCapri(mc.player);
    }

    /** Главная точка входа для отправки вопроса Капри из чата (@капри) или /capri ask (без скриншота). */
    public static void askCapri(String question) {
        askCapri(question, null);
    }

    /** Отправка вопроса Капри с опциональным сжатым скриншотом экрана (захваченным при нажатии H). */
    public static void askCapri(String question, @Nullable CompletableFuture<String> screenshotFuture) {
        CapriAiBrain.ask(question, screenshotFuture);
    }

    /** Координата Y для компактной строки ввода CapriPromptScreen прямо под спрайтом Капри. */
    public static int getPromptAnchorY() {
        return HUD_MARGIN + SPRITE_SIZE + 8;
    }

    private static void startIntroAnimation(long now) {
        // Не перезапускаем, если интро уже проигрывается последние 1.5с
        if (introStartedMs > 0L && now - introStartedMs < 1500L) return;
        introStartedMs = now;
    }

    private static void handlePayload(CapriVoicePayload payload) {
        if (!isEquipped()) return;
        if (payload.isVoiced()) {
            CapriCue cue = CapriCue.byOrdinal(payload.cueOrdinal());
            if (cue == CapriCue.INTRO || cue == CapriCue.INTRO_ALT) {
                startIntroAnimation(System.currentTimeMillis());
            }
            playVoicedCue(cue, payload.spawnHolo(), payload.hasWorldPos(), payload.wx(), payload.wy(), payload.wz());
        } else {
            CapriEmotion emo = CapriEmotion.byOrdinal(payload.emotionOrdinal());
            String text = Component.translatable(payload.textKey()).getString();
            showAmbientReaction(payload.textKey(), text, emo, payload.spawnHolo());
        }
    }

    public static void onScannerOpened() {
        if (!isEquipped()) return;
        long now = System.currentTimeMillis();
        if (now < nextScanCueMs) return;
        nextScanCueMs = now + 18000L;
        nextTargetCueMs = Math.max(nextTargetCueMs, now + 3200L);
        playVoicedCue(CapriCue.SCAN, false, false, 0.0, 0.0, 0.0);
    }

    public static void onWoundedTargetMarked(LivingEntity target) {
        if (!isEquipped() || target == null) return;
        long now = System.currentTimeMillis();
        if (now < nextTargetCueMs) return;
        if (target.getId() == lastMarkedTargetId && now < nextTargetCueMs + 10000L) return;
        lastMarkedTargetId = target.getId();
        nextTargetCueMs = now + 15000L;
        playVoicedCue(CapriCue.TARGET, false, false, 0.0, 0.0, 0.0);
    }

    /** Запускает одну из 8 ключевых .ogg-реплик Капри с жёсткой остановкой предыдущей дорожки и анти-спамом. */
    public static void playVoicedCue(CapriCue cue, boolean spawnHolo, boolean hasWorldPos,
                                     double wx, double wy, double wz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;

        long now = System.currentTimeMillis();
        String eventId = "voice:" + cue.id;
        if (eventId.equals(lastEventKey) && now - lastEventMs < SAME_EVENT_DEDUP_MS) {
            return;
        }
        if (!cue.highPriority && now - lastVoiceStartMs < VOICE_MIN_INTERVAL_MS) {
            return;
        }
        if ((thinking || (panelActive && !currentIsVoiced)) && !cue.highPriority) {
            return;
        }

        lastEventKey = eventId;
        lastEventMs = now;
        lastVoiceStartMs = now;
        lastActivityMs = now;

        stopCurrentVoice();

        activeVoice = new CapriVoiceSound(cue.soundEvent());
        mc.getSoundManager().play(activeVoice);

        thinking = false;
        panelActive = true;
        currentIsVoiced = true;
        speechEmotion = cue.emotion;
        speechText = Component.translatable(cue.textKey()).getString();
        speechStartedMs = now;
        speechAudioMs = Math.max(1800, cue.durationMs);
        speechDisplayMs = Math.max(speechAudioMs + 1000, computeDisplayDuration(speechText));

        if (spawnHolo) {
            boolean combatPose = (cue == CapriCue.LAUGH || cue == CapriCue.BUFF || cue == CapriCue.GLITCH);
            if (hasWorldPos) {
                CapriHoloRenderer.spawnAtWorldPos(combatPose, cue.emotion == CapriEmotion.GLITCH, wx, wy, wz);
            } else {
                CapriHoloRenderer.spawnPeripheral(combatPose, cue.emotion == CapriEmotion.GLITCH);
            }
        }
    }

    /** Повседневная реакция (руда, ачивки, измерения, голод, падение): только цифровой сигнал, без боевых .ogg. */
    public static void showAmbientReaction(String eventKey, String text, CapriEmotion emotion, boolean spawnHolo) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;

        long now = System.currentTimeMillis();
        if (eventKey.equals(lastEventKey) && now - lastEventMs < SAME_EVENT_DEDUP_MS) return;
        if (thinking || isVoiceCurrentlyPlaying(mc)) return;

        lastEventKey = eventKey;
        lastEventMs = now;
        lastActivityMs = now;

        playDigitalPing(mc, emotion == CapriEmotion.GLITCH ? 0.92F : 1.55F);

        thinking = false;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = emotion;
        speechText = text;
        speechStartedMs = now;
        speechDisplayMs = computeDisplayDuration(text);
        speechAudioMs = Math.max(1400, Math.min(2800, text.length() * 34));
        CapriDesktopPet.triggerNotificationHop();
        CapriAiBrain.recordAssistantMessage(text, emotion);

        if (spawnHolo) {
            CapriHoloRenderer.spawnPeripheral(emotion == CapriEmotion.EXCITED, emotion == CapriEmotion.GLITCH);
        }
    }

    /** Спонтанная реакция контекстного наблюдателя Капри: выводится в основной HUD-чат и ленту терминала [H]. */
    public static void showReactiveLine(String eventKey, String text, CapriEmotion emotion, boolean urgent, boolean spawnHolo) {
        if (text == null || text.isBlank()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;

        long now = System.currentTimeMillis();
        if (eventKey.equals(lastEventKey) && now - lastEventMs < SAME_EVENT_DEDUP_MS) return;
        if (thinking || (!urgent && isVoiceCurrentlyPlaying(mc))) return;

        lastEventKey = eventKey;
        lastEventMs = now;
        lastActivityMs = now;

        CapriEmotion emo = emotion != null ? emotion : CapriEmotion.SMIRK;
        float pitch = emo == CapriEmotion.GLITCH ? 0.85F : (urgent ? 1.78F : 1.52F);
        playDigitalPing(mc, pitch);

        thinking = false;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = emo;
        speechText = text.trim();
        speechStartedMs = now;
        speechDisplayMs = computeDisplayDuration(speechText);
        speechAudioMs = Math.max(1400, Math.min(3000, speechText.length() * 34));
        CapriDesktopPet.triggerNotificationHop();
        CapriAiBrain.recordAssistantMessage(speechText, emo);

        if (spawnHolo) {
            CapriHoloRenderer.spawnPeripheral(emo == CapriEmotion.EXCITED || emo == CapriEmotion.SHOCK, emo == CapriEmotion.GLITCH);
        }
    }

    public static void beginThinking() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return;
        stopCurrentVoice();
        playDigitalPing(mc, 1.80F);

        long now = System.currentTimeMillis();
        lastActivityMs = now;
        thinking = true;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = CapriEmotion.STEALTH;
        speechText = "";
        speechStartedMs = now;
        speechAudioMs = 15000;
        speechDisplayMs = 20000;
    }

    public static void showDialogReply(String text, CapriEmotion emotion) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        stopCurrentVoice();
        playDigitalPing(mc, 1.45F);

        long now = System.currentTimeMillis();
        lastActivityMs = now;
        thinking = false;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = emotion != null ? emotion : CapriEmotion.SMIRK;
        speechText = text != null ? text.trim() : "";
        speechStartedMs = now;
        speechDisplayMs = computeDialogDisplayDuration(speechText);
        speechAudioMs = Mth.clamp(1600 + speechText.length() * 14, 1800, 4200);
        CapriDesktopPet.triggerNotificationHop();
    }

    public static void showConfigNotice(String text, CapriEmotion emotion) {
        Minecraft mc = Minecraft.getInstance();
        playDigitalPing(mc, 1.70F);
        long now = System.currentTimeMillis();
        lastActivityMs = now;
        thinking = false;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = emotion;
        speechText = text;
        speechStartedMs = now;
        speechDisplayMs = 6000;
        speechAudioMs = 1600;
    }

    /** Выводит результат навигационного поиска (координаты, дистанцию и направление) в HUD-плашку Капри и историю терминала. */
    public static void showWaypointResult(String text, CapriEmotion emotion) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        stopCurrentVoice();
        playDigitalPing(mc, 1.65F);

        long now = System.currentTimeMillis();
        lastActivityMs = now;
        thinking = false;
        panelActive = true;
        currentIsVoiced = false;
        speechEmotion = emotion != null ? emotion : CapriEmotion.EXCITED;
        speechText = text != null ? text.trim() : "";
        speechStartedMs = now;
        speechDisplayMs = computeDialogDisplayDuration(speechText);
        speechAudioMs = Mth.clamp(1600 + speechText.length() * 14, 1800, 3800);
        CapriAiBrain.recordAssistantMessage(speechText, speechEmotion);
    }

    /** Минимум 6 секунд + 1 секунда за каждые 35 символов текста, до 18 секунд, чтобы длинные ответы успевали читаться. */
    private static int computeDialogDisplayDuration(String text) {
        int len = text == null ? 0 : text.length();
        return Mth.clamp(6000 + Math.round(len * (1000.0F / 35.0F)), 6000, 18000);
    }

    private static int computeDisplayDuration(String text) {
        return computeDialogDisplayDuration(text);
    }

    public static boolean isThinking() {
        return thinking;
    }

    public static boolean isIntroPlaying() {
        return introStartedMs > 0L && (System.currentTimeMillis() - introStartedMs) < INTRO_TOTAL_MS;
    }

    public static boolean isSpeakingNow() {
        if (!panelActive || thinking) return false;
        long elapsed = Math.max(0L, System.currentTimeMillis() - speechStartedMs);
        float typeDur = Math.max(700.0F, speechAudioMs * 0.82F);
        return elapsed < typeDur || isVoiceCurrentlyPlaying(Minecraft.getInstance());
    }

    public static CapriEmotion getCurrentEmotion() {
        return speechEmotion != null ? speechEmotion : CapriEmotion.SMIRK;
    }

    /** Выбирает актуальный спрайт Капри для бокового портрета в терминале CapriPromptScreen. */
    public static Identifier selectTerminalSprite(long now) {
        if (thinking) {
            return CapriSprites.THINKING;
        }
        long elapsed = Math.max(0L, now - speechStartedMs);
        float typeDur = Math.max(700.0F, speechAudioMs * 0.82F);
        boolean speaking = panelActive && (elapsed < typeDur || isVoiceCurrentlyPlaying(Minecraft.getInstance()));
        if (speaking) {
            int mouthIdx = (int) ((now / 95L) % CapriSprites.LIPSYNC_FRAMES.length);
            if (speechEmotion == CapriEmotion.EXCITED && mouthIdx == 0) return CapriSprites.SURPRISED;
            if (speechEmotion == CapriEmotion.SKEPTICAL && mouthIdx == 0) return CapriSprites.SKEPTICAL;
            if ((speechEmotion == CapriEmotion.SAD || speechEmotion == CapriEmotion.SHOCK) && mouthIdx == 0) return CapriSprites.SAD;
            return CapriSprites.LIPSYNC_FRAMES[mouthIdx];
        }
        if (panelActive) {
            return switch (speechEmotion) {
                case EXCITED -> ((now / 950L) % 2L == 0L) ? CapriSprites.SURPRISED : CapriSprites.IDLE_SMIRK;
                case SKEPTICAL -> ((now / 1150L) % 2L == 0L) ? CapriSprites.SKEPTICAL : CapriSprites.LOOK_RIGHT;
                case SAD -> CapriSprites.SAD;
                case SHOCK -> ((now / 600L) % 2L == 0L) ? CapriSprites.SURPRISED_CLOSED : CapriSprites.SAD;
                case STEALTH -> CapriSprites.LOOK_UP;
                case WINK -> CapriSprites.WINK_CLOSED;
                case GLITCH -> CapriSprites.CEILING_UPSIDE;
                case SMIRK -> CapriSprites.IDLE_SMIRK;
            };
        }
        long blinkCycle = now % 3600L;
        if (blinkCycle >= 3380L && blinkCycle < 3440L) return CapriSprites.WINK_HALF;
        if (blinkCycle >= 3440L && blinkCycle < 3530L) return CapriSprites.WINK_CLOSED;
        if (blinkCycle >= 3530L) return CapriSprites.WINK_HALF;
        return ((now / 7000L) % 2L == 0L) ? CapriSprites.IDLE_SMIRK : CapriSprites.NEUTRAL;
    }

    private static boolean isVoiceCurrentlyPlaying(Minecraft mc) {
        return activeVoice != null && mc.getSoundManager().isActive(activeVoice);
    }

    private static void playDigitalPing(Minecraft mc, float pitch) {
        if (mc == null || mc.player == null) return;
        mc.getSoundManager().play(new CapriPingSound(ModSounds.QUICKHACK_SELECT, 0.42F, pitch));
    }

    public static void stopCurrentVoice() {
        Minecraft mc = Minecraft.getInstance();
        var sm = mc.getSoundManager();
        if (activeVoice != null) {
            sm.stop(activeVoice);
            activeVoice = null;
        }
        for (CapriCue c : CapriCue.values()) {
            sm.stop(c.soundEvent().location(), SoundSource.PLAYERS);
        }
    }

    private static void tick(Minecraft mc) {
        CapriHoloRenderer.tick(mc);
        CapriWaypointClient.tick(mc);
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            if (panelActive || wasEquipped) reset();
            return;
        }

        long now = System.currentTimeMillis();
        boolean equipped = CyberdeckServer.hasCapri(player);
        if (equipped && !wasEquipped) {
            // Экипировка чипа или вход в мир с уже надетым чипом -> 7-кадровая интро-анимация!
            startIntroAnimation(now);
            lastActivityMs = now;
        } else if (!equipped && wasEquipped) {
            stopCurrentVoice();
            introStartedMs = 0L;
            if (panelActive && (currentIsVoiced || thinking)) {
                panelActive = false;
                thinking = false;
            }
        }
        wasEquipped = equipped;

        if (!equipped) return;

        // Отслеживание активности игрока для AFK (> 20 сек -> сонливость -> сон)
        if (Double.isNaN(lastPlayerX)
                || Math.abs(player.getX() - lastPlayerX) > 0.015
                || Math.abs(player.getY() - lastPlayerY) > 0.015
                || Math.abs(player.getZ() - lastPlayerZ) > 0.015
                || Math.abs(player.getYRot() - lastPlayerYaw) > 0.4F
                || player.swinging || player.hurtTime > 0 || player.isCrouching()) {
            lastPlayerX = player.getX();
            lastPlayerY = player.getY();
            lastPlayerZ = player.getZ();
            lastPlayerYaw = player.getYRot();
            lastActivityMs = now;
        }

        if (player.hurtTime > 0) {
            lastHurtMs = now;
            lastCombatMs = now;
        } else if (player.swinging) {
            lastCombatMs = now;
        }

        if (player.tickCount % 10 == 0) {
            AABB near = player.getBoundingBox().inflate(8.0);
            nearbyHostile = !mc.level.getEntitiesOfClass(LivingEntity.class, near,
                    e -> e != player && e.isAlive() && e instanceof Enemy).isEmpty();
        }

        if (panelActive && !thinking && now - speechStartedMs > speechDisplayMs) {
            panelActive = false;
            currentIsVoiced = false;
        }
    }

    private enum PoseAnchor { NORMAL, CEILING, DOCK_RIGHT, SIT_PANEL }

    private record SpriteChoice(Identifier texture, PoseAnchor anchor, boolean rgbGlitch) {}

    /** Выбирает точный спрайт Капри из CapriCore и точку привязки под текущее состояние, интро, липсинк или AFK. */
    private static SpriteChoice selectSprite(LocalPlayer player, Minecraft mc, long now, boolean isTyping) {
        // 1. 7-кадровая интро-анимация при установке чипа / входе в мир (~13.5 FPS)
        if (introStartedMs > 0L) {
            long introAge = now - introStartedMs;
            if (introAge >= 0L && introAge < INTRO_TOTAL_MS) {
                int idx = Math.min(CapriSprites.INTRO_FRAMES.length - 1, (int) (introAge / INTRO_FRAME_MS));
                return new SpriteChoice(CapriSprites.INTRO_FRAMES[idx], PoseAnchor.NORMAL, idx == 0);
            } else {
                introStartedMs = 0L;
            }
        }

        boolean highPsychosis = ClientSandevistanState.psychosis() || ClientSandevistanState.streak >= 2;

        // 2. Ожидание ответа нейросети (SYNCING // BLACKWALL...)
        if (thinking) {
            Identifier tex = ((now / 1150L) % 2L == 0L) ? CapriSprites.THINKING : CapriSprites.LOOK_UP;
            return new SpriteChoice(tex, PoseAnchor.NORMAL, false);
        }

        // 3. Высокий киберпсихоз или скрытность (Shift) -> свисает сверху экрана!
        if (highPsychosis || (panelActive && speechEmotion == CapriEmotion.GLITCH)) {
            Identifier tex = ((now / 1400L) % 3L == 0L) ? CapriSprites.CEILING : CapriSprites.CEILING_UPSIDE;
            return new SpriteChoice(tex, PoseAnchor.CEILING, true);
        }
        if (player.isCrouching() && !panelActive) {
            return new SpriteChoice(CapriSprites.CEILING, PoseAnchor.CEILING, false);
        }

        // 4. Активная реплика или ответ ИИ -> липсинк при печати / эмоциональная поза / посадка на край плашки
        if (panelActive) {
            boolean speaking = isTyping || isVoiceCurrentlyPlaying(mc);
            if (speaking) {
                // Цикличный 4-кадровый липсинк рта
                int mouthIdx = (int) ((now / 95L) % CapriSprites.LIPSYNC_FRAMES.length);
                if (speechEmotion == CapriEmotion.EXCITED && mouthIdx == 0) {
                    return new SpriteChoice(CapriSprites.SURPRISED, PoseAnchor.NORMAL, false);
                }
                if (speechEmotion == CapriEmotion.SKEPTICAL && mouthIdx == 0) {
                    return new SpriteChoice(CapriSprites.SKEPTICAL, PoseAnchor.NORMAL, false);
                }
                if ((speechEmotion == CapriEmotion.SAD || speechEmotion == CapriEmotion.SHOCK) && mouthIdx == 0) {
                    return new SpriteChoice(CapriSprites.SAD, PoseAnchor.NORMAL, false);
                }
                return new SpriteChoice(CapriSprites.LIPSYNC_FRAMES[mouthIdx], PoseAnchor.NORMAL, false);
            }
            // После завершения печати — выразительная поза эмоции (или сидит на верхнем крае текстовой плашки!)
            return switch (speechEmotion) {
                case EXCITED -> new SpriteChoice(
                        ((now / 900L) % 2L == 0L) ? CapriSprites.SURPRISED : CapriSprites.CROUCH,
                        PoseAnchor.NORMAL, false);
                case SKEPTICAL -> new SpriteChoice(
                        ((now / 1100L) % 2L == 0L) ? CapriSprites.SKEPTICAL : CapriSprites.LOOK_RIGHT,
                        PoseAnchor.NORMAL, false);
                case SAD -> new SpriteChoice(CapriSprites.SAD, PoseAnchor.NORMAL, false);
                case SHOCK -> new SpriteChoice(
                        ((now / 550L) % 2L == 0L) ? CapriSprites.SURPRISED_CLOSED : CapriSprites.SAD,
                        PoseAnchor.NORMAL, false);
                case STEALTH -> new SpriteChoice(CapriSprites.CEILING, PoseAnchor.CEILING, false);
                case WINK -> new SpriteChoice(CapriSprites.WINK_CLOSED, PoseAnchor.NORMAL, false);
                case GLITCH -> new SpriteChoice(CapriSprites.CEILING_UPSIDE, PoseAnchor.CEILING, true);
                case SMIRK -> new SpriteChoice(CapriSprites.SIT_EDGE, PoseAnchor.SIT_PANEL, false);
            };
        }

        // 5. Низкое здоровье (< 30%) или недавний урон
        if (player.getHealth() < player.getMaxHealth() * 0.30F || now - lastHurtMs < 2200L) {
            Identifier tex = (now - lastHurtMs < 750L) ? CapriSprites.SURPRISED_CLOSED : CapriSprites.SAD;
            return new SpriteChoice(tex, PoseAnchor.NORMAL, false);
        }

        // 6. Бой (рядом враги или недавняя атака)
        if (nearbyHostile || now - lastCombatMs < 4500L) {
            Identifier tex = (now - lastCombatMs < 900L) ? CapriSprites.SURPRISED : CapriSprites.CROUCH;
            return new SpriteChoice(tex, PoseAnchor.NORMAL, false);
        }

        // 7. Ночь или долгое бездействие (AFK > 20 сек -> sleepy -> sleep)
        long idleMs = lastActivityMs == 0L ? 0L : (now - lastActivityMs);
        boolean isOverworldNight = player.level().dimension().equals(Level.OVERWORLD)
                && (player.level().getOverworldClockTime() % 24000L) >= 13500L;
        if (idleMs > 32000L || (isOverworldNight && idleMs > 14000L)) {
            return new SpriteChoice(CapriSprites.SLEEP, PoseAnchor.NORMAL, false);
        }
        if (idleMs > 20000L || (isOverworldNight && idleMs > 5000L)) {
            return new SpriteChoice(CapriSprites.SLEEPY, PoseAnchor.NORMAL, false);
        }

        // 8. Обычный покой с естественным морганием каждые 3.5 сек (wink_half -> wink_closed -> wink_half)
        long blinkCycle = now % 3600L;
        if (blinkCycle >= 3380L && blinkCycle < 3440L) {
            return new SpriteChoice(CapriSprites.WINK_HALF, PoseAnchor.NORMAL, false);
        }
        if (blinkCycle >= 3440L && blinkCycle < 3530L) {
            return new SpriteChoice(CapriSprites.WINK_CLOSED, PoseAnchor.NORMAL, false);
        }
        if (blinkCycle >= 3530L) {
            return new SpriteChoice(CapriSprites.WINK_HALF, PoseAnchor.NORMAL, false);
        }

        // Плавное чередование спокойных поз: smirk, neutral и dock-right у правого края экрана
        long posePhase = (now / 9000L) % 4L;
        if (posePhase == 3L) {
            return new SpriteChoice(CapriSprites.DOCK_RIGHT, PoseAnchor.DOCK_RIGHT, false);
        }
        if (posePhase == 1L) {
            return new SpriteChoice(CapriSprites.NEUTRAL, PoseAnchor.NORMAL, false);
        }
        return new SpriteChoice(CapriSprites.IDLE_SMIRK, PoseAnchor.NORMAL, false);
    }

    private static void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        boolean hasCapri = CyberdeckServer.hasCapri(player);
        if (!hasCapri && !panelActive) return;
        // Когда открыт терминал связи (клавиша H), он сам рисует ленту истории и спрайт Капри справа
        if (mc.gui.screen() instanceof CapriPromptScreen) return;

        long now = System.currentTimeMillis();
        float dt = lastRenderMs == 0L ? 0.016F : Math.min(0.1F, (now - lastRenderMs) / 1000.0F);
        lastRenderMs = now;

        float slideGoal = panelActive ? 1.0F : 0.0F;
        panelSlide += (slideGoal - panelSlide) * Math.min(1.0F, dt * 11.5F);
        if (!panelActive && panelSlide < 0.015F) panelSlide = 0.0F;

        long elapsed = Math.max(0L, now - speechStartedMs);
        float typeDur = Math.max(700.0F, speechAudioMs * 0.82F);
        boolean isTyping = panelActive && !thinking && elapsed < typeDur;

        SpriteChoice choice = selectSprite(player, mc, now, isTyping);
        int sw = mc.getWindow().getGuiScaledWidth();
        float flick = HoloUi.flicker(now, 71);
        int size = SPRITE_SIZE;

        // Во время интро рисуем крупный спрайт в правом верхнем углу; в обычной игре Капри живёт как Desktop Pet внизу/на хотбаре
        boolean showTopRightSprite = isIntroPlaying();

        // Позиция плашки диалога в правом верхнем углу (не перекрывает хотбар и Desktop Pet)
        int panelFullW = speechText.length() > 160 ? 228 : 196;
        int panelRightX = showTopRightSprite ? (sw - size + 6) : (sw - HUD_MARGIN);
        int panelTopY = (showTopRightSprite && choice.anchor == PoseAnchor.SIT_PANEL) ? 58 : 10;

        if (panelSlide > 0.02F) {
            drawSpeechPanel(g, mc, panelRightX, panelTopY, panelFullW, panelSlide, choice.rgbGlitch, flick, now);
        }

        if (showTopRightSprite) {
            int bob = Math.round(Mth.sin(now * 0.0028F) * 2.5F);
            int drawX = sw - size - HUD_MARGIN;
            int drawY = HUD_MARGIN + bob;
            if (choice.rgbGlitch) {
                int shift = ((now / 55L) % 2L == 0L) ? 3 : -3;
                blitSprite(g, choice.texture, drawX + shift, drawY, size, HoloUi.argb(0.42F * flick, MAGENTA));
                blitSprite(g, choice.texture, drawX - shift, drawY, size, HoloUi.argb(0.36F * flick, NEON_GREEN));
            }
            blitSprite(g, choice.texture, drawX, drawY, size, HoloUi.argb(0.96F * flick, 0xFFFFFF));
        }

        // Компактная подсказка клавиш [H] ЧАТ • [G] РАДАР в правом верхнем углу (под плашкой, если она скрыта)
        if (hasCapri && !(mc.gui.screen() instanceof CapriPromptScreen) && !panelActive && !showTopRightSprite) {
            String keyTag = "[" + HoloUi.key(CapriCommandsClient.CHAT_KEY) + "] CAPRI  ["
                    + HoloUi.key(CapriCommandsClient.RADIAL_KEY) + "] RADAR";
            float kScale = 0.52F;
            int kw = Math.round(mc.font.width(keyTag) * kScale) + 6;
            int kx = sw - kw - HUD_MARGIN;
            int ky = HUD_MARGIN;
            g.fill(kx, ky, kx + kw, ky + 9, 0xB80A050E);
            g.fill(kx, ky, kx + kw, ky + 1, HoloUi.argb(0.80F * flick, MAGENTA));
            drawScaledText(g, mc.font, keyTag, kx + 3, ky + 2, NEON_GREEN, 0.92F * flick, kScale);
        }
    }

    private static void blitSprite(GuiGraphicsExtractor g, Identifier tex, int x, int y, int size, int argb) {
        g.blit(RenderPipelines.GUI_TEXTURED, tex, x, y, 0.0F, 0.0F,
                size, size, CapriSprites.TEX_W, CapriSprites.TEX_H,
                CapriSprites.TEX_W, CapriSprites.TEX_H, argb);
    }

    private static void drawSpeechPanel(GuiGraphicsExtractor g, Minecraft mc,
                                        int rightX, int topY, int fullW, float slide,
                                        boolean rgbGlitch, float flick, long now) {
        Font font = mc.font;
        long elapsed = Math.max(0L, now - speechStartedMs);

        String displayStr;
        if (thinking) {
            int dots = (int) ((now / 280L) % 4L);
            displayStr = Component.translatable("capri.sandevistan.syncing").getString() + ".".repeat(dots);
        } else {
            float typeDur = Math.max(700.0F, speechAudioMs * 0.82F);
            float typeProgress = Mth.clamp(elapsed / typeDur, 0.0F, 1.0F);
            int chars = speechText.isEmpty() ? 0 : Mth.clamp(Math.round(speechText.length() * typeProgress), 1, speechText.length());
            displayStr = speechText.substring(0, chars);
            if (typeProgress < 0.99F && ((now / 160L) % 2L == 0L)) {
                displayStr = displayStr + "▌";
            }
        }

        int curW = Math.max(18, Math.round(fullW * slide));
        int textAreaW = fullW - 14;
        float textScale = 0.66F;
        List<FormattedCharSequence> wrapped = font.split(Component.literal(displayStr), Math.round(textAreaW / textScale));
        int lines = Math.max(2, Math.min(12, wrapped.size()));
        int panelH = Math.max(40, 22 + lines * 8);

        int x1 = rightX;
        int x0 = x1 - curW;
        int y0 = topY;
        int y1 = y0 + panelH;
        float alpha = Mth.clamp(slide * 1.15F, 0.0F, 1.0F) * flick;

        HoloUi.glow(g, x0, y0, x1, y1, MAGENTA, 0.20F * alpha, 3);
        g.fillGradient(x0, y0, x1, y1,
                HoloUi.argb(0.88F * alpha, 0x1A0614),
                HoloUi.argb(0.92F * alpha, BG_DARK));

        int scanCol = HoloUi.argb(0.08F * alpha, MAGENTA);
        for (int sy = y0 + 2; sy < y1 - 2; sy += 2) {
            g.fill(x0 + 1, sy, x1 - 1, sy + 1, scanCol);
        }
        int sweepY = y0 + 2 + (int) ((now / 40L) % Math.max(1, panelH - 4));
        g.fill(x0 + 1, sweepY, x1 - 1, sweepY + 1, HoloUi.argb(0.20F * alpha, NEON_GREEN));

        int border = HoloUi.argb(0.85F * alpha, MAGENTA);
        g.fill(x0, y0, x1, y0 + 1, border);
        g.fill(x0, y1 - 1, x1, y1, border);
        g.fill(x0, y0, x0 + 1, y1, border);
        g.fill(x1 - 1, y0, x1, y1, border);
        g.fill(x0, y0, x0 + 3, y1, HoloUi.argb(0.95F * alpha, MAGENTA));
        g.fill(x0, y0, x0 + 3, y0 + 11, HoloUi.argb(0.98F * alpha, NEON_GREEN));

        if (slide < 0.55F) return;
        float textAlpha = Mth.clamp((slide - 0.55F) / 0.45F, 0.0F, 1.0F) * alpha;

        int tx = x0 + 7;
        int ty = y0 + 4;
        drawScaledText(g, font, "CAPRI", tx, ty, NEON_GREEN, textAlpha, 0.72F);
        drawScaledText(g, font, "// BLACKWALL", tx + 22, ty + 1, MAGENTA, 0.94F * textAlpha, 0.58F);

        boolean eqActive = thinking || elapsed < speechAudioMs || isVoiceCurrentlyPlaying(mc);
        drawEqualizer(g, x1 - 36, ty + 1, 10, 7, eqActive, textAlpha, now);

        g.fill(tx, ty + 9, x1 - 5, ty + 10, HoloUi.argb(0.45F * textAlpha, MAGENTA));
        g.fill(tx, ty + 9, tx + 24, ty + 10, HoloUi.argb(0.90F * textAlpha, NEON_GREEN));

        int lineY = ty + 13;
        int colorRgb = thinking ? (((now / 260L) % 2L == 0L) ? NEON_GREEN : MAGENTA)
                : (rgbGlitch ? 0xFFE6EE : 0xFFF2F8);
        int textArgb = HoloUi.argb(0.98F * textAlpha, colorRgb);
        int limit = Math.min(12, wrapped.size());
        for (int i = 0; i < limit; i++) {
            g.pose().pushMatrix();
            g.pose().translate(tx, lineY + i * 8);
            g.pose().scale(textScale, textScale);
            g.text(font, wrapped.get(i), 0, 0, textArgb, false);
            g.pose().popMatrix();
        }
    }

    private static void drawEqualizer(GuiGraphicsExtractor g, int x, int y, int bars, int maxH,
                                      boolean active, float alpha, long now) {
        for (int i = 0; i < bars; i++) {
            float wave = active
                    ? (0.28F + 0.72F * Math.abs(Mth.sin(now * 0.016F + i * 0.92F) * Mth.cos(now * 0.010F - i * 0.45F)))
                    : 0.16F;
            int bh = Math.max(1, Math.round(maxH * wave));
            int bx = x + i * 3;
            int col = (i % 3 == 0) ? NEON_GREEN : MAGENTA;
            g.fill(bx, y + maxH - bh, bx + 2, y + maxH, HoloUi.argb((active ? 0.95F : 0.38F) * alpha, col));
        }
    }

    private static void drawScaledText(GuiGraphicsExtractor g, Font font, String text,
                                       int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private static final class CapriVoiceSound extends AbstractTickableSoundInstance {
        CapriVoiceSound(SoundEvent event) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.looping = false;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.x = 0.0;
            this.y = 0.0;
            this.z = 0.0;
            this.volume = 0.95F;
            this.pitch = 1.0F;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) {
                stop();
            }
        }
    }

    private static final class CapriPingSound extends AbstractTickableSoundInstance {
        CapriPingSound(SoundEvent event, float vol, float pitch) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.looping = false;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = vol;
            this.pitch = pitch;
        }

        @Override
        public void tick() {}
    }
}
