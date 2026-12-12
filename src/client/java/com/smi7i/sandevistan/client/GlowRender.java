package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;

/**
 * Светящиеся эффекты мода (кольца, молнии, свечение, волны) — сложение света.
 * Без шейдеров — ванильный тип «молния» (просто цвет). С шейдерпаком Iris тип «молния» рисуется шейдером как
 * настоящая молния — БЕЛЫМ (Photon и др.), поэтому тогда берём тип «светящиеся глаза» (eyes) с белой текстурой:
 * он тоже складывается со светом, но цвет вершины сохраняется.
 * Вершины всегда пишутся полностью (цвет, текстура, наложение, свет, нормаль) — лишнее игра для «молнии» пропускает.
 */
public final class GlowRender {
    private static final int FULL_BRIGHT = 15728880;
    private static Identifier whiteId;
    private static RenderType eyes;
    private static RenderType solid;
    /** С шейдерпаком рисовать свечение через «глаза» (цвет сохраняется) вместо «молнии» (белая у Photon). */
    public static final boolean USE_EYES_WITH_SHADERS = false;

    private GlowRender() {}

    public static RenderType type() {
        // Пользователь: «верни как было» — всегда «молния» (в ванилле красивее; с шейдерпаком Photon она белая).
        // Чтобы снова включить цветной режим для шейдеров: USE_EYES_WITH_SHADERS = true.
        return USE_EYES_WITH_SHADERS && IrisCompat.shadersActive() ? eyesType() : RenderTypes.lightning();
    }

    /** Всегда использует RenderTypes.eyes с белой текстурой и FULL_BRIGHT — сохраняет точный RGB-цвет вершины. */
    public static RenderType eyes() {
        return eyesType();
    }

    /** Непрозрачный затенённый материал с белой текстурой для 3D-геометрии снарядов и деталей. */
    public static RenderType solid() {
        if (solid == null) {
            solid = RenderTypes.entitySolid(whiteTexture());
        }
        return solid;
    }

    private static Identifier whiteTexture() {
        if (whiteId == null) {
            whiteId = Identifier.fromNamespaceAndPath("sandevistan", "dynamic/glow_white");
            NativeImage img = new NativeImage(4, 4, false);
            for (int x = 0; x < 4; x++) for (int y = 0; y < 4; y++) img.setPixel(x, y, 0xFFFFFFFF);
            Minecraft.getInstance().getTextureManager().register(whiteId, new DynamicTexture(() -> "sandevistan glow white", img));
        }
        return whiteId;
    }

    private static RenderType eyesType() {
        if (eyes == null) {
            eyes = RenderTypes.eyes(whiteTexture());
        }
        return eyes;
    }

    public static void vertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z, int argb) {
        b.addVertex(pose, x, y, z).setColor(argb).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(FULL_BRIGHT).setNormal(pose, 0.0F, 1.0F, 0.0F);
    }

    public static void litVertex(VertexConsumer b, PoseStack.Pose pose, float x, float y, float z,
                                 int argb, int light, float nx, float ny, float nz) {
        b.addVertex(pose, x, y, z).setColor(argb).setUv(0.5F, 0.5F).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, nx, ny, nz);
    }
}
