package com.smi7i.sandevistan;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

/**
 * Адресный пакет Сервер -> Клиент (отправляется СТРОГО носителю cyberdeck_capri):
 * - Если isVoiced == true: запускает одну из 8 ключевых .ogg реплик (cueOrdinal) и опционально 3D-голограмму;
 * - Если isVoiced == false: показывает текстовую реакцию по ключу textKey с выбранной эмоцией emotionOrdinal
 *   и лёгким цифровым сигналом входящего сообщения (без боевых .ogg-реплик).
 */
public record CapriVoicePayload(
        boolean isVoiced,
        int cueOrdinal,
        int emotionOrdinal,
        String textKey,
        boolean spawnHolo,
        boolean hasWorldPos,
        double wx,
        double wy,
        double wz
) implements CustomPacketPayload {
    public static final Type<CapriVoicePayload> TYPE =
            new Type<>(Identifier.fromNamespaceAndPath("sandevistan", "capri_voice"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CapriVoicePayload> CODEC =
            StreamCodec.of(
                    (buf, p) -> {
                        buf.writeBoolean(p.isVoiced);
                        buf.writeVarInt(p.cueOrdinal);
                        buf.writeVarInt(p.emotionOrdinal);
                        buf.writeUtf(p.textKey, 128);
                        buf.writeBoolean(p.spawnHolo);
                        buf.writeBoolean(p.hasWorldPos);
                        if (p.hasWorldPos) {
                            buf.writeDouble(p.wx);
                            buf.writeDouble(p.wy);
                            buf.writeDouble(p.wz);
                        }
                    },
                    buf -> {
                        boolean voiced = buf.readBoolean();
                        int cue = buf.readVarInt();
                        int emo = buf.readVarInt();
                        String key = buf.readUtf(128);
                        boolean holo = buf.readBoolean();
                        boolean hasPos = buf.readBoolean();
                        double x = hasPos ? buf.readDouble() : 0.0;
                        double y = hasPos ? buf.readDouble() : 0.0;
                        double z = hasPos ? buf.readDouble() : 0.0;
                        return new CapriVoicePayload(voiced, cue, emo, key, holo, hasPos, x, y, z);
                    }
            );

    public static CapriVoicePayload peripheral(CapriCue cue, boolean spawnHolo) {
        return new CapriVoicePayload(true, cue.ordinal(), cue.emotion.ordinal(), "", spawnHolo, false, 0.0, 0.0, 0.0);
    }

    public static CapriVoicePayload atWorldPos(CapriCue cue, double x, double y, double z) {
        return new CapriVoicePayload(true, cue.ordinal(), cue.emotion.ordinal(), "", true, true, x, y, z);
    }

    public static CapriVoicePayload textReaction(String translationKey, CapriEmotion emotion, boolean spawnHolo) {
        return new CapriVoicePayload(false, -1, emotion.ordinal(), translationKey, spawnHolo, false, 0.0, 0.0, 0.0);
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
