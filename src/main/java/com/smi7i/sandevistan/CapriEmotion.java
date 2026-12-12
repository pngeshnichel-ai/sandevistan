package com.smi7i.sandevistan;

import java.util.Locale;
import org.jetbrains.annotations.Nullable;

/**
 * Эмоции Капри, используемые для тегов нейросети ([SMIRK], [WINK], [EXCITED], [STEALTH], [SKEPTICAL], [SAD], [SHOCK], [GLITCH])
 * и выбора соответствующих спрайтов из CapriCore.
 */
public enum CapriEmotion {
    SMIRK(0, "SMIRK"),
    WINK(1, "WINK"),
    EXCITED(2, "EXCITED"),
    STEALTH(3, "STEALTH"),
    SHOCK(4, "SHOCK"),
    GLITCH(5, "GLITCH"),
    SKEPTICAL(6, "SKEPTICAL"),
    SAD(7, "SAD");

    public final int frameIndex;
    public final String tag;

    CapriEmotion(int frameIndex, String tag) {
        this.frameIndex = frameIndex;
        this.tag = tag;
    }

    public static CapriEmotion byOrdinal(int ord) {
        CapriEmotion[] all = values();
        return (ord >= 0 && ord < all.length) ? all[ord] : SMIRK;
    }

    /** Извлекает тег эмоции [...] из начала ответа нейросети. */
    @Nullable
    public static CapriEmotion parseLeadingTag(@Nullable String text) {
        if (text == null) return null;
        String t = text.trim();
        if (!t.startsWith("[")) return null;
        int end = t.indexOf(']');
        if (end <= 1 || end > 16) return null;
        String token = t.substring(1, end).trim().toUpperCase(Locale.ROOT);
        for (CapriEmotion e : values()) {
            if (e.tag.equals(token)) return e;
        }
        return null;
    }

    /** Убирает ведущий тег эмоции [...] из текста перед показом игроку. */
    public static String stripLeadingTag(String text) {
        if (text == null) return "";
        String t = text.trim();
        if (parseLeadingTag(t) != null) {
            int end = t.indexOf(']');
            return t.substring(end + 1).trim();
        }
        return t;
    }
}
