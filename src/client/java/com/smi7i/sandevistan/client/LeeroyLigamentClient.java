package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.LeeroyLigamentServer;
import com.smi7i.sandevistan.LegDashPayload;
import com.smi7i.sandevistan.ModAttachments;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Клиент «Связок Лироя» (слот ног):
 * - 2 заряда тактического рывка-уклонения по клавише G (в сторону WASD или по взгляду);
 * - синергия с Сандевистаном (ускоренная перезарядка зарядов и усиленный импульс);
 * - индикатор зарядов под прицелом.
 */
public final class LeeroyLigamentClient {
    public static KeyMapping DASH_KEY;

    private static final int MAX_CHARGES = 2;
    private static final int RECHARGE_TICKS = 50; // 2.5 сек на 1 заряд

    private static final double GROUND_DASH_SPEED = 1.28;
    private static final double AIR_DASH_SPEED = 1.08;
    private static final double SANDEVISTAN_MULT = 1.22;

    private static int charges = MAX_CHARGES;
    private static int rechargeProgress = 0;
    private static int hudFadeTicks = 0;
    private static boolean prevDashDown = false;

    private LeeroyLigamentClient() {}

    public static void init(KeyMapping.Category category) {
        DASH_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.leeroy_dash", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

        LeeroyDashRenderer.init();

        ClientTickEvents.END_CLIENT_TICK.register(LeeroyLigamentClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        charges = MAX_CHARGES;
        rechargeProgress = 0;
        hudFadeTicks = 0;
        prevDashDown = false;
        LeeroyDashRenderer.clear();
    }

    public static int getCharges() {
        return charges;
    }

    public static int getMaxCharges() {
        return MAX_CHARGES;
    }

    public static float getRechargeRatio() {
        if (charges >= MAX_CHARGES) return 1.0F;
        Minecraft mc = Minecraft.getInstance();
        int maxTicks = Math.max(15, Math.round(RECHARGE_TICKS * com.smi7i.sandevistan.PerkManager.leeroyDashCooldownMult(mc.player)));
        return Mth.clamp(rechargeProgress / (float) maxTicks, 0.0F, 1.0F);
    }

    private static void tick(Minecraft mc) {
        LeeroyDashRenderer.tick();

        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        boolean equipped = LeeroyLigamentServer.hasLeeroyLigament(player);
        if (!equipped) {
            charges = MAX_CHARGES;
            rechargeProgress = 0;
            hudFadeTicks = 0;
            prevDashDown = false;
            return;
        }

        // Восстановление зарядов (в Сандевистане в 2 раза быстрее + «Синаптический ускоритель» + «Кошачья грация»)
        int effRecharge = Math.max(15, Math.round(RECHARGE_TICKS * com.smi7i.sandevistan.PerkManager.leeroyDashCooldownMult(player)));
        if (charges < MAX_CHARGES) {
            int step = ClientSandevistanState.active ? 2 : 1;
            rechargeProgress += step;
            hudFadeTicks = 30;
            if (rechargeProgress >= effRecharge) {
                rechargeProgress -= effRecharge;
                charges++;
                player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.32F, 1.55F + 0.15F * charges);
                if (charges == MAX_CHARGES) {
                    rechargeProgress = 0;
                }
            }
        } else if (hudFadeTicks > 0) {
            hudFadeTicks--;
        }

        boolean dashDown = DASH_KEY != null && DASH_KEY.isDown() && mc.gui.screen() == null;
        boolean justPressed = dashDown && !prevDashDown;
        prevDashDown = dashDown;

        if (!justPressed || charges <= 0) return;
        if (canSkipDash(player)) return;

        performDash(mc, player);
    }

    private static boolean canSkipDash(LocalPlayer player) {
        if (player.isSpectator() || player.getAbilities().flying || player.isFallFlying()) return true;
        if (player.isInWater() || player.isInLava() || player.isPassenger()) return true;
        if (ModAttachments.hasMech(player)) return true;
        if (ClientSandevistanState.psychosis() || PlayerFreeze.frozen()) return true;
        return false;
    }

    private static void performDash(Minecraft mc, LocalPlayer player) {
        charges--;
        hudFadeTicks = 35;

        boolean sandy = ClientSandevistanState.active;
        double speed = (player.onGround() ? GROUND_DASH_SPEED : AIR_DASH_SPEED) * (sandy ? SANDEVISTAN_MULT : 1.0);

        Vec3 dir = resolveDashDirection(mc, player);
        Vec3 currentVel = player.getDeltaMovement();
        double vy = player.onGround() ? Math.max(currentVel.y, 0.16) : Math.max(currentVel.y * 0.45, 0.12);

        player.setDeltaMovement(dir.x * speed, vy, dir.z * speed);
        player.fallDistance = 0.0F;

        player.playSound(SoundEvents.BREEZE_SLIDE, 0.75F, sandy ? 1.45F : 1.25F);
        for (int i = 0; i < 12; i++) {
            double ox = (player.getRandom().nextDouble() - 0.5) * 0.6;
            double oy = player.getRandom().nextDouble() * 1.2;
            double oz = (player.getRandom().nextDouble() - 0.5) * 0.6;
            mc.level.addParticle(ParticleTypes.CLOUD,
                    player.getX() + ox, player.getY() + oy, player.getZ() + oz,
                    -dir.x * 0.25, 0.02, -dir.z * 0.25);
        }

        int color = sandy ? 0x39FF6A : 0x2AE0C0;
        LeeroyDashRenderer.spawnTrail(player.position(), dir, color);

        ClientPlayNetworking.send(new LegDashPayload(sandy));
    }

    /** Направление рывка по нажатым клавишам WASD; если не нажаты — вперёд по взгляду. */
    private static Vec3 resolveDashDirection(Minecraft mc, LocalPlayer player) {
        float forward = 0.0F;
        float strafe = 0.0F;
        if (mc.options.keyUp.isDown()) forward += 1.0F;
        if (mc.options.keyDown.isDown()) forward -= 1.0F;
        if (mc.options.keyLeft.isDown()) strafe += 1.0F;
        if (mc.options.keyRight.isDown()) strafe -= 1.0F;

        float yawRad = player.getYRot() * Mth.DEG_TO_RAD;
        double lookX = -Math.sin(yawRad);
        double lookZ = Math.cos(yawRad);

        if (forward == 0.0F && strafe == 0.0F) {
            return new Vec3(lookX, 0.0, lookZ).normalize();
        }

        double rightX = Math.cos(yawRad);
        double rightZ = Math.sin(yawRad);

        double dx = lookX * forward + rightX * strafe;
        double dz = lookZ * forward + rightZ * strafe;
        Vec3 vec = new Vec3(dx, 0.0, dz);
        return vec.lengthSqr() > 1.0E-4 ? vec.normalize() : new Vec3(lookX, 0.0, lookZ);
    }
}