package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Пассивные атрибуты и серверная обработка рывка «Связок Лироя». */
public final class LeeroyLigamentServer {
    public static final Identifier SPEED_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "leeroy_ligament_speed");
    public static final Identifier STEP_HEIGHT_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "leeroy_ligament_step");
    public static final Identifier SAFE_FALL_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "leeroy_ligament_safe_fall");
    public static final Identifier FALL_DAMAGE_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "leeroy_ligament_fall_damage");

    private static final double SPEED_BONUS = 0.25;         // +25% к скорости передвижения
    private static final double STEP_BONUS = 0.6;           // подъём на 1.1 блока без прыжка
    private static final double SAFE_FALL_BONUS = 1.5;      // +1.5 блока безопасного падения
    private static final double FALL_DAMAGE_MULT = -0.25;   // -25% урона от падения

    private LeeroyLigamentServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(LeeroyLigamentServer::tick);
    }

    public static boolean hasLeeroyLigament(Player player) {
        if (player == null) return false;
        return player.getAttachedOrCreate(ModAttachments.LEGS_IMPLANT).is(ModItems.LEEROY_LIGAMENT_SYSTEM);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean active = hasLeeroyLigament(player) && !ModAttachments.hasMech(player);
            setModifier(player.getAttribute(Attributes.MOVEMENT_SPEED), SPEED_ID, SPEED_BONUS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, active);
            setModifier(player.getAttribute(Attributes.STEP_HEIGHT), STEP_HEIGHT_ID, STEP_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, active);
            setModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), SAFE_FALL_ID, SAFE_FALL_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, active);
            setModifier(player.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER), FALL_DAMAGE_ID, FALL_DAMAGE_MULT,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, active);
        }
    }

    private static void setModifier(AttributeInstance attr, Identifier id, double amount,
                                    AttributeModifier.Operation op, boolean on) {
        if (attr == null) return;
        boolean has = attr.hasModifier(id);
        if (on && !has) {
            attr.addTransientModifier(new AttributeModifier(id, amount, op));
        } else if (!on && has) {
            attr.removeModifier(id);
        }
    }

    public static void onDash(ServerPlayer player, boolean sandevistanBoosted) {
        if (!hasLeeroyLigament(player) || ModAttachments.hasMech(player)) return;
        if (player.isSpectator() || player.getAbilities().flying) return;

        player.fallDistance = 0.0F;
        // «Нанопокрытие»: 100% рикошет снарядов на 1.5с после рывка + риск перегрузки 81-100%
        SkinImplantServer.grantNanoDeflectWindow(player, SkinImplantServer.NANO_DASH_DEFLECT_TICKS);
        CyberwareCapacity.onActiveAbilityUse(player, 0.14F);
        PerkManager.onDashTriggered(player);
        // Краткое окно уклонения при рывке
        if (player.invulnerableTime < 8) {
            player.invulnerableTime = 8;
        }

        ServerLevel level = player.level();
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREEZE_SLIDE, SoundSource.PLAYERS, 0.75F, sandevistanBoosted ? 1.45F : 1.25F);
        level.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 0.35, player.getZ(),
                12, 0.3, 0.15, 0.3, 0.08);
    }
}