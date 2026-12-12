package com.smi7i.sandevistan.mob;

/**
 * Семейство 3D киберимплантов рук для мобов Cyberpunk 2077.
 */
public enum MobArmImplant {
    PLS,       // Система запуска снарядов / Ручная пушка Мейна
    MANTIS,    // Клинки Богомола (обе руки)
    GORILLA,   // Руки Гориллы (обе руки)
    MONOWIRE;  // Моноструна + светящаяся нить (обе руки)

    public static MobArmImplant byOrdinal(int ord) {
        MobArmImplant[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : PLS;
    }

    /** Тип 3D-импланта на спине моба. */
    public enum BackImplant {
        NONE,
        SANDEVISTAN,
        SANDEVISTAN_DAVID
    }
}
