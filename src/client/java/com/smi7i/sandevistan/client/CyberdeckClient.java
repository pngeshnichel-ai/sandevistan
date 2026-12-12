package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModSounds;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.QuickhackFxPayload;
import com.smi7i.sandevistan.QuickhackSelectPayload;
import com.smi7i.sandevistan.QuickhackType;
import com.smi7i.sandevistan.QuickhackUploadPayload;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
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
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * Отдельный режим Сканера / Взлома в стиле Cyberpunk 2077 (активируется клавишей CAPS LOCK — нажми или удерживай):
 * - Работает при наличии Оптики Кироси (Head) ИЛИ Кибердеки (Back);
 * - По краям экрана рисуется рамка визора сканера + лёгкая фокусировка камеры;
 * - Сверху по центру: ячейки памяти Кибердеки («ПАМЯТЬ КИБЕРДЕКИ»);
 * - Слева при наведении на сущность (≤ 18м): «ДОСТУПНЫЕ СКРИПТЫ» (колёсико мыши + клавиша [F] запуск);
 * - Справа при наведении на сущность (≤ 24м): карточка «ДАННЫЕ» (имя, HP, броня, оружие, уязвимости).
 */
public final class CyberdeckClient {
    public static KeyMapping SCANNER_MODE_KEY;
    public static KeyMapping UPLOAD_KEY;

    private static final double DATA_SCAN_RANGE = 24.0;
    private static final double QUICKHACK_RANGE = 18.0;
    private static final int HOLD_THRESHOLD_TICKS = 7;

    // Палитра визора сканера Cyberpunk 2077
    private static final int CRIMSON = 0xE63442;
    private static final int CYAN = 0x2CE8F5;
    private static final int AMBER = 0xF0B828;

    private static boolean scannerActive = false;
    private static boolean prevScannerKeyDown = false;
    private static int scannerHoldTicks = 0;

    private static float scannerFocus = 0.0F;
    private static float prevScannerFocus = 0.0F;

    private static LivingEntity scannedTarget = null;
    private static double scannedDistance = 0.0;
    private static float targetCardAlpha = 0.0F;
    /** Автоматически выделенная Капри цель с самым низким HP в режиме сканера. */
    private static LivingEntity capriPriorityTarget = null;

    private static int selectedIndex = 0;
    private static boolean prevUploadDown = false;
    private static float displayRam = 0.0F;
    private static float prevDisplayRam = 0.0F;
    private static int ramFlashTicks = 0;

    private CyberdeckClient() {}

    public static void init(KeyMapping.Category category) {
        SCANNER_MODE_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.scanner_mode", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_CAPS_LOCK, category));
        UPLOAD_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.quickhack_upload", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_F, category));

        CyberdeckFx.init();

        ClientPlayNetworking.registerGlobalReceiver(QuickhackFxPayload.TYPE,
                (payload, context) -> CyberdeckFx.spawn(payload));

        HudElementRegistry.attachElementBefore(VanillaHudElements.CROSSHAIR,
                Identifier.fromNamespaceAndPath("sandevistan", "cyberpunk_scanner"),
                CyberdeckClient::renderScannerHud);

        ClientTickEvents.END_CLIENT_TICK.register(CyberdeckClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        scannerActive = false;
        prevScannerKeyDown = false;
        scannerHoldTicks = 0;
        scannerFocus = 0.0F;
        prevScannerFocus = 0.0F;
        scannedTarget = null;
        scannedDistance = 0.0;
        targetCardAlpha = 0.0F;
        capriPriorityTarget = null;
        selectedIndex = 0;
        prevUploadDown = false;
        displayRam = 0.0F;
        prevDisplayRam = 0.0F;
        ramFlashTicks = 0;
        CyberdeckFx.clear();
    }

    public static boolean canUseScanner(@Nullable Player player) {
        if (player == null || ModAttachments.hasMech(player) || player.isSpectator()) return false;
        return KiroshiClient.hasKiroshiEquipped(player) || CyberdeckServer.hasCyberdeck(player);
    }

    public static boolean isScannerModeActive() {
        return scannerActive;
    }

    @Nullable
    public static LivingEntity getScannedTarget() {
        return scannerActive ? scannedTarget : null;
    }

    public static double getDataScanRange(@Nullable Player player) {
        com.smi7i.sandevistan.KiroshiType k = KiroshiClient.getEquippedType(player);
        return k != null ? k.dataScanRange : DATA_SCAN_RANGE;
    }

    public static double getQuickhackRange(@Nullable Player player) {
        com.smi7i.sandevistan.KiroshiType k = KiroshiClient.getEquippedType(player);
        return k != null ? k.quickhackRange : QUICKHACK_RANGE;
    }

    /** Плавный прогресс фокусировки визора сканера 0..1 (используется для лёгкого зума FOV в CameraMixin). */
    public static float getScannerFocus(float partial) {
        return Mth.clamp(Mth.lerp(partial, prevScannerFocus, scannerFocus), 0.0F, 1.0F);
    }

    public static QuickhackType getSelectedQuickhack() {
        Minecraft mc = Minecraft.getInstance();
        CyberdeckTier tier = CyberdeckServer.getTier(mc.player);
        List<QuickhackType> avail = QuickhackType.availableFor(tier);
        if (avail.isEmpty()) return QuickhackType.byOrdinal(selectedIndex);
        QuickhackType cur = QuickhackType.byOrdinal(selectedIndex);
        if (!cur.isAvailableFor(tier)) {
            selectedIndex = avail.get(0).ordinal();
            return avail.get(0);
        }
        return cur;
    }

    public static boolean isCapriPriorityTarget(@Nullable net.minecraft.world.entity.Entity e) {
        return scannerActive && capriPriorityTarget != null && e != null && e.getId() == capriPriorityTarget.getId();
    }

    @Nullable
    public static LivingEntity getCapriPriorityTarget() {
        return scannerActive ? capriPriorityTarget : null;
    }

    public static float getRam(float partial) {
        return Math.max(0.0F, Mth.lerp(partial, prevDisplayRam, displayRam));
    }

    public static boolean isRamFlashing() {
        return ramFlashTicks > 0;
    }

    /** Прокрутка колёсика мыши в режиме Сканера при надетой Кибердеке листает доступные быстрые скрипты. */
    public static boolean onQuickhackScroll(double yOffset) {
        if (Math.abs(yOffset) < 0.01 || !scannerActive) return false;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        CyberdeckTier tier = CyberdeckServer.getTier(player);
        if (player == null || tier == null) return false;

        List<QuickhackType> avail = QuickhackType.availableFor(tier);
        if (avail.isEmpty()) return false;
        int curPos = 0;
        for (int i = 0; i < avail.size(); i++) {
            if (avail.get(i).ordinal() == selectedIndex) {
                curPos = i;
                break;
            }
        }
        int step = yOffset > 0 ? -1 : 1;
        int nextPos = (curPos + step + avail.size()) % avail.size();
        selectedIndex = avail.get(nextPos).ordinal();
        player.playSound(ModSounds.QUICKHACK_SELECT, 0.35F, 1.15F + 0.12F * nextPos);
        ClientPlayNetworking.send(new QuickhackSelectPayload(selectedIndex));
        return true;
    }

    private static void tick(Minecraft mc) {
        CyberdeckFx.tick(mc);

        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        if (ramFlashTicks > 0) ramFlashTicks--;

        boolean lockedInput = mc.gui.screen() != null || ModAttachments.hasMech(player)
                || ClientSandevistanState.psychosis() || PlayerFreeze.frozen();
        boolean eligible = canUseScanner(player) && !lockedInput;

        // 1. Вход / выход из режима Сканера (нажатие = переключение, удержание > 0.35с + отпускание = выход)
        boolean scanKeyDown = eligible && SCANNER_MODE_KEY != null && SCANNER_MODE_KEY.isDown();
        if (scanKeyDown && !prevScannerKeyDown) {
            scannerHoldTicks = 0;
            scannerActive = !scannerActive;
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.42F, scannerActive ? 1.55F : 0.85F);
            if (scannerActive && CyberdeckServer.hasCapri(player)) {
                CapriClient.onScannerOpened();
            }
        } else if (scanKeyDown) {
            scannerHoldTicks++;
        } else if (prevScannerKeyDown && scannerHoldTicks >= HOLD_THRESHOLD_TICKS && scannerActive) {
            scannerActive = false;
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 0.85F);
        }
        prevScannerKeyDown = scanKeyDown;

        if (!eligible) {
            scannerActive = false;
            scannerHoldTicks = 0;
        }

        // Плавная интерполяция фокусировки визора
        prevScannerFocus = scannerFocus;
        scannerFocus += ((scannerActive ? 1.0F : 0.0F) - scannerFocus) * 0.30F;
        if (scannerFocus < 0.005F && !scannerActive) scannerFocus = 0.0F;

        // 2. Плавная интерполяция RAM Кибердеки
        CyberdeckTier tier = CyberdeckServer.getTier(player);
        prevDisplayRam = displayRam;
        float targetRam = 0.0F;
        if (tier != null) {
            int maxRam = CyberdeckServer.maxRam(player, tier);
            float rawRam = ModAttachments.cyberdeckRam(player);
            targetRam = rawRam < 0.0F ? maxRam : Mth.clamp(rawRam, 0.0F, maxRam);
            if (displayRam <= 0.001F && targetRam > 0.5F) {
                displayRam = targetRam;
                prevDisplayRam = targetRam;
            } else {
                displayRam = Mth.lerp(0.42F, displayRam, targetRam);
            }
        } else {
            displayRam = 0.0F;
        }

        // 3. Трассировка цели и авто-выделение раненого врага Капри в режиме Сканера
        if (scannerActive) {
            updateScannerTarget(player);
            updateCapriPriorityTarget(player);
        } else {
            scannedTarget = null;
            scannedDistance = 0.0;
            capriPriorityTarget = null;
        }
        float cardGoal = (scannerActive && scannedTarget != null) ? 1.0F : 0.0F;
        targetCardAlpha += (cardGoal - targetCardAlpha) * 0.34F;
        if (targetCardAlpha < 0.02F) targetCardAlpha = 0.0F;

        // 4. Запуск выбранного скрипта по клавише [F] (UPLOAD_KEY):
        //    - по сущности в режиме Сканера — загрузка боевого скрипта;
        //    - с ИИ-чипом Капри при наведении на редстоун-механизм — удалённый взлом ([F] переключение, [Shift+F] перегрузка/блок)
        double maxHackRange = getQuickhackRange(player);
        boolean uploadDown = tier != null && UPLOAD_KEY != null && UPLOAD_KEY.isDown() && !lockedInput;
        if (uploadDown && !prevUploadDown) {
            if (scannerActive && scannedTarget != null && scannedTarget.isAlive() && scannedDistance <= maxHackRange) {
                QuickhackType hack = getSelectedQuickhack();
                boolean canOverclock = com.smi7i.sandevistan.PerkManager.has(player, com.smi7i.sandevistan.PerkNode.INT_NEURAL_OVERCLOCK)
                        && (player.getAbilities().instabuild || player.getHealth() > (hack.ramCost - targetRam) * 3.0F + 0.5F);
                if (targetRam + 0.01F < hack.ramCost && !canOverclock) {
                    ramFlashTicks = 18;
                    player.playSound(ModSounds.QUICKHACK_FAIL, 0.65F, 0.85F);
                } else {
                    ClientPlayNetworking.send(new QuickhackUploadPayload(scannedTarget.getId(), hack.ordinal()));
                    if (tier == CyberdeckTier.CAPRI) {
                        CapriDesktopPet.triggerScanOrHack(
                                hack == QuickhackType.BLACKWALL_GATEWAY ? 70 : 40,
                                hack.color,
                                hack == QuickhackType.BLACKWALL_GATEWAY ? "BLACKWALL" : "HACKING");
                    }
                }
            } else if (tier == CyberdeckTier.CAPRI) {
                CapriRadialMenuScreen.tryHackAimedMechanism(mc, player.isShiftKeyDown());
            }
        }
        prevUploadDown = uploadDown;
    }

    private static void updateScannerTarget(Player player) {
        double range = getDataScanRange(player);
        Vec3 eye = player.getEyePosition(1.0F);
        Vec3 look = player.getViewVector(1.0F);
        Vec3 end = eye.add(look.scale(range));

        BlockHitResult blockHit = player.level().clip(new ClipContext(
                eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        double blockDist = blockHit.getType() != HitResult.Type.MISS
                ? blockHit.getLocation().distanceTo(eye)
                : range;

        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.25);
        EntityHitResult entityHit = ProjectileUtil.getEntityHitResult(
                player, eye, end, box,
                e -> e instanceof LivingEntity le && le.isAlive() && e != player && !e.isSpectator(),
                range * range);

        if (entityHit != null && entityHit.getEntity() instanceof LivingEntity living) {
            double d = entityHit.getLocation().distanceTo(eye);
            if (d <= blockDist + 0.4 || KiroshiClient.isEntityHighlighted(living) || isCapriPriorityTarget(living)) {
                scannedTarget = living;
                scannedDistance = d;
                return;
            }
        }
        scannedTarget = null;
        scannedDistance = 0.0;
    }

    /** Капри автоматически выделяет ближайшего врага с самым низким HP в сканере ало-золотой меткой приоритета. */
    private static void updateCapriPriorityTarget(Player player) {
        if (!CyberdeckServer.hasCapri(player)) {
            capriPriorityTarget = null;
            return;
        }
        double range = getDataScanRange(player);
        AABB box = player.getBoundingBox().inflate(range);
        List<LivingEntity> hostiles = player.level().getEntitiesOfClass(LivingEntity.class, box,
                e -> e != player && e.isAlive() && !e.isSpectator() && !player.isAlliedTo(e)
                        && (e instanceof Enemy || e instanceof Player
                            || (e instanceof Mob m && m.getTarget() == player)
                            || e.getHealth() < e.getMaxHealth()));
        LivingEntity best = null;
        float bestHp = Float.MAX_VALUE;
        double bestDistSq = Double.MAX_VALUE;
        for (LivingEntity e : hostiles) {
            double dSq = e.distanceToSqr(player);
            if (dSq > range * range) continue;
            float hp = e.getHealth();
            if (hp + 0.25F < bestHp || (Math.abs(hp - bestHp) <= 0.25F && dSq < bestDistSq)) {
                best = e;
                bestHp = hp;
                bestDistSq = dSq;
            }
        }
        capriPriorityTarget = best;
        if (best != null && (best.getHealth() < best.getMaxHealth() * 0.85F
                || (scannedTarget != null && scannedTarget.getId() == best.getId() && best.getHealth() < best.getMaxHealth()))) {
            CapriClient.onWoundedTargetMarked(best);
        }
    }

    /** Полноэкранный голографический HUD режима Сканера / Взлома Cyberpunk 2077. */
    private static void renderScannerHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gui.screen() != null) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        float focus = getScannerFocus(partial);
        if (focus <= 0.02F) return;

        int w = mc.getWindow().getGuiScaledWidth();
        int h = mc.getWindow().getGuiScaledHeight();
        long now = System.currentTimeMillis();
        float flick = focus * HoloUi.flicker(now, 23);

        CyberdeckTier deck = CyberdeckServer.getTier(player);
        com.smi7i.sandevistan.KiroshiType kiroshi = KiroshiClient.getEquippedType(player);
        float ram = deck != null ? getRam(partial) : 0.0F;
        double maxHackRange = getQuickhackRange(player);

        // 1. Зеленоватый оттенок всего экрана (как при Сандевистане) + тактическая рамка визора с оттенком модели Кироси
        SandevistanHud.fillGreenTint(g, w, h, 0.78F * focus);
        drawScannerVisorFrame(g, mc, w, h, kiroshi, focus, flick, now);

        // 2. Сверху по центру: «ПАМЯТЬ КИБЕРДЕКИ» (если установлена Кибердека)
        if (deck != null) {
            drawTopMemoryBar(g, mc, w, deck, kiroshi == com.smi7i.sandevistan.KiroshiType.SENTRY, ram, flick, now);
        }

        // 3. При наведении на живую сущность:
        //    - Центральный ромб-метка имени цели (+ приоритетная цель «Оракула»);
        //    - СЛЕВА: «ДОСТУПНЫЕ СКРИПТЫ» (если установлена Кибердека и дистанция ≤ maxHackRange);
        //    - СПРАВА: карточка «ДАННЫЕ» (имя, HP, броня, оружие, уязвимости).
        if (scannedTarget != null && targetCardAlpha > 0.03F) {
            float cardAlpha = targetCardAlpha * flick;
            int cy = h / 2;

            // Центральный бейдж цели над прицелом (с ало-золотой меткой приоритета Капри)
            String targetName = scannedTarget.getDisplayName().getString().toUpperCase(Locale.ROOT);
            if (targetName.length() > 24) targetName = targetName.substring(0, 23) + "…";
            boolean capriMark = isCapriPriorityTarget(scannedTarget);
            boolean priority = KiroshiClient.isOraclePriorityTarget(scannedTarget);
            int badgeCol = capriMark ? (((now / 260L) % 2L == 0L) ? CRIMSON : AMBER) : (priority ? AMBER : CYAN);
            String prefix = capriMark ? "◈ " : (priority ? "★ " : "◆ ");
            HoloUi.centeredText(g, mc.font, prefix + targetName, w / 2, Math.max(48, cy - 58), badgeCol, cardAlpha);
            if (capriMark) {
                drawCenteredSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.capri_priority").getString(), w / 2, Math.max(58, cy - 48),
                        AMBER, 0.96F * cardAlpha, 0.62F);
            } else if (priority) {
                drawCenteredSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.oracle_priority").getString(), w / 2, Math.max(58, cy - 48),
                        AMBER, 0.92F * cardAlpha, 0.62F);
            }

            if (deck != null && scannedDistance <= maxHackRange) {
                drawLeftQuickhacksPanel(g, mc, 18, Math.max(54, cy - 42), deck, ram,
                        MonowireServer.hasMonowire(player), cardAlpha, now);
            }
            drawRightDataCard(g, mc, w - 166, Math.max(54, cy - 46), scannedTarget, scannedDistance,
                    deck != null, cardAlpha, now);
        }

        // Индикатор авто-пометки Капри в сканере, даже если взгляд отведён в сторону от цели
        if (deck == CyberdeckTier.CAPRI && capriPriorityTarget != null && capriPriorityTarget.isAlive()
                && (scannedTarget == null || scannedTarget.getId() != capriPriorityTarget.getId())) {
            String cname = capriPriorityTarget.getDisplayName().getString().toUpperCase(Locale.ROOT);
            if (cname.length() > 16) cname = cname.substring(0, 15) + "…";
            String markTxt = Component.translatable("hud.sandevistan.scanner.capri_mark", cname, Math.round(capriPriorityTarget.getHealth())).getString();
            int markY = 38;
            int mw = Math.round(mc.font.width(markTxt) * 0.64F) + 12;
            g.fill(w / 2 - mw / 2, markY - 2, w / 2 + mw / 2, markY + 8, HoloUi.argb(0.70F * flick, 0x240710));
            g.fill(w / 2 - mw / 2, markY - 2, w / 2 + mw / 2, markY - 1, HoloUi.argb(0.95F * flick, AMBER));
            g.fill(w / 2 - mw / 2, markY + 7, w / 2 + mw / 2, markY + 8, HoloUi.argb(0.95F * flick, CRIMSON));
            drawCenteredSmallText(g, mc, markTxt, w / 2, markY, AMBER, 0.96F * flick, 0.64F);
        }

        // Подсказка удалённого взлома редстоун-механизма при наведении с чипом Капри в режиме Сканера
        if (deck == CyberdeckTier.CAPRI && scannedTarget == null) {
            HitResult mechHit = player.pick(com.smi7i.sandevistan.CapriRedstoneServer.REMOTE_HACK_RANGE, partial, false);
            if (mechHit instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
                net.minecraft.world.level.block.Block blk = player.level().getBlockState(bhr.getBlockPos()).getBlock();
                if (com.smi7i.sandevistan.CapriRedstoneServer.isHackableMechanism(blk)) {
                    String bName = blk.getName().getString().toUpperCase(Locale.ROOT);
                    String keyStr = HoloUi.key(UPLOAD_KEY);
                    int cy = h / 2;
                    HoloUi.centeredText(g, mc.font, "◈ " + bName, w / 2, Math.max(48, cy - 36), CYAN, flick);
                    drawCenteredSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.redstone_hint", keyStr).getString(),
                            w / 2, Math.max(58, cy - 26), AMBER, 0.94F * flick, 0.62F);
                }
            }
        }

        // 4. Нижняя строка подсказок управления в стиле Cyberpunk 2077
        drawBottomKeyHints(g, mc, w, h, deck != null && scannedTarget != null && scannedDistance <= maxHackRange, flick);
    }

    private static void drawScannerVisorFrame(GuiGraphicsExtractor g, Minecraft mc, int w, int h,
                                              @Nullable com.smi7i.sandevistan.KiroshiType kiroshi,
                                              float focus, float flick, long now) {
        int accent = kiroshi != null ? kiroshi.scannerFrameRgb : CRIMSON;

        // Лёгкое затемнение периферии экрана + тонкий цветовой оттенок текущей модели Кироси
        int edgeTint = HoloUi.argb(0.24F * focus, 0x0B080A);
        g.fill(0, 0, w, 24, edgeTint);
        g.fill(0, h - 24, w, h, edgeTint);
        g.fill(0, 24, 18, h - 24, edgeTint);
        g.fill(w - 18, 24, w, h - 24, edgeTint);
        if (kiroshi != null && kiroshi != com.smi7i.sandevistan.KiroshiType.BASIC) {
            int modelWash = HoloUi.argb(0.08F * focus, accent);
            g.fill(0, 0, w, 14, modelWash);
            g.fill(0, h - 14, w, h, modelWash);
        }

        // Внутренняя рамка сканера + массивные угловые скобки в оттенке модели Кироси
        int padX = Math.max(22, w / 10);
        int padY = Math.max(26, h / 10);
        int frameCol = HoloUi.argb(0.32F * flick, accent);
        int bracketCol = HoloUi.argb(0.86F * flick, accent);
        int bLen = 18;

        g.fill(padX, padY, w - padX, padY + 1, frameCol);
        g.fill(padX, h - padY - 1, w - padX, h - padY, frameCol);
        g.fill(padX, padY, padX + 1, h - padY, frameCol);
        g.fill(w - padX - 1, padY, w - padX, h - padY, frameCol);

        // 4 жирные угловые скобки
        g.fill(padX, padY, padX + bLen, padY + 2, bracketCol);
        g.fill(padX, padY, padX + 2, padY + bLen, bracketCol);
        g.fill(w - padX - bLen, padY, w - padX, padY + 2, bracketCol);
        g.fill(w - padX - 2, padY, w - padX, padY + bLen, bracketCol);
        g.fill(padX, h - padY - 2, padX + bLen, h - padY, bracketCol);
        g.fill(padX, h - padY - bLen, padX + 2, h - padY, bracketCol);
        g.fill(w - padX - bLen, h - padY - 2, w - padX, h - padY, bracketCol);
        g.fill(w - padX - 2, h - padY - bLen, w - padX, h - padY, bracketCol);

        // Центральная тактическая сетка фокусировки вокруг прицела
        int cx = w / 2;
        int cy = h / 2;
        int dotCol = HoloUi.argb(0.42F * flick, accent);
        for (int gx = -2; gx <= 2; gx++) {
            for (int gy = -2; gy <= 2; gy++) {
                if (gx == 0 && gy == 0) continue;
                int dx = cx + gx * 22;
                int dy = cy + gy * 18;
                g.fill(dx - 1, dy - 1, dx + 1, dy + 1, dotCol);
            }
        }

        // Боковые вертикальные шкалы-линейки (как в визоре Cyberpunk 2077)
        int rulerL = cx - 72;
        int rulerR = cx + 72;
        int tickCol = HoloUi.argb(0.45F * flick, accent);
        for (int i = -6; i <= 6; i++) {
            int ty = cy + i * 7;
            int len = (i % 3 == 0) ? 5 : 2;
            g.fill(rulerL - len, ty, rulerL, ty + 1, tickCol);
            g.fill(rulerR, ty, rulerR + len, ty + 1, tickCol);
        }
        if (scannedTarget != null) {
            drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.dist", String.format(Locale.ROOT, "%.1f", scannedDistance)).getString(),
                    rulerR + 8, cy - 3, accent, 0.90F * flick, 0.70F);
        }

        // Верхний левый микро-индикатор REC + модель оптики
        int recCol = (now / 450) % 2 == 0 ? accent : 0x5A1A22;
        g.fill(14, 12, 18, 16, HoloUi.argb(flick, recCol));
        String tag = kiroshi != null ? kiroshi.localizedHudTag() + " // SCAN" : "SCANNER // ACTIVE";
        drawSmallText(g, mc, tag, 21, 12, accent, 0.85F * flick, 0.68F);
    }

    /** Верхняя центральная панель «ПАМЯТЬ КИБЕРДЕКИ» с ячейками RAM и предупреждением о нехватке памяти. */
    private static void drawTopMemoryBar(GuiGraphicsExtractor g, Minecraft mc, int w,
                                         CyberdeckTier deck, boolean sentryBoost, float ram, float flick, long now) {
        int maxRam = CyberdeckServer.maxRam(mc.player, deck);
        int full = Mth.floor(ram + 0.001F);
        float frac = Mth.clamp(ram - full, 0.0F, 1.0F);
        int cx = w / 2;
        int topY = 10;

        String title = Component.translatable(sentryBoost ? "hud.sandevistan.scanner.ram_boost" : "hud.sandevistan.scanner.ram", full, maxRam).getString();
        drawCenteredSmallText(g, mc, title, cx, topY, sentryBoost ? CYAN : CRIMSON, 0.92F * flick, 0.72F);

        int cellW = 7;
        int cellH = 12;
        int gap = 3;
        int totalW = maxRam * cellW + (maxRam - 1) * gap;
        int startX = cx - totalW / 2;
        int cellsY = topY + 9;

        for (int i = 0; i < maxRam; i++) {
            int x0 = startX + i * (cellW + gap);
            int x1 = x0 + cellW;
            int y1 = cellsY + cellH;
            boolean filled = i < full;

            g.fill(x0, cellsY, x1, y1, HoloUi.argb(0.55F * flick, 0x16090C));
            int border = HoloUi.argb((filled ? 0.95F : 0.45F) * flick, filled ? CYAN : CRIMSON);
            g.fill(x0, cellsY, x1, cellsY + 1, border);
            g.fill(x0, y1 - 1, x1, y1, border);
            g.fill(x0, cellsY, x0 + 1, y1, border);
            g.fill(x1 - 1, cellsY, x1, y1, border);

            if (filled) {
                HoloUi.glow(g, x0 + 1, cellsY + 1, x1 - 1, y1 - 1, CYAN, 0.18F * flick, 2);
                g.fillGradient(x0 + 1, cellsY + 1, x1 - 1, y1 - 1,
                        HoloUi.argb(0.95F * flick, 0x8CFFFF), HoloUi.argb(0.88F * flick, CYAN));
            } else if (i == full && frac > 0.04F) {
                int fillH = Math.max(1, Math.round((cellH - 2) * frac));
                g.fill(x0 + 1, y1 - 1 - fillH, x1 - 1, y1 - 1, HoloUi.argb(0.65F * flick, CYAN));
            }
        }

        // Красное предупреждение «НЕДОСТАТОЧНО ПАМЯТИ ▲», если выбранный скрипт дороже текущего RAM
        QuickhackType sel = getSelectedQuickhack();
        boolean lowRam = (scannedTarget != null && ram + 0.01F < sel.ramCost) || ramFlashTicks > 0;
        if (lowRam) {
            float blink = (now / 160) % 2 == 0 ? 1.0F : 0.65F;
            int wy = cellsY + cellH + 4;
            String warn = Component.translatable("hud.sandevistan.scanner.low_ram").getString();
            int ww = Math.round(mc.font.width(warn) * 0.68F) + 12;
            g.fill(cx - ww / 2, wy, cx + ww / 2, wy + 10, HoloUi.argb(0.75F * flick * blink, 0x8A141E));
            g.fill(cx - ww / 2, wy, cx + ww / 2, wy + 1, HoloUi.argb(flick, CRIMSON));
            drawCenteredSmallText(g, mc, warn, cx, wy + 2, 0xFFECEE, flick * blink, 0.68F);
        }
    }

    /** Левая панель «ДОСТУПНЫЕ СКРИПТЫ:» в фирменном красно-неоновом стиле Cyberpunk 2077. */
    private static void drawLeftQuickhacksPanel(GuiGraphicsExtractor g, Minecraft mc, int x0, int y0,
                                                CyberdeckTier deck, float ram, boolean hasMonowire,
                                                float flick, long now) {
        int cardW = 148;
        int cardH = 22;
        int cardGap = 4;

        drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.quickhacks").getString(), x0 + 2, y0 - 10, CYAN, 0.95F * flick, 0.72F);

        List<QuickhackType> hacks = QuickhackType.availableFor(deck);
        QuickhackType selectedHack = getSelectedQuickhack();
        for (int i = 0; i < hacks.size(); i++) {
            QuickhackType q = hacks.get(i);
            int cy0 = y0 + i * (cardH + cardGap);
            int cy1 = cy0 + cardH;
            int x1 = x0 + cardW;
            boolean sel = (q == selectedHack);
            boolean afford = ram + 0.01F >= q.ramCost;

            int borderCol = sel ? (afford ? CYAN : CRIMSON) : (afford ? CRIMSON : 0x6A1A24);
            int bgCol = sel ? (afford ? 0x9220141A : 0x98340E14) : 0x721C090D;

            if (sel) {
                HoloUi.glow(g, x0, cy0, x1, cy1, borderCol, 0.22F * flick, 3);
            }
            g.fill(x0, cy0, x1, cy1, HoloUi.argb(flick, bgCol));
            g.fill(x0, cy0, x1, cy0 + 1, HoloUi.argb((sel ? 0.95F : 0.55F) * flick, borderCol));
            g.fill(x0, cy1 - 1, x1, cy1, HoloUi.argb((sel ? 0.95F : 0.45F) * flick, borderCol));
            g.fill(x0, cy0, x0 + (sel ? 3 : 2), cy1, HoloUi.argb(0.95F * flick, sel ? q.color : borderCol));
            g.fill(x1 - 1, cy0, x1, cy1, HoloUi.argb(0.55F * flick, borderCol));

            // Название скрипта
            int titleCol = !afford ? 0xC8606A : (sel ? 0xFFFFFF : 0xFF9EA6);
            drawSmallText(g, mc, (sel ? "▸ " : "") + q.localizedName(), x0 + 7, cy0 + 4, titleCol, flick, 0.76F);

            // Подзаголовок: эффект, «РАЗГОН (-HP)» или «НЕДОСТАТОЧНО ПАМЯТИ»
            boolean overclockReady = !afford && com.smi7i.sandevistan.PerkManager.has(mc.player, com.smi7i.sandevistan.PerkNode.INT_NEURAL_OVERCLOCK);
            String sub = afford ? q.localizedTag()
                    : overclockReady ? Component.translatable("hud.sandevistan.scanner.overclock", Math.round(Math.max(1.0F, (q.ramCost - ram) * 3.0F))).getString()
                    : Component.translatable("hud.sandevistan.scanner.no_ram").getString();
            int subCol = afford ? (sel ? q.color : 0x9ED8D6) : (overclockReady ? AMBER : CRIMSON);
            drawSmallText(g, mc, sub, x0 + 7, cy0 + 13, subCol, 0.90F * flick, 0.58F);

            // Справа: число стоимости RAM + мини-иконка ячейки памяти (как «2 ▮» на скриншоте)
            String costStr = String.valueOf(q.ramCost);
            int costCol = afford ? (sel ? CYAN : 0xFFE6EA) : CRIMSON;
            int costX = x1 - 24;
            drawSmallText(g, mc, costStr, costX, cy0 + 6, costCol, flick, 0.92F);
            // Мини-прямоугольник ячейки RAM
            int icX = x1 - 12;
            g.fill(icX, cy0 + 5, icX + 5, cy0 + 15, HoloUi.argb(0.85F * flick, costCol));
            g.fill(icX + 1, cy0 + 6, icX + 4, cy0 + 14, HoloUi.argb(0.35F * flick, 0x0A080C));
        }

        if (hasMonowire) {
            QuickhackType sel = getSelectedQuickhack();
            int hy = y0 + hacks.size() * (cardH + cardGap) + 2;
            String syn = Component.translatable("hud.sandevistan.scanner.monowire_synergy", String.format(Locale.ROOT, "%.1f", sel.ramCost * 0.5F)).getString();
            drawSmallText(g, mc, syn, x0 + 2, hy, AMBER, 0.92F * flick, 0.64F);
        }
    }

    /** Правая карточка «ДАННЫЕ» в стиле Cyberpunk 2077 (имя моба, HP, броня, оружие, уязвимости). */
    private static void drawRightDataCard(GuiGraphicsExtractor g, Minecraft mc, int x0, int y0,
                                          LivingEntity target, double dist, boolean hasDeck,
                                          float flick, long now) {
        int cardW = 148;
        Player viewer = mc.player;
        KiroshiClient.Threat threat = KiroshiClient.classify(target, viewer);

        List<String> vulns = computeVulnerabilities(target);
        ItemStack held = target.getMainHandItem();
        boolean hasWeapon = !held.isEmpty();

        int cardH = 82 + (hasWeapon ? 11 : 0) + Math.min(3, vulns.size()) * 9;
        int x1 = x0 + cardW;
        int y1 = y0 + cardH;

        // Тёмно-бордовый корпус карточки с тонкой неоновой рамкой
        HoloUi.glow(g, x0, y0, x1, y1, CRIMSON, 0.14F * flick, 3);
        g.fillGradient(x0, y0, x1, y1, HoloUi.argb(0.82F * flick, 0x200D16), HoloUi.argb(0.88F * flick, 0x100814));
        int border = HoloUi.argb(0.65F * flick, CRIMSON);
        g.fill(x0, y0, x1, y0 + 1, border);
        g.fill(x0, y1 - 1, x1, y1, border);
        g.fill(x0, y0, x0 + 1, y1, border);
        g.fill(x1 - 1, y0, x1, y1, border);

        // Вкладки в шапке: «ДАННЫЕ» (подчёркнута бирюзовым) и «ВЗЛОМ»
        g.fill(x0 + 1, y0 + 1, x1 - 1, y0 + 14, HoloUi.argb(0.75F * flick, 0x140A12));
        drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.tab.data").getString(), x0 + 6, y0 + 4, CYAN, flick, 0.72F);
        g.fill(x0 + 4, y0 + 13, x0 + 48, y0 + 15, HoloUi.argb(0.95F * flick, CYAN));
        if (hasDeck) {
            drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.tab.hack", HoloUi.key(UPLOAD_KEY)).getString(), x1 - 54, y0 + 4, CRIMSON, 0.85F * flick, 0.64F);
        }

        // Результаты сканирования: Имя + класс угрозы
        drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.results").getString(), x0 + 6, y0 + 18, 0x8A7888, 0.85F * flick, 0.52F);
        String name = target.getDisplayName().getString().toUpperCase(Locale.ROOT);
        if (name.length() > 21) name = name.substring(0, 20) + "…";
        drawSmallText(g, mc, name, x0 + 6, y0 + 25, AMBER, flick, 0.76F);
        drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.threat_class", threat.localizedLabel()).getString(), x0 + 6, y0 + 35, threat.color, 0.92F * flick, 0.62F);

        // Полоса HP
        float hp = Math.max(0.0F, target.getHealth());
        float maxHp = Math.max(1.0F, target.getMaxHealth());
        float ratio = Mth.clamp(hp / maxHp, 0.0F, 1.0F);
        int barY = y0 + 44;
        g.fill(x0 + 6, barY, x1 - 6, barY + 4, HoloUi.argb(0.50F * flick, 0x160A0E));
        int hpCol = ratio > 0.5F ? 0x39FF6E : (ratio > 0.25F ? AMBER : CRIMSON);
        g.fill(x0 + 6, barY, x0 + 6 + Math.round((cardW - 12) * ratio), barY + 4, HoloUi.argb(flick, hpCol));

        int curY = y0 + 51;
        String hpArmor = Component.translatable("hud.sandevistan.scanner.hp_armor", Math.round(hp), Math.round(maxHp), target.getArmorValue()).getString();
        drawSmallText(g, mc, hpArmor, x0 + 6, curY, 0xE6F8F8, 0.92F * flick, 0.66F);
        curY += 10;

        if (hasWeapon) {
            String weap = held.getHoverName().getString();
            if (weap.length() > 20) weap = weap.substring(0, 19) + "…";
            drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.weapon", weap).getString(), x0 + 6, curY, 0xFFD27D, 0.88F * flick, 0.62F);
            curY += 10;
        }

        // Секция УЯЗВИМОСТИ
        g.fill(x0 + 6, curY, x1 - 6, curY + 1, HoloUi.argb(0.35F * flick, CRIMSON));
        curY += 3;
        drawSmallText(g, mc, Component.translatable("hud.sandevistan.scanner.vulns").getString(), x0 + 6, curY, CRIMSON, 0.92F * flick, 0.60F);
        curY += 8;
        for (int i = 0; i < Math.min(3, vulns.size()); i++) {
            drawSmallText(g, mc, vulns.get(i), x0 + 6, curY, 0x9EF2FF, 0.90F * flick, 0.60F);
            curY += 9;
        }

        // Логотип KIROSHI внизу справа карточки (как на референсе)
        drawSmallText(g, mc, "KIROSHI", x1 - 32, y1 + 2, 0x8A7888, 0.70F * flick, 0.58F);
    }

    private static List<String> computeVulnerabilities(LivingEntity target) {
        List<String> list = new ArrayList<>(3);
        String typePath = BuiltInRegistries.ENTITY_TYPE.getKey(target.getType()).getPath();
        boolean mechOrGolem = ModAttachments.hasMech(target)
                || typePath.equals("iron_golem") || typePath.equals("copper_golem");
        if (mechOrGolem || target.getArmorValue() >= 4) {
            list.add(Component.translatable("hud.sandevistan.scanner.vuln.short_circuit").getString());
        }
        if (!target.fireImmune()) {
            list.add(Component.translatable("hud.sandevistan.scanner.vuln.overheat").getString());
        }
        if (target instanceof Player || (target instanceof Mob && (target instanceof Enemy || ((Mob) target).getTarget() != null))) {
            list.add(Component.translatable("hud.sandevistan.scanner.vuln.cyberpsychosis").getString());
        }
        if (list.isEmpty()) {
            list.add(Component.translatable("hud.sandevistan.scanner.vuln.contagion").getString());
        }
        return list;
    }

    private static void drawBottomKeyHints(GuiGraphicsExtractor g, Minecraft mc, int w, int h,
                                           boolean canLaunch, float flick) {
        // Поднято выше хотбара, сердечек и шкалы голода, чтобы текст не перекрывался интерфейсом
        int y = h - 48;
        StringBuilder sb = new StringBuilder();
        if (canLaunch) {
            sb.append(Component.translatable("hud.sandevistan.scanner.hint.launch", HoloUi.key(UPLOAD_KEY)).getString()).append("    ");
        }
        sb.append(Component.translatable("hud.sandevistan.scanner.hint.scroll").getString()).append("    ");
        sb.append(Component.translatable("hud.sandevistan.scanner.hint.exit", HoloUi.key(SCANNER_MODE_KEY)).getString());
        String text = sb.toString();
        float scale = 0.72F;
        int sw = Math.round(mc.font.width(text) * scale);
        int cx = w / 2;
        int x0 = cx - sw / 2 - 6;
        int x1 = cx + sw / 2 + 6;
        g.fill(x0, y - 3, x1, y + 9, HoloUi.argb(0.58F * flick, 0x0A0C0E));
        g.fill(x0, y - 3, x1, y - 2, HoloUi.argb(0.65F * flick, AMBER));
        drawCenteredSmallText(g, mc, text, cx, y, AMBER, 0.96F * flick, scale);
    }

    private static void drawSmallText(GuiGraphicsExtractor g, Minecraft mc, String text,
                                      int x, int y, int rgb, float alpha, float scale) {
        g.pose().pushMatrix();
        g.pose().translate(x, y);
        g.pose().scale(scale, scale);
        HoloUi.text(g, mc.font, text, 0, 0, rgb, alpha);
        g.pose().popMatrix();
    }

    private static void drawCenteredSmallText(GuiGraphicsExtractor g, Minecraft mc, String text,
                                              int cx, int y, int rgb, float alpha, float scale) {
        int sw = Math.round(mc.font.width(text) * scale);
        drawSmallText(g, mc, text, cx - sw / 2, y, rgb, alpha, scale);
    }
}
