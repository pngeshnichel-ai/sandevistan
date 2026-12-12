package com.smi7i.sandevistan.client;

import net.minecraft.resources.Identifier;

/**
 * Централизованный реестр всех готовых PNG-спрайтов Капри из CapriCore (1254x1254),
 * расположенных непосредственно в assets/sandevistan/textures/gui/.
 */
public final class CapriSprites {
    public static final int TEX_W = 1254;
    public static final int TEX_H = 1254;

    // === 7-кадровая интро-анимация при установке чипа / входе в мир ===
    public static final Identifier INTRO_01_SIGNAL   = gui("01-signal.png");
    public static final Identifier INTRO_02_GAZE     = gui("02-gaze.png");
    public static final Identifier INTRO_03_ARRIVAL  = gui("03-arrival.png");
    public static final Identifier INTRO_04_LANDING  = gui("04-landing.png");
    public static final Identifier INTRO_05_GREETING = gui("05-greeting.png");
    public static final Identifier INTRO_06_WINK     = gui("06-wink.png");
    public static final Identifier INTRO_07_READY    = gui("07-ready.png");

    public static final Identifier[] INTRO_FRAMES = {
            INTRO_01_SIGNAL,
            INTRO_02_GAZE,
            INTRO_03_ARRIVAL,
            INTRO_04_LANDING,
            INTRO_05_GREETING,
            INTRO_06_WINK,
            INTRO_07_READY
    };

    // === Покой, привязка к краю и моргание ===
    public static final Identifier NEUTRAL           = gui("capri-neutral.png");
    public static final Identifier IDLE_SMIRK        = gui("capri-idle-smirk.png");
    public static final Identifier DOCK_RIGHT        = gui("capri-dock-right.png");
    public static final Identifier DOCK_LEFT         = gui("capri-dock-left.png");
    public static final Identifier WINK_HALF         = gui("capri-idle-wink_half.png");
    public static final Identifier WINK_CLOSED       = gui("capri-idle-wink_closed.png");

    // === Кадры липсинка (анимация речи) ===
    public static final Identifier MOUTH_SMALL       = gui("capri-idle-mouth_small.png");
    public static final Identifier MOUTH_ROUND       = gui("capri-idle-mouth_round.png");
    public static final Identifier MOUTH_WIDE        = gui("capri-idle-mouth_wide.png");

    public static final Identifier[] LIPSYNC_FRAMES = {
            IDLE_SMIRK,
            MOUTH_SMALL,
            MOUTH_ROUND,
            MOUTH_WIDE
    };

    // === Размышление / ожидание ИИ ===
    public static final Identifier THINKING          = gui("capri-idle-thinking.png");
    public static final Identifier LOOK_UP           = gui("capri-idle-look_up.png");
    public static final Identifier LOOK_RIGHT        = gui("capri-idle-look_right.png");

    // === Бой, удивление, скепсис, грусть/испуг ===
    public static final Identifier SURPRISED         = gui("capri-idle-surprised.png");
    public static final Identifier SURPRISED_CLOSED  = gui("capri-idle-surprised_closed.png");
    public static final Identifier CROUCH            = gui("capri-crouch.png");
    public static final Identifier SKEPTICAL         = gui("capri-idle-skeptical.png");
    public static final Identifier SAD               = gui("capri-idle-sad.png");

    // === Потолок (киберпсихоз / скрытность), сидение и сон (ночь / AFK) ===
    public static final Identifier CEILING           = gui("capri-ceiling.png");
    public static final Identifier CEILING_UPSIDE    = gui("capri-ceiling-upside-down.png");
    public static final Identifier SIT_EDGE          = gui("capri-sit-edge.png");
    public static final Identifier SIT_FLOOR         = gui("capri-sit-floor.png");
    public static final Identifier SLEEPY            = gui("capri-idle-sleepy.png");
    public static final Identifier SLEEP             = gui("capri-sleep.png");

    private CapriSprites() {}

    private static Identifier gui(String fileName) {
        return Identifier.fromNamespaceAndPath("sandevistan", "textures/gui/" + fileName);
    }
}
