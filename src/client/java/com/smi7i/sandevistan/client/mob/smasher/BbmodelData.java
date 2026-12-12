package com.smi7i.sandevistan.client.mob.smasher;

import java.util.Map;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;

/**
 * Распарсенная модель Blockbench 5.0 Generic Model (.bbmodel) с полигональными мешами,
 * 4 текстурами и ключевыми кадрами анимаций (linear / catmullrom / step).
 */
public final class BbmodelData {
    public enum RenderKind {
        CUTOUT,
        TRANSLUCENT,
        EMISSIVE
    }

    public enum Interp {
        LINEAR,
        CATMULLROM,
        STEP
    }

    public record TextureEntry(
            int index,
            String name,
            Identifier textureId,
            float uvWidth,
            float uvHeight,
            RenderKind renderKind
    ) {}

    /** Запечённый пакет квадов одного меша для одной текстуры (треугольники дублируют 3-ю вершину). */
    public static final class MeshBatch {
        public final int textureIndex;
        public final int quadCount;
        /** [quad * 12 + v * 3 + (0=x,1=y,2=z)] в блоках (уже разделено на 16). */
        public final float[] pos;
        /** [quad * 8 + v * 2 + (0=u,1=v)] нормализованные [0..1]. */
        public final float[] uv;
        /** [quad * 3 + (0=nx,1=ny,2=nz)] единичная нормаль грани. */
        public final float[] norm;

        public MeshBatch(int textureIndex, int quadCount, float[] pos, float[] uv, float[] norm) {
            this.textureIndex = textureIndex;
            this.quadCount = quadCount;
            this.pos = pos;
            this.uv = uv;
            this.norm = norm;
        }
    }

    public static final class BoneNode {
        public final String uuid;
        public final String name;
        public final float ox, oy, oz; // пивот в блоках (origin / 16)
        public final float rx, ry, rz; // базовый поворот в градусах
        public final boolean defaultVisible;
        public final MeshBatch[] batches;
        public final BoneNode[] children;

        // Предвычисленные флаги для быстрого скрытия/показа эффектов и состояний брони
        public final boolean isGroundImpactFx;
        public final boolean isShoulderFx;
        public final boolean isIntactState;
        public final boolean isBrokenState;
        public final boolean isBreakFlying;
        public final boolean isHeadBone;

        public BoneNode(String uuid, String name, float ox, float oy, float oz,
                        float rx, float ry, float rz, boolean defaultVisible,
                        MeshBatch[] batches, BoneNode[] children) {
            this.uuid = uuid;
            this.name = name;
            this.ox = ox;
            this.oy = oy;
            this.oz = oz;
            this.rx = rx;
            this.ry = ry;
            this.rz = rz;
            this.defaultVisible = defaultVisible;
            this.batches = batches;
            this.children = children;

            String low = name.toLowerCase(java.util.Locale.ROOT);
            this.isGroundImpactFx = low.equals("ground_impact_fx");
            this.isShoulderFx = low.startsWith("fx_shoulder_");
            this.isIntactState = low.startsWith("state_intact_");
            this.isBrokenState = low.startsWith("state_broken_");
            this.isBreakFlying = low.startsWith("break_flying_");
            this.isHeadBone = low.equals("head");
        }
    }

    public record Keyframe(float time, float x, float y, float z, Interp interp) {}

    public static final class BoneTimeline {
        public final Keyframe[] pos;
        public final Keyframe[] rot;
        public final Keyframe[] scale;

        public BoneTimeline(Keyframe[] pos, Keyframe[] rot, Keyframe[] scale) {
            this.pos = pos;
            this.rot = rot;
            this.scale = scale;
        }

        public static void sample(Keyframe[] keys, float time, float[] out, float defX, float defY, float defZ) {
            if (keys == null || keys.length == 0) {
                out[0] = defX;
                out[1] = defY;
                out[2] = defZ;
                return;
            }
            if (keys.length == 1 || time <= keys[0].time) {
                out[0] = keys[0].x;
                out[1] = keys[0].y;
                out[2] = keys[0].z;
                return;
            }
            int last = keys.length - 1;
            if (time >= keys[last].time) {
                out[0] = keys[last].x;
                out[1] = keys[last].y;
                out[2] = keys[last].z;
                return;
            }

            // Бинарный поиск правого кадра
            int lo = 0;
            int hi = last;
            while (lo + 1 < hi) {
                int mid = (lo + hi) >>> 1;
                if (keys[mid].time <= time) {
                    lo = mid;
                } else {
                    hi = mid;
                }
            }
            Keyframe k1 = keys[lo];
            Keyframe k2 = keys[hi];
            float dt = k2.time - k1.time;
            if (dt <= 1.0E-6F || k1.interp == Interp.STEP) {
                out[0] = k1.x;
                out[1] = k1.y;
                out[2] = k1.z;
                return;
            }
            float t = (time - k1.time) / dt;
            if (k1.interp == Interp.CATMULLROM || k2.interp == Interp.CATMULLROM) {
                Keyframe k0 = keys[Math.max(0, lo - 1)];
                Keyframe k3 = keys[Math.min(last, hi + 1)];
                out[0] = catmullRom(k0.x, k1.x, k2.x, k3.x, t);
                out[1] = catmullRom(k0.y, k1.y, k2.y, k3.y, t);
                out[2] = catmullRom(k0.z, k1.z, k2.z, k3.z, t);
            } else {
                out[0] = k1.x + (k2.x - k1.x) * t;
                out[1] = k1.y + (k2.y - k1.y) * t;
                out[2] = k1.z + (k2.z - k1.z) * t;
            }
        }

        private static float catmullRom(float p0, float p1, float p2, float p3, float t) {
            float t2 = t * t;
            float t3 = t2 * t;
            return 0.5F * ((2.0F * p1)
                    + (-p0 + p2) * t
                    + (2.0F * p0 - 5.0F * p1 + 4.0F * p2 - p3) * t2
                    + (-p0 + 3.0F * p1 - 3.0F * p2 + p3) * t3);
        }
    }

    public static final class AnimData {
        public final String name;
        public final float length;
        public final boolean loop;
        public final boolean hold;
        public final Map<String, BoneTimeline> byUuid;
        public final Map<String, BoneTimeline> byName;

        public AnimData(String name, float length, boolean loop, boolean hold,
                        Map<String, BoneTimeline> byUuid, Map<String, BoneTimeline> byName) {
            this.name = name;
            this.length = length;
            this.loop = loop;
            this.hold = hold;
            this.byUuid = byUuid;
            this.byName = byName;
        }

        @Nullable
        public BoneTimeline timelineFor(BoneNode bone) {
            BoneTimeline tl = byUuid.get(bone.uuid);
            return tl != null ? tl : byName.get(bone.name);
        }
    }

    public final String modelKey;
    public final TextureEntry[] textures;
    public final BoneNode[] roots;
    public final Map<String, AnimData> animations;

    public BbmodelData(String modelKey, TextureEntry[] textures, BoneNode[] roots, Map<String, AnimData> animations) {
        this.modelKey = modelKey;
        this.textures = textures;
        this.roots = roots;
        this.animations = animations;
    }

    @Nullable
    public AnimData animation(String clipName) {
        return animations.get(clipName);
    }
}
