package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.PerkManager;
import com.smi7i.sandevistan.PlsFirePayload;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsSyncPayload;
import com.smi7i.sandevistan.PlsTogglePayload;
import com.smi7i.sandevistan.PlsVariant;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.player.Player;
import org.lwjgl.glfw.GLFW;

/**
 * Клиентская логика «Системы запуска снарядов» (PLS) и «Ручной пушки Мейна»:
 * - Открытие / закрытие створки и ствола по общей клавише импланта рук [C] (как у Клинков Богомола и Моноструны);
 * - Когда пушка открыта: ПКМ или [X] — выстрел (удержание — Усиленный залп);
 * - Когда пушка закрыта: [X] автоматически откидывает створку и ствол, делает залп и плавно закрывает её обратно;
 * - Синхронная интерполяция открытия/закрытия для всех игроков в 3-м лице.
 */
public final class PlsClient {
    public static KeyMapping FIRE_KEY;

    private static final float DEPLOY_STEP = 0.14F; // ~7 тиков на плавное раскрытие люка и ствола
    private static final float STOW_STEP = 0.16F;   // ~6 тиков на закрытие

    private static final Map<Integer, AnimState> ENTITY_ANIMS = new HashMap<>();

    private static int charges = 1;
    private static int maxCharges = 1;
    private static int cooldownTicks = 0;
    private static int maxCooldownTicks = 180;

    private static boolean prevToggleDown = false;
    private static float quickDraw = 0.0F;
    private static float prevQuickDraw = 0.0F;
    private static int quickDrawHoldAfterFire = 0;

    private static boolean holding = false;
    private static int holdTicks = 0;
    private static int prevHoldTicks = 0;
    private static int chargeRequiredTicks = 20;
    private static boolean playedFullChime = false;

    private static float recoil = 0.0F;
    private static float prevRecoil = 0.0F;

    private static final class AnimState {
        float prevDeploy;
        float deploy;
        int staleTicks;
    }

    private PlsClient() {}

    public static void init(KeyMapping.Category category) {
        FIRE_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.pls_fire", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, category));

        EntityRendererRegistry.register(PlsServer.PLS_ROCKET, PlsProjectileRenderer::new);

        ClientPlayNetworking.registerGlobalReceiver(PlsSyncPayload.TYPE, (payload, context) -> {
            charges = payload.charges();
            maxCharges = Math.max(1, payload.maxCharges());
            cooldownTicks = payload.cooldownTicks();
            maxCooldownTicks = Math.max(1, payload.maxCooldownTicks());
        });

        HudElementRegistry.attachElementBefore(VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath("sandevistan", "pls_charge_hud"),
                PlsClient::renderChargeHud);

        ClientTickEvents.END_CLIENT_TICK.register(PlsClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((h, c) -> reset());
    }

    public static void reset() {
        ENTITY_ANIMS.clear();
        charges = 1;
        maxCharges = 1;
        cooldownTicks = 0;
        maxCooldownTicks = 180;
        prevToggleDown = false;
        quickDraw = 0.0F;
        prevQuickDraw = 0.0F;
        quickDrawHoldAfterFire = 0;
        holding = false;
        holdTicks = 0;
        prevHoldTicks = 0;
        playedFullChime = false;
        recoil = 0.0F;
        prevRecoil = 0.0F;
    }

    public static int getCharges() { return charges; }
    public static int getMaxCharges() { return maxCharges; }
    public static int getCooldownTicks() { return cooldownTicks; }
    public static float getCooldownProgress() {
        if (charges >= maxCharges || cooldownTicks <= 0) return 1.0F;
        return 1.0F - Mth.clamp(cooldownTicks / (float) Math.max(1, maxCooldownTicks), 0.0F, 1.0F);
    }

    public static boolean isCharging() {
        return holding && holdTicks > 0;
    }

    public static float getChargeProgress(float partial) {
        if (!holding && holdTicks <= 0) return 0.0F;
        float h = Mth.lerp(partial, prevHoldTicks, holdTicks);
        return Mth.clamp(h / (float) Math.max(1, chargeRequiredTicks), 0.0F, 1.0F);
    }

    public static float getRecoil(float partial) {
        return Mth.clamp(Mth.lerp(partial, prevRecoil, recoil), 0.0F, 1.0F);
    }

    /** Интерполированный прогресс открытия створки и ствола (0 = закрыто, 1 = открыто) для любого игрока. */
    public static float getDeployProgress(Avatar entity, float partialTick) {
        if (entity == null) return 0.0F;
        AnimState st = ENTITY_ANIMS.get(entity.getId());
        float baseDeploy;
        if (st == null) {
            baseDeploy = (entity instanceof Player p && PlsServer.isDeployed(p)) ? 1.0F : 0.0F;
        } else {
            baseDeploy = Mth.lerp(partialTick, st.prevDeploy, st.deploy);
        }
        if (entity == Minecraft.getInstance().player) {
            float qd = Mth.lerp(partialTick, prevQuickDraw, quickDraw);
            return Math.max(baseDeploy, qd);
        }
        return baseDeploy;
    }

    /** Пока пушка открыта ([C]) или делает быстрый залп ([X]), основная рука занимает боевую стойку от 1-го лица. */
    public static boolean shouldRenderFirstPerson(LocalPlayer player, float partial) {
        if (player == null || player.isInvisible() || ModAttachments.hasMech(player)) return false;
        if (PlsServer.getVariant(player) == null) return false;
        return getDeployProgress(player, partial) > 0.01F;
    }

    /** В закрытом состоянии на пустой основной руке всё равно видно аккуратное закрытое киберпредплечье. */
    public static boolean shouldRenderEmptyMainHand(LocalPlayer player) {
        if (player == null || ModAttachments.hasMech(player)) return false;
        return PlsServer.getVariant(player) != null && player.getMainHandItem().isEmpty();
    }

    private static void tick(Minecraft mc) {
        prevHoldTicks = holdTicks;
        prevRecoil = recoil;
        prevQuickDraw = quickDraw;
        if (recoil > 0.0F) {
            recoil = Math.max(0.0F, recoil - 0.14F);
        }
        if (quickDrawHoldAfterFire > 0) {
            quickDrawHoldAfterFire--;
        }

        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        // Обновляем интерполяцию открытия/закрытия для всех игроков в мире
        for (Player p : mc.level.players()) {
            AnimState st = ENTITY_ANIMS.computeIfAbsent(p.getId(), k -> new AnimState());
            st.staleTicks = 0;
            st.prevDeploy = st.deploy;
            if (PlsServer.isDeployed(p)) {
                st.deploy = Math.min(1.0F, st.deploy + DEPLOY_STEP);
            } else {
                st.deploy = Math.max(0.0F, st.deploy - STOW_STEP);
            }
        }
        Iterator<Map.Entry<Integer, AnimState>> it = ENTITY_ANIMS.entrySet().iterator();
        while (it.hasNext()) {
            if (++it.next().getValue().staleTicks > 40) it.remove();
        }

        PlsVariant variant = PlsServer.getVariant(player);
        boolean lockedInput = mc.gui.screen() != null || ModAttachments.hasMech(player)
                || ClientSandevistanState.psychosis() || PlayerFreeze.frozen() || player.isSpectator();

        if (variant == null || lockedInput) {
            holding = false;
            holdTicks = 0;
            playedFullChime = false;
            prevToggleDown = false;
            quickDraw = Math.max(0.0F, quickDraw - STOW_STEP);
            return;
        }

        // Открытие / закрытие по общей клавише импланта рук [C] (как Клинки Богомола и Моноструна)
        boolean toggleDown = MantisBladesClient.TOGGLE_KEY != null && MantisBladesClient.TOGGLE_KEY.isDown();
        if (toggleDown && !prevToggleDown) {
            ClientPlayNetworking.send(new PlsTogglePayload());
        }
        prevToggleDown = toggleDown;

        chargeRequiredTicks = PerkManager.hasFastCapacitor(player) ? 10 : 20;

        if (charges < maxCharges && cooldownTicks > 0 && !mc.isPaused()) {
            cooldownTicks--;
        }

        boolean deployed = PlsServer.isDeployed(player);
        boolean canFire = charges > 0 || player.getAbilities().instabuild;
        boolean fireKeyDown = FIRE_KEY != null && FIRE_KEY.isDown();
        boolean rmbDown = deployed && mc.options.keyUse.isDown();
        boolean down = fireKeyDown || rmbDown;

        if (down && canFire) {
            if (!holding) {
                holding = true;
                holdTicks = 0;
                playedFullChime = false;
                if (!deployed) {
                    // Звук быстрого откидывания створки при стрельбе на [X] из закрытого состояния
                    player.playSound(SoundEvents.PISTON_EXTEND, 0.35F, 1.55F);
                } else {
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 0.90F);
                }
            } else {
                holdTicks = Math.min(chargeRequiredTicks + 4, holdTicks + 1);
                if (!playedFullChime && holdTicks >= chargeRequiredTicks) {
                    playedFullChime = true;
                    player.playSound(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.50F, 1.55F);
                }
            }
        } else if (holding) {
            boolean charged = holdTicks >= chargeRequiredTicks;
            holding = false;
            holdTicks = 0;
            playedFullChime = false;
            if (canFire) {
                recoil = charged ? 1.0F : 0.72F;
                if (!deployed) {
                    quickDrawHoldAfterFire = 10;
                }
                ClientPlayNetworking.send(new PlsFirePayload(charged));
            }
        } else {
            holdTicks = 0;
            playedFullChime = false;
        }

        // Быстрое авто-открытие створки на [X] из закрытого состояния и плавное закрытие после отдачи
        boolean wantQuickDraw = !deployed && (holding || recoil > 0.04F || quickDrawHoldAfterFire > 0);
        if (wantQuickDraw) {
            quickDraw = Math.min(1.0F, quickDraw + 0.22F);
        } else {
            if (quickDraw > 0.0F && quickDraw <= STOW_STEP && !deployed) {
                player.playSound(SoundEvents.IRON_TRAPDOOR_CLOSE, 0.28F, 1.45F);
            }
            quickDraw = Math.max(0.0F, quickDraw - STOW_STEP);
        }
    }

    /** Полоска зарядки усиленного выстрела под прицелом (при удержании [X] или ПКМ). */
    private static void renderChargeHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || mc.gui.screen() != null) return;

        PlsVariant variant = PlsServer.getVariant(player);
        if (variant == null) return;

        float partial = deltaTracker.getGameTimeDeltaPartialTick(true);
        float prog = getChargeProgress(partial);
        if (prog <= 0.01F) return;

        int sw = mc.getWindow().getGuiScaledWidth();
        int sh = mc.getWindow().getGuiScaledHeight();
        int cx = sw / 2;
        int y = sh / 2 + 16;
        int w = 72;
        int h = 5;
        int x0 = cx - w / 2;
        int x1 = cx + w / 2;

        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 41);
        boolean full = prog >= 0.99F;
        int col = full ? (((now / 110L) % 2L == 0L) ? variant.glowColor : variant.primaryColor) : variant.primaryColor;

        HoloUi.glow(g, x0, y, x1, y + h, col, (full ? 0.30F : 0.14F) * flick, 3);
        g.fill(x0, y, x1, y + h, 0xB80A060E);
        int fillW = Math.round((w - 2) * prog);
        if (fillW > 0) {
            g.fillGradient(x0 + 1, y + 1, x0 + 1 + fillW, y + h - 1,
                    HoloUi.argb(0.96F * flick, variant.glowColor),
                    HoloUi.argb(0.92F * flick, variant.primaryColor));
        }
        int border = HoloUi.argb(0.85F * flick, col);
        g.fill(x0, y, x1, y + 1, border);
        g.fill(x0, y + h - 1, x1, y + h, border);
        g.fill(x0, y, x0 + 1, y + h, border);
        g.fill(x1 - 1, y, x1, y + h, border);

        String lbl = full
                ? Component.translatable(variant == PlsVariant.MAINE ? "hud.sandevistan.pls.overload_ready" : "hud.sandevistan.pls.charged_salvo").getString()
                : Component.translatable("hud.sandevistan.pls.charging", Math.round(prog * 100.0F)).getString();
        float scale = 0.56F;
        int tw = Math.round(mc.font.width(lbl) * scale);
        g.pose().pushMatrix();
        g.pose().translate(cx - tw * 0.5F, y + 7);
        g.pose().scale(scale, scale);
        HoloUi.text(g, mc.font, lbl, 0, 0, col, 0.96F * flick);
        g.pose().popMatrix();
    }
}
