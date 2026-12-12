package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisLungePayload;
import com.smi7i.sandevistan.MantisTogglePayload;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModSounds;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.lwjgl.glfw.GLFW;

/**
 * Клиентское управление всеми 3 вариациями Клинков Богомола «Арасака»:
 * - Переключение состояния (сложены / разложены) по клавише C;
 * - Кинематографичная 3-фазная анимация активации (вынос предплечий -> раскрытие -> X-скрещивание -> боевая стойка);
 * - Зарядка и запуск рывка (Lunge) строго по зажатию ПКМ (с X-скрещиванием клинков перед экраном);
 * - Чередующиеся диагональные рубящие взмахи правой и левой рукой при атаках ЛКМ.
 * Индикация состояния и кулдауна перенесена в компактный слот ImplantSlotsHud справа от панели SANDEVISTAN.
 */
public final class MantisBladesClient {
    public static KeyMapping TOGGLE_KEY;

    private static final float DEPLOY_STEP = 0.14F;       // ~7 тиков на раскрытие геометрии
    private static final float STOW_STEP = 0.15F;         // ~7 тиков на складывание
    private static final int DEPLOY_CINEMATIC_TICKS = 18; // 0.9 сек: вынос -> раскрытие -> X-cross -> боевая стойка
    private static final int CHARGE_TICKS = 7;            // 0.35 сек полной зарядки ПКМ
    private static final int MIN_CHARGE_TICKS = 4;        // 0.20 сек минимум для рывка

    private static final Map<Integer, AnimState> ENTITY_ANIMS = new HashMap<>();

    private static boolean prevToggleDown = false;
    private static boolean prevUseDown = false;
    private static boolean prevLocalDeployed = false;
    private static boolean prevPlayerSwinging = false;

    private static int deployCinematicTick = 0;
    private static int prevDeployCinematicTick = 0;
    private static boolean deployCinematicActive = false;

    private static int chargeTicks = 0;
    private static int prevChargeTicks = 0;
    private static int lungeCooldownTicks = 0;
    private static int lungeCooldownMax = MantisBladesServer.LUNGE_COOLDOWN_TICKS;
    private static int lockedTargetId = -1;

    // Визуальный отклик на атаки: нагрев кромки и чередующиеся диагональные взмахи
    private static float heatBoost = 0.0F;
    private static float prevHeatBoost = 0.0F;
    private static float rightSlash = 0.0F;
    private static float prevRightSlash = 0.0F;
    private static float leftSlash = 0.0F;
    private static float prevLeftSlash = 0.0F;
    private static boolean nextSlashLeft = false;

    private static final class AnimState {
        float prevDeploy;
        float deploy;
        int staleTicks;
    }

    private MantisBladesClient() {}

    public static void init(KeyMapping.Category category) {
        TOGGLE_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.mantis_toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_C, category));

        MantisSounds.init();
        MantisBladesFx.init();

        ClientTickEvents.END_CLIENT_TICK.register(MantisBladesClient::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        ENTITY_ANIMS.clear();
        prevToggleDown = false;
        prevUseDown = false;
        prevLocalDeployed = false;
        prevPlayerSwinging = false;
        deployCinematicTick = 0;
        prevDeployCinematicTick = 0;
        deployCinematicActive = false;
        chargeTicks = 0;
        prevChargeTicks = 0;
        lungeCooldownTicks = 0;
        lockedTargetId = -1;
        heatBoost = 0.0F;
        prevHeatBoost = 0.0F;
        rightSlash = 0.0F;
        prevRightSlash = 0.0F;
        leftSlash = 0.0F;
        prevLeftSlash = 0.0F;
        nextSlashLeft = false;
        MantisSounds.reset();
        MantisBladesFx.clear();
    }

    /** Вызывается из MultiPlayerGameModeMixin при атаке по цели или при взмахе в воздух. */
    public static void onLocalAttack() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !MantisBladesServer.isCombatReady(player)) return;
        triggerDiagonalSlash(mc, player);
    }

    private static void triggerDiagonalSlash(Minecraft mc, LocalPlayer player) {
        MantisVariant variant = MantisBladesServer.getVariant(player);
        if (variant == null) return;

        heatBoost = Math.min(1.6F, heatBoost + 0.9F);
        boolean useLeft = nextSlashLeft;
        nextSlashLeft = !nextSlashLeft;

        if (useLeft) {
            leftSlash = 0.01F;
            prevLeftSlash = 0.0F;
        } else {
            rightSlash = 0.01F;
            prevRightSlash = 0.0F;
        }

        MantisSounds.playLocalSwing(mc, useLeft ? 1.12F : 0.96F);
        MantisBladesFx.spawnSlashTrail(player, variant, !useLeft, false);
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null) {
            reset();
            return;
        }

        // Обновляем интерполяцию раскрытия для всех игроков в мире
        for (Player p : mc.level.players()) {
            AnimState st = ENTITY_ANIMS.computeIfAbsent(p.getId(), k -> new AnimState());
            st.staleTicks = 0;
            st.prevDeploy = st.deploy;
            boolean wantDeployed = MantisBladesServer.isDeployed(p);
            if (wantDeployed) {
                st.deploy = Math.min(1.0F, st.deploy + DEPLOY_STEP);
            } else {
                st.deploy = Math.max(0.0F, st.deploy - STOW_STEP);
            }
        }
        Iterator<Map.Entry<Integer, AnimState>> it = ENTITY_ANIMS.entrySet().iterator();
        while (it.hasNext()) {
            AnimState st = it.next().getValue();
            if (++st.staleTicks > 40) it.remove();
        }

        // Кинематографичная 3-фазная анимация активации при развёртывании локального игрока
        boolean nowDeployed = MantisBladesServer.isDeployed(player);
        if (nowDeployed && !prevLocalDeployed) {
            deployCinematicActive = true;
            deployCinematicTick = 0;
            prevDeployCinematicTick = 0;
            heatBoost = 1.35F;
        } else if (!nowDeployed) {
            deployCinematicActive = false;
            deployCinematicTick = 0;
            prevDeployCinematicTick = 0;
        }
        prevLocalDeployed = nowDeployed;

        prevDeployCinematicTick = deployCinematicTick;
        if (deployCinematicActive) {
            deployCinematicTick++;
            if (deployCinematicTick == 10) {
                // Момент X-скрещивания клинков перед экраном: звон стали + вспышка искр
                MantisSounds.playCrossClang(mc);
                MantisVariant v = MantisBladesServer.getVariant(player);
                if (v != null) {
                    MantisBladesFx.spawnCrossSparks(player, v);
                }
            }
            if (deployCinematicTick >= DEPLOY_CINEMATIC_TICKS) {
                deployCinematicActive = false;
            }
        }

        // Затухание импульса нагрева и чередующихся диагональных взмахов
        prevHeatBoost = heatBoost;
        heatBoost = Math.max(0.0F, heatBoost - 0.075F);

        prevRightSlash = rightSlash;
        if (rightSlash > 0.0F) {
            rightSlash += 0.21F;
            if (rightSlash >= 1.0F) {
                rightSlash = 0.0F;
                prevRightSlash = 0.0F;
            }
        }
        prevLeftSlash = leftSlash;
        if (leftSlash > 0.0F) {
            leftSlash += 0.21F;
            if (leftSlash >= 1.0F) {
                leftSlash = 0.0F;
                prevLeftSlash = 0.0F;
            }
        }

        // Отлавливаем также взмахи в воздух ЛКМ (когда цель не попала в attack())
        boolean combatReady = MantisBladesServer.isCombatReady(player);
        boolean swinging = player.swinging;
        if (combatReady && swinging && !prevPlayerSwinging && rightSlash <= 0.0F && leftSlash <= 0.0F) {
            triggerDiagonalSlash(mc, player);
        }
        prevPlayerSwinging = swinging;

        // Кулдаун Lunge (в Сандевистане в 2 раза быстрее)
        if (lungeCooldownTicks > 0) {
            int step = ClientSandevistanState.active ? 2 : 1;
            lungeCooldownTicks = Math.max(0, lungeCooldownTicks - step);
        }

        boolean hasImplant = MantisBladesServer.hasMantisBlades(player);
        boolean lockedInput = mc.gui.screen() != null || ModAttachments.hasMech(player)
                || ClientSandevistanState.psychosis() || PlayerFreeze.frozen();

        // Переключение состояния (сложены / разложены) по горячей клавише C
        boolean toggleDown = TOGGLE_KEY != null && TOGGLE_KEY.isDown() && !lockedInput;
        if (toggleDown && !prevToggleDown && hasImplant && !player.isSpectator()) {
            ClientPlayNetworking.send(new MantisTogglePayload());
        }
        prevToggleDown = toggleDown;

        // Зарядка рывка (Lunge) строго по зажатию ПКМ при активных клинках и пустой основной руке
        prevChargeTicks = chargeTicks;
        boolean canCharge = combatReady && !lockedInput && !player.isSpectator();
        boolean useDown = canCharge && mc.options.keyUse.isDown();

        if (useDown && lungeCooldownTicks <= 0) {
            if (chargeTicks == 0) {
                MantisVariant v = MantisBladesServer.getVariant(player);
                if (v == MantisVariant.ELECTRIC) {
                    player.playSound(ModSounds.BOOM_ZAP, 0.25F, 1.85F);
                } else if (v == MantisVariant.THERMAL) {
                    player.playSound(SoundEvents.BLAZE_SHOOT, 0.22F, 1.9F);
                } else {
                    MantisSounds.playCrossClang(mc);
                }
            }
            if (chargeTicks < CHARGE_TICKS) {
                chargeTicks++;
                if (chargeTicks == CHARGE_TICKS) {
                    player.playSound(SoundEvents.UI_BUTTON_CLICK.value(), 0.35F, 1.85F);
                }
            }
            updateLockedTarget(mc, player);
        } else {
            if (prevUseDown && canCharge && lungeCooldownTicks <= 0 && chargeTicks >= MIN_CHARGE_TICKS) {
                triggerLunge(mc, player);
            }
            chargeTicks = 0;
            lockedTargetId = -1;
        }
        prevUseDown = useDown;

        // Кастомные 3D-частицы вдоль лезвий активных клинков (искры/дымок/микродуги)
        MantisBladesFx.tick(mc);
    }

    public static void resetLungeCooldown() {
        lungeCooldownTicks = 0;
    }

    private static void triggerLunge(Minecraft mc, LocalPlayer player) {
        updateLockedTarget(mc, player);
        boolean sandy = ClientSandevistanState.active;
        int baseCd = sandy ? MantisBladesServer.LUNGE_COOLDOWN_SANDY_TICKS : MantisBladesServer.LUNGE_COOLDOWN_TICKS;
        lungeCooldownMax = Math.max(8, Math.round(com.smi7i.sandevistan.KiroshiServer.getLungeCooldownTicks(player, baseCd)
                * com.smi7i.sandevistan.PerkManager.dashAndLungeCooldownMult(player)));
        lungeCooldownTicks = lungeCooldownMax;
        heatBoost = 1.65F;
        rightSlash = 0.01F;
        leftSlash = 0.01F;
        prevRightSlash = 0.0F;
        prevLeftSlash = 0.0F;
        player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);

        MantisVariant variant = MantisBladesServer.getVariant(player);
        if (variant != null) {
            MantisBladesFx.spawnSlashTrail(player, variant, true, true);
            MantisBladesFx.spawnSlashTrail(player, variant, false, true);
        }

        var particle = variant == MantisVariant.ELECTRIC ? ParticleTypes.ELECTRIC_SPARK
                : variant == MantisVariant.PHYSICAL ? ParticleTypes.CRIT : ParticleTypes.FLAME;
        Vec3 look = player.getLookAngle();
        for (int i = 0; i < 12; i++) {
            double ox = (player.getRandom().nextDouble() - 0.5) * 0.55;
            double oy = 0.7 + player.getRandom().nextDouble() * 0.65;
            double oz = (player.getRandom().nextDouble() - 0.5) * 0.55;
            mc.level.addParticle(particle,
                    player.getX() + ox, player.getY() + oy, player.getZ() + oz,
                    -look.x * 0.18, 0.04, -look.z * 0.18);
        }

        ClientPlayNetworking.send(new MantisLungePayload(lockedTargetId));
    }

    private static void updateLockedTarget(Minecraft mc, LocalPlayer player) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        double range = MantisBladesServer.LUNGE_RANGE;

        LivingEntity best = null;
        double bestScore = Double.MAX_VALUE;

        AABB area = new AABB(eye, eye).inflate(range);
        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, area,
                ent -> ent != player && ent.isAlive() && !ent.isSpectator() && !player.isAlliedTo(ent))) {
            Vec3 center = e.position().add(0.0, e.getBbHeight() * 0.55, 0.0);
            Vec3 to = center.subtract(eye);
            double dist = to.length();
            if (dist < 1.2 || dist > range) continue;
            double dot = to.scale(1.0 / dist).dot(look);
            if (dot < 0.78) continue;
            if (!player.hasLineOfSight(e)) continue;
            double score = dist * (1.25 - dot);
            if (score < bestScore) {
                bestScore = score;
                best = e;
            }
        }

        lockedTargetId = best != null ? best.getId() : -1;
    }

    /** Интерполированный прогресс раскрытия клинков (0 = сложены, 1 = разложены) для любого игрока. */
    public static float getDeployProgress(Avatar entity, float partialTick) {
        if (entity == null) return 0.0F;
        AnimState st = ENTITY_ANIMS.get(entity.getId());
        if (st == null) {
            return (entity instanceof Player p && MantisBladesServer.isDeployed(p)) ? 1.0F : 0.0F;
        }
        return Mth.lerp(partialTick, st.prevDeploy, st.deploy);
    }

    /** Прогресс кинематографичной анимации активации 0..1 (-1, если завершена). */
    public static float getDeployCinematicProgress(float partialTick) {
        if (!deployCinematicActive) return -1.0F;
        float t = Mth.lerp(partialTick, prevDeployCinematicTick, deployCinematicTick);
        return Mth.clamp(t / (float) DEPLOY_CINEMATIC_TICKS, 0.0F, 1.0F);
    }

    /** Вес фазы выноса предплечья горизонтально перед экраном (кадры 4-5 Cyberpunk 2077). */
    public static float getPresentWeight(float partialTick) {
        float t = getDeployCinematicProgress(partialTick);
        if (t < 0.0F || t > 0.55F) return 0.0F;
        return Mth.sin((t / 0.55F) * Mth.PI);
    }

    /** Вес X-скрещивания клинков перед экраном (только в финале кинематографичной анимации активации). */
    public static float getCrossWeight(float partialTick) {
        float t = getDeployCinematicProgress(partialTick);
        if (t >= 0.36F && t <= 0.88F) {
            float local = (t - 0.36F) / 0.52F;
            return Mth.sin(local * Mth.PI);
        }
        return 0.0F;
    }

    public static boolean shouldRenderFirstPerson(LocalPlayer player, float partialTick) {
        if (player == null || player.isInvisible() || ModAttachments.hasMech(player)) return false;
        if (!MantisBladesServer.hasMantisBlades(player)) return false;
        return getDeployProgress(player, partialTick) > 0.01F;
    }

    public static float getLungeCharge(float partialTick) {
        return Mth.clamp(Mth.lerp(partialTick, prevChargeTicks, chargeTicks) / (float) CHARGE_TICKS, 0.0F, 1.0F);
    }

    public static float getHeatBoost(float partialTick) {
        return Mth.lerp(partialTick, prevHeatBoost, heatBoost);
    }

    public static float getRightSlash(float partialTick) {
        if (rightSlash <= 0.0F) return 0.0F;
        return Mth.clamp(Mth.lerp(partialTick, prevRightSlash, rightSlash), 0.0F, 1.0F);
    }

    public static float getLeftSlash(float partialTick) {
        if (leftSlash <= 0.0F) return 0.0F;
        return Mth.clamp(Mth.lerp(partialTick, prevLeftSlash, leftSlash), 0.0F, 1.0F);
    }

    // ===== Геттеры для ImplantSlotsHud =====

    public static boolean isLungeOnCooldown() {
        return lungeCooldownTicks > 0;
    }

    public static float getLungeCooldownProgress() {
        if (lungeCooldownTicks <= 0) return 1.0F;
        return 1.0F - Mth.clamp(lungeCooldownTicks / (float) Math.max(1, lungeCooldownMax), 0.0F, 1.0F);
    }

    public static int getLungeCooldownTicks() {
        return lungeCooldownTicks;
    }

    public static boolean hasLockedTarget() {
        return lockedTargetId >= 0;
    }
}
