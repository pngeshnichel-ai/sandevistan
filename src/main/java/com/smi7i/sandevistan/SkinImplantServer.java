package com.smi7i.sandevistan;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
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
import net.minecraft.world.entity.projectile.Projectile;
import org.jetbrains.annotations.Nullable;

/**
 * Серверная логика имплантов категории «Кожа» (Integumentary System):
 * - COGNITIVE_MESH: +3 брони; при Кибердеке и RAM < 50% включает энергощит (+6 доп. брони, +2 твёрдости);
 * - CARAPACE: +6 брони, +2 твёрдости брони, +0.3 сопротивления отбрасыванию;
 * - NANO_PLATING: +4 брони, 15% пассивный рикошет снарядов и 100% на 1.5с (30 тиков) после рывка ног / Lunge Клинков.
 */
public final class SkinImplantServer {
    private static final Identifier BASE_ARMOR_ID = Identifier.fromNamespaceAndPath("sandevistan", "skin_base_armor");
    private static final Identifier BASE_TOUGH_ID = Identifier.fromNamespaceAndPath("sandevistan", "skin_base_toughness");
    private static final Identifier BASE_KB_ID = Identifier.fromNamespaceAndPath("sandevistan", "skin_base_kb_res");
    private static final Identifier SHIELD_ARMOR_ID = Identifier.fromNamespaceAndPath("sandevistan", "cognitive_shield_armor");
    private static final Identifier SHIELD_TOUGH_ID = Identifier.fromNamespaceAndPath("sandevistan", "cognitive_shield_toughness");

    private static final double COGNITIVE_SHIELD_ARMOR = 6.0;
    private static final double COGNITIVE_SHIELD_TOUGHNESS = 2.0;
    private static final float NANO_PASSIVE_CHANCE = 0.15F;
    public static final int NANO_DASH_DEFLECT_TICKS = 30; // 1.5 секунды 100% рикошета

    private static final Map<UUID, Long> NANO_DEFLECT_UNTIL = new HashMap<>();

    private SkinImplantServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(SkinImplantServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                NANO_DEFLECT_UNTIL.remove(handler.player.getUUID()));
    }

    @Nullable
    public static SkinImplantType getType(@Nullable Player player) {
        if (player == null) return null;
        return SkinImplantType.fromStack(player.getAttachedOrCreate(ModAttachments.SKIN_IMPLANT));
    }

    /** Активирует окно 100%-го отражения снарядов для «Нанопокрытия» (после рывка ног или Lunge Клинков). */
    public static void grantNanoDeflectWindow(ServerPlayer player, int ticks) {
        if (getType(player) != SkinImplantType.NANO_PLATING || ModAttachments.hasMech(player)) return;
        long until = player.level().getGameTime() + ticks;
        NANO_DEFLECT_UNTIL.merge(player.getUUID(), until, Math::max);
    }

    /** Проверяет, активно ли прямо сейчас окно 100%-го рикошета «Нанопокрытия». */
    public static boolean isNanoDeflectGuaranteed(ServerPlayer player) {
        Long until = NANO_DEFLECT_UNTIL.get(player.getUUID());
        return until != null && player.level().getGameTime() <= until;
    }

    /**
     * Попытка отклонить/уничтожить летящий снаряд «Нанопокрытием» (вызывается из LivingEntityDamageMixin).
     * Возвращает true, если снаряд полностью отражён и урон нужно обнулить.
     */
    public static boolean tryDeflectProjectile(ServerPlayer player, Projectile projectile) {
        if (getType(player) != SkinImplantType.NANO_PLATING || ModAttachments.hasMech(player)) return false;

        boolean guaranteed = isNanoDeflectGuaranteed(player);
        if (!guaranteed && player.getRandom().nextFloat() >= NANO_PASSIVE_CHANCE) {
            return false;
        }

        ServerLevel level = player.level();
        double px = projectile.getX();
        double py = projectile.getY();
        double pz = projectile.getZ();

        // Уничтожаем снаряд + металлический рикошет и искры
        projectile.discard();
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.85F, guaranteed ? 1.75F : 1.45F);
        level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 0.25F, 1.95F);
        level.sendParticles(ParticleTypes.CRIT, px, py, pz, guaranteed ? 14 : 9, 0.22, 0.22, 0.22, 0.16);
        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, px, py, pz, guaranteed ? 10 : 5, 0.20, 0.20, 0.20, 0.12);
        return true;
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            SkinImplantType type = getType(player);
            boolean active = type != null && !ModAttachments.hasMech(player);

            double tierMult = CyberwareUpgradeHelper.statMultiplier(player.getAttachedOrCreate(ModAttachments.SKIN_IMPLANT));
            double armorMult = PerkManager.skinArmorMultiplier(player) * tierMult;
            double armor = active ? type.baseArmor * armorMult : 0.0;
            double tough = active ? type.baseToughness * tierMult : 0.0;
            double kbRes = active ? type.knockbackResistance : 0.0;

            setModifier(player.getAttribute(Attributes.ARMOR), BASE_ARMOR_ID, armor, active && armor > 0.0);
            setModifier(player.getAttribute(Attributes.ARMOR_TOUGHNESS), BASE_TOUGH_ID, tough, active && tough > 0.0);
            setModifier(player.getAttribute(Attributes.KNOCKBACK_RESISTANCE), BASE_KB_ID, kbRes, active && kbRes > 0.0);

            // «Когнитивная сетка»: энергощит (+6 брони, +2 твёрдости) когда надета Кибердека и RAM < 50%
            boolean wantShield = false;
            if (active && type == SkinImplantType.COGNITIVE_MESH) {
                CyberdeckTier deck = CyberdeckServer.getTier(player);
                if (deck != null) {
                    float ram = ModAttachments.cyberdeckRam(player);
                    if (ram >= 0.0F && ram < deck.maxRam * 0.5F) {
                        wantShield = true;
                    }
                }
            }

            boolean wasShield = ModAttachments.isCognitiveShieldActive(player);
            if (wantShield != wasShield) {
                player.setAttached(ModAttachments.COGNITIVE_SHIELD_ACTIVE, wantShield);
                if (wantShield) {
                    ServerLevel level = player.level();
                    level.playSound(null, player.getX(), player.getY() + 1.0, player.getZ(),
                            SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.45F, 1.80F);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.0, player.getZ(),
                            14, 0.4, 0.5, 0.4, 0.08);
                }
            }

            setModifier(player.getAttribute(Attributes.ARMOR), SHIELD_ARMOR_ID, COGNITIVE_SHIELD_ARMOR * armorMult, wantShield);
            setModifier(player.getAttribute(Attributes.ARMOR_TOUGHNESS), SHIELD_TOUGH_ID, COGNITIVE_SHIELD_TOUGHNESS, wantShield);
        }
    }

    private static void setModifier(@Nullable AttributeInstance attr, Identifier id, double amount, boolean on) {
        if (attr == null) return;
        AttributeModifier existing = attr.getModifier(id);
        if (on) {
            if (existing == null || Math.abs(existing.amount() - amount) > 1.0E-4) {
                if (existing != null) attr.removeModifier(id);
                attr.addTransientModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
            }
        } else if (existing != null) {
            attr.removeModifier(id);
        }
    }
}
