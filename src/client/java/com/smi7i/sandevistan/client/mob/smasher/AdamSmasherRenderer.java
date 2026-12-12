package com.smi7i.sandevistan.client.mob.smasher;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.smi7i.sandevistan.mob.AdamSmasherEntity;
import com.smi7i.sandevistan.mob.SmasherAnimClip;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * Кастомный рендерер Адама Смэшера, напрямую рисующий полигональные меши, 4 текстуры
 * и все 9 анимаций из {@code smash1.bbmodel} (Фаза 1) и {@code destroyed.bbmodel} (Фаза 2),
 * плюс красные голографические силуэты при Контр-Сандевистане.
 */
public class AdamSmasherRenderer extends EntityRenderer<AdamSmasherEntity, AdamSmasherRenderState> {
    private static final int FULL_BRIGHT = 15728880;
    private static final int TRAIL_LIFE_TICKS = 13;

    private record StoredSnap(
            double x, double y, double z,
            float bodyRot, float headRelYaw, float headPitch,
            SmasherAnimClip clip, float animTimeSec, boolean phase2,
            long tick
    ) {}

    private record DrawCall(Matrix4f posMat, Matrix3f normMat, BbmodelData.MeshBatch batch) {}

    private static final Map<Integer, Deque<StoredSnap>> TRAILS = new HashMap<>();
    private static final Map<Integer, Long> LAST_SNAP_TICK = new HashMap<>();

    public static void clearTrails() {
        TRAILS.clear();
        LAST_SNAP_TICK.clear();
    }

    public AdamSmasherRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.shadowRadius = 1.05F;
    }

    @Override
    public AdamSmasherRenderState createRenderState() {
        return new AdamSmasherRenderState();
    }

    @Override
    public void extractRenderState(AdamSmasherEntity entity, AdamSmasherRenderState state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        state.bodyRot = Mth.rotLerp(partialTicks, entity.yBodyRotO, entity.yBodyRot);
        float headYaw = Mth.rotLerp(partialTicks, entity.yHeadRotO, entity.yHeadRot);
        state.headRelYaw = Mth.clamp(Mth.wrapDegrees(headYaw - state.bodyRot), -45.0F, 45.0F);
        state.headPitch = Mth.clamp(Mth.lerp(partialTicks, entity.xRotO, entity.getXRot()), -30.0F, 30.0F);

        state.clip = entity.getAnimClip();
        state.animTimeSec = (entity.getAnimTicks() + partialTicks) / 20.0F;
        state.phase2 = entity.isPhase2Model();
        state.counterSandevistan = entity.isCounterSandevistanActive();
        state.hurtFlash = entity.hurtTime > 0 || entity.deathTime > 0;
        state.deathTime = entity.deathTime > 0 ? (entity.deathTime + partialTicks) : 0.0F;

        // Трекинг красных голографических силуэтов Контр-Сандевистана
        state.trailGhosts.clear();
        long now = entity.level().getGameTime();
        int id = entity.getId();
        Deque<StoredSnap> queue = TRAILS.computeIfAbsent(id, k -> new ArrayDeque<>());
        while (!queue.isEmpty() && now - queue.peekFirst().tick > TRAIL_LIFE_TICKS) {
            queue.pollFirst();
        }
        if (state.counterSandevistan && entity.isAlive()) {
            long last = LAST_SNAP_TICK.getOrDefault(id, -100L);
            boolean movedFar = queue.isEmpty()
                    || Math.abs(entity.getX() - queue.peekLast().x) + Math.abs(entity.getZ() - queue.peekLast().z) > 0.45;
            if (now - last >= 2 || movedFar) {
                LAST_SNAP_TICK.put(id, now);
                queue.addLast(new StoredSnap(
                        entity.getX(), entity.getY(), entity.getZ(),
                        state.bodyRot, state.headRelYaw, state.headPitch,
                        state.clip, state.animTimeSec, state.phase2, now
                ));
                while (queue.size() > 7) queue.pollFirst();
            }
        }
        if (queue.isEmpty()) {
            TRAILS.remove(id);
            LAST_SNAP_TICK.remove(id);
        } else {
            for (StoredSnap snap : queue) {
                float age = (now - snap.tick) + partialTicks;
                float alpha = Mth.clamp(1.0F - age / (float) TRAIL_LIFE_TICKS, 0.0F, 1.0F) * 0.68F;
                if (alpha <= 0.04F) continue;
                state.trailGhosts.add(new AdamSmasherRenderState.TrailGhost(
                        snap.x - state.x,
                        snap.y - state.y,
                        snap.z - state.z,
                        snap.bodyRot,
                        snap.headRelYaw,
                        snap.headPitch,
                        snap.clip,
                        snap.animTimeSec,
                        snap.phase2,
                        alpha
                ));
            }
        }
    }

    @Override
    public void submit(AdamSmasherRenderState state, PoseStack poseStack,
                       SubmitNodeCollector collector, CameraRenderState camera) {
        BbmodelData model = state.phase2 ? BbmodelLoader.getDestroyedModel() : BbmodelLoader.getIntactModel();
        if (model == null) {
            model = BbmodelLoader.getIntactModel();
        }
        if (model == null) {
            super.submit(state, poseStack, collector, camera);
            return;
        }

        // 1) Основной корпус Смэшера (все 4 текстурных слоя)
        int overlay = OverlayTexture.pack(OverlayTexture.u(0.0F), OverlayTexture.v(state.hurtFlash));
        poseStack.pushPose();
        // Поворот сущности: в Blockbench лицо смотрит на -Z, при 180 - bodyRot оно совпадает с направлением сущности
        poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - state.bodyRot));
        if (state.deathTime > 0.0F) {
            float fall = Mth.clamp(state.deathTime / 20.0F, 0.0F, 1.0F);
            poseStack.mulPose(Axis.ZP.rotationDegrees(fall * fall * 90.0F));
        }

        List<List<DrawCall>> perTex = collectDrawCalls(
                model, state.clip, state.animTimeSec, state.phase2,
                state.headRelYaw, state.headPitch, false);

        for (int t = 0; t < model.textures.length; t++) {
            List<DrawCall> calls = perTex.get(t);
            if (calls.isEmpty()) continue;
            BbmodelData.TextureEntry tex = model.textures[t];
            RenderType rt = renderTypeFor(tex);
            int light = (tex.renderKind() == BbmodelData.RenderKind.EMISSIVE) ? FULL_BRIGHT : state.lightCoords;
            int r = 255, g = 255, b = 255, a = 255;
            if (state.counterSandevistan && tex.renderKind() == BbmodelData.RenderKind.CUTOUT) {
                // Лёгкий алый отблеск перегрузки Контр-Сандевистана
                g = 232;
                b = 232;
            }
            final int fr = r, fg = g, fb = b, fa = a, fl = light, fo = overlay;
            collector.submitCustomGeometry(poseStack, rt, (rootPose, buf) ->
                    emitCalls(rootPose, buf, calls, fr, fg, fb, fa, fo, fl));
        }
        poseStack.popPose();

        // 2) Красные голографические силуэты Контр-Сандевистана
        if (!state.trailGhosts.isEmpty() && model.textures.length > 0) {
            RenderType ghostRt = RenderTypes.entityTranslucentEmissive(model.textures[0].textureId());
            for (AdamSmasherRenderState.TrailGhost ghost : state.trailGhosts) {
                BbmodelData gModel = ghost.phase2() ? BbmodelLoader.getDestroyedModel() : BbmodelLoader.getIntactModel();
                if (gModel == null) gModel = model;

                List<List<DrawCall>> ghostPerTex = collectDrawCalls(
                        gModel, ghost.clip(), ghost.animTimeSec(), ghost.phase2(),
                        ghost.headRelYaw(), ghost.headPitch(), true);
                List<DrawCall> mainCalls = ghostPerTex.isEmpty() ? List.of() : ghostPerTex.get(0);
                if (mainCalls.isEmpty()) continue;

                int alpha = Math.max(14, Math.min(255, Math.round(ghost.alpha() * 255.0F)));
                poseStack.pushPose();
                poseStack.translate(ghost.relX(), ghost.relY(), ghost.relZ());
                poseStack.mulPose(Axis.YP.rotationDegrees(180.0F - ghost.bodyRot()));
                collector.order(2).submitCustomGeometry(poseStack, ghostRt, (rootPose, buf) ->
                        emitCalls(rootPose, buf, mainCalls, 255, 22, 42, alpha, OverlayTexture.NO_OVERLAY, FULL_BRIGHT));
                poseStack.popPose();
            }
        }

        super.submit(state, poseStack, collector, camera);
    }

    private static RenderType renderTypeFor(BbmodelData.TextureEntry tex) {
        return switch (tex.renderKind()) {
            case EMISSIVE -> RenderTypes.entityTranslucentEmissive(tex.textureId());
            case TRANSLUCENT -> RenderTypes.entityTranslucent(tex.textureId());
            case CUTOUT -> RenderTypes.entityCutout(tex.textureId());
        };
    }

    private static List<List<DrawCall>> collectDrawCalls(BbmodelData model, SmasherAnimClip clip,
                                                         float rawTimeSec, boolean phase2,
                                                         float headRelYaw, float headPitch,
                                                         boolean mainChassisOnly) {
        int texCount = Math.max(1, model.textures.length);
        List<List<DrawCall>> perTex = new ArrayList<>(texCount);
        for (int i = 0; i < texCount; i++) {
            perTex.add(new ArrayList<>(32));
        }

        BbmodelData.AnimData anim = model.animation(clip.clipName);
        float sampleTime = 0.0F;
        if (anim != null && anim.length > 0.0F) {
            if (anim.loop) {
                sampleTime = rawTimeSec % anim.length;
                if (sampleTime < 0.0F) sampleTime += anim.length;
            } else {
                sampleTime = Mth.clamp(rawTimeSec, 0.0F, anim.length);
            }
        }

        PoseStack localStack = new PoseStack();
        float[] tmpPos = new float[3];
        float[] tmpRot = new float[3];
        float[] tmpScale = new float[3];

        for (BbmodelData.BoneNode root : model.roots) {
            traverseBone(root, anim, sampleTime, clip, phase2, headRelYaw, headPitch,
                    mainChassisOnly, localStack, perTex, tmpPos, tmpRot, tmpScale);
        }
        return perTex;
    }

    private static void traverseBone(BbmodelData.BoneNode bone,
                                     @Nullable BbmodelData.AnimData anim,
                                     float timeSec,
                                     SmasherAnimClip clip,
                                     boolean phase2,
                                     float headRelYaw,
                                     float headPitch,
                                     boolean mainChassisOnly,
                                     PoseStack stack,
                                     List<List<DrawCall>> perTex,
                                     float[] tmpPos,
                                     float[] tmpRot,
                                     float[] tmpScale) {
        if (!bone.defaultVisible) return;

        // Скрытие/показ групп эффектов и состояний брони
        if (bone.isGroundImpactFx && (mainChassisOnly || !clip.isGroundSlam())) {
            return;
        }
        if (bone.isShoulderFx && (mainChassisOnly || clip != SmasherAnimClip.SHOULDER_FIRE)) {
            return;
        }
        if (clip != SmasherAnimClip.BREAKDOWN) {
            if (bone.isBreakFlying) return;
            if (!phase2 && bone.isBrokenState) return;
            if (phase2 && bone.isIntactState) return;
        }

        // Семплируем анимационные каналы кости
        float ax = 0.0F, ay = 0.0F, az = 0.0F;
        float arx = 0.0F, ary = 0.0F, arz = 0.0F;
        float sx = 1.0F, sy = 1.0F, sz = 1.0F;
        if (anim != null) {
            BbmodelData.BoneTimeline tl = anim.timelineFor(bone);
            if (tl != null) {
                BbmodelData.BoneTimeline.sample(tl.pos, timeSec, tmpPos, 0.0F, 0.0F, 0.0F);
                ax = tmpPos[0] / 16.0F;
                ay = tmpPos[1] / 16.0F;
                az = tmpPos[2] / 16.0F;

                BbmodelData.BoneTimeline.sample(tl.rot, timeSec, tmpRot, 0.0F, 0.0F, 0.0F);
                arx = tmpRot[0];
                ary = tmpRot[1];
                arz = tmpRot[2];

                BbmodelData.BoneTimeline.sample(tl.scale, timeSec, tmpScale, 1.0F, 1.0F, 1.0F);
                sx = tmpScale[0];
                sy = tmpScale[1];
                sz = tmpScale[2];
            }
        }

        // Если масштаб схлопнут в 0 ключевым кадром (например скрытые части в breakdown / эффекты) — пропускаем подветку!
        if (Math.abs(sx) < 1.0E-4F && Math.abs(sy) < 1.0E-4F && Math.abs(sz) < 1.0E-4F) {
            return;
        }

        float rx = bone.rx + arx;
        float ry = bone.ry + ary;
        float rz = bone.rz + arz;

        // Плавный поворот головы за целью вне кинематографических клипов
        if (bone.isHeadBone && clip != SmasherAnimClip.BREAKDOWN) {
            ry += -headRelYaw * 0.65F;
            rx += -headPitch * 0.45F;
        }

        stack.pushPose();
        boolean hasTransform = Math.abs(ax) > 1.0E-5F || Math.abs(ay) > 1.0E-5F || Math.abs(az) > 1.0E-5F
                || Math.abs(rx) > 1.0E-4F || Math.abs(ry) > 1.0E-4F || Math.abs(rz) > 1.0E-4F
                || Math.abs(sx - 1.0F) > 1.0E-4F || Math.abs(sy - 1.0F) > 1.0E-4F || Math.abs(sz - 1.0F) > 1.0E-4F;

        if (hasTransform) {
            stack.translate(bone.ox + ax, bone.oy + ay, bone.oz + az);
            if (Math.abs(rz) > 1.0E-4F) stack.mulPose(Axis.ZP.rotationDegrees(rz));
            if (Math.abs(ry) > 1.0E-4F) stack.mulPose(Axis.YP.rotationDegrees(ry));
            if (Math.abs(rx) > 1.0E-4F) stack.mulPose(Axis.XP.rotationDegrees(rx));
            if (Math.abs(sx - 1.0F) > 1.0E-4F || Math.abs(sy - 1.0F) > 1.0E-4F || Math.abs(sz - 1.0F) > 1.0E-4F) {
                stack.scale(sx, sy, sz);
            }
            stack.translate(-bone.ox, -bone.oy, -bone.oz);
        }

        if (bone.batches.length > 0) {
            PoseStack.Pose pose = stack.last();
            Matrix4f mat4 = new Matrix4f(pose.pose());
            Matrix3f mat3 = new Matrix3f(pose.normal());
            for (BbmodelData.MeshBatch batch : bone.batches) {
                if (mainChassisOnly && batch.textureIndex != 0) continue;
                int tIdx = (batch.textureIndex >= 0 && batch.textureIndex < perTex.size()) ? batch.textureIndex : 0;
                perTex.get(tIdx).add(new DrawCall(mat4, mat3, batch));
            }
        }

        for (BbmodelData.BoneNode child : bone.children) {
            traverseBone(child, anim, timeSec, clip, phase2, headRelYaw, headPitch,
                    mainChassisOnly, stack, perTex, tmpPos, tmpRot, tmpScale);
        }
        stack.popPose();
    }

    private static void emitCalls(PoseStack.Pose rootPose, VertexConsumer buf,
                                  List<DrawCall> calls,
                                  int r, int g, int b, int a, int overlay, int light) {
        Matrix4f root4 = rootPose.pose();
        Matrix3f root3 = rootPose.normal();
        Matrix4f m4 = new Matrix4f();
        Matrix3f m3 = new Matrix3f();

        for (DrawCall call : calls) {
            root4.mul(call.posMat, m4);
            root3.mul(call.normMat, m3);
            BbmodelData.MeshBatch batch = call.batch;
            float[] pos = batch.pos;
            float[] uv = batch.uv;
            float[] norm = batch.norm;
            int qCount = batch.quadCount;

            for (int q = 0; q < qCount; q++) {
                int nBase = q * 3;
                float nx = norm[nBase];
                float ny = norm[nBase + 1];
                float nz = norm[nBase + 2];
                float tnx = m3.m00() * nx + m3.m10() * ny + m3.m20() * nz;
                float tny = m3.m01() * nx + m3.m11() * ny + m3.m21() * nz;
                float tnz = m3.m02() * nx + m3.m12() * ny + m3.m22() * nz;
                float nLen = (float) Math.sqrt(tnx * tnx + tny * tny + tnz * tnz);
                if (nLen > 1.0E-5F) {
                    tnx /= nLen;
                    tny /= nLen;
                    tnz /= nLen;
                } else {
                    tnx = 0.0F;
                    tny = 1.0F;
                    tnz = 0.0F;
                }

                int pBase = q * 12;
                int uBase = q * 8;
                for (int v = 0; v < 4; v++) {
                    int pi = pBase + v * 3;
                    int ui = uBase + v * 2;
                    buf.addVertex(m4, pos[pi], pos[pi + 1], pos[pi + 2])
                            .setColor(r, g, b, a)
                            .setUv(uv[ui], uv[ui + 1])
                            .setOverlay(overlay)
                            .setLight(light)
                            .setNormal(tnx, tny, tnz);
                }
            }
        }
    }
}
