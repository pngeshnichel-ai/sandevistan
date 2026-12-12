package com.smi7i.sandevistan.client.mob.smasher;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.smi7i.sandevistan.Sandevistan;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.Resource;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Прямой загрузчик файлов Blockbench 5.0 {@code .bbmodel} (Generic Model с полигональными мешами):
 * - Читает {@code smash1.bbmodel} и {@code destroyed.bbmodel} прямо из ресурсов мода;
 * - Декодирует все 4 встроенные base64 PNG-текстуры через {@link NativeImage} + {@link DynamicTexture};
 * - Собирает иерархию костей ({@code groups[]} + {@code outliner[]}), запекает меши в квады с нормалями
 *   и строит таблицы ключевых кадров всех 9 анимаций.
 */
public final class BbmodelLoader {
    private static final Identifier SMASH1_LOC = Sandevistan.id("models/entity/smasher/smash1.bbmodel");
    private static final Identifier DESTROYED_LOC = Sandevistan.id("models/entity/smasher/destroyed.bbmodel");

    @Nullable
    private static BbmodelData smash1Model;
    @Nullable
    private static BbmodelData destroyedModel;
    private static boolean triedSmash1 = false;
    private static boolean triedDestroyed = false;

    private BbmodelLoader() {}

    @Nullable
    public static BbmodelData getIntactModel() {
        if (!triedSmash1) {
            triedSmash1 = true;
            smash1Model = load("smash1", SMASH1_LOC);
        }
        return smash1Model;
    }

    @Nullable
    public static BbmodelData getDestroyedModel() {
        if (!triedDestroyed) {
            triedDestroyed = true;
            destroyedModel = load("destroyed", DESTROYED_LOC);
        }
        return destroyedModel;
    }

    public static void clearCache() {
        smash1Model = null;
        destroyedModel = null;
        triedSmash1 = false;
        triedDestroyed = false;
    }

    @Nullable
    private static BbmodelData load(String modelKey, Identifier location) {
        Minecraft mc = Minecraft.getInstance();
        try {
            Optional<Resource> resOpt = mc.getResourceManager().getResource(location);
            if (resOpt.isEmpty()) {
                Sandevistan.LOGGER.error("Adam Smasher bbmodel not found: {}", location);
                return null;
            }
            JsonObject root;
            try (var in = resOpt.get().open();
                 var reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
                root = JsonParser.parseReader(reader).getAsJsonObject();
            }

            float resW = 128.0F;
            float resH = 64.0F;
            if (root.has("resolution") && root.get("resolution").isJsonObject()) {
                JsonObject res = root.getAsJsonObject("resolution");
                resW = getFloat(res, "width", 128.0F);
                resH = getFloat(res, "height", 64.0F);
            }

            // 1) Загружаем и регистрируем все встроенные текстуры (smasher_materials, impact_dust_stone, smasher_battle_damage, smasher_shoulder_burst)
            BbmodelData.TextureEntry[] textures = loadTextures(mc, modelKey, root.getAsJsonArray("textures"), resW, resH);

            // 2) Индексируем элементы-меши по UUID и сразу запекаем их геометрию по текстурам
            Map<String, List<BbmodelData.MeshBatch>> meshMap = new HashMap<>();
            JsonArray elements = root.getAsJsonArray("elements");
            if (elements != null) {
                for (JsonElement je : elements) {
                    if (!je.isJsonObject()) continue;
                    JsonObject el = je.getAsJsonObject();
                    String uuid = getString(el, "uuid", "");
                    String type = getString(el, "type", "cube");
                    if ("mesh".equals(type)) {
                        List<BbmodelData.MeshBatch> batches = bakeMesh(el, textures);
                        if (!batches.isEmpty()) {
                            meshMap.put(uuid, batches);
                        }
                    }
                }
            }

            // 3) Индексируем метаданные групп из массива "groups" (формат Blockbench 5.0)
            Map<String, JsonObject> groupMeta = new HashMap<>();
            JsonArray groupsArr = root.getAsJsonArray("groups");
            if (groupsArr != null) {
                for (JsonElement ge : groupsArr) {
                    if (!ge.isJsonObject()) continue;
                    JsonObject g = ge.getAsJsonObject();
                    String uuid = getString(g, "uuid", "");
                    if (!uuid.isEmpty()) {
                        groupMeta.put(uuid, g);
                    }
                }
            }

            // 4) Собираем дерево костей из outliner
            List<BbmodelData.BoneNode> rootBones = new ArrayList<>();
            List<BbmodelData.MeshBatch> looseRootBatches = new ArrayList<>();
            JsonArray outliner = root.getAsJsonArray("outliner");
            if (outliner != null) {
                for (JsonElement oe : outliner) {
                    if (oe.isJsonObject()) {
                        rootBones.add(buildBone(oe.getAsJsonObject(), groupMeta, meshMap));
                    } else if (oe.isJsonPrimitive()) {
                        List<BbmodelData.MeshBatch> mb = meshMap.get(oe.getAsString());
                        if (mb != null) looseRootBatches.addAll(mb);
                    }
                }
            }
            if (!looseRootBatches.isEmpty()) {
                rootBones.add(new BbmodelData.BoneNode(
                        "__loose__", "__loose__", 0, 0, 0, 0, 0, 0, true,
                        mergeBatchesByTexture(looseRootBatches), new BbmodelData.BoneNode[0]));
            }

            // 5) Парсим все анимации
            Map<String, BbmodelData.AnimData> animations = parseAnimations(root.getAsJsonArray("animations"));

            Sandevistan.LOGGER.info("Loaded Smasher bbmodel '{}': {} textures, {} root bones, {} animations",
                    modelKey, textures.length, rootBones.size(), animations.size());
            return new BbmodelData(modelKey, textures, rootBones.toArray(new BbmodelData.BoneNode[0]), animations);
        } catch (Exception e) {
            Sandevistan.LOGGER.error("Failed to load Adam Smasher bbmodel '{}'", location, e);
            return null;
        }
    }

    private static BbmodelData.TextureEntry[] loadTextures(Minecraft mc, String modelKey,
                                                           @Nullable JsonArray arr, float defW, float defH) {
        if (arr == null || arr.isEmpty()) return new BbmodelData.TextureEntry[0];
        BbmodelData.TextureEntry[] result = new BbmodelData.TextureEntry[arr.size()];
        for (int i = 0; i < arr.size(); i++) {
            JsonObject t = arr.get(i).getAsJsonObject();
            String name = getString(t, "name", "tex_" + i);
            float uvW = getFloat(t, "uv_width", getFloat(t, "width", defW));
            float uvH = getFloat(t, "uv_height", getFloat(t, "height", defH));
            if (uvW <= 0.0F) uvW = defW;
            if (uvH <= 0.0F) uvH = defH;

            String lowName = name.toLowerCase(Locale.ROOT);
            BbmodelData.RenderKind kind = BbmodelData.RenderKind.CUTOUT;
            if (lowName.contains("burst") || lowName.contains("flare") || lowName.contains("glow")) {
                kind = BbmodelData.RenderKind.EMISSIVE;
            } else if (lowName.contains("dust") || lowName.contains("smoke") || lowName.contains("impact")) {
                kind = BbmodelData.RenderKind.TRANSLUCENT;
            }

            String safeName = lowName.replaceAll("[^a-z0-9._-]", "_");
            Identifier texId = Sandevistan.id("dynamic/smasher/" + modelKey + "/" + i + "_" + safeName);

            String source = getString(t, "source", "");
            int comma = source.indexOf(',');
            if (comma >= 0) {
                try {
                    byte[] pngBytes = Base64.getDecoder().decode(source.substring(comma + 1).trim());
                    NativeImage img = NativeImage.read(pngBytes);
                    final int texIndex = i;
                    DynamicTexture dyn = new DynamicTexture(() -> "smasher_" + modelKey + "_" + texIndex, img);
                    mc.getTextureManager().register(texId, dyn);
                } catch (Exception ex) {
                    Sandevistan.LOGGER.error("Failed to decode embedded texture {} in {}", name, modelKey, ex);
                }
            }
            result[i] = new BbmodelData.TextureEntry(i, name, texId, uvW, uvH, kind);
        }
        return result;
    }

    private static BbmodelData.BoneNode buildBone(JsonObject outlinerObj,
                                                  Map<String, JsonObject> groupMeta,
                                                  Map<String, List<BbmodelData.MeshBatch>> meshMap) {
        String uuid = getString(outlinerObj, "uuid", "");
        JsonObject meta = groupMeta.getOrDefault(uuid, outlinerObj);

        String name = getString(meta, "name", getString(outlinerObj, "name", uuid));
        float[] orig = readVec3(meta, "origin", 0, 0, 0);
        float[] rot = readVec3(meta, "rotation", 0, 0, 0);
        boolean visible = !meta.has("visibility") || meta.get("visibility").getAsBoolean();

        List<BbmodelData.MeshBatch> batches = new ArrayList<>();
        List<BbmodelData.BoneNode> children = new ArrayList<>();

        JsonArray chArr = outlinerObj.getAsJsonArray("children");
        if (chArr != null) {
            for (JsonElement ce : chArr) {
                if (ce.isJsonObject()) {
                    children.add(buildBone(ce.getAsJsonObject(), groupMeta, meshMap));
                } else if (ce.isJsonPrimitive()) {
                    List<BbmodelData.MeshBatch> mb = meshMap.get(ce.getAsString());
                    if (mb != null) batches.addAll(mb);
                }
            }
        }

        return new BbmodelData.BoneNode(
                uuid, name,
                orig[0] / 16.0F, orig[1] / 16.0F, orig[2] / 16.0F,
                rot[0], rot[1], rot[2],
                visible,
                mergeBatchesByTexture(batches),
                children.toArray(new BbmodelData.BoneNode[0])
        );
    }

    private static List<BbmodelData.MeshBatch> bakeMesh(JsonObject meshObj, BbmodelData.TextureEntry[] textures) {
        if (meshObj.has("visibility") && !meshObj.get("visibility").getAsBoolean()) {
            return List.of();
        }
        JsonObject vertsObj = meshObj.getAsJsonObject("vertices");
        JsonObject facesObj = meshObj.getAsJsonObject("faces");
        if (vertsObj == null || facesObj == null) return List.of();

        float[] orig = readVec3(meshObj, "origin", 0, 0, 0);
        float[] rot = readVec3(meshObj, "rotation", 0, 0, 0);
        boolean hasRot = Math.abs(rot[0]) > 1.0E-4F || Math.abs(rot[1]) > 1.0E-4F || Math.abs(rot[2]) > 1.0E-4F;
        Quaternionf q = null;
        if (hasRot) {
            q = new Quaternionf()
                    .rotateZ((float) Math.toRadians(rot[2]))
                    .rotateY((float) Math.toRadians(rot[1]))
                    .rotateX((float) Math.toRadians(rot[0]));
        }

        // Вычисляем глобальные координаты вершин меша (в блоках, /16)
        Map<String, Vector3f> worldVerts = new HashMap<>(vertsObj.size() * 2);
        for (var ve : vertsObj.entrySet()) {
            JsonArray arr = ve.getValue().getAsJsonArray();
            Vector3f v = new Vector3f(arr.get(0).getAsFloat(), arr.get(1).getAsFloat(), arr.get(2).getAsFloat());
            if (q != null) q.transform(v);
            v.add(orig[0], orig[1], orig[2]).mul(1.0F / 16.0F);
            worldVerts.put(ve.getKey(), v);
        }

        // Группируем квады по индексу текстуры
        Map<Integer, List<float[]>> posByTex = new LinkedHashMap<>();
        Map<Integer, List<float[]>> uvByTex = new LinkedHashMap<>();
        Map<Integer, List<float[]>> normByTex = new LinkedHashMap<>();

        for (var fe : facesObj.entrySet()) {
            JsonObject f = fe.getValue().getAsJsonObject();
            JsonArray fv = f.getAsJsonArray("vertices");
            if (fv == null || fv.size() < 3) continue;

            int texIdx = 0;
            if (f.has("texture") && !f.get("texture").isJsonNull()) {
                JsonElement te = f.get("texture");
                if (te.isJsonPrimitive() && te.getAsJsonPrimitive().isNumber()) {
                    texIdx = te.getAsInt();
                } else if (te.isJsonPrimitive()) {
                    try {
                        texIdx = Integer.parseInt(te.getAsString());
                    } catch (NumberFormatException ignored) {
                        texIdx = 0;
                    }
                }
            }
            if (texIdx < 0 || texIdx >= textures.length) texIdx = 0;
            float invU = textures.length > 0 ? (1.0F / textures[texIdx].uvWidth()) : (1.0F / 128.0F);
            float invV = textures.length > 0 ? (1.0F / textures[texIdx].uvHeight()) : (1.0F / 64.0F);

            JsonObject uvObj = f.has("uv") && f.get("uv").isJsonObject() ? f.getAsJsonObject("uv") : null;
            int n = fv.size();
            Vector3f[] pts = new Vector3f[n];
            float[] uArr = new float[n];
            float[] vArr = new float[n];
            boolean ok = true;
            for (int i = 0; i < n; i++) {
                String vid = fv.get(i).getAsString();
                Vector3f pt = worldVerts.get(vid);
                if (pt == null) {
                    ok = false;
                    break;
                }
                pts[i] = pt;
                if (uvObj != null && uvObj.has(vid)) {
                    JsonArray uvPair = uvObj.getAsJsonArray(vid);
                    uArr[i] = uvPair.get(0).getAsFloat() * invU;
                    vArr[i] = uvPair.get(1).getAsFloat() * invV;
                }
            }
            if (!ok) continue;

            // Для 4-угольников гарантируем циклический (не перекрученный "бантиком") порядок обхода
            if (n == 4) {
                fixQuadWinding(pts, uArr, vArr);
            }

            // Нормаль грани
            Vector3f e1 = new Vector3f(pts[1]).sub(pts[0]);
            Vector3f e2 = new Vector3f(pts[2]).sub(pts[0]);
            Vector3f norm = e1.cross(e2);
            if (norm.lengthSquared() < 1.0E-10F) {
                norm.set(0.0F, 1.0F, 0.0F);
            } else {
                norm.normalize();
            }

            List<float[]> pList = posByTex.computeIfAbsent(texIdx, k -> new ArrayList<>());
            List<float[]> uList = uvByTex.computeIfAbsent(texIdx, k -> new ArrayList<>());
            List<float[]> nList = normByTex.computeIfAbsent(texIdx, k -> new ArrayList<>());

            if (n == 3) {
                addQuad(pList, uList, nList, pts[0], pts[1], pts[2], pts[2],
                        uArr[0], vArr[0], uArr[1], vArr[1], uArr[2], vArr[2], uArr[2], vArr[2], norm);
            } else if (n == 4) {
                addQuad(pList, uList, nList, pts[0], pts[1], pts[2], pts[3],
                        uArr[0], vArr[0], uArr[1], vArr[1], uArr[2], vArr[2], uArr[3], vArr[3], norm);
            } else {
                // Веерная триангуляция на случай n > 4
                for (int i = 1; i + 1 < n; i++) {
                    addQuad(pList, uList, nList, pts[0], pts[i], pts[i + 1], pts[i + 1],
                            uArr[0], vArr[0], uArr[i], vArr[i], uArr[i + 1], vArr[i + 1], uArr[i + 1], vArr[i + 1], norm);
                }
            }
        }

        List<BbmodelData.MeshBatch> out = new ArrayList<>(posByTex.size());
        for (int texIdx : posByTex.keySet()) {
            List<float[]> pList = posByTex.get(texIdx);
            List<float[]> uList = uvByTex.get(texIdx);
            List<float[]> nList = normByTex.get(texIdx);
            int qCount = pList.size();
            float[] pos = new float[qCount * 12];
            float[] uv = new float[qCount * 8];
            float[] norm = new float[qCount * 3];
            for (int i = 0; i < qCount; i++) {
                System.arraycopy(pList.get(i), 0, pos, i * 12, 12);
                System.arraycopy(uList.get(i), 0, uv, i * 8, 8);
                System.arraycopy(nList.get(i), 0, norm, i * 3, 3);
            }
            out.add(new BbmodelData.MeshBatch(texIdx, qCount, pos, uv, norm));
        }
        return out;
    }

    /**
     * В Blockbench Generic Mesh вершины 4-угольника иногда лежат в порядке "песочных часов" (bowtie).
     * Если диагонали не выпуклы — переставляем вершины циклически в плоскости грани с сохранением ориентации.
     */
    private static void fixQuadWinding(Vector3f[] pts, float[] u, float[] v) {
        Vector3f n012 = new Vector3f(pts[1]).sub(pts[0]).cross(new Vector3f(pts[2]).sub(pts[0]));
        Vector3f n023 = new Vector3f(pts[2]).sub(pts[0]).cross(new Vector3f(pts[3]).sub(pts[0]));
        if (n012.dot(n023) >= 0.0F) {
            return; // уже выпуклый циклический квад
        }
        // Вычисляем центр и ортонормированный базис плоскости грани
        Vector3f center = new Vector3f(pts[0]).add(pts[1]).add(pts[2]).add(pts[3]).mul(0.25F);
        Vector3f refAxis = new Vector3f(pts[0]).sub(center);
        if (refAxis.lengthSquared() < 1.0E-8F) return;
        refAxis.normalize();

        Vector3f planeN = n012.lengthSquared() > 1.0E-8F ? new Vector3f(n012).normalize()
                : new Vector3f(pts[2]).sub(pts[0]).cross(new Vector3f(pts[3]).sub(pts[0]));
        if (planeN.lengthSquared() < 1.0E-8F) return;
        planeN.normalize();
        Vector3f bitangent = new Vector3f(planeN).cross(refAxis).normalize();

        Integer[] order = {0, 1, 2, 3};
        double[] angles = new double[4];
        for (int i = 0; i < 4; i++) {
            Vector3f d = new Vector3f(pts[i]).sub(center);
            angles[i] = Math.atan2(d.dot(bitangent), d.dot(refAxis));
        }
        Arrays.sort(order, Comparator.comparingDouble(i -> angles[i]));

        Vector3f[] nPts = new Vector3f[4];
        float[] nU = new float[4];
        float[] nV = new float[4];
        for (int i = 0; i < 4; i++) {
            nPts[i] = pts[order[i]];
            nU[i] = u[order[i]];
            nV[i] = v[order[i]];
        }
        System.arraycopy(nPts, 0, pts, 0, 4);
        System.arraycopy(nU, 0, u, 0, 4);
        System.arraycopy(nV, 0, v, 0, 4);
    }

    private static void addQuad(List<float[]> pList, List<float[]> uList, List<float[]> nList,
                                Vector3f p0, Vector3f p1, Vector3f p2, Vector3f p3,
                                float u0, float v0, float u1, float v1, float u2, float v2, float u3, float v3,
                                Vector3f n) {
        pList.add(new float[]{
                p0.x, p0.y, p0.z,
                p1.x, p1.y, p1.z,
                p2.x, p2.y, p2.z,
                p3.x, p3.y, p3.z
        });
        uList.add(new float[]{u0, v0, u1, v1, u2, v2, u3, v3});
        nList.add(new float[]{n.x, n.y, n.z});
    }

    private static BbmodelData.MeshBatch[] mergeBatchesByTexture(List<BbmodelData.MeshBatch> batches) {
        if (batches.isEmpty()) return new BbmodelData.MeshBatch[0];
        Map<Integer, List<BbmodelData.MeshBatch>> grouped = new LinkedHashMap<>();
        for (BbmodelData.MeshBatch b : batches) {
            grouped.computeIfAbsent(b.textureIndex, k -> new ArrayList<>()).add(b);
        }
        BbmodelData.MeshBatch[] merged = new BbmodelData.MeshBatch[grouped.size()];
        int idx = 0;
        for (var entry : grouped.entrySet()) {
            int tex = entry.getKey();
            List<BbmodelData.MeshBatch> list = entry.getValue();
            if (list.size() == 1) {
                merged[idx++] = list.get(0);
                continue;
            }
            int totalQ = 0;
            for (BbmodelData.MeshBatch b : list) totalQ += b.quadCount;
            float[] pos = new float[totalQ * 12];
            float[] uv = new float[totalQ * 8];
            float[] norm = new float[totalQ * 3];
            int qOff = 0;
            for (BbmodelData.MeshBatch b : list) {
                System.arraycopy(b.pos, 0, pos, qOff * 12, b.pos.length);
                System.arraycopy(b.uv, 0, uv, qOff * 8, b.uv.length);
                System.arraycopy(b.norm, 0, norm, qOff * 3, b.norm.length);
                qOff += b.quadCount;
            }
            merged[idx++] = new BbmodelData.MeshBatch(tex, totalQ, pos, uv, norm);
        }
        return merged;
    }

    private static Map<String, BbmodelData.AnimData> parseAnimations(@Nullable JsonArray animsArr) {
        Map<String, BbmodelData.AnimData> map = new LinkedHashMap<>();
        if (animsArr == null) return map;
        for (JsonElement ae : animsArr) {
            if (!ae.isJsonObject()) continue;
            JsonObject a = ae.getAsJsonObject();
            String name = getString(a, "name", "");
            if (name.isEmpty()) continue;
            float length = getFloat(a, "length", 1.0F);
            String loopStr = getString(a, "loop", "once").toLowerCase(Locale.ROOT);
            boolean loop = "loop".equals(loopStr);
            boolean hold = "hold".equals(loopStr);

            Map<String, BbmodelData.BoneTimeline> byUuid = new HashMap<>();
            Map<String, BbmodelData.BoneTimeline> byName = new HashMap<>();

            JsonObject animators = a.has("animators") && a.get("animators").isJsonObject()
                    ? a.getAsJsonObject("animators") : null;
            if (animators != null) {
                for (var ent : animators.entrySet()) {
                    if (!ent.getValue().isJsonObject()) continue;
                    String uuid = ent.getKey();
                    JsonObject ao = ent.getValue().getAsJsonObject();
                    String boneName = getString(ao, "name", "");
                    JsonArray kfs = ao.has("keyframes") && ao.get("keyframes").isJsonArray()
                            ? ao.getAsJsonArray("keyframes") : null;
                    if (kfs == null || kfs.isEmpty()) continue;

                    List<BbmodelData.Keyframe> pos = new ArrayList<>();
                    List<BbmodelData.Keyframe> rot = new ArrayList<>();
                    List<BbmodelData.Keyframe> scl = new ArrayList<>();

                    for (JsonElement ke : kfs) {
                        if (!ke.isJsonObject()) continue;
                        JsonObject kf = ke.getAsJsonObject();
                        String ch = getString(kf, "channel", "");
                        float time = getFloat(kf, "time", 0.0F);
                        String interpStr = getString(kf, "interpolation", "linear").toLowerCase(Locale.ROOT);
                        BbmodelData.Interp interp = switch (interpStr) {
                            case "catmullrom" -> BbmodelData.Interp.CATMULLROM;
                            case "step" -> BbmodelData.Interp.STEP;
                            default -> BbmodelData.Interp.LINEAR;
                        };
                        JsonArray dps = kf.has("data_points") && kf.get("data_points").isJsonArray()
                                ? kf.getAsJsonArray("data_points") : null;
                        if (dps == null || dps.isEmpty() || !dps.get(0).isJsonObject()) continue;
                        JsonObject dp = dps.get(0).getAsJsonObject();

                        float def = "scale".equals(ch) ? 1.0F : 0.0F;
                        float x = parseAnimFloat(dp.get("x"), def);
                        float y = parseAnimFloat(dp.get("y"), def);
                        float z = parseAnimFloat(dp.get("z"), def);

                        BbmodelData.Keyframe key = new BbmodelData.Keyframe(time, x, y, z, interp);
                        switch (ch) {
                            case "position" -> pos.add(key);
                            case "rotation" -> rot.add(key);
                            case "scale" -> scl.add(key);
                            default -> {}
                        }
                    }

                    Comparator<BbmodelData.Keyframe> byTime = Comparator.comparingDouble(BbmodelData.Keyframe::time);
                    pos.sort(byTime);
                    rot.sort(byTime);
                    scl.sort(byTime);

                    BbmodelData.BoneTimeline tl = new BbmodelData.BoneTimeline(
                            pos.toArray(new BbmodelData.Keyframe[0]),
                            rot.toArray(new BbmodelData.Keyframe[0]),
                            scl.toArray(new BbmodelData.Keyframe[0])
                    );
                    byUuid.put(uuid, tl);
                    if (!boneName.isEmpty()) byName.put(boneName, tl);
                }
            }
            map.put(name, new BbmodelData.AnimData(name, length, loop, hold, byUuid, byName));
        }
        return map;
    }

    private static float parseAnimFloat(@Nullable JsonElement el, float def) {
        if (el == null || el.isJsonNull()) return def;
        try {
            if (el.isJsonPrimitive()) {
                if (el.getAsJsonPrimitive().isNumber()) return el.getAsFloat();
                String s = el.getAsString().trim();
                if (s.isEmpty()) return def;
                return Float.parseFloat(s);
            }
        } catch (Exception ignored) {
        }
        return def;
    }

    private static float[] readVec3(JsonObject obj, String key, float dx, float dy, float dz) {
        if (obj.has(key) && obj.get(key).isJsonArray()) {
            JsonArray a = obj.getAsJsonArray(key);
            if (a.size() >= 3) {
                return new float[]{a.get(0).getAsFloat(), a.get(1).getAsFloat(), a.get(2).getAsFloat()};
            }
        }
        return new float[]{dx, dy, dz};
    }

    private static String getString(JsonObject o, String key, String def) {
        if (o.has(key) && !o.get(key).isJsonNull()) {
            try {
                return o.get(key).getAsString();
            } catch (Exception ignored) {
            }
        }
        return def;
    }

    private static float getFloat(JsonObject o, String key, float def) {
        if (o.has(key) && !o.get(key).isJsonNull()) {
            try {
                return o.get(key).getAsFloat();
            } catch (Exception ignored) {
            }
        }
        return def;
    }
}
