package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.KiroshiServer;
import com.smi7i.sandevistan.KiroshiStatePayload;
import com.smi7i.sandevistan.KiroshiType;
import com.smi7i.sandevistan.ModAttachments;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DecoratedPotBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Оптика «Кироси» (слот головы):
 * 1) Импульсное сканирование местности (48м для целей, 18м для контейнеров и руд);
 * 2) Оптический зум (2x / 4x / 8x) с дальномерной шкалой на визоре;
 * 3) Голографическая карточка телеметрии цели (HP, броня, дистанция, оружие).
 */
public final class KiroshiClient {
    public static KeyMapping SCAN_KEY;
    public static KeyMapping ZOOM_KEY;

    // ===== Настройки сканера =====
    public static final double SCAN_RADIUS = 48.0;
    public static final double BLOCK_SCAN_RADIUS = 18.0;
    public static final int SCAN_PHASE_TICKS = 30;      // 1.5 сек — волна сканирования по земле
    public static final int HIGHLIGHT_TICKS = 160;      // 8.0 сек — удержание подсветки
    public static final int COOLDOWN_TICKS = 120;       // 6.0 сек — перезарядка
    private static final int COOLDOWN_POPUP_TICKS = 32; // 1.6 сек — окно перезарядки
    private static final int MAX_HIGHLIGHTED_BLOCKS = 120;

    // ===== Настройки оптического зума =====
    private static final float[] ZOOM_LEVELS = {1.0F, 2.0F, 4.0F, 8.0F};
    private static final int ZOOM_HOLD_THRESHOLD_TICKS = 7; // > 0.35 сек — режим удержания
    private static final double RANGEFINDER_MAX_DIST = 128.0;

    // ===== Цвета Cyberpunk 2077 =====
    public static final int COLOR_HOSTILE = 0xFF2A2A;   // Красный — враги
    public static final int COLOR_POTENTIAL = 0xFFAA1D; // Оранжево-жёлтый — потенциальные угрозы / контейнеры
    public static final int COLOR_FRIENDLY = 0x2EFF6E;  // Зелёный — мирные / базовые руды
    public static final int COLOR_RARE_ORE = 0x28F0FF;  // Неоново-бирюзовый — редкие руды

    private static final int CYAN = 0x2AE0C0;
    private static final int RED = 0xFF3A4A;
    private static final int WIDTH = 196;
    private static final int HEIGHT = 52;

    public enum Threat {
        HOSTILE(COLOR_HOSTILE, "hud.sandevistan.threat.hostile"),
        POTENTIAL(COLOR_POTENTIAL, "hud.sandevistan.threat.potential"),
        FRIENDLY(COLOR_FRIENDLY, "hud.sandevistan.threat.friendly");

        public final int color;
        public final String labelKey;

        Threat(int color, String labelKey) {
            this.color = color;
            this.labelKey = labelKey;
        }

        public String localizedLabel() {
            return Component.translatable(labelKey).getString();
        }
    }

    public enum BlockCategory {
        REDSTONE_TRAP(0xFF364A, 4),
        CONTAINER(COLOR_POTENTIAL, 3),
        RARE_ORE(COLOR_RARE_ORE, 2),
        COMMON_ORE(COLOR_FRIENDLY, 1);

        public final int color;
        public final int priority;

        BlockCategory(int color, int priority) {
            this.color = color;
            this.priority = priority;
        }
    }

    public static final int ORACLE_PERSIST_TICKS = 300; // 15 секунд удержания подсветки у «Оракула»
    private static final double SENTRY_REDSTONE_RADIUS = 20.0;
    private static final double ORACLE_SCAN_RADIUS = 20.0;
    private static final int COLOR_PRIORITY_TARGET = 0xFFD028;

    // ===== Состояние сканера =====
    private static int scanTicksLeft = 0;
    private static int highlightTicksLeft = 0;
    private static int cooldownTicksLeft = 0;
    private static boolean prevScanDown = false;
    private static Vec3 scanOrigin = null;

    private static final Map<UUID, Threat> SCANNED_TARGETS = new HashMap<>();
    private static final Set<BlockPos> CHECKED_BLOCKS = new HashSet<>();
    private static final Map<BlockPos, BlockCategory> SCANNED_BLOCKS = new HashMap<>();
    // Спец-эффекты «Часового» и «Оракула» в режиме сканера / после выхода из сканера
    private static final Map<UUID, Threat> LIVE_SCANNER_TARGETS = new HashMap<>();
    private static final Map<BlockPos, BlockCategory> LIVE_SCANNER_BLOCKS = new HashMap<>();
    private static final Map<UUID, Threat> ORACLE_PERSIST_TARGETS = new HashMap<>();
    private static int oraclePersistTicksLeft = 0;
    private static UUID oraclePriorityUuid = null;
    private static int oraclePriorityEntityId = -1;
    private static int oraclePriorityTicksLeft = 0;
    private static int liveScanRefreshTick = 0;
    private static boolean lastSentScannerActive = false;
    private static int lastSentPriorityId = -1;
    private static int stateHeartbeatTicks = 0;
    private static int hostileCount = 0;
    private static int potentialCount = 0;
    private static int friendlyCount = 0;
    private static int containerCount = 0;
    private static int oreCount = 0;

    // ===== Состояние оптического зума =====
    private static int zoomIndex = 0;
    private static float currentZoom = 1.0F;
    private static float prevZoom = 1.0F;
    private static boolean prevZoomDown = false;
    private static int zoomHoldTicks = 0;
    private static double measuredDistance = -1.0;
    private static BlockPos measuredBlockPos = null;

    // ===== Состояние карточки цели при наведении =====
    private static LivingEntity hoveredTarget = null;
    private static double hoveredDistance = 0.0;
    private static float targetCardAlpha = 0.0F;

    private static Holo3D.Panel statusPanel;
    private static Holo3D.Panel cooldownPanel;

    private KiroshiClient() {}

    public static void init(KeyMapping.Category category) {
        SCAN_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.kiroshi_scan", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
        ZOOM_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.kiroshi_zoom", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, category));

        KiroshiScanRenderer.init();

        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("sandevistan", "kiroshi_visor"), KiroshiClient::renderVisorHud);

        ClientTickEvents.END_CLIENT_TICK.register(KiroshiClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        scanTicksLeft = 0;
        highlightTicksLeft = 0;
        cooldownTicksLeft = 0;
        prevScanDown = false;
        scanOrigin = null;
        SCANNED_TARGETS.clear();
        CHECKED_BLOCKS.clear();
        SCANNED_BLOCKS.clear();
        LIVE_SCANNER_TARGETS.clear();
        LIVE_SCANNER_BLOCKS.clear();
        ORACLE_PERSIST_TARGETS.clear();
        oraclePersistTicksLeft = 0;
        oraclePriorityUuid = null;
        oraclePriorityEntityId = -1;
        oraclePriorityTicksLeft = 0;
        liveScanRefreshTick = 0;
        lastSentScannerActive = false;
        lastSentPriorityId = -1;
        stateHeartbeatTicks = 0;
        hostileCount = 0;
        potentialCount = 0;
        friendlyCount = 0;
        containerCount = 0;
        oreCount = 0;

        zoomIndex = 0;
        currentZoom = 1.0F;
        prevZoom = 1.0F;
        prevZoomDown = false;
        zoomHoldTicks = 0;
        measuredDistance = -1.0;
        measuredBlockPos = null;

        hoveredTarget = null;
        hoveredDistance = 0.0;
        targetCardAlpha = 0.0F;

        KiroshiScanRenderer.clear();
        removePanels();
    }

    private static void removePanels() {
        if (statusPanel != null) {
            statusPanel.remove();
            statusPanel = null;
        }
        if (cooldownPanel != null) {
            cooldownPanel.remove();
            cooldownPanel = null;
        }
    }

    @Nullable
    public static KiroshiType getEquippedType(@Nullable Player player) {
        return KiroshiServer.getType(player);
    }

    public static boolean hasKiroshiEquipped(Player player) {
        return getEquippedType(player) != null;
    }

    public static int getVisorAccentColor() {
        Player p = Minecraft.getInstance().player;
        KiroshiType type = getEquippedType(p);
        return type != null ? type.visorRgb : CYAN;
    }

    public static float[] getZoomLevels(@Nullable Player player) {
        KiroshiType type = getEquippedType(player);
        return type != null ? type.zoomLevels : ZOOM_LEVELS;
    }

    public static boolean isOraclePriorityTarget(@Nullable Entity entity) {
        return entity != null && oraclePriorityTicksLeft > 0 && entity.getUUID().equals(oraclePriorityUuid);
    }

    public static int getOraclePersistTicksLeft() {
        return oraclePersistTicksLeft;
    }

    public static boolean isScanning() {
        return scanTicksLeft > 0;
    }

    public static boolean isHighlighting() {
        return highlightTicksLeft > 0 || !LIVE_SCANNER_BLOCKS.isEmpty();
    }

    public static float getHighlightAlpha(float partial) {
        if (!LIVE_SCANNER_BLOCKS.isEmpty() || scanTicksLeft > 0) return 0.85F;
        if (highlightTicksLeft <= 0) return 0.0F;
        float remain = Mth.clamp((highlightTicksLeft - partial) / HIGHLIGHT_TICKS, 0.0F, 1.0F);
        return remain > 0.2F ? 0.85F : (remain / 0.2F) * 0.85F;
    }

    public static Vec3 getScanOrigin() {
        return scanOrigin;
    }

    public static float getScanAgeTicks(float partial) {
        if (scanTicksLeft <= 0) return 0.0F;
        return (SCAN_PHASE_TICKS - scanTicksLeft) + partial;
    }

    public static boolean isEntityHighlighted(Entity entity) {
        UUID id = entity.getUUID();
        if (oraclePriorityTicksLeft > 0 && id.equals(oraclePriorityUuid)) return true;
        if (oraclePersistTicksLeft > 0 && ORACLE_PERSIST_TARGETS.containsKey(id)) return true;
        if (!LIVE_SCANNER_TARGETS.isEmpty() && LIVE_SCANNER_TARGETS.containsKey(id)) return true;
        if (scanTicksLeft <= 0 && highlightTicksLeft <= 0) return false;
        return SCANNED_TARGETS.containsKey(id);
    }

    public static int getHighlightColor(Entity entity) {
        UUID id = entity.getUUID();
        if (oraclePriorityTicksLeft > 0 && id.equals(oraclePriorityUuid)) {
            return COLOR_PRIORITY_TARGET;
        }
        Threat live = LIVE_SCANNER_TARGETS.get(id);
        if (live != null) return live.color;
        Threat oracle = ORACLE_PERSIST_TARGETS.get(id);
        if (oracle != null) return oracle.color;
        Threat cached = SCANNED_TARGETS.get(id);
        if (cached != null) return cached.color;
        return classify(entity, Minecraft.getInstance().player).color;
    }

    public static boolean isZooming() {
        return zoomIndex > 0 || currentZoom > 1.02F;
    }

    public static float getCurrentZoom() {
        return currentZoom;
    }

    public static float getZoomFactor(float partial) {
        return Mth.lerp(partial, prevZoom, currentZoom);
    }

    public static boolean isScannerActive() {
        return scanTicksLeft > 0 || highlightTicksLeft > 0;
    }

    public static boolean isScannerOnCooldown() {
        return cooldownTicksLeft > 0 && !isScannerActive();
    }

    public static float getScannerCooldownProgress() {
        if (cooldownTicksLeft <= 0) return 1.0F;
        return 1.0F - Mth.clamp(cooldownTicksLeft / (float) COOLDOWN_TICKS, 0.0F, 1.0F);
    }

    public static float getScannerDurationProgress() {
        if (scanTicksLeft > 0) return 1.0F;
        if (highlightTicksLeft > 0) return Mth.clamp(highlightTicksLeft / (float) HIGHLIGHT_TICKS, 0.0F, 1.0F);
        return 0.0F;
    }

    public static int getActiveZoomIndex() {
        return zoomIndex;
    }

    /** Цель под прицелом для быстрых скриптов Кибердеки (визор Кироси активен и дистанция ≤ 18 блоков). */
    public static LivingEntity getQuickhackTarget() {
        boolean visorMode = scanTicksLeft > 0 || highlightTicksLeft > 0 || zoomIndex > 0 || currentZoom > 1.03F;
        if (!visorMode || hoveredTarget == null || !hoveredTarget.isAlive()) return null;
        return hoveredDistance <= 18.0 ? hoveredTarget : null;
    }

    /** Показывается ли сейчас список быстрых скриптов рядом с карточкой цели Кироси. */
    public static boolean isQuickhackMenuVisible(Player player) {
        return hasKiroshiEquipped(player) && CyberdeckServer.hasCyberdeck(player) && getQuickhackTarget() != null;
    }

    /** Прокрутка колёсика мыши меняет кратность зума текущей модели Кироси. */
    public static boolean onZoomScroll(double yOffset) {
        if (zoomIndex <= 0 || Math.abs(yOffset) < 0.01) return false;
        Minecraft mc = Minecraft.getInstance();
        if (!hasKiroshiEquipped(mc.player)) return false;

        float[] levels = getZoomLevels(mc.player);
        int next = zoomIndex + (yOffset > 0 ? 1 : -1);
        next = Mth.clamp(next, 1, levels.length - 1);
        if (next != zoomIndex) {
            zoomIndex = next;
            if (mc.player != null) {
                mc.player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 1.35F + 0.15F * zoomIndex);
            }
        }
        return true;
    }

    /** Классификация цели как в Cyberpunk 2077: враг / потенциальная угроза / мирный. */
    public static Threat classify(Entity entity, Player viewer) {
        if (entity instanceof Enemy) {
            return Threat.HOSTILE;
        }
        if (entity instanceof NeutralMob neutral && neutral.isAngry()) {
            return Threat.HOSTILE;
        }
        if (entity instanceof Mob mob && mob.getTarget() != null) {
            return Threat.HOSTILE;
        }
        if (entity instanceof NeutralMob) {
            return Threat.POTENTIAL;
        }
        if (entity instanceof Player other) {
            if (viewer != null && viewer.isAlliedTo(other)) {
                return Threat.FRIENDLY;
            }
            return Threat.POTENTIAL;
        }
        return Threat.FRIENDLY;
    }

    /** Определяет редстоун-механизмы и динамит для подсветки «Кироси «Часовой»» сквозь стены. */
    public static boolean isRedstoneOrTnt(Block block) {
        return block == Blocks.TNT
                || block == Blocks.REDSTONE_WIRE
                || block == Blocks.REDSTONE_TORCH || block == Blocks.REDSTONE_WALL_TORCH
                || block == Blocks.REDSTONE_BLOCK || block == Blocks.REDSTONE_LAMP
                || block == Blocks.REPEATER || block == Blocks.COMPARATOR
                || block == Blocks.DISPENSER || block == Blocks.DROPPER
                || block == Blocks.PISTON || block == Blocks.STICKY_PISTON
                || block == Blocks.OBSERVER || block == Blocks.LEVER
                || block == Blocks.TRIPWIRE_HOOK || block == Blocks.TRIPWIRE
                || block == Blocks.DAYLIGHT_DETECTOR || block == Blocks.TARGET
                || block == Blocks.TRAPPED_CHEST || block == Blocks.HOPPER
                || block == Blocks.SCULK_SENSOR || block == Blocks.CALIBRATED_SCULK_SENSOR
                || block instanceof ButtonBlock
                || block instanceof BasePressurePlateBlock;
    }

    /** Классификация блоков для тактического сканера (контейнеры, руды, а с «Часовым» — редстоун/TNT). */
    public static BlockCategory classifyBlock(Level level, BlockPos pos, BlockState state, boolean includeRedstone) {
        if (state.isAir()) return null;
        Block block = state.getBlock();

        if (includeRedstone && isRedstoneOrTnt(block)) {
            return BlockCategory.REDSTONE_TRAP;
        }

        if (block instanceof EnderChestBlock || block instanceof DecoratedPotBlock) {
            return BlockCategory.CONTAINER;
        }
        if (state.hasBlockEntity()) {
            BlockEntity be = level.getBlockEntity(pos);
            if (be instanceof Container) {
                return BlockCategory.CONTAINER;
            }
        }

        if (block == Blocks.DIAMOND_ORE || block == Blocks.DEEPSLATE_DIAMOND_ORE
                || block == Blocks.EMERALD_ORE || block == Blocks.DEEPSLATE_EMERALD_ORE
                || block == Blocks.ANCIENT_DEBRIS
                || block == Blocks.GOLD_ORE || block == Blocks.DEEPSLATE_GOLD_ORE || block == Blocks.NETHER_GOLD_ORE
                || block == Blocks.LAPIS_ORE || block == Blocks.DEEPSLATE_LAPIS_ORE
                || block == Blocks.REDSTONE_ORE || block == Blocks.DEEPSLATE_REDSTONE_ORE) {
            return BlockCategory.RARE_ORE;
        }

        if (block == Blocks.IRON_ORE || block == Blocks.DEEPSLATE_IRON_ORE
                || block == Blocks.COPPER_ORE || block == Blocks.DEEPSLATE_COPPER_ORE
                || block == Blocks.COAL_ORE || block == Blocks.DEEPSLATE_COAL_ORE
                || block == Blocks.NETHER_QUARTZ_ORE) {
            return BlockCategory.COMMON_ORE;
        }

        return null;
    }

    private static void tick(Minecraft mc) {
        KiroshiScanRenderer.tick();

        Player player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        KiroshiType equippedType = getEquippedType(player);
        boolean equipped = equippedType != null;
        if (!equipped) {
            if (scanTicksLeft > 0 || highlightTicksLeft > 0 || !LIVE_SCANNER_TARGETS.isEmpty()
                    || !LIVE_SCANNER_BLOCKS.isEmpty() || oraclePersistTicksLeft > 0 || oraclePriorityTicksLeft > 0) {
                scanTicksLeft = 0;
                highlightTicksLeft = 0;
                scanOrigin = null;
                SCANNED_TARGETS.clear();
                CHECKED_BLOCKS.clear();
                SCANNED_BLOCKS.clear();
                LIVE_SCANNER_TARGETS.clear();
                LIVE_SCANNER_BLOCKS.clear();
                ORACLE_PERSIST_TARGETS.clear();
                oraclePersistTicksLeft = 0;
                oraclePriorityUuid = null;
                oraclePriorityEntityId = -1;
                oraclePriorityTicksLeft = 0;
                KiroshiScanRenderer.clear();
                removePanels();
            }
            zoomIndex = 0;
            zoomHoldTicks = 0;
            prevZoomDown = false;
            hoveredTarget = null;
            syncStateToServer(false, -1);
        }

        boolean noScreen = mc.gui.screen() == null;

        // ===== 1. Управление оптическим зумом (Z) =====
        float[] levels = getZoomLevels(player);
        if (zoomIndex >= levels.length) {
            zoomIndex = levels.length - 1;
        }
        prevZoom = currentZoom;
        boolean zoomDown = equipped && ZOOM_KEY != null && ZOOM_KEY.isDown() && noScreen;
        if (zoomDown && !prevZoomDown) {
            zoomHoldTicks = 0;
            zoomIndex = (zoomIndex + 1) % levels.length;
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.4F, zoomIndex == 0 ? 0.9F : 1.3F + 0.12F * zoomIndex);
        } else if (zoomDown) {
            zoomHoldTicks++;
        } else if (prevZoomDown && zoomHoldTicks >= ZOOM_HOLD_THRESHOLD_TICKS && zoomIndex > 0) {
            zoomIndex = 0;
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 0.9F);
        }
        prevZoomDown = zoomDown;

        float targetZoom = equipped ? levels[zoomIndex] : 1.0F;
        currentZoom += (targetZoom - currentZoom) * 0.32F;
        if (Math.abs(currentZoom - 1.0F) < 0.005F && zoomIndex == 0) {
            currentZoom = 1.0F;
        }

        // ===== 2. Дальномер и карточка цели под прицелом =====
        if (equipped && noScreen) {
            updateTelemetryRaycast(mc, player);
            updateSpecializedOptics(player, equippedType);
        } else {
            hoveredTarget = null;
            measuredDistance = -1.0;
            measuredBlockPos = null;
            if (equipped) {
                syncStateToServer(false, oraclePriorityTicksLeft > 0 ? oraclePriorityEntityId : -1);
            }
        }

        float cardTargetAlpha = hoveredTarget != null ? 1.0F : 0.0F;
        targetCardAlpha += (cardTargetAlpha - targetCardAlpha) * 0.35F;
        if (targetCardAlpha < 0.02F) targetCardAlpha = 0.0F;

        // ===== 3. Запуск и цикл сканирования (R) =====
        boolean scanDown = SCAN_KEY != null && SCAN_KEY.isDown() && noScreen;
        if (scanDown && !prevScanDown && equipped) {
            onPressScan(player);
        }
        prevScanDown = scanDown;

        // Фаза активного сканирования (волна расширяется от 0 до SCAN_RADIUS)
        if (scanTicksLeft > 0) {
            float progress = 1.0F - (float) scanTicksLeft / SCAN_PHASE_TICKS;
            float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
            double currentRadius = SCAN_RADIUS * Mth.clamp(eased, 0.08F, 1.0F);
            collectTargets(player, currentRadius);
            collectBlocks(player, Math.min(currentRadius, BLOCK_SCAN_RADIUS));

            scanTicksLeft--;
            if (scanTicksLeft == 0) {
                collectTargets(player, SCAN_RADIUS);
                collectBlocks(player, BLOCK_SCAN_RADIUS);
                highlightTicksLeft = HIGHLIGHT_TICKS;
                if (hostileCount > 0) {
                    player.playSound(SoundEvents.NOTE_BLOCK_BIT.value(), 0.65F, 0.75F);
                } else {
                    player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.45F, 1.45F);
                }
            }
            return;
        }

        // Фаза удержания подсветки целей и блоков
        if (highlightTicksLeft > 0) {
            highlightTicksLeft--;
            if (highlightTicksLeft == 0) {
                SCANNED_TARGETS.clear();
                CHECKED_BLOCKS.clear();
                SCANNED_BLOCKS.clear();
                pushMergedBlocks();
                scanOrigin = null;
                cooldownTicksLeft = Math.max(20, Math.round(COOLDOWN_TICKS * com.smi7i.sandevistan.PerkManager.implantCooldownMult(player)));
                if (statusPanel != null) {
                    statusPanel.remove();
                    statusPanel = null;
                }
            }
            return;
        }

        // Перезарядка
        if (cooldownTicksLeft > 0) {
            cooldownTicksLeft--;
            if (cooldownTicksLeft == 0 && cooldownPanel != null) {
                cooldownPanel.remove();
                cooldownPanel = null;
            }
        }
    }

    /** Трассировка взгляда для дальномера зума и карточки характеристик цели. */
    private static void updateTelemetryRaycast(Minecraft mc, Player player) {
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);

        double maxDist = isZooming() ? RANGEFINDER_MAX_DIST : SCAN_RADIUS;
        Vec3 farEnd = eyePos.add(lookVec.scale(maxDist));
        BlockHitResult blockHit = player.level().clip(new ClipContext(
                eyePos, farEnd, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));

        double blockDist = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceTo(eyePos)
                : maxDist;

        double entityLimit = Math.min(SCAN_RADIUS, maxDist);
        Vec3 entityEnd = eyePos.add(lookVec.scale(entityLimit));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(entityLimit)).inflate(1.2);

        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player, eyePos, entityEnd, searchBox,
                e -> e instanceof LivingEntity le && le.isAlive() && e != player && !e.isSpectator(),
                entityLimit * entityLimit);

        LivingEntity resolvedTarget = null;
        double resolvedDist = 0.0;
        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity living) {
            double d = entityHit.getLocation().distanceTo(eyePos);
            if (d <= blockDist + 0.35 || isEntityHighlighted(living)) {
                resolvedTarget = living;
                resolvedDist = d;
            }
        }

        hoveredTarget = resolvedTarget;
        hoveredDistance = resolvedDist;

        if (resolvedTarget != null) {
            measuredDistance = resolvedDist;
            measuredBlockPos = resolvedTarget.blockPosition();
        } else if (blockHit.getType() != HitResult.Type.MISS) {
            measuredDistance = blockDist;
            measuredBlockPos = blockHit.getBlockPos();
        } else {
            measuredDistance = -1.0;
            measuredBlockPos = null;
        }
    }

    private static void onPressScan(Player player) {
        if (scanTicksLeft > 0 || highlightTicksLeft > 0) {
            showStatusPanel();
            return;
        }

        if (cooldownTicksLeft > 0) {
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.5F, 0.65F);
            showCooldownPopup();
            return;
        }

        SCANNED_TARGETS.clear();
        CHECKED_BLOCKS.clear();
        SCANNED_BLOCKS.clear();
        pushMergedBlocks();
        hostileCount = 0;
        potentialCount = 0;
        friendlyCount = 0;
        containerCount = 0;
        oreCount = 0;
        scanOrigin = player.position();
        scanTicksLeft = Math.round(SCAN_PHASE_TICKS * com.smi7i.sandevistan.PerkManager.kiroshiDurationMult(player));

        player.playSound(SoundEvents.BEACON_ACTIVATE, 0.45F, 1.85F);
        showStatusPanel();
    }

    private static void collectTargets(Player player, double radius) {
        Vec3 center = scanOrigin != null ? scanOrigin : player.position();
        AABB box = new AABB(center, center).inflate(radius);
        for (LivingEntity living : player.level().getEntitiesOfClass(LivingEntity.class, box)) {
            if (living == player || !living.isAlive()) continue;
            if (living.position().distanceToSqr(center) <= radius * radius) {
                if (!SCANNED_TARGETS.containsKey(living.getUUID())) {
                    Threat threat = classify(living, player);
                    SCANNED_TARGETS.put(living.getUUID(), threat);
                    switch (threat) {
                        case HOSTILE -> hostileCount++;
                        case POTENTIAL -> potentialCount++;
                        case FRIENDLY -> friendlyCount++;
                    }
                    KiroshiScanRenderer.spawnTargetPing(living.position(), living.getBbHeight(), threat.color);
                }
            }
        }
    }

    /** Постепенное сканирование контейнеров и полезных руд по мере расширения импульса (до 18 блоков). */
    private static void collectBlocks(Player player, double radius) {
        Level level = player.level();
        Vec3 center = scanOrigin != null ? scanOrigin : player.position();
        int cx = Mth.floor(center.x);
        int cy = Mth.floor(center.y + 1.0);
        int cz = Mth.floor(center.z);
        int r = Mth.ceil(radius);
        double rSq = radius * radius;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                int y = cy + dy;
                if (y < level.getMinY() || y >= level.getMaxY()) continue;
                for (int dz = -r; dz <= r; dz++) {
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq > rSq) continue;

                    cursor.set(cx + dx, y, cz + dz);
                    if (!CHECKED_BLOCKS.add(cursor.immutable())) continue;

                    BlockState state = level.getBlockState(cursor);
                    boolean includeRedstone = getEquippedType(player) == KiroshiType.SENTRY;
                    BlockCategory cat = classifyBlock(level, cursor, state, includeRedstone);
                    if (cat != null) {
                        BlockPos imm = cursor.immutable();
                        SCANNED_BLOCKS.put(imm, cat);
                        if (cat == BlockCategory.CONTAINER || cat == BlockCategory.REDSTONE_TRAP) {
                            containerCount++;
                        } else {
                            oreCount++;
                        }
                    }
                }
            }
        }

        // Оставляем до MAX_HIGHLIGHTED_BLOCKS самых приоритетных и ближайших блоков
        if (SCANNED_BLOCKS.size() > MAX_HIGHLIGHTED_BLOCKS) {
            List<BlockPos> sorted = new ArrayList<>(SCANNED_BLOCKS.keySet());
            sorted.sort(Comparator.comparingInt((BlockPos p) -> SCANNED_BLOCKS.get(p).priority)
                    .reversed()
                    .thenComparingDouble(p -> p.distToCenterSqr(center.x, center.y, center.z)));

            Map<BlockPos, BlockCategory> filtered = new HashMap<>();
            for (int i = 0; i < MAX_HIGHLIGHTED_BLOCKS; i++) {
                BlockPos pos = sorted.get(i);
                filtered.put(pos, SCANNED_BLOCKS.get(pos));
            }
            SCANNED_BLOCKS.clear();
            SCANNED_BLOCKS.putAll(filtered);
        }

        pushMergedBlocks();
    }

    /** Объединяет блоки импульсного скана [R] и живого сканера «Часового» [CAPS LOCK]. */
    private static void pushMergedBlocks() {
        if (SCANNED_BLOCKS.isEmpty() && LIVE_SCANNER_BLOCKS.isEmpty()) {
            KiroshiScanRenderer.clearBlocks();
            return;
        }
        Map<BlockPos, BlockCategory> merged = new HashMap<>(SCANNED_BLOCKS);
        merged.putAll(LIVE_SCANNER_BLOCKS);
        KiroshiScanRenderer.setHighlightedBlocks(merged);
    }

    /**
     * Спец-логика моделей «Часовой» (подсветка врагов и редстоуна/TNT в режиме сканера + буст RAM)
     * и «Оракул» (подсветка мобов в радиусе 20м на 15с после выхода из сканера + приоритетная цель).
     */
    private static void updateSpecializedOptics(Player player, KiroshiType type) {
        boolean scannerMode = CyberdeckClient.isScannerModeActive();
        boolean anyScanActive = scannerMode || scanTicksLeft > 0;

        // 1. «Часовой» (SENTRY): в режиме сканера подсвечивает врагов до 36м и редстоун/TNT до 20м сквозь стены
        if (type == KiroshiType.SENTRY && scannerMode) {
            liveScanRefreshTick++;
            if (liveScanRefreshTick >= 6 || LIVE_SCANNER_TARGETS.isEmpty()) {
                liveScanRefreshTick = 0;
                LIVE_SCANNER_TARGETS.clear();
                Vec3 center = player.position();
                AABB box = new AABB(center, center).inflate(type.dataScanRange);
                for (LivingEntity le : player.level().getEntitiesOfClass(LivingEntity.class, box)) {
                    if (le == player || !le.isAlive()) continue;
                    if (le.position().distanceToSqr(center) <= type.dataScanRange * type.dataScanRange) {
                        Threat threat = classify(le, player);
                        if (threat == Threat.HOSTILE || threat == Threat.POTENTIAL) {
                            LIVE_SCANNER_TARGETS.put(le.getUUID(), threat);
                        }
                    }
                }
                scanSentryRedstoneBlocks(player);
            }
        } else if (!LIVE_SCANNER_TARGETS.isEmpty() || !LIVE_SCANNER_BLOCKS.isEmpty()) {
            LIVE_SCANNER_TARGETS.clear();
            LIVE_SCANNER_BLOCKS.clear();
            liveScanRefreshTick = 0;
            pushMergedBlocks();
        }

        // 2. «Оракул» (ORACLE): при сканировании подсвечивает всех мобов в радиусе 20м на 15с после выхода из сканера
        if (type == KiroshiType.ORACLE) {
            if (anyScanActive) {
                oraclePersistTicksLeft = ORACLE_PERSIST_TICKS;
                Vec3 center = player.position();
                AABB box = new AABB(center, center).inflate(ORACLE_SCAN_RADIUS);
                for (LivingEntity le : player.level().getEntitiesOfClass(LivingEntity.class, box)) {
                    if (le == player || !le.isAlive()) continue;
                    if (le.position().distanceToSqr(center) <= ORACLE_SCAN_RADIUS * ORACLE_SCAN_RADIUS) {
                        ORACLE_PERSIST_TARGETS.put(le.getUUID(), classify(le, player));
                    }
                }
            } else if (oraclePersistTicksLeft > 0) {
                oraclePersistTicksLeft--;
                if (oraclePersistTicksLeft == 0) {
                    ORACLE_PERSIST_TARGETS.clear();
                }
            }

            // Помечаем ближайшего врага в прицеле как приоритетную цель (+10% урона в ближнем бою)
            LivingEntity aimed = CyberdeckClient.getScannedTarget();
            if (aimed == null) aimed = hoveredTarget;
            if (aimed != null && aimed.isAlive() && (anyScanActive || isZooming())) {
                Threat t = classify(aimed, player);
                if (t == Threat.HOSTILE || t == Threat.POTENTIAL || aimed instanceof Mob) {
                    if (!aimed.getUUID().equals(oraclePriorityUuid)) {
                        KiroshiScanRenderer.spawnTargetPing(aimed.position(), aimed.getBbHeight(), COLOR_PRIORITY_TARGET);
                    }
                    oraclePriorityUuid = aimed.getUUID();
                    oraclePriorityEntityId = aimed.getId();
                    oraclePriorityTicksLeft = ORACLE_PERSIST_TICKS;
                }
            }
            if (oraclePriorityTicksLeft > 0) {
                oraclePriorityTicksLeft--;
                if (oraclePriorityTicksLeft == 0) {
                    oraclePriorityUuid = null;
                    oraclePriorityEntityId = -1;
                }
            }
        } else {
            if (oraclePersistTicksLeft > 0 || oraclePriorityTicksLeft > 0) {
                oraclePersistTicksLeft = 0;
                ORACLE_PERSIST_TARGETS.clear();
                oraclePriorityTicksLeft = 0;
                oraclePriorityUuid = null;
                oraclePriorityEntityId = -1;
            }
        }

        // 3. Синхронизация состояния сканера и приоритетной цели на сервер
        boolean sentryBoost = (type == KiroshiType.SENTRY) && anyScanActive;
        int priorityId = (type == KiroshiType.ORACLE && oraclePriorityTicksLeft > 0) ? oraclePriorityEntityId : -1;
        syncStateToServer(sentryBoost, priorityId);
    }

    private static void scanSentryRedstoneBlocks(Player player) {
        LIVE_SCANNER_BLOCKS.clear();
        Level level = player.level();
        Vec3 center = player.position();
        int cx = Mth.floor(center.x);
        int cy = Mth.floor(center.y + 1.0);
        int cz = Mth.floor(center.z);
        int r = Mth.ceil(SENTRY_REDSTONE_RADIUS);
        double rSq = SENTRY_REDSTONE_RADIUS * SENTRY_REDSTONE_RADIUS;

        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -r; dy <= r; dy++) {
                int y = cy + dy;
                if (y < level.getMinY() || y >= level.getMaxY()) continue;
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > rSq) continue;
                    cursor.set(cx + dx, y, cz + dz);
                    BlockState st = level.getBlockState(cursor);
                    if (!st.isAir() && isRedstoneOrTnt(st.getBlock())) {
                        LIVE_SCANNER_BLOCKS.put(cursor.immutable(), BlockCategory.REDSTONE_TRAP);
                        if (LIVE_SCANNER_BLOCKS.size() >= MAX_HIGHLIGHTED_BLOCKS) {
                            pushMergedBlocks();
                            return;
                        }
                    }
                }
            }
        }
        pushMergedBlocks();
    }

    private static void syncStateToServer(boolean scannerActive, int priorityId) {
        stateHeartbeatTicks++;
        boolean changed = (scannerActive != lastSentScannerActive) || (priorityId != lastSentPriorityId);
        boolean heartbeat = (scannerActive || priorityId >= 0) && stateHeartbeatTicks >= 20;
        if (changed || heartbeat) {
            lastSentScannerActive = scannerActive;
            lastSentPriorityId = priorityId;
            stateHeartbeatTicks = 0;
            ClientPlayNetworking.send(new KiroshiStatePayload(scannerActive, priorityId));
        }
    }

    /** Экранный визор Кироси: рамки сканера, оптический зум с дальномерной шкалой и карточка цели. */
    private static void renderVisorHud(GuiGraphicsExtractor graphics, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.gui.screen() != null) return;
        if (!hasKiroshiEquipped(mc.player)) return;

        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        long now = System.currentTimeMillis();

        int visorRgb = getVisorAccentColor();
        // 1. Визор сканирования (лазерная полоса + угловые рамки с оттенком текущей модели Кироси)
        if (scanTicksLeft > 0 || highlightTicksLeft > 0) {
            float alpha;
            if (scanTicksLeft > 0) {
                float t = Mth.clamp(getScanAgeTicks(partial) / SCAN_PHASE_TICKS, 0.0F, 1.0F);
                alpha = 0.85F;

                int scanY = Math.round(h * t);
                int beamMain = HoloUi.argb(0.55F, visorRgb);
                int beamGlow = HoloUi.argb(0.16F, visorRgb);
                graphics.fill(0, Math.max(0, scanY - 6), w, Math.min(h, scanY + 6), beamGlow);
                graphics.fill(0, Math.max(0, scanY - 1), w, Math.min(h, scanY + 1), beamMain);
            } else {
                float remain = Mth.clamp((highlightTicksLeft - partial) / HIGHLIGHT_TICKS, 0.0F, 1.0F);
                alpha = remain > 0.15F ? 0.55F : (remain / 0.15F) * 0.55F;
            }

            int frameColor = HoloUi.argb(alpha, hostileCount > 0 && scanTicksLeft == 0 ? 0xFF5544 : visorRgb);
            drawCornerFrames(graphics, w, h, 12, 18, frameColor);
        }

        // 2. Интерфейс оптического зума (2x / 4x или 2x / 4x / 8x у «Василиска») + дальномерная шкала
        float zoom = getZoomFactor(partial);
        if (zoom > 1.03F) {
            renderZoomOverlay(graphics, mc, w, h, zoom, now);
        }
    }

    private static void drawCornerFrames(GuiGraphicsExtractor g, int w, int h, int pad, int len, int color) {
        int thick = 1;
        g.fill(pad, pad, pad + len, pad + thick, color);
        g.fill(pad, pad, pad + thick, pad + len, color);

        g.fill(w - pad - len, pad, w - pad, pad + thick, color);
        g.fill(w - pad - thick, pad, w - pad, pad + len, color);

        g.fill(pad, h - pad - thick, pad + len, h - pad, color);
        g.fill(pad, h - pad - len, pad + thick, h - pad, color);

        g.fill(w - pad - len, h - pad - thick, w - pad, h - pad, color);
        g.fill(w - pad - thick, h - pad - len, w - pad, h - pad, color);
    }

    /** Оптический визор зума: дальномерная шкала, перекрестие и индикатор кратности под текущую модель Кироси. */
    private static void renderZoomOverlay(GuiGraphicsExtractor g, Minecraft mc, int w, int h, float zoom, long now) {
        float fade = Mth.clamp((zoom - 1.0F) / 0.8F, 0.0F, 1.0F) * HoloUi.flicker(now, 17);
        int cx = w / 2;
        int cy = h / 2;

        KiroshiType type = getEquippedType(mc.player);
        int accent = type != null ? type.visorRgb : CYAN;
        int lineCol = HoloUi.argb(0.55F * fade, accent);
        int dimCol = HoloUi.argb(0.24F * fade, accent);

        // Внутренние скобки оптического прицела
        int boxR = Math.round(54 + (zoom - 2.0F) * 4.0F);
        int bracket = 12;
        g.fill(cx - boxR, cy - boxR, cx - boxR + bracket, cy - boxR + 1, lineCol);
        g.fill(cx - boxR, cy - boxR, cx - boxR + 1, cy - boxR + bracket, lineCol);
        g.fill(cx + boxR - bracket, cy - boxR, cx + boxR, cy - boxR + 1, lineCol);
        g.fill(cx + boxR - 1, cy - boxR, cx + boxR, cy - boxR + bracket, lineCol);
        g.fill(cx - boxR, cy + boxR - 1, cx - boxR + bracket, cy + boxR, lineCol);
        g.fill(cx - boxR, cy + boxR - bracket, cx - boxR + 1, cy + boxR, lineCol);
        g.fill(cx + boxR - bracket, cy + boxR - 1, cx + boxR, cy + boxR, lineCol);
        g.fill(cx + boxR - 1, cy + boxR - bracket, cx + boxR, cy + boxR, lineCol);

        // Горизонтальная дальномерная линейка с засечками
        for (int step = -4; step <= 4; step++) {
            if (step == 0) continue;
            int tx = cx + step * 16;
            int tickH = (step % 2 == 0) ? 5 : 3;
            g.fill(tx, cy - tickH, tx + 1, cy + tickH + 1, dimCol);
        }

        // Вертикальная шкала кратности (2X / 4X, а у «Василиска» — 2X / 4X / 8X) слева от прицела
        int scaleX = cx - boxR - 34;
        float[] levels = getZoomLevels(mc.player);
        int count = levels.length - 1;
        for (int i = 0; i < count; i++) {
            int ly = cy - (count - 1) * 7 + i * 14;
            boolean active = (zoomIndex == i + 1);
            int col = active ? 0x39FF6E : accent;
            float a = (active ? 0.95F : 0.45F) * fade;
            if (active) {
                g.fill(scaleX - 4, ly + 2, scaleX - 2, ly + 6, HoloUi.argb(a, col));
            }
            String lbl = Math.round(levels[i + 1]) + "X";
            HoloUi.text(g, mc.font, lbl, scaleX, ly, col, a);
        }

        // Индикатор текущей кратности и дальномер под прицелом
        String zoomBadge = String.format(Locale.ROOT, "%s %.1fX", type != null ? type.localizedHudTag() : "OPTICS", zoom);
        HoloUi.centeredText(g, mc.font, zoomBadge, cx, cy - boxR - 12, accent, 0.85F * fade);

        String distText = measuredDistance >= 0.0
                ? Component.translatable("hud.sandevistan.kiroshi.dist", String.format(Locale.ROOT, "%.1f", measuredDistance)).getString()
                : Component.translatable("hud.sandevistan.kiroshi.dist_far").getString();
        HoloUi.centeredText(g, mc.font, distText, cx, cy + boxR + 5, 0xB8FFF2, 0.9F * fade);

        if (measuredBlockPos != null) {
            String coords = String.format(Locale.ROOT, "XYZ: %d %d %d",
                    measuredBlockPos.getX(), measuredBlockPos.getY(), measuredBlockPos.getZ());
            HoloUi.centeredText(g, mc.font, coords, cx, cy + boxR + 16, accent, 0.72F * fade);
        }
    }

    /** Голографическая карточка характеристик цели при наведении. */
    private static void renderTargetTelemetryCard(GuiGraphicsExtractor g, Minecraft mc, int w, int h,
                                                  LivingEntity target, double dist, float alpha, long now) {
        Player viewer = mc.player;
        Threat threat = SCANNED_TARGETS.getOrDefault(target.getUUID(), classify(target, viewer));
        int accent = threat.color;
        float flick = alpha * HoloUi.flicker(now, 29);

        String name = target.getDisplayName().getString();
        if (name.length() > 22) {
            name = name.substring(0, 21) + "…";
        }
        String header = name + " [" + threat.localizedLabel() + "]";

        float hp = Math.max(0.0F, target.getHealth());
        float maxHp = Math.max(1.0F, target.getMaxHealth());
        float hpRatio = Mth.clamp(hp / maxHp, 0.0F, 1.0F);
        int armor = target.getArmorValue();

        String hpLine = Component.translatable("hud.sandevistan.kiroshi.hp_dist",
                String.format(Locale.ROOT, "%.1f", hp),
                String.format(Locale.ROOT, "%.1f", maxHp),
                String.format(Locale.ROOT, "%.1f", dist)).getString();
        String armorLine = Component.translatable("hud.sandevistan.kiroshi.armor", armor).getString();

        ItemStack held = target.getMainHandItem();
        String weaponLine = !held.isEmpty() ? Component.translatable("hud.sandevistan.kiroshi.weapon", held.getHoverName().getString()).getString() : null;
        if (weaponLine != null && weaponLine.length() > 28) {
            weaponLine = weaponLine.substring(0, 27) + "…";
        }

        int cardW = Math.max(134, Math.max(mc.font.width(header), mc.font.width(hpLine)) + 14);
        if (weaponLine != null) {
            cardW = Math.max(cardW, mc.font.width(weaponLine) + 14);
        }
        int cardH = weaponLine != null ? 54 : 43;

        boolean showQuickhacks = CyberdeckServer.hasCyberdeck(viewer) && dist <= 18.0;
        int totalReserveW = showQuickhacks ? (cardW + 6 + 144) : cardW;
        int x0 = Math.max(8, Math.min(w - totalReserveW - 10, w / 2 + 18));
        int y0 = Math.min(h - cardH - 10, h / 2 + 12);
        int x1 = x0 + cardW;
        int y1 = y0 + cardH;

        HoloUi.begin(g, x0, y0, HoloUi.TILT);
        try {
            HoloUi.panel(g, x0, y0, x1, y1, accent, flick * 0.9F);

            // Имя и уровень угрозы
            HoloUi.text(g, mc.font, header, x0 + 6, y0 + 5, accent, flick);

            // Полоса HP
            int barX0 = x0 + 6;
            int barX1 = x1 - 6;
            int barY = y0 + 16;
            g.fill(barX0, barY, barX1, barY + 4, HoloUi.argb(0.45F * flick, 0x1A1A1A));
            int hpColor = hpRatio > 0.5F ? 0x39FF6E : (hpRatio > 0.25F ? 0xFFAA1D : 0xFF2A2A);
            int fillX = barX0 + Math.round((barX1 - barX0) * hpRatio);
            g.fill(barX0, barY, fillX, barY + 4, HoloUi.argb(flick, hpColor));

            // Текст HP + дистанция + броня
            HoloUi.text(g, mc.font, hpLine, x0 + 6, y0 + 23, 0xE6FFF8, 0.92F * flick);
            HoloUi.text(g, mc.font, armorLine, x0 + 6, y0 + 33, 0x7CE8FF, 0.90F * flick);

            if (weaponLine != null) {
                HoloUi.text(g, mc.font, weaponLine, x0 + 6, y0 + 43, 0xFFD27D, 0.88F * flick);
            }
        } finally {
            g.pose().popMatrix();
        }
    }

    private static void showStatusPanel() {
        if (cooldownPanel != null) {
            cooldownPanel.remove();
            cooldownPanel = null;
        }
        if (statusPanel != null) {
            statusPanel.remove();
        }
        int totalLifetime = SCAN_PHASE_TICKS + HIGHLIGHT_TICKS + 5;
        statusPanel = Holo3D.add(0.0F, -0.32F, 1.3F, 0.0F, 12.0F, 0.0F, WIDTH, HEIGHT, totalLifetime,
                KiroshiClient::drawStatusHud);
    }

    private static void showCooldownPopup() {
        if (cooldownPanel != null) {
            cooldownPanel.remove();
        }
        cooldownPanel = Holo3D.add(0.0F, -0.32F, 1.3F, 0.0F, 12.0F, 0.0F, WIDTH, HEIGHT, COOLDOWN_POPUP_TICKS,
                KiroshiClient::drawCooldownHud);
    }

    private static void drawStatusHud(Holo3D.Canvas c, float alpha, long timeMs) {
        boolean scanning = scanTicksLeft > 0;
        int accent = scanning ? CYAN : (hostileCount > 0 ? COLOR_HOSTILE : COLOR_FRIENDLY);

        c.panel(WIDTH, HEIGHT, accent, alpha);

        float bx0 = 10, bx1 = WIDTH - 10, by = HEIGHT - 8;
        c.fill(bx0, by, bx1, by + 3, HoloUi.argb(0.35F * alpha, 0x0A2420));

        if (scanning) {
            float progress = 1.0F - (float) scanTicksLeft / SCAN_PHASE_TICKS;
            float eased = 1.0F - (1.0F - progress) * (1.0F - progress);
            int meters = Mth.clamp((int) (SCAN_RADIUS * eased), 0, (int) SCAN_RADIUS);

            c.centeredText(Component.translatable("hud.sandevistan.kiroshi.pulse_title").getString(), WIDTH / 2.0F, 5, CYAN, alpha, 1.0F);
            String sub = Component.translatable("hud.sandevistan.kiroshi.pulse_sub",
                    meters, (int) SCAN_RADIUS, SCANNED_TARGETS.size()).getString();
            c.centeredText(sub, WIDTH / 2.0F, 17, 0xB8FFF2, 0.9F * alpha, 1.0F);
            String blocks = Component.translatable("hud.sandevistan.kiroshi.pulse_blocks", containerCount, oreCount).getString();
            c.centeredText(blocks, WIDTH / 2.0F, 28, 0xFFE08A, 0.85F * alpha, 1.0F);

            float fill = (bx1 - bx0) * Mth.clamp(eased, 0.0F, 1.0F);
            c.glow(bx0, by, bx0 + fill, by + 3, CYAN, 0.30F * alpha, 3);
            c.fill(bx0, by, bx0 + fill, by + 3, HoloUi.argb(alpha, CYAN));
        } else {
            float remain = Mth.clamp((float) highlightTicksLeft / HIGHLIGHT_TICKS, 0.0F, 1.0F);
            float sec = highlightTicksLeft / 20.0F;

            c.centeredText(Component.translatable("hud.sandevistan.kiroshi.active_title", String.format(Locale.ROOT, "%.1f", sec)).getString(),
                    WIDTH / 2.0F, 5, accent, alpha, 1.0F);

            String stats = Component.translatable("hud.sandevistan.kiroshi.active_stats",
                    hostileCount, potentialCount, friendlyCount).getString();
            c.centeredText(stats, WIDTH / 2.0F, 17, 0xFFFFFF, 0.95F * alpha, 1.0F);

            String blocks = Component.translatable("hud.sandevistan.kiroshi.active_blocks",
                    containerCount, oreCount, HoloUi.key(ZOOM_KEY)).getString();
            c.centeredText(blocks, WIDTH / 2.0F, 28, 0xD8FFF8, 0.90F * alpha, 1.0F);

            float fill = (bx1 - bx0) * remain;
            c.glow(bx0, by, bx0 + fill, by + 3, accent, 0.25F * alpha, 3);
            c.fill(bx0, by, bx0 + fill, by + 3, HoloUi.argb(alpha, accent));
        }
    }

    private static void drawCooldownHud(Holo3D.Canvas c, float alpha, long timeMs) {
        c.panel(WIDTH, HEIGHT, RED, alpha);
        c.centeredText(Component.translatable("hud.sandevistan.kiroshi.cooldown_title").getString(), WIDTH / 2.0F, 8, RED, alpha, 1.0F);

        float sec = cooldownTicksLeft / 20.0F;
        String time = Component.translatable("hud.sandevistan.kiroshi.cooldown_ready", String.format(Locale.ROOT, "%.1f", sec)).getString();
        c.centeredText(time, WIDTH / 2.0F, 22, 0xFFB0B0, 0.85F * alpha, 1.0F);

        float progress = 1.0F - Mth.clamp((float) cooldownTicksLeft / COOLDOWN_TICKS, 0.0F, 1.0F);
        float bx0 = 10, bx1 = WIDTH - 10, by = HEIGHT - 9;
        c.fill(bx0, by, bx1, by + 3, HoloUi.argb(0.4F * alpha, 0x401010));
        float fill = (bx1 - bx0) * progress;
        c.glow(bx0, by, bx0 + fill, by + 3, RED, 0.25F * alpha, 3);
        c.fill(bx0, by, bx0 + fill, by + 3, HoloUi.argb(alpha, RED));
    }
}