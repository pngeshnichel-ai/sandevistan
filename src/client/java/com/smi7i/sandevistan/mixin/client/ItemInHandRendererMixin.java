package com.smi7i.sandevistan.mixin.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.GorillaArmsServer;
import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.MantisBladesServer;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.MonowireServer;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PlsServer;
import com.smi7i.sandevistan.PlsVariant;
import com.smi7i.sandevistan.client.GorillaArmsClient;
import com.smi7i.sandevistan.client.GorillaArmsRenderer;
import com.smi7i.sandevistan.client.MantisBladesClient;
import com.smi7i.sandevistan.client.MantisBladesRenderer;
import com.smi7i.sandevistan.client.MonowireClient;
import com.smi7i.sandevistan.client.MonowireRenderer;
import com.smi7i.sandevistan.client.PlsArmsRenderer;
import com.smi7i.sandevistan.client.PlsClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 1) В костюме-мехе рука «от первого лица» не рисуется.
 * 2) Клинки Богомола: обе пустые руки, 3-фазная активация с X-скрещиванием, Lunge и диагональные взмахи.
 * 3) Руки гориллы: обе пустые руки в тяжёлой боксёрской стойке с накладками/кастетами, сжатием при зарядке ПКМ,
 *    чередующимися хуками и сокрушительным Power Slam.
 */
@Mixin(ItemInHandRenderer.class)
public abstract class ItemInHandRendererMixin {
    @Shadow @Final private Minecraft minecraft;

    @Shadow
    protected abstract void renderPlayerArm(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                            float equipProgress, float swingProgress, HumanoidArm arm);

    @Unique
    private float sandevistan$partialTick = 1.0F;

    @Inject(method = "submitHandsWithItems", at = @At("HEAD"), cancellable = true)
    private void sandevistan$noHandInMech(float frameInterp, PoseStack poseStack, SubmitNodeCollector collector,
                                         LocalPlayer player, int lightCoords, CallbackInfo ci) {
        this.sandevistan$partialTick = frameInterp;
        MonowireRenderer.beginFirstPersonFrame();
        if (ModAttachments.hasMech(player)) ci.cancel();
    }

    @Inject(method = "submitHandsWithItems", at = @At("TAIL"))
    private void sandevistan$renderMonowireFilament(float frameInterp, PoseStack poseStack, SubmitNodeCollector collector,
                                                    LocalPlayer player, int lightCoords, CallbackInfo ci) {
        if (!MonowireClient.shouldRenderFirstPerson(player, frameInterp)) return;
        MonowireVariant variant = MonowireServer.getVariant(player);
        if (variant == null) return;
        float deploy = MonowireClient.getDeployProgress(player, frameInterp);
        float charge = MonowireClient.getChargeRatio(frameInterp);
        float heavyCharge = MonowireClient.getHeavyCharge(frameInterp);
        float whipAnim = MonowireClient.getWhipAnim(frameInterp);
        float heavyAnim = MonowireClient.getHeavyAnim(frameInterp);
        // Используем единичный PoseStack, т.к. координаты сопел захвачены уже в финальном пространстве камеры
        MonowireRenderer.renderFirstPersonFilament(new PoseStack(), collector, variant,
                deploy, charge, heavyCharge, whipAnim, MonowireClient.isWhipSwingRight(), heavyAnim);
    }

    /**
     * 1) Пока Клинки Богомола или Моноструна активированы, они полностью занимают ОБЕ руки (предметы скрываются).
     * 2) При Руках гориллы (и пустой руке) также рисуем пустую вторую руку.
     */
    @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    private void sandevistan$renderOffhandCyberArm(AbstractClientPlayer player, float partialTick, float pitch,
                                                   InteractionHand hand, float swingProgress, ItemStack itemStack,
                                                   float equipProgress, PoseStack poseStack,
                                                   SubmitNodeCollector collector, int light, CallbackInfo ci) {
        if (!(player instanceof LocalPlayer local)) return;

        // Активные Клинки Богомола или Моноструна: обе руки всегда свободны от предметов
        if (MantisBladesClient.shouldRenderFirstPerson(local, partialTick)
                || MonowireClient.shouldRenderFirstPerson(local, partialTick)) {
            HumanoidArm arm = hand == InteractionHand.MAIN_HAND
                    ? player.getMainArm()
                    : player.getMainArm().getOpposite();
            poseStack.pushPose();
            this.renderPlayerArm(poseStack, collector, light, 0.0F, 0.0F, arm);
            poseStack.popPose();
            ci.cancel();
            return;
        }

        // Открытая Система запуска снарядов (PLS [C]) или быстрый выстрел [X]: основная рука в боевой стойке пушки
        if (hand == InteractionHand.MAIN_HAND && PlsClient.shouldRenderFirstPerson(local, partialTick)) {
            poseStack.pushPose();
            this.renderPlayerArm(poseStack, collector, light, 0.0F, 0.0F, player.getMainArm());
            poseStack.popPose();
            ci.cancel();
            return;
        }

        if (hand != InteractionHand.OFF_HAND || !itemStack.isEmpty()) return;
        if (GorillaArmsClient.shouldRenderFirstPerson(local) && local.getMainHandItem().isEmpty()) {
            HumanoidArm offArm = player.getMainArm().getOpposite();
            poseStack.pushPose();
            this.renderPlayerArm(poseStack, collector, light, 0.0F, 0.0F, offArm);
            poseStack.popPose();
            ci.cancel();
        }
    }

    /** Подавляем стандартный ванильный тычок кулаком, заменяя его на взмахи Клинков / Моноструны / хуки Рук гориллы. */
    @ModifyVariable(method = "renderPlayerArm", at = @At("HEAD"), ordinal = 1, argsOnly = true)
    private float sandevistan$suppressVanillaPunch(float swingProgress, PoseStack poseStack,
                                                   SubmitNodeCollector collector, int light,
                                                   float equipProgress, float origSwing, HumanoidArm arm) {
        LocalPlayer player = this.minecraft.player;
        if (sandevistan$isHandEmptyForMantis(player, arm)
                || sandevistan$isHandEmptyForMonowire(player, arm)
                || sandevistan$isHandEmptyForGorilla(player, arm)
                || (player != null && arm == player.getMainArm() && PlsClient.shouldRenderFirstPerson(player, this.sandevistan$partialTick))) {
            return 0.0F;
        }
        return swingProgress;
    }

    /** Боевая стойка и анимации от 1-го лица для Клинков Богомола и Рук гориллы. */
    @Inject(method = "renderPlayerArm", at = @At("HEAD"))
    private void sandevistan$cyberArmStance(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                            float equipProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        LocalPlayer player = this.minecraft.player;
        boolean isRight = arm == HumanoidArm.RIGHT;
        float side = isRight ? 1.0F : -1.0F;

        if (sandevistan$isHandEmptyForMantis(player, arm)) {
            float deploy = MantisBladesClient.getDeployProgress(player, this.sandevistan$partialTick);
            float present = MantisBladesClient.getPresentWeight(this.sandevistan$partialTick);
            float cross = MantisBladesClient.getCrossWeight(this.sandevistan$partialTick);
            float charge = MantisBladesClient.getLungeCharge(this.sandevistan$partialTick);
            float slash = isRight
                    ? MantisBladesClient.getRightSlash(this.sandevistan$partialTick)
                    : MantisBladesClient.getLeftSlash(this.sandevistan$partialTick);

            float tx = side * (0.07F * deploy);
            float ty = -0.06F * deploy;
            float tz = -0.04F * deploy;
            float ry = side * (6.0F * deploy);
            float rx = -8.0F * deploy;
            float rz = side * (-4.0F * deploy);

            if (present > 0.001F) {
                tx += side * (-0.18F * present);
                ty += 0.09F * present;
                tz += -0.10F * present;
                ry += side * (36.0F * present);
                rx += 8.0F * present;
                rz += side * (28.0F * present);
            }

            if (cross > 0.001F) {
                tx += side * (-0.23F * cross);
                ty += 0.11F * cross;
                tz += -0.08F * cross + (isRight ? 0.025F : -0.025F) * cross;
                ry += side * (24.0F * cross);
                rx += 12.0F * cross;
                rz += side * (36.0F * cross);
            }

            // Зарядка Lunge (удержание ПКМ): разводим обе руки широко к краям экрана, освобождая прицел,
            // и направляем лезвия остриями строго вперёд на цель (как два копья) с вибрацией на полном заряде
            if (charge > 0.001F) {
                float jitter = charge > 0.85F
                        ? 0.007F * Mth.sin(System.currentTimeMillis() * 0.072F + (isRight ? 0.0F : 2.3F))
                        : 0.0F;
                tx += side * (0.28F * charge) + jitter;
                ty += 0.04F * charge + jitter * 0.7F;
                tz += 0.14F * charge;
                ry += side * (-8.0F * charge);
                rx += -4.0F * charge;
                rz += side * (-14.0F * charge);
            }

            if (slash > 0.001F) {
                float arc = Mth.sin(slash * Mth.PI);
                float sweep = Mth.sin(Mth.clamp((slash - 0.12F) / 0.72F, 0.0F, 1.0F) * Mth.PI);
                float windup = slash < 0.25F ? Mth.sin((slash / 0.25F) * Mth.PI) : 0.0F;

                tx += side * (0.14F * windup - 0.42F * sweep);
                ty += 0.22F * windup - 0.24F * sweep;
                tz += -0.26F * arc;
                ry += side * (-18.0F * windup + 44.0F * sweep);
                rx += 18.0F * windup - 38.0F * sweep;
                rz += side * (-22.0F * windup + 52.0F * sweep);
            }

            poseStack.translate(tx, ty, tz);
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            return;
        }

        if (sandevistan$isHandEmptyForMonowire(player, arm)) {
            float deploy = MonowireClient.getDeployProgress(player, this.sandevistan$partialTick);
            float heavyCharge = MonowireClient.getHeavyCharge(this.sandevistan$partialTick);
            float whip = MonowireClient.getWhipAnim(this.sandevistan$partialTick);
            boolean whipRight = MonowireClient.isWhipSwingRight();
            float heavy = MonowireClient.getHeavyAnim(this.sandevistan$partialTick);

            // Боевая стойка Моноструны: руки разведены по нижним краям, запястья обращены вперёд,
            // между ними натянута тонкая светящаяся нить (прицел в центре полностью свободен)
            float tx = side * (0.12F * deploy);
            float ty = -0.10F * deploy;
            float tz = -0.06F * deploy;
            float ry = side * (16.0F * deploy);
            float rx = -10.0F * deploy;
            float rz = side * (14.0F * deploy);

            // Зарядка кругового взмаха ПКМ: правая рука отводится широко назад-вправо, левая натягивает нить
            if (heavyCharge > 0.001F) {
                float jitter = heavyCharge > 0.80F
                        ? 0.006F * Mth.sin(System.currentTimeMillis() * 0.085F + (isRight ? 0.0F : 2.1F))
                        : 0.0F;
                if (isRight) {
                    tx += 0.24F * heavyCharge + jitter;
                    ty += 0.08F * heavyCharge;
                    tz += 0.14F * heavyCharge;
                    ry += -32.0F * heavyCharge;
                    rx += 12.0F * heavyCharge;
                    rz += -24.0F * heavyCharge;
                } else {
                    tx += -0.08F * heavyCharge + jitter;
                    ty += -0.04F * heavyCharge;
                    tz += -0.08F * heavyCharge;
                    ry += 14.0F * heavyCharge;
                }
            }

            // Обычный удар ЛКМ: правая рука резко хлещет вперёд и по дуге, растягивая светящуюся нить перед экраном
            if (whip > 0.001F) {
                float wind = whip < 0.22F ? Mth.sin((whip / 0.22F) * Mth.PI) : 0.0F;
                float snap = Mth.sin(Mth.clamp((whip - 0.12F) / 0.72F, 0.0F, 1.0F) * Mth.PI);
                float dir = whipRight ? 1.0F : -1.0F;
                if (isRight) {
                    tx += dir * (0.16F * wind - 0.56F * snap);
                    ty += 0.14F * wind - 0.08F * snap;
                    tz += 0.10F * wind - 0.42F * snap;
                    ry += dir * (-24.0F * wind + 58.0F * snap);
                    rx += 14.0F * wind - 26.0F * snap;
                    rz += dir * (-18.0F * wind + 46.0F * snap);
                } else {
                    tx += -0.06F * snap;
                    tz += 0.08F * snap;
                }
            }

            // Усиленный круговой взмах ПКМ: широкий горизонтальный вынос правой рукой через весь экран
            if (heavy > 0.001F) {
                float sweep = Mth.sin(heavy * Mth.PI);
                float swing = Mth.cos(heavy * Mth.PI);
                if (isRight) {
                    tx += -0.62F * sweep + 0.18F * swing;
                    ty += 0.06F * sweep;
                    tz += -0.46F * sweep;
                    ry += 72.0F * sweep;
                    rx += -14.0F * sweep;
                    rz += 58.0F * sweep;
                } else {
                    tx += -0.18F * sweep;
                    ty += -0.06F * sweep;
                    tz += 0.10F * sweep;
                    ry += -22.0F * sweep;
                }
            }

            poseStack.translate(tx, ty, tz);
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            return;
        }

        if (sandevistan$isHandEmptyForGorilla(player, arm)) {
            float charge = GorillaArmsClient.getChargeRatio(this.sandevistan$partialTick);
            boolean holding = GorillaArmsClient.isHoldingCharge();
            float clench = holding ? (0.35F + 0.65F * charge) : charge * 0.25F;
            float hook = isRight
                    ? GorillaArmsClient.getRightHook(this.sandevistan$partialTick)
                    : GorillaArmsClient.getLeftHook(this.sandevistan$partialTick);
            float slam = GorillaArmsClient.getSlamAnim(this.sandevistan$partialTick);

            // Естественная боксёрская стойка: обе руки в нижних боковых углах на комфортной высоте
            // (выше самого края, с хорошо видимыми кастетами и полностью открытым центром экрана)
            float tx = side * 0.21F;
            float ty = -0.09F;
            float tz = -0.04F;
            float ry = side * 18.0F;
            float rx = -2.0F;
            float rz = side * 12.0F;

            // Накачка гидравлики (ПКМ / 100% заряд): сжатие и лёгкий отвод кулаков + дрожь давления
            if (clench > 0.01F) {
                float rumble = (holding || charge >= 0.99F)
                        ? (0.004F + 0.006F * charge) * Mth.sin(System.currentTimeMillis() * 0.075F + (isRight ? 0.0F : 1.7F))
                        : 0.0F;
                tx += side * (0.05F * clench) + rumble;
                ty += 0.04F * clench + rumble;
                tz += 0.12F * clench;
                ry += side * (-6.0F * clench);
                rx += 10.0F * clench;
                rz += side * (-8.0F * clench);
            }

            // Чередующийся тяжёлый боксёрский хук (замах наружу -> мощный вынос по дуге в центр экрана)
            if (hook > 0.001F) {
                float wind = hook < 0.24F ? Mth.sin((hook / 0.24F) * Mth.PI) : 0.0F;
                float punch = Mth.sin(Mth.clamp((hook - 0.14F) / 0.68F, 0.0F, 1.0F) * Mth.PI);
                tx += side * (0.12F * wind - 0.46F * punch);
                ty += -0.03F * wind + 0.24F * punch;
                tz += 0.10F * wind - 0.40F * punch;
                ry += side * (-18.0F * wind + 36.0F * punch);
                rx += -8.0F * wind + 22.0F * punch;
                rz += side * (-14.0F * wind + 32.0F * punch);
            }

            // Сокрушительный удар обеими руками (Power Slam)
            if (slam > 0.001F) {
                float lift = slam < 0.28F ? Mth.sin((slam / 0.28F) * Mth.PI) : 0.0F;
                float smash = Mth.sin(Mth.clamp((slam - 0.20F) / 0.65F, 0.0F, 1.0F) * Mth.PI);
                tx += side * (-0.18F * smash);
                ty += 0.34F * lift - 0.18F * smash;
                tz += 0.06F * lift - 0.44F * smash;
                rx += 26.0F * lift - 40.0F * smash;
                ry += side * (16.0F * smash);
                rz += side * (18.0F * smash);
            }

            poseStack.translate(tx, ty, tz);
            poseStack.mulPose(Axis.YP.rotationDegrees(ry));
            poseStack.mulPose(Axis.XP.rotationDegrees(rx));
            poseStack.mulPose(Axis.ZP.rotationDegrees(rz));
            return;
        }

        // Боевая стойка, плавное раскрытие и отдача «Системы запуска снарядов» (PLS)
        if (player != null && arm == player.getMainArm() && PlsClient.shouldRenderFirstPerson(player, this.sandevistan$partialTick)) {
            float deploy = PlsClient.getDeployProgress(player, this.sandevistan$partialTick);
            float chg = PlsClient.getChargeProgress(this.sandevistan$partialTick);
            float rec = PlsClient.getRecoil(this.sandevistan$partialTick);
            float jitter = chg > 0.85F ? 0.008F * Mth.sin(System.currentTimeMillis() * 0.095F) : 0.0F;
            float aim = Mth.clamp(deploy * 0.65F + chg * 0.35F, 0.0F, 1.0F);
            poseStack.translate(
                    side * (-0.06F * deploy - 0.05F * chg) + jitter,
                    0.07F * deploy + 0.07F * chg + 0.06F * rec,
                    -0.12F * deploy - 0.08F * chg + 0.24F * rec);
            poseStack.mulPose(Axis.XP.rotationDegrees(-18.0F * aim + 28.0F * rec));
            poseStack.mulPose(Axis.YP.rotationDegrees(side * (16.0F * deploy + 4.0F * chg)));
            poseStack.mulPose(Axis.ZP.rotationDegrees(side * (-6.0F * deploy)));
        }
    }

    /** Прикрепляем 3D-модель Клинков Богомола или Рук гориллы поверх голой руки от 1-го лица. */
    @Inject(method = "renderPlayerArm", at = @At("TAIL"))
    private void sandevistan$renderCyberArmAttachment(PoseStack poseStack, SubmitNodeCollector collector, int light,
                                                      float equipProgress, float swingProgress, HumanoidArm arm, CallbackInfo ci) {
        LocalPlayer player = this.minecraft.player;
        if (sandevistan$isHandEmptyForMantis(player, arm)) {
            MantisVariant variant = MantisBladesServer.getVariant(player);
            if (variant == null) return;
            float deploy = MantisBladesClient.getDeployProgress(player, this.sandevistan$partialTick);
            float cross = MantisBladesClient.getCrossWeight(this.sandevistan$partialTick);
            float charge = MantisBladesClient.getLungeCharge(this.sandevistan$partialTick);
            float heat = MantisBladesClient.getHeatBoost(this.sandevistan$partialTick);
            MantisBladesRenderer.renderFirstPerson(poseStack, collector, light, player, variant,
                    arm == HumanoidArm.RIGHT, deploy, cross, charge, heat);
            return;
        }

        if (sandevistan$isHandEmptyForMonowire(player, arm)) {
            MonowireVariant variant = MonowireServer.getVariant(player);
            if (variant == null) return;
            float deploy = MonowireClient.getDeployProgress(player, this.sandevistan$partialTick);
            float charge = MonowireClient.getChargeRatio(this.sandevistan$partialTick);
            MonowireRenderer.renderFirstPerson(poseStack, collector, light, player, variant,
                    arm == HumanoidArm.RIGHT, deploy, charge);
            return;
        }

        if (sandevistan$isHandEmptyForGorilla(player, arm)) {
            GorillaVariant variant = GorillaArmsServer.getVariant(player);
            if (variant == null) return;
            float charge = GorillaArmsClient.getChargeRatio(this.sandevistan$partialTick);
            float pulse = GorillaArmsClient.getImpactPulse(this.sandevistan$partialTick);
            GorillaArmsRenderer.renderFirstPerson(poseStack, collector, light, player, variant,
                    arm == HumanoidArm.RIGHT, charge, pulse);
            return;
        }

        if (player != null && arm == player.getMainArm()
                && (PlsClient.shouldRenderFirstPerson(player, this.sandevistan$partialTick)
                || PlsClient.shouldRenderEmptyMainHand(player))) {
            PlsVariant pls = PlsServer.getVariant(player);
            if (pls != null) {
                PlsArmsRenderer.renderFirstPerson(poseStack, collector, light, player, pls,
                        arm == HumanoidArm.RIGHT,
                        PlsClient.getDeployProgress(player, this.sandevistan$partialTick),
                        PlsClient.getChargeProgress(this.sandevistan$partialTick),
                        PlsClient.getRecoil(this.sandevistan$partialTick));
            }
        }
    }

    @Unique
    private boolean sandevistan$isHandEmptyForMantis(LocalPlayer player, HumanoidArm arm) {
        return MantisBladesClient.shouldRenderFirstPerson(player, this.sandevistan$partialTick);
    }

    @Unique
    private boolean sandevistan$isHandEmptyForMonowire(LocalPlayer player, HumanoidArm arm) {
        return MonowireClient.shouldRenderFirstPerson(player, this.sandevistan$partialTick);
    }

    @Unique
    private boolean sandevistan$isHandEmptyForGorilla(LocalPlayer player, HumanoidArm arm) {
        if (!GorillaArmsClient.shouldRenderFirstPerson(player)) return false;
        InteractionHand hand = arm == player.getMainArm() ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        return player.getItemInHand(hand).isEmpty();
    }
}
