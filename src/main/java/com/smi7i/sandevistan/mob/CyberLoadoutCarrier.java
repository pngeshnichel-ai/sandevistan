package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.GorillaVariant;
import com.smi7i.sandevistan.MantisVariant;
import com.smi7i.sandevistan.MonowireVariant;
import com.smi7i.sandevistan.PlsVariant;

/**
 * Единый интерфейс носителя 3D-киберимплантов рук и спины для всех боевых мобов.
 * Используется универсальным клиентским слоем MobCyberwareLayer.
 */
public interface CyberLoadoutCarrier {
    MobArmImplant getArmImplant();

    /** Индекс стихии/варианта: 0=PHYSICAL, 1=THERMAL, 2=ELECTRIC, 3=MAINE. */
    int getArmElement();

    boolean isArmDeployed();

    /** Прогресс зарядки способности (0.0 .. 1.0): заряд PLS, Lunge Клинков, Power Slam Гориллы, Моноструны. */
    float getArmChargeProgress();

    /** Импульс отдачи / удара (0.0 .. 1.0). */
    float getArmActionPulse();

    default MobArmImplant.BackImplant getBackImplant() {
        return MobArmImplant.BackImplant.NONE;
    }

    default boolean isBackImplantActive() {
        return false;
    }

    default PlsVariant getPlsVariant() {
        return PlsVariant.byOrdinal(getArmElement());
    }

    default MantisVariant getMantisVariant() {
        int e = getArmElement();
        if (e == 1) return MantisVariant.THERMAL;
        if (e == 2) return MantisVariant.ELECTRIC;
        return MantisVariant.PHYSICAL;
    }

    default GorillaVariant getGorillaVariant() {
        return GorillaVariant.byOrdinal(Math.min(2, Math.max(0, getArmElement())));
    }

    default MonowireVariant getMonowireVariant() {
        return MonowireVariant.byOrdinal(Math.min(2, Math.max(0, getArmElement())));
    }
}
