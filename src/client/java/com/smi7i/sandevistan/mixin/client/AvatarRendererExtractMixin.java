package com.smi7i.sandevistan.mixin.client;

import com.smi7i.sandevistan.CyberdeckTier;
import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.client.GorillaArmsClient;
import com.smi7i.sandevistan.client.GorillaArmsLayer;
import com.smi7i.sandevistan.client.GorillaArmsRenderer;
import com.smi7i.sandevistan.client.ImplantBackLayer;
import com.smi7i.sandevistan.client.MantisBladesClient;
import com.smi7i.sandevistan.client.MantisBladesLayer;
import com.smi7i.sandevistan.client.MantisBladesRenderer;
import com.smi7i.sandevistan.client.MonowireClient;
import com.smi7i.sandevistan.client.MonowireLayer;
import com.smi7i.sandevistan.client.MonowireRenderer;
import com.smi7i.sandevistan.client.PlsArmsLayer;
import com.smi7i.sandevistan.client.PlsArmsRenderer;
import com.smi7i.sandevistan.client.PlsClient;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.world.entity.Avatar;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Когда игра готовит игрока к отрисовке, кладём в состояние модель надетого импланта (для ImplantBackLayer). */
@Mixin(AvatarRenderer.class)
public abstract class AvatarRendererExtractMixin {
    @Inject(method = "extractRenderState(Lnet/minecraft/world/entity/Avatar;Lnet/minecraft/client/renderer/entity/state/AvatarRenderState;F)V",
            at = @At("TAIL"))
    private void sandevistan$extractImplant(Avatar entity, AvatarRenderState state, float partialTicks, CallbackInfo ci) {
        boolean mech = ModAttachments.hasMech(entity);
        state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.IN_MECH, mech);
        state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.STAGE, false);
        state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.STAGE_SIT, false);
        // Кат-сцена посадки: время с ПКМ (тики), -1 — нет. По нему рисуется стук рукой по броне.
        long boardStart = entity.getAttachedOrElse(ModAttachments.MECH_BOARD_START, 0L);
        state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.BOARD_TIME,
                boardStart > 0 ? entity.level().getGameTime() - boardStart + partialTicks : -1.0F);
        if (mech) {
            // Корпус костюма разворачивается по движению, голова пилота — за взглядом; время шага — в родном темпе анимации.
            com.smi7i.sandevistan.client.mech.MechMotion.Gait gait =
                    com.smi7i.sandevistan.client.mech.MechMotion.apply(entity, state, partialTicks);
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.WALK_TIME, gait.walkTime());
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.WALK_WEIGHT, gait.weight());
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.STRAFE_TIME, gait.strafeTime());
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.STRAFE_WEIGHT, gait.strafeWeight());
            // Атака костюма: время с начала (секунды), -1 — не атакует. Видят все игроки.
            // С Сандевистаном атака идёт в 2 раза быстрее (attackAge уже умножен на скорость).
            float attackAge = entity instanceof net.minecraft.world.entity.player.Player pl
                    ? com.smi7i.sandevistan.mech.MechManager.attackAge(pl, partialTicks) : -1.0F;
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.ATTACK_TIME, attackAge >= 0 ? attackAge / 20.0F : -1.0F);
            // «Последний бой»: со стороны — трясущаяся голова в кат-сцене; гибель — анимация death.
            if (entity instanceof net.minecraft.world.entity.player.Player sp) {
                float sa = com.smi7i.sandevistan.client.mech.MechShowdownClient.age(sp, partialTicks);
                // Со стороны (не свой игрок — свою тряску даёт камера).
                state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.SHOWDOWN_GLITCH,
                        sa >= 0 && sa < com.smi7i.sandevistan.mech.MechShowdown.CUTSCENE && sp != net.minecraft.client.Minecraft.getInstance().player);
                state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.GLIDE,
                        com.smi7i.sandevistan.client.mech.MechShowdownClient.running(sp));
                float dt = com.smi7i.sandevistan.client.mech.MechShowdownClient.deathTime(sp, partialTicks);
                state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.DEATH_TIME, dt);
                // Погиб в «Последнем бою»: костюм уже лежит лицом в землю — обычное «заваливание набок» при смерти не нужно.
                if (dt >= 0) state.deathTime = 0.0F;
            }
            // «Вихрь»: секунды с начала (-1 — нет).
            long skillStart = entity.getAttachedOrElse(ModAttachments.MECH_SKILL_START, 0L);
            float skillT = skillStart > 0 ? (entity.level().getGameTime() - skillStart + partialTicks) / 20.0F : -1.0F;
            // «Метеор» — та же анимация skill: прыжок = её взлёт (0..1.1 с), появление → удар (2.5..3.6 с) → подъём (до 5.0 с).
            if (entity instanceof net.minecraft.world.entity.player.Player mp && com.smi7i.sandevistan.mech.MechMeteor.isActive(mp)) {
                long ms = com.smi7i.sandevistan.mech.MechMeteor.startTime(mp), md = com.smi7i.sandevistan.mech.MechMeteor.dropTime(mp);
                long gt = entity.level().getGameTime();
                if (md > 0) skillT = 2.5F + (gt - md + partialTicks) / 20.0F;
                else skillT = Math.min(1.1F, (gt - ms + partialTicks) / com.smi7i.sandevistan.mech.MechMeteor.LAUNCH * 1.1F);
            }
            // «Сингулярность» — та же анимация skill: взлёт (0..2.2 с), парение (покачивание 1.8..2.6 с), спуск после взрыва (3.0..5.0 с).
            if (entity instanceof net.minecraft.world.entity.player.Player sp2 && com.smi7i.sandevistan.mech.MechSingularity.isActive(sp2)) {
                long ss = com.smi7i.sandevistan.mech.MechSingularity.startTime(sp2), sf = com.smi7i.sandevistan.mech.MechSingularity.fireTime(sp2);
                float gt = entity.level().getGameTime() + partialTicks;
                float age = gt - ss;
                float down = sf > 0 ? gt - sf - (com.smi7i.sandevistan.mech.MechSingularity.NOVA + 8) : -1;
                if (down >= 0) skillT = Math.min(5.0F, 3.0F + down / 20.0F);
                else if (age < 44) skillT = age / 20.0F;
                else skillT = 2.2F + 0.4F * (float) Math.sin((age - 44) * 0.05);
            }
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.SKILL_TIME, skillT);
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.BANK, com.smi7i.sandevistan.client.mech.MechMotion.bank(entity, partialTicks));
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.LOST,
                    entity.getAttachedOrElse(com.smi7i.sandevistan.ModAttachments.MECH_LOST, 0));
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.OWNER_ID, entity.getId());
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.HP,
                    entity instanceof net.minecraft.world.entity.LivingEntity le ? le.getHealth() / Math.max(1, le.getMaxHealth()) : 1.0F);
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.PUSH_TIME,
                    entity instanceof net.minecraft.world.entity.player.Player pp ? com.smi7i.sandevistan.client.mech.MechPushClient.age(pp, partialTicks) / 20.0F : -1.0F);
            // Посадка в костюм: секунды с ПКМ (-1 — уже сидит).
            long equipStart = entity.getAttachedOrElse(ModAttachments.MECH_EQUIP_START, 0L);
            float equip = equipStart > 0 ? (entity.level().getGameTime() - equipStart + partialTicks) / 20.0F : -1.0F;
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.EQUIP_TIME,
                    equip < com.smi7i.sandevistan.client.mech.MechPoses.EQUIP_SECONDS ? equip : -1.0F);
            state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.FIRST_PERSON, false);
        }
        state.setData(com.smi7i.sandevistan.client.mech.MechWornLayer.LIQUID,
                entity.getAttachedOrElse(ModAttachments.MECH_DOSES, 0) / (float) com.smi7i.sandevistan.mech.MechManager.DOSES);

        // Клинки Богомола (слот Arms): извлекаем 3 сегмента + emissive кромку под надетый вариант для 3-го лица.
        MantisVariant mantisVariant = !mech && entity instanceof net.minecraft.world.entity.player.Player mp
                ? MantisBladesServer.getVariant(mp) : null;
        boolean hasMantis = mantisVariant != null;
        state.setData(MantisBladesLayer.EQUIPPED, hasMantis);
        if (hasMantis) {
            float deploy = MantisBladesClient.getDeployProgress(entity, partialTicks);
            state.setData(MantisBladesLayer.DEPLOY, deploy);
            boolean isLocal = entity == Minecraft.getInstance().player;
            state.setData(MantisBladesLayer.CHARGE, isLocal ? MantisBladesClient.getLungeCharge(partialTicks) : 0.0F);
            state.setData(MantisBladesLayer.HEAT, isLocal ? MantisBladesClient.getHeatBoost(partialTicks) : 0.0F);
            resolve(state, MantisBladesLayer.SEG_BASE, MantisBladesRenderer.templateStack(mantisVariant.baseModel), entity);
            if (deploy > 0.02F) {
                resolve(state, MantisBladesLayer.SEG_ARM, MantisBladesRenderer.templateStack(mantisVariant.armModel), entity);
                resolve(state, MantisBladesLayer.SEG_EDGE, MantisBladesRenderer.templateStack(mantisVariant.edgeModel), entity);
                if (mantisVariant.hasGlow && mantisVariant.edgeGlowModel != null) {
                    resolve(state, MantisBladesLayer.SEG_EDGE_GLOW, MantisBladesRenderer.templateStack(mantisVariant.edgeGlowModel), entity);
                } else {
                    clear(state, MantisBladesLayer.SEG_EDGE_GLOW);
                }
            } else {
                clear(state, MantisBladesLayer.SEG_ARM);
                clear(state, MantisBladesLayer.SEG_EDGE);
                clear(state, MantisBladesLayer.SEG_EDGE_GLOW);
            }
        } else {
            state.setData(MantisBladesLayer.DEPLOY, 0.0F);
            state.setData(MantisBladesLayer.CHARGE, 0.0F);
            state.setData(MantisBladesLayer.HEAT, 0.0F);
            clear(state, MantisBladesLayer.SEG_BASE);
            clear(state, MantisBladesLayer.SEG_ARM);
            clear(state, MantisBladesLayer.SEG_EDGE);
            clear(state, MantisBladesLayer.SEG_EDGE_GLOW);
        }

        // Руки гориллы (слот Arms): извлекаем накладку/кастеты + emissive-слой и заряд гидравлики для 3-го лица.
        GorillaVariant gorillaVariant = !mech && entity instanceof net.minecraft.world.entity.player.Player gp
                ? GorillaArmsServer.getVariant(gp) : null;
        boolean hasGorilla = gorillaVariant != null;
        state.setData(GorillaArmsLayer.EQUIPPED, hasGorilla);
        if (hasGorilla) {
            boolean isLocal = entity == Minecraft.getInstance().player;
            float charge = isLocal
                    ? GorillaArmsClient.getChargeRatio(partialTicks)
                    : ModAttachments.gorillaCharge(entity) / (float) GorillaArmsServer.MAX_CHARGE;
            state.setData(GorillaArmsLayer.CHARGE, charge);
            state.setData(GorillaArmsLayer.PULSE, isLocal ? GorillaArmsClient.getImpactPulse(partialTicks) : 0.0F);
            resolve(state, GorillaArmsLayer.GAUNTLET, GorillaArmsRenderer.templateStack(gorillaVariant.gauntletModel), entity);
            if (gorillaVariant.hasGlow && gorillaVariant.gauntletGlowModel != null) {
                resolve(state, GorillaArmsLayer.GAUNTLET_GLOW, GorillaArmsRenderer.templateStack(gorillaVariant.gauntletGlowModel), entity);
            } else {
                clear(state, GorillaArmsLayer.GAUNTLET_GLOW);
            }
        } else {
            state.setData(GorillaArmsLayer.CHARGE, 0.0F);
            state.setData(GorillaArmsLayer.PULSE, 0.0F);
            clear(state, GorillaArmsLayer.GAUNTLET);
            clear(state, GorillaArmsLayer.GAUNTLET_GLOW);
        }

        // Моноструна (слот Arms): извлекаем запястные катушки-эмиттеры, светящуюся маску и состояние нити для 3-го лица.
        MonowireVariant monowireVariant = !mech && entity instanceof net.minecraft.world.entity.player.Player wp
                ? MonowireServer.getVariant(wp) : null;
        boolean hasMonowire = monowireVariant != null;
        state.setData(MonowireLayer.EQUIPPED, hasMonowire);
        if (hasMonowire) {
            float deploy = MonowireClient.getDeployProgress(entity, partialTicks);
            boolean isLocal = entity == Minecraft.getInstance().player;
            float charge = isLocal
                    ? MonowireClient.getChargeRatio(partialTicks)
                    : ModAttachments.monowireCharge(entity) / (float) MonowireServer.MAX_CHARGE;
            state.setData(MonowireLayer.DEPLOY, deploy);
            state.setData(MonowireLayer.CHARGE, charge);
            state.setData(MonowireLayer.VARIANT, monowireVariant);
            resolve(state, MonowireLayer.EMITTER, MonowireRenderer.templateStack(monowireVariant.emitterModel), entity);
            resolve(state, MonowireLayer.EMITTER_GLOW, MonowireRenderer.templateStack(monowireVariant.emitterGlowModel), entity);
        } else {
            state.setData(MonowireLayer.DEPLOY, 0.0F);
            state.setData(MonowireLayer.CHARGE, 0.0F);
            state.setData(MonowireLayer.VARIANT, null);
            clear(state, MonowireLayer.EMITTER);
            clear(state, MonowireLayer.EMITTER_GLOW);
        }

        // Система запуска снарядов / Ручная пушка Мейна (слот Arms): 3-сегментная анимация открытия/закрытия для 3-го лица.
        PlsVariant plsVariant = !mech && entity instanceof net.minecraft.world.entity.player.Player pp
                ? PlsServer.getVariant(pp) : null;
        boolean hasPls = plsVariant != null;
        state.setData(PlsArmsLayer.EQUIPPED, hasPls);
        if (hasPls) {
            boolean isLocal = entity == Minecraft.getInstance().player;
            float deploy = PlsClient.getDeployProgress(entity, partialTicks);
            state.setData(PlsArmsLayer.VARIANT, plsVariant);
            state.setData(PlsArmsLayer.RIGHT_ARM, entity.getMainArm() == net.minecraft.world.entity.HumanoidArm.RIGHT);
            state.setData(PlsArmsLayer.DEPLOY, deploy);
            state.setData(PlsArmsLayer.CHARGE, isLocal ? PlsClient.getChargeProgress(partialTicks) : 0.0F);
            state.setData(PlsArmsLayer.RECOIL, isLocal ? PlsClient.getRecoil(partialTicks) : 0.0F);
            resolve(state, PlsArmsLayer.SEG_BASE, PlsArmsRenderer.segmentStack(plsVariant, "base", false), entity);
            resolve(state, PlsArmsLayer.SEG_BASE_GLOW, PlsArmsRenderer.segmentStack(plsVariant, "base", true), entity);
            resolve(state, PlsArmsLayer.SEG_HATCH, PlsArmsRenderer.segmentStack(plsVariant, "hatch", false), entity);
            resolve(state, PlsArmsLayer.SEG_HATCH_GLOW, PlsArmsRenderer.segmentStack(plsVariant, "hatch", true), entity);
            if (deploy > 0.02F) {
                resolve(state, PlsArmsLayer.SEG_BARREL, PlsArmsRenderer.segmentStack(plsVariant, "barrel", false), entity);
                resolve(state, PlsArmsLayer.SEG_BARREL_GLOW, PlsArmsRenderer.segmentStack(plsVariant, "barrel", true), entity);
            } else {
                clear(state, PlsArmsLayer.SEG_BARREL);
                clear(state, PlsArmsLayer.SEG_BARREL_GLOW);
            }
        } else {
            state.setData(PlsArmsLayer.VARIANT, null);
            state.setData(PlsArmsLayer.DEPLOY, 0.0F);
            state.setData(PlsArmsLayer.CHARGE, 0.0F);
            state.setData(PlsArmsLayer.RECOIL, 0.0F);
            clear(state, PlsArmsLayer.SEG_BASE);
            clear(state, PlsArmsLayer.SEG_BASE_GLOW);
            clear(state, PlsArmsLayer.SEG_HATCH);
            clear(state, PlsArmsLayer.SEG_HATCH_GLOW);
            clear(state, PlsArmsLayer.SEG_BARREL);
            clear(state, PlsArmsLayer.SEG_BARREL_GLOW);
        }

        // Крупный 3D-рендер на спине — ТОЛЬКО для Сандевистана (классического и экспериментального Дэвида).
        ItemStack implant = entity.getAttached(ModAttachments.IMPLANT);
        if (implant == null || !com.smi7i.sandevistan.SandevistanManager.isAnySandevistan(implant)) {
            clear(state, ImplantBackLayer.IMPLANT_ITEM);
            clear(state, ImplantBackLayer.IMPLANT_GLOW);
            state.setData(ImplantBackLayer.CYBERDECK_RAM_RATIO, -1.0F);
            return;
        }
        resolve(state, ImplantBackLayer.IMPLANT_ITEM, implant, entity);
        // Та же 3D-модель, но с маской свечения (sandevistan_glow или sandevistan_david_glow).
        ItemStack glow = implant.copyWithCount(1);
        glow.set(DataComponents.ITEM_MODEL,
                com.smi7i.sandevistan.SandevistanManager.isDavidSandevistan(implant) ? DAVID_GLOW_MODEL : GLOW_MODEL);
        resolve(state, ImplantBackLayer.IMPLANT_GLOW, glow, entity);
        state.setData(ImplantBackLayer.CYBERDECK_RAM_RATIO, -1.0F);
    }

    private static final Identifier GLOW_MODEL = Identifier.fromNamespaceAndPath("sandevistan", "sandevistan_glow");
    private static final Identifier DAVID_GLOW_MODEL = Identifier.fromNamespaceAndPath("sandevistan", "sandevistan_david_glow");

    private static void resolve(AvatarRenderState state, RenderStateDataKey<ItemStackRenderState> key, ItemStack stack, Avatar entity) {
        ItemStackRenderState item = state.getData(key);
        if (item == null) {
            item = new ItemStackRenderState();
            state.setData(key, item);
        }
        Minecraft.getInstance().getItemModelResolver().updateForLiving(item, stack, ItemDisplayContext.NONE, entity);
    }

    private static void clear(AvatarRenderState state, RenderStateDataKey<ItemStackRenderState> key) {
        ItemStackRenderState item = state.getData(key);
        if (item != null) item.clear();
    }
}
