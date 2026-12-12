package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.fabricmc.fabric.api.event.player.UseItemCallback;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * Серверный менеджер «Системы запуска снарядов» (PLS) и «Ручной пушки Мейна»:
 * все модификации (двойной заряд, ускорение перезарядки, синхронизация с Сандевистаном, рокет-джамп)
 * берутся из единого древа прокачки персонажа {@link PerkManager}.
 */
public final class PlsServer {
    public static final ResourceKey<EntityType<?>> PLS_ROCKET_KEY =
            ResourceKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath("sandevistan", "pls_rocket"));

    public static final EntityType<PlsProjectileEntity> PLS_ROCKET = Registry.register(
            BuiltInRegistries.ENTITY_TYPE,
            PLS_ROCKET_KEY,
            EntityType.Builder.<PlsProjectileEntity>of(PlsProjectileEntity::new, MobCategory.MISC)
                    .sized(0.45F, 0.45F)
                    .clientTrackingRange(64)
                    .updateInterval(1)
                    .build(PLS_ROCKET_KEY)
    );

    private static final class PlayerPlsState {
        int charges = 1;
        int maxCharges = 1;
        int cooldownTicks = 0;
        int maxCooldownTicks = 180;
        boolean dirty = true;
    }

    private static final class BleedingTarget {
        final ServerLevel level;
        final UUID targetId;
        int ticksLeft;
        int interval = 20;

        BleedingTarget(ServerLevel level, UUID targetId, int ticksLeft) {
            this.level = level;
            this.targetId = targetId;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final Map<UUID, PlayerPlsState> STATES = new HashMap<>();
    private static final List<BleedingTarget> BLEEDING = new ArrayList<>();

    private PlsServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(PlsServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                STATES.remove(handler.player.getUUID()));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            PlayerPlsState st = STATES.computeIfAbsent(handler.player.getUUID(), id -> new PlayerPlsState());
            st.dirty = true;
        });
        // Когда пусковая установка открыта ([C]), ПКМ заряжает/выпускает снаряд вместо использования предметов
        UseItemCallback.EVENT.register((player, world, hand) ->
                isDeployed(player) ? InteractionResult.FAIL : InteractionResult.PASS);
        UseBlockCallback.EVENT.register((player, world, hand, hitResult) ->
                isDeployed(player) ? InteractionResult.FAIL : InteractionResult.PASS);
    }

    public static boolean isDeployed(@Nullable Player player) {
        return getVariant(player) != null && ModAttachments.isPlsActive(player) && !ModAttachments.hasMech(player);
    }

    /** «Компенсатор памяти» (Скелет): срезает текущую перезарядку заряда PLS на долю fraction (0.15..0.35). */
    public static boolean reduceCooldownByFraction(ServerPlayer player, float fraction) {
        PlayerPlsState st = STATES.get(player.getUUID());
        if (st == null || st.charges >= st.maxCharges || st.cooldownTicks <= 1 || fraction <= 0.0F) return false;
        int cut = Math.max(1, Math.round(st.cooldownTicks * fraction));
        st.cooldownTicks = Math.max(1, st.cooldownTicks - cut);
        st.dirty = true;
        return true;
    }

    /** Переключение состояния (закрыта / открыта) по клавише [C] с механическим звуком и частицами. */
    public static void onToggle(ServerPlayer player) {
        PlsVariant variant = getVariant(player);
        if (variant == null || ModAttachments.hasMech(player) || player.isSpectator() || !player.isAlive()) {
            if (ModAttachments.isPlsActive(player)) {
                player.setAttached(ModAttachments.PLS_ACTIVE, false);
            }
            return;
        }

        boolean next = !ModAttachments.isPlsActive(player);
        player.setAttached(ModAttachments.PLS_ACTIVE, next);

        ServerLevel level = player.level();
        if (next) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PISTON_EXTEND, SoundSource.PLAYERS, 0.58F, variant.iconic ? 1.15F : 1.55F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.50F, variant.iconic ? 0.95F : 1.35F);
            switch (variant) {
                case PHYSICAL -> level.sendParticles(ParticleTypes.SMOKE,
                        player.getX(), player.getY() + 1.15, player.getZ(), 6, 0.25, 0.15, 0.25, 0.03);
                case THERMAL -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 0.32F, 1.70F);
                    level.sendParticles(ParticleTypes.FLAME,
                            player.getX(), player.getY() + 1.15, player.getZ(), 8, 0.28, 0.18, 0.28, 0.04);
                }
                case ELECTRIC -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.45F, 1.45F);
                    level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            player.getX(), player.getY() + 1.15, player.getZ(), 10, 0.30, 0.20, 0.30, 0.10);
                }
                case MAINE -> {
                    level.playSound(null, player.getX(), player.getY(), player.getZ(),
                            ModSounds.MANTIS_DEPLOY, SoundSource.PLAYERS, 0.65F, 0.78F);
                    level.sendParticles(ParticleTypes.FLAME,
                            player.getX(), player.getY() + 1.15, player.getZ(), 10, 0.30, 0.20, 0.30, 0.05);
                    level.sendParticles(ParticleTypes.SMOKE,
                            player.getX(), player.getY() + 1.15, player.getZ(), 8, 0.28, 0.18, 0.28, 0.04);
                }
            }
        } else {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.PISTON_CONTRACT, SoundSource.PLAYERS, 0.55F, variant.iconic ? 1.10F : 1.45F);
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 0.48F, variant.iconic ? 0.90F : 1.40F);
            level.sendParticles(ParticleTypes.SMOKE,
                    player.getX(), player.getY() + 1.10, player.getZ(), 5, 0.20, 0.12, 0.20, 0.02);
        }
    }

    @Nullable
    public static PlsVariant getVariant(@Nullable Player player) {
        if (player == null) return null;
        return PlsVariant.fromStack(player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT));
    }

    public static ItemStack getEquippedStack(@Nullable Player player) {
        if (player == null) return ItemStack.EMPTY;
        ItemStack st = player.getAttachedOrCreate(ModAttachments.ARMS_IMPLANT);
        return PlsVariant.fromStack(st) != null ? st : ItemStack.EMPTY;
    }

    public static void applyBleeding(ServerLevel level, LivingEntity target, @Nullable ServerPlayer caster, int ticks) {
        BLEEDING.removeIf(b -> b.targetId.equals(target.getUUID()));
        BLEEDING.add(new BleedingTarget(level, target.getUUID(), ticks));
    }

    /** Уменьшает текущий кулдаун PLS (например, от ульты Хладнокровия «Протокол ликвидатора»). */
    public static void reduceCooldown(ServerPlayer player, int ticks) {
        PlayerPlsState st = STATES.get(player.getUUID());
        if (st == null || st.cooldownTicks <= 0) return;
        st.cooldownTicks = Math.max(1, st.cooldownTicks - ticks);
        st.dirty = true;
    }

    /** Обработка C2S-пакета выстрела PLS. */
    public static void onFireRequest(ServerPlayer player, boolean charged) {
        if (player == null || !player.isAlive() || player.isSpectator() || ModAttachments.hasMech(player)) return;
        PlsVariant variant = getVariant(player);
        if (variant == null) return;

        int maxCharges = PerkManager.plsMaxCharges(player);
        int cdTicks = Math.max(60, Math.round(variant.baseCooldownTicks * PerkManager.plsCooldownMult(player)));

        PlayerPlsState st = STATES.computeIfAbsent(player.getUUID(), id -> new PlayerPlsState());
        st.maxCharges = maxCharges;
        st.maxCooldownTicks = cdTicks;
        if (st.charges > maxCharges) st.charges = maxCharges;

        if (st.charges <= 0 && !player.getAbilities().instabuild) {
            player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.55F, 0.90F);
            sync(player, st);
            return;
        }

        if (!player.getAbilities().instabuild) {
            st.charges--;
            if (st.cooldownTicks <= 0) {
                st.cooldownTicks = cdTicks;
            }
        }
        st.dirty = true;

        boolean bypassSandevistan = PerkManager.hasBallisticSync(player)
                && TimeDilation.users().contains(player);

        ServerLevel level = player.level();
        PlsProjectileEntity rocket = new PlsProjectileEntity(level, player, variant, charged, bypassSandevistan);

        Vec3 look = player.getLookAngle();
        Vec3 spawnPos = player.getEyePosition().add(look.scale(0.65)).add(0.0, -0.10, 0.0);
        rocket.setPos(spawnPos.x, spawnPos.y, spawnPos.z);

        float speed = variant == PlsVariant.MAINE
                ? (charged ? 2.95F : 2.55F)
                : (charged ? 2.35F : 1.95F);
        rocket.shoot(look.x, look.y, look.z, speed, charged ? 0.30F : 0.70F);
        level.addFreshEntity(rocket);

        level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z,
                SoundEvents.FIREWORK_ROCKET_LAUNCH, SoundSource.PLAYERS, charged ? 1.10F : 0.85F,
                variant == PlsVariant.MAINE ? 0.68F : (charged ? 0.85F : 1.15F));
        if (charged) {
            level.playSound(null, spawnPos.x, spawnPos.y, spawnPos.z,
                    ModSounds.BOOM_ZAP, SoundSource.PLAYERS, 0.60F, 1.35F);
        }
        level.sendParticles(ParticleTypes.FLAME, spawnPos.x, spawnPos.y, spawnPos.z, charged ? 14 : 7, 0.12, 0.12, 0.12, 0.06);
        level.sendParticles(ParticleTypes.SMOKE, spawnPos.x, spawnPos.y, spawnPos.z, 10, 0.15, 0.15, 0.15, 0.04);

        // Ручная пушка Мейна добавляет очки киберпсихоза игроку при усиленном выстреле
        if (variant == PlsVariant.MAINE && charged) {
            SandevistanManager.addNeuralLoad(player, 0.24F);
        }
        CyberwareCapacity.onActiveAbilityUse(player, charged ? 0.22F : 0.10F);
        PerkManager.markCombat(player);
        sync(player, st);
    }

    private static void sync(ServerPlayer player, PlayerPlsState st) {
        st.dirty = false;
        ServerPlayNetworking.send(player, new PlsSyncPayload(st.charges, st.maxCharges, st.cooldownTicks, st.maxCooldownTicks));
    }

    private static void tick(MinecraftServer server) {
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PlsVariant variant = getVariant(player);
            boolean inMech = ModAttachments.hasMech(player);
            if ((variant == null || inMech || !player.isAlive()) && ModAttachments.isPlsActive(player)) {
                player.setAttached(ModAttachments.PLS_ACTIVE, false);
            }
            if (variant == null) {
                if (STATES.remove(player.getUUID()) != null) {
                    ServerPlayNetworking.send(player, new PlsSyncPayload(0, 1, 0, 180));
                }
                continue;
            }
            int maxCharges = PerkManager.plsMaxCharges(player);
            int cdMax = Math.max(60, Math.round(variant.baseCooldownTicks * PerkManager.plsCooldownMult(player)));

            PlayerPlsState st = STATES.computeIfAbsent(player.getUUID(), id -> {
                PlayerPlsState n = new PlayerPlsState();
                n.charges = maxCharges;
                n.maxCharges = maxCharges;
                n.maxCooldownTicks = cdMax;
                n.dirty = true;
                return n;
            });

            if (st.maxCharges != maxCharges || st.maxCooldownTicks != cdMax) {
                int oldMax = st.maxCharges;
                st.maxCharges = maxCharges;
                st.maxCooldownTicks = cdMax;
                if (maxCharges > oldMax && st.charges == oldMax && st.cooldownTicks <= 0) {
                    st.charges = maxCharges;
                }
                if (st.charges > maxCharges) st.charges = maxCharges;
                st.dirty = true;
            }

            if (st.charges < st.maxCharges) {
                if (st.cooldownTicks <= 0) {
                    st.cooldownTicks = st.maxCooldownTicks;
                }
                st.cooldownTicks--;
                if (st.cooldownTicks <= 0) {
                    st.charges++;
                    st.cooldownTicks = (st.charges < st.maxCharges) ? st.maxCooldownTicks : 0;
                    st.dirty = true;
                    player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                            SoundEvents.UI_BUTTON_CLICK.value(), SoundSource.PLAYERS, 0.35F, 1.65F);
                } else if (st.cooldownTicks % 5 == 0) {
                    st.dirty = true;
                }
            }

            if (st.dirty) {
                sync(player, st);
            }
        }

        // Периодический урон кровотечения
        for (Iterator<BleedingTarget> it = BLEEDING.iterator(); it.hasNext(); ) {
            BleedingTarget b = it.next();
            b.ticksLeft--;
            if (b.ticksLeft <= 0) {
                it.remove();
                continue;
            }
            if (--b.interval <= 0) {
                b.interval = 20;
                Entity raw = b.level.getEntity(b.targetId);
                if (!(raw instanceof LivingEntity target) || !target.isAlive()) {
                    it.remove();
                    continue;
                }
                target.hurtServer(b.level, b.level.damageSources().magic(), 2.0F);
                b.level.sendParticles(ParticleTypes.DAMAGE_INDICATOR,
                        target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                        4, 0.25, 0.25, 0.25, 0.05);
            }
        }
    }
}
