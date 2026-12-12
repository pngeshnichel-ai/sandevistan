package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModSounds;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;

/**
 * Фоновое звуковое сопровождение активных Клинков Богомола на клиенте:
 * - Зацикленный мягкий гул термического нагрева (mantis_thermal_hum) пока разложены термические клинки;
 * - Периодический тихий электрический треск (mantis_electric_hum) пока разложены электрические клинки;
 * - Звук рассечения воздуха при взмахах (mantis_swing) и X-скрещивании при активации.
 */
public final class MantisSounds {
    private static final float THERMAL_HUM_VOL = 0.24F;
    private static final int FADE_TICKS = 10;

    private static ThermalHumLoop thermalHum;
    private static int electricCrackleTimer = 0;

    private MantisSounds() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(MantisSounds::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        thermalHum = null;
        electricCrackleTimer = 0;
    }

    public static void playLocalSwing(Minecraft mc, float pitch) {
        if (mc.player == null) return;
        mc.player.playSound(ModSounds.MANTIS_SWING, 0.62F, pitch);
    }

    public static void playCrossClang(Minecraft mc) {
        if (mc.player == null) return;
        mc.player.playSound(ModSounds.MANTIS_HIT, 0.45F, 1.55F);
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !player.isAlive()) {
            thermalHum = null;
            return;
        }

        boolean active = MantisBladesServer.isCombatReady(player);
        MantisVariant variant = active ? MantisBladesServer.getVariant(player) : null;

        // Фоновый гул термических клинков
        boolean wantThermal = variant == MantisVariant.THERMAL;
        if (wantThermal && (thermalHum == null || !mc.getSoundManager().isActive(thermalHum) || thermalHum.fadingOut)) {
            thermalHum = new ThermalHumLoop(ModSounds.MANTIS_THERMAL_HUM, THERMAL_HUM_VOL);
            mc.getSoundManager().play(thermalHum);
        }

        // Периодический тихий электрический треск разряда
        if (variant == MantisVariant.ELECTRIC) {
            if (--electricCrackleTimer <= 0) {
                player.playSound(ModSounds.MANTIS_ELECTRIC_HUM, 0.22F, 0.95F + player.getRandom().nextFloat() * 0.25F);
                electricCrackleTimer = 28 + player.getRandom().nextInt(32);
            }
        } else {
            electricCrackleTimer = 10;
        }
    }

    private static final class ThermalHumLoop extends AbstractTickableSoundInstance {
        private final float targetVol;
        boolean fadingOut = false;

        ThermalHumLoop(SoundEvent event, float targetVol) {
            super(event, SoundSource.PLAYERS, RandomSource.create());
            this.targetVol = targetVol;
            this.looping = true;
            this.delay = 0;
            this.relative = true;
            this.attenuation = SoundInstance.Attenuation.NONE;
            this.volume = 0.01F;
            this.pitch = 1.0F;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            LocalPlayer p = mc.player;
            boolean keep = p != null && p.isAlive()
                    && MantisBladesServer.isCombatReady(p)
                    && MantisBladesServer.getVariant(p) == MantisVariant.THERMAL;
            float step = targetVol / FADE_TICKS;
            if (!fadingOut && keep) {
                this.volume = Math.min(targetVol, this.volume + step);
            } else {
                this.fadingOut = true;
                this.volume -= step;
                if (this.volume <= 0.01F) {
                    stop();
                }
            }
        }
    }
}
