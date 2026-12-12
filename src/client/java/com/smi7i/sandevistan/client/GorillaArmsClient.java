package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.GorillaChargePayload;
import com.smi7i.sandevistan.GorillaFxPayload;
import com.smi7i.sandevistan.GorillaSlamPayload;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Клиентское управление Руками гориллы (Gorilla Arms — 3 вариации):
 * - Автоматическая работа при пустых руках (без отдельного переключения);
 * - Накачка гидравлики (0..100%) при удержании ПКМ с нарастающим гидравлическим гулом;
 * - При 100% заряде отпускание ПКМ или следующий удар (в т.ч. в прыжке) запускает Power Slam;
 * - Чередующиеся тяжёлые боксёрские хуки правой и левой рукой при атаках ЛКМ.
 */
public final class GorillaArmsClient {
    private static boolean prevHoldingRmb = false;
    private static boolean prevPlayerSwinging = false;
    private static int prevSyncedCharge = 0;

    private static float smoothCharge = 0.0F;
    private static float prevSmoothCharge = 0.0F;
    private static float impactPulse = 0.0F;
    private static float prevImpactPulse = 0.0F;

    private static float rightHook = 0.0F;
    private static float prevRightHook = 0.0F;
    private static float leftHook = 0.0F;
    private static float prevLeftHook = 0.0F;
    private static float slamAnim = 0.0F;
    private static float prevSlamAnim = 0.0F;
    private static boolean nextHookLeft = false;

    private static ChargeHumLoop chargeSound;

    private GorillaArmsClient() {}

    public static void init() {
        GorillaArmsFx.init();

        ClientPlayNetworking.registerGlobalReceiver(GorillaFxPayload.TYPE, (payload, context) ->
                context.client().execute(() -> {
                    GorillaVariant variant = GorillaVariant.byOrdinal(payload.variantOrdinal());
                    GorillaArmsFx.spawnPowerSlam(
                            new Vec3(payload.x(), payload.y(), payload.z()),
                            variant,
                            payload.chainEntityIds()
                    );
                }));

        ClientTickEvents.END_CLIENT_TICK.register(GorillaArmsClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        prevHoldingRmb = false;
        prevPlayerSwinging = false;
        prevSyncedCharge = 0;
        smoothCharge = 0.0F;
        prevSmoothCharge = 0.0F;
        impactPulse = 0.0F;
        prevImpactPulse = 0.0F;
        rightHook = 0.0F;
        prevRightHook = 0.0F;
        leftHook = 0.0F;
        prevLeftHook = 0.0F;
        slamAnim = 0.0F;
        prevSlamAnim = 0.0F;
        nextHookLeft = false;
        chargeSound = null;
        GorillaArmsFx.clear();
    }

    /** Вызывается из MultiPlayerGameModeMixin при ЛКМ-ударе по сущности. */
    public static void onLocalAttack() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !GorillaArmsServer.isCombatReady(player)) return;
        int charge = ModAttachments.gorillaCharge(player);
        if (charge >= GorillaArmsServer.MAX_CHARGE) {
            triggerSlamVisuals();
        } else {
            triggerBoxingHook(player);
        }
    }

    private static void triggerBoxingHook(LocalPlayer player) {
        impactPulse = Math.min(1.4F, impactPulse + 0.75F);
        boolean useLeft = nextHookLeft && player.getOffhandItem().isEmpty();
        nextHookLeft = !nextHookLeft;
        if (useLeft) {
            leftHook = 0.01F;
            prevLeftHook = 0.0F;
        } else {
            rightHook = 0.01F;
            prevRightHook = 0.0F;
        }
        player.playSound(ModSounds.GORILLA_PUNCH, 0.48F, useLeft ? 0.96F : 0.88F);
    }

    private static void triggerSlamVisuals() {
        impactPulse = 1.8F;
        slamAnim = 0.01F;
        prevSlamAnim = 0.0F;
        rightHook = 0.0F;
        leftHook = 0.0F;
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        boolean combatReady = GorillaArmsServer.isCombatReady(player)
                && !player.isSpectator()
                && !ClientSandevistanState.psychosis()
                && !PlayerFreeze.frozen();
        boolean noScreen = mc.gui.screen() == null;

        int syncedCharge = combatReady ? ModAttachments.gorillaCharge(player) : 0;
        if (syncedCharge >= GorillaArmsServer.MAX_CHARGE && prevSyncedCharge < GorillaArmsServer.MAX_CHARGE) {
            player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.45F, 1.75F);
            impactPulse = 1.2F;
        }
        prevSyncedCharge = syncedCharge;

        prevSmoothCharge = smoothCharge;
        float targetCharge = syncedCharge / (float) GorillaArmsServer.MAX_CHARGE;
        smoothCharge = Mth.lerp(0.35F, smoothCharge, targetCharge);

        // Затухание импульсов и анимаций хуков / Power Slam
        prevImpactPulse = impactPulse;
        impactPulse = Math.max(0.0F, impactPulse - 0.08F);

        prevRightHook = rightHook;
        if (rightHook > 0.0F) {
            rightHook += 0.20F;
            if (rightHook >= 1.0F) {
                rightHook = 0.0F;
                prevRightHook = 0.0F;
            }
        }
        prevLeftHook = leftHook;
        if (leftHook > 0.0F) {
            leftHook += 0.20F;
            if (leftHook >= 1.0F) {
                leftHook = 0.0F;
                prevLeftHook = 0.0F;
            }
        }
        prevSlamAnim = slamAnim;
        if (slamAnim > 0.0F) {
            slamAnim += 0.14F;
            if (slamAnim >= 1.0F) {
                slamAnim = 0.0F;
                prevSlamAnim = 0.0F;
            }
        }

        // Отлавливаем взмахи ЛКМ в воздух (и удар в прыжке на 100% заряде!)
        boolean swinging = player.swinging;
        if (combatReady && noScreen && swinging && !prevPlayerSwinging && rightHook <= 0.0F && leftHook <= 0.0F && slamAnim <= 0.0F) {
            if (syncedCharge >= GorillaArmsServer.MAX_CHARGE && !player.onGround()) {
                triggerSlamVisuals();
                ClientPlayNetworking.send(new GorillaSlamPayload(true));
            } else {
                triggerBoxingHook(player);
            }
        }
        prevPlayerSwinging = swinging;

        // Накачка гидравлики при удержании ПКМ (при пустой основной руке)
        boolean holdingRmb = combatReady && noScreen && mc.options.keyUse.isDown();
        if (holdingRmb != prevHoldingRmb) {
            ClientPlayNetworking.send(new GorillaChargePayload(holdingRmb));
            // Отпустили ПКМ на 100% заряде — запускаем Power Slam!
            if (!holdingRmb && prevHoldingRmb && combatReady && syncedCharge >= GorillaArmsServer.MAX_CHARGE) {
                triggerSlamVisuals();
                player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                ClientPlayNetworking.send(new GorillaSlamPayload(!player.onGround()));
            }
        }
        prevHoldingRmb = holdingRmb;

        // Звук гидравлического гула при удержании ПКМ
        if (holdingRmb && syncedCharge < GorillaArmsServer.MAX_CHARGE) {
            if (chargeSound == null || !mc.getSoundManager().isActive(chargeSound) || chargeSound.fading) {
                chargeSound = new ChargeHumLoop();
                mc.getSoundManager().play(chargeSound);
            }
        }

        GorillaArmsFx.tick(mc);
    }

    public static boolean shouldRenderFirstPerson(LocalPlayer player) {
        return player != null && !player.isInvisible() && !ModAttachments.hasMech(player)
                && GorillaArmsServer.hasGorillaArms(player);
    }

    public static float getChargeRatio(float partial) {
        return Mth.clamp(Mth.lerp(partial, prevSmoothCharge, smoothCharge), 0.0F, 1.0F);
    }

    public static int getChargePercent() {
        Minecraft mc = Minecraft.getInstance();
        return mc.player != null ? ModAttachments.gorillaCharge(mc.player) : 0;
    }

    public static boolean isHoldingCharge() {
        return prevHoldingRmb;
    }

    public static float getImpactPulse(float partial) {
        return Mth.lerp(partial, prevImpactPulse, impactPulse);
    }

    public static float getRightHook(float partial) {
        return rightHook <= 0.0F ? 0.0F : Mth.clamp(Mth.lerp(partial, prevRightHook, rightHook), 0.0F, 1.0F);
    }

    public static float getLeftHook(float partial) {
        return leftHook <= 0.0F ? 0.0F : Mth.clamp(Mth.lerp(partial, prevLeftHook, leftHook), 0.0F, 1.0F);
    }

    public static float getSlamAnim(float partial) {
        return slamAnim <= 0.0F ? 0.0F : Mth.clamp(Mth.lerp(partial, prevSlamAnim, slamAnim), 0.0F, 1.0F);
    }

    /** Нарастающий гидравлический гул при накачке заряда Рук гориллы (ПКМ). */
    private static final class ChargeHumLoop extends AbstractTickableSoundInstance {
        boolean fading = false;

        ChargeHumLoop() {
            super(ModSounds.GORILLA_CHARGE, SoundSource.PLAYERS, RandomSource.create());
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.05F;
            this.pitch = 0.85F;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            int charge = p != null ? ModAttachments.gorillaCharge(p) : 0;
            boolean keep = p != null && p.isAlive() && prevHoldingRmb && charge < GorillaArmsServer.MAX_CHARGE;
            if (!fading && keep) {
                this.volume = Math.min(0.42F, this.volume + 0.04F);
                this.pitch = 0.85F + 0.65F * (charge / (float) GorillaArmsServer.MAX_CHARGE);
            } else {
                this.fading = true;
                this.volume -= 0.06F;
                if (this.volume <= 0.01F) stop();
            }
        }
    }
}
