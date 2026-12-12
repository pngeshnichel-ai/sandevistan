package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

/** Пассивные атрибуты и серверная обработка заряжаемого прыжка «Укреплённых лодыжек». */
public final class FortifiedAnklesServer {
    public static final Identifier ARMOR_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "fortified_ankles_armor");
    public static final Identifier FALL_DAMAGE_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "fortified_ankles_fall_damage");
    public static final Identifier SAFE_FALL_ID =
            Identifier.fromNamespaceAndPath("sandevistan", "fortified_ankles_safe_fall");

    private static final double ARMOR_BONUS = 3.0;          // +3.0 брони (ADD_VALUE)
    private static final double FALL_DAMAGE_MULT = -0.4;    // -40% урона от падения (ADD_MULTIPLIED_BASE)
    private static final double SAFE_FALL_BONUS = 2.0;      // +2.0 блока безопасного падения (ADD_VALUE)

    private FortifiedAnklesServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(FortifiedAnklesServer::tick);
    }

    public static boolean hasFortifiedAnkles(Player player) {
        if (player == null) return false;
        return player.getAttachedOrCreate(ModAttachments.LEGS_IMPLANT).is(ModItems.FORTIFIED_ANKLES);
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            boolean active = hasFortifiedAnkles(player) && !ModAttachments.hasMech(player);
            setModifier(player.getAttribute(Attributes.ARMOR), ARMOR_ID, ARMOR_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, active);
            setModifier(player.getAttribute(Attributes.FALL_DAMAGE_MULTIPLIER), FALL_DAMAGE_ID, FALL_DAMAGE_MULT,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE, active);
            setModifier(player.getAttribute(Attributes.SAFE_FALL_DISTANCE), SAFE_FALL_ID, SAFE_FALL_BONUS,
                    AttributeModifier.Operation.ADD_VALUE, active);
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

    public static void onChargeJump(ServerPlayer player, float rawCharge) {
        if (!hasFortifiedAnkles(player) || ModAttachments.hasMech(player)) return;
        if (player.isSpectator() || player.getAbilities().flying) return;

        float charge = Mth.clamp(rawCharge, 0.0F, 1.0F);
        player.fallDistance = 0.0F;
        // «Нанопокрытие»: 100% рикошет снарядов на 1.5с после заряженного прыжка + риск перегрузки (снижается «Кошачьей грацией»)
        SkinImplantServer.grantNanoDeflectWindow(player, SkinImplantServer.NANO_DASH_DEFLECT_TICKS);
        CyberwareCapacity.onActiveAbilityUse(player, 0.12F * PerkManager.catGraceAnklesRiskMult(player));
        PerkManager.onDashTriggered(player);

        ServerLevel level = player.level();
        float pitch = 1.05F + 0.45F * charge;
        level.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.55F + 0.30F * charge, pitch);

        int count = 6 + Math.round(10 * charge);
        level.sendParticles(ParticleTypes.CLOUD,
                player.getX(), player.getY() + 0.08, player.getZ(),
                count, 0.25, 0.05, 0.25, 0.05 + 0.04 * charge);
    }
}