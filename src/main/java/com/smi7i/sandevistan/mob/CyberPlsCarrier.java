package com.smi7i.sandevistan.mob;

import com.smi7i.sandevistan.PlsVariant;

/**
 * Общий интерфейс для мобов-носителей 3D «Системы запуска снарядов» (PLS) в предплечье.
 * Используется клиентским слоем MobPlsArmLayer для анимации створки, выдвижения ствола, зарядки и отдачи.
 */
public interface CyberPlsCarrier {
    PlsVariant getPlsVariant();

    boolean isPlsDeployed();

    /** Прогресс зарядки выстрела (0.0 .. 1.0) для нарастающего свечения ствола и дула. */
    float getPlsChargeProgress();

    /** Прогресс отдачи сразу после выстрела (0.0 .. 1.0). */
    float getPlsRecoilProgress();
}
