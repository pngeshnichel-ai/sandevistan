package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriCue;
import net.minecraft.world.entity.LivingEntity;

/**
 * Тонкий фасад совместимости поверх единого менеджера {@link CapriDialogueManager}.
 */
public final class CapriClient {
    private CapriClient() {}

    public static void init() {
        CapriDialogueManager.init();
    }

    public static void reset() {
        CapriDialogueManager.reset();
    }

    public static void onScannerOpened() {
        CapriDialogueManager.onScannerOpened();
    }

    public static void onWoundedTargetMarked(LivingEntity target) {
        CapriDialogueManager.onWoundedTargetMarked(target);
    }

    public static void trigger(CapriCue cue, boolean spawnHolo, boolean hasWorldPos, double wx, double wy, double wz) {
        CapriDialogueManager.playVoicedCue(cue, spawnHolo, hasWorldPos, wx, wy, wz);
    }
}
