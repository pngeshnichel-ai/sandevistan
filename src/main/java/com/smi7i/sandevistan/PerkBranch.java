package com.smi7i.sandevistan;

/**
 * 5 характеристик (веток) древа прокачки персонажа в стиле Cyberpunk 2077 2.0:
 * Сила (Body), Реакция (Reflexes), Техника (Technical Ability), Интеллект (Intelligence), Хладнокровие (Cool).
 */
public enum PerkBranch {
    BODY("body", 0xFF4C3B),
    REFLEX("reflex", 0x2CE8F5),
    TECH("tech", 0xF5C838),
    INTELLIGENCE("intelligence", 0xB858FF),
    COOL("cool", 0x28F2A0);

    public final String id;
    public final int accentRgb;

    PerkBranch(String id, int accentRgb) {
        this.id = id;
        this.accentRgb = accentRgb;
    }

    public String translationKey() {
        return "perk.branch.sandevistan." + id;
    }

    public PerkBranch next() {
        PerkBranch[] all = values();
        return all[(ordinal() + 1) % all.length];
    }

    public PerkBranch prev() {
        PerkBranch[] all = values();
        return all[(ordinal() - 1 + all.length) % all.length];
    }

    /** Тиры древа (снизу вверх: НОВИЧОК -> ПРОФИ -> ФЕНОМЕН -> ЛЕГЕНДА). */
    public enum Tier {
        ROOKIE(0, "rookie"),
        PRO(1, "pro"),
        PHENOM(2, "phenom"),
        LEGEND(3, "legend");

        public final int index;
        public final String id;

        Tier(int index, String id) {
            this.index = index;
            this.id = id;
        }

        public String translationKey() {
            return "perk.tier.sandevistan." + id;
        }
    }
}
