package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.FortifiedAnklesServer;
import com.smi7i.sandevistan.LegJumpPayload;
import com.smi7i.sandevistan.ModAttachments;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * Клиент «Укреплённых лодыжек» (слот ног):
 * - удержание Пробела на земле заряжает гидравлику (0..20 тиков = 1.0 сек, в т.ч. в Сандевистане);
 * - под прицелом рисуется тонкая голографическая шкала заряда;
 * - отпускание запускает игрока вверх (от стандартного прыжка до ~4.8 блоков на максимуме).
 */
public final class FortifiedAnklesClient {
    public static final int MAX_CHARGE_TICKS = 20; // 1.0 секунда до 100% заряда
    private static final int MIN_CHARGE_TICKS = 4; // до 0.2 сек — обычный прыжок

    private static final double VANILLA_JUMP_VY = 0.42;
    private static final double MIN_CHARGED_VY = 0.50; // ~1.7 блока
    private static final double MAX_CHARGED_VY = 0.88; // ~4.8 блока

    private static int chargeTicks = 0;
    private static boolean charging = false;

    private FortifiedAnklesClient() {}

    public static void init() {
        FortifiedAnklesRenderer.init();

        ClientTickEvents.END_CLIENT_TICK.register(FortifiedAnklesClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        chargeTicks = 0;
        charging = false;
        FortifiedAnklesRenderer.clear();
    }

    public static boolean isCharging() {
        return charging && chargeTicks > 0;
    }

    public static float getChargeProgress(float partial) {
        if (!charging || chargeTicks <= 0) return 0.0F;
        int maxTicks = com.smi7i.sandevistan.PerkManager.fortifiedAnklesChargeTicks(Minecraft.getInstance().player);
        return Mth.clamp((chargeTicks + partial) / (float) maxTicks, 0.0F, 1.0F);
    }

    /** Блокируем ванильный авто-прыжок на 1-м тике зажатия, пока игрок стоит на земле и заряжает имплант. */
    public static boolean shouldSuppressVanillaJump() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (!canUseChargeJump(mc, player)) return false;
        return charging || (player.onGround() && mc.options.keyJump.isDown());
    }

    private static boolean canUseChargeJump(Minecraft mc, LocalPlayer player) {
        if (player == null || mc.level == null) return false;
        if (mc.gui.screen() != null) return false;
        if (!FortifiedAnklesServer.hasFortifiedAnkles(player)) return false;
        if (player.isSpectator() || player.getAbilities().flying || player.isFallFlying()) return false;
        if (player.isInWater() || player.isInLava() || player.isPassenger()) return false;
        if (ModAttachments.hasMech(player)) return false;
        if (ClientSandevistanState.psychosis() || PlayerFreeze.frozen()) return false;
        return true;
    }

    private static void tick(Minecraft mc) {
        FortifiedAnklesRenderer.tick();

        LocalPlayer player = mc.player;
        if (!canUseChargeJump(mc, player)) {
            chargeTicks = 0;
            charging = false;
            return;
        }

        int maxTicks = com.smi7i.sandevistan.PerkManager.fortifiedAnklesChargeTicks(player);
        boolean jumpDown = mc.options.keyJump.isDown();

        if (jumpDown && player.onGround()) {
            charging = true;
            if (chargeTicks < maxTicks) {
                chargeTicks++;
                // Тихий нарастающий звук натяжения гидравлики
                if (chargeTicks % 3 == 1 || chargeTicks == maxTicks) {
                    float ratio = chargeTicks / (float) maxTicks;
                    float pitch = chargeTicks == maxTicks ? 1.55F : (0.65F + 0.70F * ratio);
                    player.playSound(SoundEvents.NOTE_BLOCK_HAT.value(), 0.16F, pitch);
                }
            }
            return;
        }

        // Если зарядка шла, но кнопка отпущена (или игрок сошёл с уступа) — выполняем прыжок
        if (charging) {
            int held = chargeTicks;
            chargeTicks = 0;
            charging = false;
            if (player.onGround() && held > 0) {
                releaseJump(mc, player, held, maxTicks);
            }
        }
    }

    private static void releaseJump(Minecraft mc, LocalPlayer player, int heldTicks, int maxTicks) {
        Vec3 vel = player.getDeltaMovement();

        if (heldTicks < MIN_CHARGE_TICKS) {
            // Быстрый тап Пробела — стандартный прыжок без задержки
            player.setDeltaMovement(vel.x, VANILLA_JUMP_VY, vel.z);
            return;
        }

        float ratio = Mth.clamp(
                (heldTicks - MIN_CHARGE_TICKS) / (float) Math.max(1, maxTicks - MIN_CHARGE_TICKS),
                0.0F, 1.0F);
        double vy = Mth.lerp(ratio, MIN_CHARGED_VY, MAX_CHARGED_VY);

        player.setDeltaMovement(vel.x, vy, vel.z);
        player.fallDistance = 0.0F;

        float pitch = 1.05F + 0.45F * ratio;
        player.playSound(SoundEvents.BREEZE_JUMP, 0.55F + 0.30F * ratio, pitch);

        int count = 6 + Math.round(10 * ratio);
        for (int i = 0; i < count; i++) {
            double ox = (player.getRandom().nextDouble() - 0.5) * 0.5;
            double oz = (player.getRandom().nextDouble() - 0.5) * 0.5;
            mc.level.addParticle(ParticleTypes.CLOUD,
                    player.getX() + ox, player.getY() + 0.05, player.getZ() + oz,
                    ox * 0.25, -0.06, oz * 0.25);
        }

        int ringColor = (ratio >= 0.99F || ClientSandevistanState.active) ? 0x39FF6A : 0x2AE0C0;
        FortifiedAnklesRenderer.spawnRing(player.position(), ringColor);

        ClientPlayNetworking.send(new LegJumpPayload(ratio));
    }
}