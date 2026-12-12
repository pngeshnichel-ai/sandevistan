package com.smi7i.sandevistan.mob;

/**
 * Все 9 клипов анимаций Адама Смэшера из {@code smash1.bbmodel} / {@code destroyed.bbmodel}.
 * Используется и на сервере (синхронизация состояния и таймингов атак), и на клиенте (рендер .bbmodel).
 */
public enum SmasherAnimClip {
    IDLE("animation.smasher.idle", 1.85F, true, false),
    WALK("animation.smasher.walk", 1.75F, true, false),
    RUN("animation.smasher.run", 0.80F, true, false),
    PUNCH("animation.smasher.punch", 1.25F, false, false),
    SHOULDER_FIRE("animation.smasher.shoulder_fire", 1.80F, false, false),
    GROUND_SLAM_PRESS("animation.smasher.ground_slam_press", 1.30F, false, false),
    GROUND_SLAM_STEP_RAM("animation.smasher.ground_slam_step_ram", 0.80F, false, false),
    GROUND_SLAM_KNEE_DROP("animation.smasher.ground_slam_knee_drop", 1.60F, false, false),
    BREAKDOWN("animation.smasher.breakdown", 2.20F, false, true);

    public final String clipName;
    public final float lengthSeconds;
    public final int lengthTicks;
    public final boolean loop;
    public final boolean holdLastFrame;

    SmasherAnimClip(String clipName, float lengthSeconds, boolean loop, boolean holdLastFrame) {
        this.clipName = clipName;
        this.lengthSeconds = lengthSeconds;
        this.lengthTicks = Math.max(1, Math.round(lengthSeconds * 20.0F));
        this.loop = loop;
        this.holdLastFrame = holdLastFrame;
    }

    public boolean isGroundSlam() {
        return this == GROUND_SLAM_PRESS || this == GROUND_SLAM_STEP_RAM || this == GROUND_SLAM_KNEE_DROP;
    }

    public boolean isActionAttack() {
        return this == PUNCH || this == SHOULDER_FIRE || isGroundSlam();
    }

    public static SmasherAnimClip byOrdinal(int ord) {
        SmasherAnimClip[] vals = values();
        return (ord >= 0 && ord < vals.length) ? vals[ord] : IDLE;
    }
}
