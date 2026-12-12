package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.mixin.client.AbstractContainerScreenAccessor;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;

/**
 * Полноэкранный интерактивный HUD-компаньон (Desktop Pet) ИИ-чипа «Капри»:
 * 1. Рендерится поверх игрового HUD (HudElementRegistry) И поверх всех открытых экранов/инвентарей
 *    (ScreenEvents.AFTER_INIT -> ScreenEvents.afterExtract + graphics.nextStratum() выше слотов и тултипов);
 * 2. Перемещается по всему периметру экрана: пол, левая/правая стены (поворот ±90°), потолок (вверх ногами /
 *    подвес capri-ceiling.png), верхняя грань хотбара и левая нижняя плашка RAM / Киберпсихоза;
 * 3. Взаимодействует с открытыми окнами AbstractContainerScreen (инвентарь, креатив, сундуки, кибердека):
 *    запрыгивает на верхнюю рамку (включая вкладки), бегает по бокам окна, свешивается с края и прыгает обратно;
 * 4. Поддерживает плавный переход через углы стен и Blackwall глитч-телепорт между гранями экрана.
 */
public final class CapriDesktopPet {
    public enum Surface {
        FLOOR,
        LEFT_WALL,
        RIGHT_WALL,
        CEILING,
        HOTBAR_TOP,
        RAM_WIDGET_TOP,
        WIN_TOP,
        WIN_LEFT,
        WIN_RIGHT
    }

    public enum PetState {
        IDLE,
        WALKING,
        SITTING,
        JUMPING,
        GLITCH_TELEPORT,
        NOTIFICATION_HOP,
        SCANNING_HACKING,
        PANIC_ALERT
    }

    private record Rect(float x0, float y0, float x1, float y1) {
        float width() { return x1 - x0; }
        float height() { return y1 - y0; }
    }

    private static final int PET_SIZE = 54;
    private static final int HOTBAR_W = 182;
    private static final int HOTBAR_H = 22;
    private static final float WALK_SPEED = 1.75F;
    private static final int TELEPORT_HALF_TICKS = 8;
    private static final Random R = new Random();

    private static Surface surface = Surface.FLOOR;
    private static PetState state = PetState.IDLE;
    private static PetState returnStateAfterHop = PetState.IDLE;
    private static boolean initializedPos = false;
    private static boolean wasContainerOpen = false;

    // Контактная точка на текущей поверхности (ноги / линия посадки) в GUI-пикселях
    private static float x = 0.0F;
    private static float y = 0.0F;
    private static float prevX = 0.0F;
    private static float prevY = 0.0F;

    // Угол поворота спрайта в радианах (0 = прямо, +PI/2 = левая стена, -PI/2 = правая стена, PI = потолок)
    private static float angle = 0.0F;
    private static float prevAngle = 0.0F;
    private static float targetAngle = 0.0F;

    // Параметры движения вдоль грани
    private static float targetCoord = 0.0F;
    private static boolean facingPositive = true; // true = вправо (на горизонталях) или вниз (на вертикалях)
    private static float walkPhase = 0.0F;

    // Параметры прыжка между поверхностями
    private static float jumpStartX, jumpStartY, jumpEndX, jumpEndY;
    private static float jumpArcHeight = 28.0F;
    private static float jumpProgress = 0.0F;
    private static Surface jumpTargetSurface = Surface.FLOOR;
    private static PetState jumpLandingState = PetState.IDLE;

    // Параметры Blackwall глитч-телепорта
    private static int teleportTick = 0;
    private static float tpDestX, tpDestY;
    private static Surface tpDestSurface = Surface.CEILING;
    private static PetState tpDestState = PetState.IDLE;
    private static boolean tpSwapped = false;

    // Параметры подпрыгивания (уведомления) вдоль нормали к поверхности
    private static float hopOffset = 0.0F;
    private static float prevHopOffset = 0.0F;
    private static float hopVel = 0.0F;

    private static int stateTicksLeft = 75;
    private static int scanHackTicksLeft = 0;
    private static int scanHackColor = 0x2CE8F5;
    private static String scanHackTag = "SCANNING";

    private CapriDesktopPet() {}

    public static void init() {
        // 1. Рендер поверх игрового HUD (когда экран/меню закрыт)
        HudElementRegistry.addLast(
                Identifier.fromNamespaceAndPath("sandevistan", "capri_desktop_pet"),
                CapriDesktopPet::renderHud);

        // 2. Рендер поверх ЛЮБОГО открытого экрана (инвентарь, креатив, сундуки, меню и т.д.)
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            ScreenEvents.afterExtract(screen).register((scr, graphics, mouseX, mouseY, tickDelta) ->
                    renderOverScreen(scr, graphics, tickDelta));
        });

        ClientTickEvents.END_CLIENT_TICK.register(CapriDesktopPet::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> reset());
    }

    public static void reset() {
        surface = Surface.FLOOR;
        state = PetState.IDLE;
        returnStateAfterHop = PetState.IDLE;
        initializedPos = false;
        wasContainerOpen = false;
        angle = 0.0F;
        prevAngle = 0.0F;
        targetAngle = 0.0F;
        hopOffset = 0.0F;
        prevHopOffset = 0.0F;
        hopVel = 0.0F;
        scanHackTicksLeft = 0;
        stateTicksLeft = 70;
    }

    public static PetState getState() {
        return state;
    }

    /** Подпрыгивание вдоль нормали текущей грани при получении уведомления, новой реплики или находки радара. */
    public static void triggerNotificationHop() {
        if (state == PetState.PANIC_ALERT || state == PetState.JUMPING || state == PetState.GLITCH_TELEPORT) {
            return;
        }
        if (state != PetState.NOTIFICATION_HOP) {
            returnStateAfterHop = (state == PetState.SCANNING_HACKING) ? PetState.IDLE : state;
        }
        state = PetState.NOTIFICATION_HOP;
        hopVel = 4.8F;
        hopOffset = 0.1F;
    }

    /** Переключает Капри в анимацию сканирования / взлома (радар, редстоун, Чёрный заслон). */
    public static void triggerScanOrHack(int durationTicks, int accentColorRgb, String tag) {
        scanHackTicksLeft = Math.max(scanHackTicksLeft, durationTicks);
        scanHackColor = accentColorRgb;
        scanHackTag = (tag == null || tag.isBlank()) ? "HACKING" : tag;
        if (state != PetState.PANIC_ALERT && state != PetState.JUMPING && state != PetState.GLITCH_TELEPORT) {
            state = PetState.SCANNING_HACKING;
            hopVel = 2.8F;
            hopOffset = 0.1F;
        }
    }

    // ==================== КОНЕЧНЫЙ АВТОМАТ (TICK) ====================

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        if (player == null || mc.level == null || !CyberdeckServer.hasCapri(player)) {
            initializedPos = false;
            wasContainerOpen = false;
            scanHackTicksLeft = 0;
            return;
        }

        int sw = Math.max(240, mc.getWindow().getGuiScaledWidth());
        int sh = Math.max(160, mc.getWindow().getGuiScaledHeight());
        Screen screen = mc.gui.screen();
        boolean hasScreen = screen != null;
        Rect winRect = getContainerRect(screen, sw, sh);
        Rect ramRect = hasScreen ? null : getRamWidgetRect(mc);
        Rect hotbarRect = hasScreen ? null : new Rect(sw * 0.5F - HOTBAR_W * 0.5F, sh - HOTBAR_H, sw * 0.5F + HOTBAR_W * 0.5F, sh);

        if (!initializedPos) {
            surface = Surface.FLOOR;
            x = Math.min(sw - 38.0F, sw * 0.5F + HOTBAR_W * 0.5F + 40.0F);
            y = sh - 1.0F;
            prevX = x;
            prevY = y;
            angle = 0.0F;
            prevAngle = 0.0F;
            targetAngle = 0.0F;
            state = PetState.IDLE;
            stateTicksLeft = 55 + R.nextInt(55);
            initializedPos = true;
        }

        prevX = x;
        prevY = y;
        prevAngle = angle;
        prevHopOffset = hopOffset;

        // Плавная интерполяция угла поворота по кратчайшей дуге
        targetAngle = surfaceRotation(surface);
        angle = approachAngle(angle, targetAngle, 0.28F);

        // Физика подпрыгивания вдоль нормали к поверхности
        if (hopOffset > 0.0F || hopVel > 0.0F) {
            hopOffset += hopVel;
            hopVel -= 0.55F;
            if (hopOffset <= 0.0F) {
                hopOffset = 0.0F;
                hopVel = 0.0F;
                if (state == PetState.NOTIFICATION_HOP) {
                    state = scanHackTicksLeft > 0 ? PetState.SCANNING_HACKING : returnStateAfterHop;
                }
            }
        }

        // Реакция на открытие / закрытие контейнера (инвентарь, креатив, сундук, меню имплантов)
        boolean containerOpen = winRect != null;
        if (containerOpen && !wasContainerOpen) {
            onContainerOpened(winRect, sw, sh);
        } else if (!containerOpen && wasContainerOpen) {
            if (isWindowSurface(surface)) {
                jumpOffMissingSurface(sw, sh, hotbarRect, ramRect);
            }
        }
        wasContainerOpen = containerOpen;

        // Если поверхность исчезла (например, открыли экран поверх хотбара/виджета RAM) — плавно переводим Капри
        if ((surface == Surface.HOTBAR_TOP && hotbarRect == null)
                || (surface == Surface.RAM_WIDGET_TOP && ramRect == null)
                || (isWindowSurface(surface) && winRect == null)) {
            if (state != PetState.JUMPING && state != PetState.GLITCH_TELEPORT) {
                if (winRect != null) {
                    onContainerOpened(winRect, sw, sh);
                } else {
                    jumpOffMissingSurface(sw, sh, hotbarRect, ramRect);
                }
            }
        }

        // Автоматическая тревога при критическом HP (<30%) или высоком киберпсихозе
        boolean danger = player.getHealth() < player.getMaxHealth() * 0.30F
                || ClientSandevistanState.psychosis()
                || ClientSandevistanState.streak >= 2;
        if (danger) {
            if (state != PetState.JUMPING && state != PetState.GLITCH_TELEPORT) {
                state = PetState.PANIC_ALERT;
                snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
            }
            if (scanHackTicksLeft > 0) scanHackTicksLeft--;
            if (state == PetState.PANIC_ALERT) return;
        } else if (state == PetState.PANIC_ALERT) {
            state = PetState.IDLE;
            stateTicksLeft = 45;
        }

        // Таймер анимации сканирования / взлома
        if (scanHackTicksLeft > 0) {
            scanHackTicksLeft--;
            if (state != PetState.JUMPING && state != PetState.GLITCH_TELEPORT && state != PetState.NOTIFICATION_HOP) {
                state = PetState.SCANNING_HACKING;
            }
            if (scanHackTicksLeft == 0 && state == PetState.SCANNING_HACKING) {
                state = (surface == Surface.HOTBAR_TOP || surface == Surface.RAM_WIDGET_TOP || surface == Surface.WIN_TOP)
                        ? PetState.SITTING : PetState.IDLE;
                stateTicksLeft = 55 + R.nextInt(55);
            }
        }

        // Основной цикл конечного автомата
        switch (state) {
            case IDLE, SITTING -> {
                snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
                if (--stateTicksLeft <= 0) {
                    chooseNextAction(sw, sh, hotbarRect, ramRect, winRect);
                }
            }
            case WALKING -> tickWalking(sw, sh, hotbarRect, ramRect, winRect);
            case JUMPING -> {
                jumpProgress += 0.062F;
                float t = Mth.clamp(jumpProgress, 0.0F, 1.0F);
                x = Mth.lerp(t, jumpStartX, jumpEndX);
                float linearY = Mth.lerp(t, jumpStartY, jumpEndY);
                float arc = 4.0F * t * (1.0F - t) * jumpArcHeight;
                y = linearY - arc;
                facingPositive = jumpEndX >= jumpStartX;
                if (t >= 1.0F) {
                    surface = jumpTargetSurface;
                    x = jumpEndX;
                    y = jumpEndY;
                    state = jumpLandingState;
                    snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
                    stateTicksLeft = (state == PetState.SITTING) ? (120 + R.nextInt(130)) : (50 + R.nextInt(65));
                }
            }
            case GLITCH_TELEPORT -> {
                teleportTick++;
                if (!tpSwapped && teleportTick >= TELEPORT_HALF_TICKS) {
                    tpSwapped = true;
                    surface = tpDestSurface;
                    x = tpDestX;
                    y = tpDestY;
                    prevX = x;
                    prevY = y;
                    angle = surfaceRotation(surface);
                    prevAngle = angle;
                    targetAngle = angle;
                }
                if (teleportTick >= TELEPORT_HALF_TICKS * 2) {
                    state = tpDestState;
                    snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
                    stateTicksLeft = (state == PetState.SITTING) ? (110 + R.nextInt(110)) : (50 + R.nextInt(60));
                }
            }
            case NOTIFICATION_HOP, SCANNING_HACKING -> {
                snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
                if (state == PetState.NOTIFICATION_HOP && hopOffset <= 0.0F && hopVel <= 0.0F) {
                    state = returnStateAfterHop;
                }
            }
            case PANIC_ALERT -> snapToSurface(sw, sh, hotbarRect, ramRect, winRect);
        }
    }

    private static void onContainerOpened(Rect win, int sw, int sh) {
        if (win.width() < 40.0F) return;
        float destX = Mth.lerp(0.18F + R.nextFloat() * 0.64F, win.x0 + 18.0F, win.x1 - 18.0F);
        float destY = win.y0;
        if (R.nextFloat() < 0.72F) {
            // Запрыгивает прямо на верхнюю рамку открытого окна (на вкладки!)
            startJump(destX, destY, Surface.WIN_TOP, R.nextBoolean() ? PetState.SITTING : PetState.WALKING, 34.0F);
            targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.70F, win.x0 + 16.0F, win.x1 - 16.0F);
        } else {
            // Глитч-телепорт сразу на крышу или боковой край открытого окна
            if (R.nextBoolean()) {
                startGlitchTeleport(destX, destY, Surface.WIN_TOP, PetState.SITTING);
            } else {
                boolean left = R.nextBoolean() && win.x0 > 46.0F;
                Surface side = left ? Surface.WIN_LEFT : Surface.WIN_RIGHT;
                float sy = Mth.lerp(0.25F + R.nextFloat() * 0.50F, win.y0 + 20.0F, win.y1 - 20.0F);
                startGlitchTeleport(left ? win.x0 : win.x1, sy, side, PetState.IDLE);
            }
        }
    }

    private static void jumpOffMissingSurface(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram) {
        float roll = R.nextFloat();
        if (hotbar != null && roll < 0.35F) {
            float hx = Mth.lerp(0.2F + R.nextFloat() * 0.6F, hotbar.x0 + 14.0F, hotbar.x1 - 14.0F);
            startJump(hx, hotbar.y0, Surface.HOTBAR_TOP, PetState.SITTING, 26.0F);
        } else if (ram != null && roll < 0.55F) {
            float rx = Mth.lerp(0.25F + R.nextFloat() * 0.50F, ram.x0 + 14.0F, ram.x1 - 14.0F);
            startJump(rx, ram.y0, Surface.RAM_WIDGET_TOP, PetState.SITTING, 26.0F);
        } else {
            float fx = Mth.clamp(x, 30.0F, sw - 30.0F);
            startJump(fx, sh - 1.0F, Surface.FLOOR, PetState.IDLE, 24.0F);
        }
    }

    private static void tickWalking(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram, @Nullable Rect win) {
        walkPhase += 0.44F;
        if (--stateTicksLeft <= 0) {
            state = PetState.IDLE;
            stateTicksLeft = 45 + R.nextInt(60);
            return;
        }

        switch (surface) {
            case FLOOR -> {
                y = sh - 1.0F;
                float dir = Math.signum(targetCoord - x);
                if (dir == 0.0F) dir = facingPositive ? 1.0F : -1.0F;
                facingPositive = dir > 0.0F;
                x += dir * WALK_SPEED;

                // Дошла до угла экрана — плавно залезает на левую или правую стену!
                if (x <= 18.0F && dir < 0.0F) {
                    surface = Surface.LEFT_WALL;
                    x = 1.0F;
                    y = sh - 22.0F;
                    targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.65F, 26.0F, sh - 30.0F);
                    facingPositive = targetCoord > y;
                    return;
                }
                if (x >= sw - 18.0F && dir > 0.0F) {
                    surface = Surface.RIGHT_WALL;
                    x = sw - 1.0F;
                    y = sh - 22.0F;
                    targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.65F, 26.0F, sh - 30.0F);
                    facingPositive = targetCoord > y;
                    return;
                }
                if (Math.abs(targetCoord - x) <= WALK_SPEED + 0.8F) {
                    x = Mth.clamp(targetCoord, 20.0F, sw - 20.0F);
                    state = PetState.IDLE;
                    stateTicksLeft = 45 + R.nextInt(65);
                }
            }
            case LEFT_WALL, RIGHT_WALL -> {
                x = (surface == Surface.LEFT_WALL) ? 1.0F : (sw - 1.0F);
                float dir = Math.signum(targetCoord - y);
                if (dir == 0.0F) dir = -1.0F;
                facingPositive = dir > 0.0F;
                y += dir * WALK_SPEED;

                // Долезла до верхнего угла — переходит на потолок!
                if (y <= 18.0F && dir < 0.0F) {
                    boolean fromLeft = (surface == Surface.LEFT_WALL);
                    surface = Surface.CEILING;
                    y = 1.0F;
                    x = fromLeft ? 22.0F : (sw - 22.0F);
                    targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.70F, 28.0F, sw - 28.0F);
                    facingPositive = targetCoord > x;
                    return;
                }
                // Спустилась к полу — переходит обратно на пол!
                if (y >= sh - 18.0F && dir > 0.0F) {
                    boolean fromLeft = (surface == Surface.LEFT_WALL);
                    surface = Surface.FLOOR;
                    y = sh - 1.0F;
                    x = fromLeft ? 22.0F : (sw - 22.0F);
                    targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.70F, 28.0F, sw - 28.0F);
                    facingPositive = targetCoord > x;
                    return;
                }
                if (Math.abs(targetCoord - y) <= WALK_SPEED + 0.8F) {
                    y = Mth.clamp(targetCoord, 22.0F, sh - 22.0F);
                    state = PetState.IDLE;
                    stateTicksLeft = 45 + R.nextInt(60);
                }
            }
            case CEILING -> {
                y = 1.0F;
                float dir = Math.signum(targetCoord - x);
                if (dir == 0.0F) dir = facingPositive ? 1.0F : -1.0F;
                facingPositive = dir > 0.0F;
                x += dir * WALK_SPEED;

                if (x <= 18.0F && dir < 0.0F) {
                    surface = Surface.LEFT_WALL;
                    x = 1.0F;
                    y = 22.0F;
                    targetCoord = Mth.lerp(0.25F + R.nextFloat() * 0.60F, 30.0F, sh - 28.0F);
                    return;
                }
                if (x >= sw - 18.0F && dir > 0.0F) {
                    surface = Surface.RIGHT_WALL;
                    x = sw - 1.0F;
                    y = 22.0F;
                    targetCoord = Mth.lerp(0.25F + R.nextFloat() * 0.60F, 30.0F, sh - 28.0F);
                    return;
                }
                if (Math.abs(targetCoord - x) <= WALK_SPEED + 0.8F) {
                    x = Mth.clamp(targetCoord, 22.0F, sw - 22.0F);
                    state = R.nextFloat() < 0.65F ? PetState.SITTING : PetState.IDLE;
                    stateTicksLeft = 65 + R.nextInt(80);
                }
            }
            case HOTBAR_TOP -> {
                if (hotbar == null) { jumpOffMissingSurface(sw, sh, null, ram); return; }
                y = hotbar.y0;
                walkOnBoundedHorizontal(hotbar.x0 + 12.0F, hotbar.x1 - 12.0F, true);
            }
            case RAM_WIDGET_TOP -> {
                if (ram == null) { jumpOffMissingSurface(sw, sh, hotbar, null); return; }
                y = ram.y0;
                walkOnBoundedHorizontal(ram.x0 + 12.0F, ram.x1 - 12.0F, true);
            }
            case WIN_TOP -> {
                if (win == null) { jumpOffMissingSurface(sw, sh, hotbar, ram); return; }
                y = win.y0;
                float dir = Math.signum(targetCoord - x);
                if (dir == 0.0F) dir = facingPositive ? 1.0F : -1.0F;
                facingPositive = dir > 0.0F;
                x += dir * (WALK_SPEED * 0.90F);

                // Дошла до края окна — перелезает на боковую стенку окна (если есть место снаружи)
                if (x <= win.x0 + 6.0F && dir < 0.0F && win.x0 > 40.0F) {
                    surface = Surface.WIN_LEFT;
                    x = win.x0;
                    y = win.y0 + 18.0F;
                    targetCoord = Mth.lerp(0.25F + R.nextFloat() * 0.60F, win.y0 + 20.0F, win.y1 - 20.0F);
                    return;
                }
                if (x >= win.x1 - 6.0F && dir > 0.0F && sw - win.x1 > 40.0F) {
                    surface = Surface.WIN_RIGHT;
                    x = win.x1;
                    y = win.y0 + 18.0F;
                    targetCoord = Mth.lerp(0.25F + R.nextFloat() * 0.60F, win.y0 + 20.0F, win.y1 - 20.0F);
                    return;
                }
                if (Math.abs(targetCoord - x) <= WALK_SPEED + 0.8F || x <= win.x0 + 10.0F || x >= win.x1 - 10.0F) {
                    x = Mth.clamp(x, win.x0 + 12.0F, win.x1 - 12.0F);
                    state = PetState.SITTING;
                    stateTicksLeft = 90 + R.nextInt(100);
                }
            }
            case WIN_LEFT, WIN_RIGHT -> {
                if (win == null) { jumpOffMissingSurface(sw, sh, hotbar, ram); return; }
                x = (surface == Surface.WIN_LEFT) ? win.x0 : win.x1;
                float dir = Math.signum(targetCoord - y);
                if (dir == 0.0F) dir = -1.0F;
                facingPositive = dir > 0.0F;
                y += dir * (WALK_SPEED * 0.88F);

                if (y <= win.y0 + 8.0F && dir < 0.0F) {
                    boolean fromLeft = (surface == Surface.WIN_LEFT);
                    surface = Surface.WIN_TOP;
                    y = win.y0;
                    x = fromLeft ? (win.x0 + 14.0F) : (win.x1 - 14.0F);
                    targetCoord = Mth.lerp(0.20F + R.nextFloat() * 0.60F, win.x0 + 16.0F, win.x1 - 16.0F);
                    return;
                }
                if (Math.abs(targetCoord - y) <= WALK_SPEED + 0.8F || y >= win.y1 - 14.0F) {
                    y = Mth.clamp(y, win.y0 + 18.0F, win.y1 - 16.0F);
                    state = PetState.IDLE;
                    stateTicksLeft = 55 + R.nextInt(65);
                }
            }
        }
    }

    private static void walkOnBoundedHorizontal(float minX, float maxX, boolean sitAfter) {
        if (maxX <= minX + 4.0F) {
            state = PetState.SITTING;
            stateTicksLeft = 75;
            return;
        }
        float dir = Math.signum(targetCoord - x);
        if (dir == 0.0F) dir = facingPositive ? 1.0F : -1.0F;
        facingPositive = dir > 0.0F;
        x += dir * (WALK_SPEED * 0.85F);
        if (Math.abs(targetCoord - x) <= WALK_SPEED + 0.8F || x <= minX || x >= maxX) {
            x = Mth.clamp(x, minX, maxX);
            state = sitAfter ? PetState.SITTING : PetState.IDLE;
            stateTicksLeft = 95 + R.nextInt(100);
        }
    }

    private static void chooseNextAction(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram, @Nullable Rect win) {
        float roll = R.nextFloat();

        // 1. 18% шанс — эффектный Blackwall глитч-телепорт на случайную другую грань экрана или окно!
        if (roll < 0.18F) {
            pickRandomGlitchDestination(sw, sh, hotbar, ram, win);
            return;
        }

        // 2. Если открыто окно контейнера (инвентарь / креатив / сундук) — активно взаимодействуем с ним!
        if (win != null) {
            if (isWindowSurface(surface)) {
                if (roll < 0.56F) {
                    // Прогулка по текущей грани окна (с переходом через угол на боковые стенки!)
                    startWalkAlongCurrent(sw, sh, hotbar, ram, win, true);
                } else if (roll < 0.78F && surface == Surface.WIN_TOP && state != PetState.SITTING) {
                    state = PetState.SITTING;
                    stateTicksLeft = 95 + R.nextInt(95);
                } else {
                    // Прыжок с окна обратно на стены / потолок / пол экрана
                    jumpToRandomPerimeter(sw, sh);
                }
                return;
            } else if (roll < 0.52F) {
                // Запрыгиваем со стены/пола экрана на верхнюю рамку открытого окна!
                float destX = Mth.lerp(0.15F + R.nextFloat() * 0.70F, win.x0 + 16.0F, win.x1 - 16.0F);
                startJump(destX, win.y0, Surface.WIN_TOP, R.nextBoolean() ? PetState.SITTING : PetState.WALKING, 34.0F);
                targetCoord = Mth.lerp(0.15F + R.nextFloat() * 0.70F, win.x0 + 14.0F, win.x1 - 14.0F);
                return;
            }
        }

        // 3. В игровом HUD (без открытых окон) — прыжки на хотбар и плашку RAM / Киберпсихоза!
        if (win == null && roll < 0.48F) {
            if (surface != Surface.RAM_WIDGET_TOP && ram != null && ram.width() > 36.0F && R.nextFloat() < 0.45F) {
                float rx = Mth.lerp(0.20F + R.nextFloat() * 0.60F, ram.x0 + 14.0F, ram.x1 - 14.0F);
                startJump(rx, ram.y0, Surface.RAM_WIDGET_TOP, PetState.SITTING, 32.0F);
                return;
            }
            if (surface != Surface.HOTBAR_TOP && hotbar != null && R.nextFloat() < 0.62F) {
                float hx = Mth.lerp(0.15F + R.nextFloat() * 0.70F, hotbar.x0 + 14.0F, hotbar.x1 - 14.0F);
                startJump(hx, hotbar.y0, Surface.HOTBAR_TOP, PetState.SITTING, 30.0F);
                return;
            }
            if (surface == Surface.HOTBAR_TOP || surface == Surface.RAM_WIDGET_TOP) {
                // Спрыгиваем с виджета/хотбара на пол или стену
                jumpToRandomPerimeter(sw, sh);
                return;
            }
        }

        // 4. Прогулка по текущей грани (иногда до самого угла, чтобы залезть на стену или потолок!)
        boolean aimForCorner = R.nextFloat() < 0.42F;
        startWalkAlongCurrent(sw, sh, hotbar, ram, win, aimForCorner);
    }

    private static void startWalkAlongCurrent(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram,
                                              @Nullable Rect win, boolean allowCorner) {
        switch (surface) {
            case FLOOR, CEILING -> {
                if (allowCorner) {
                    targetCoord = R.nextBoolean() ? 4.0F : (sw - 4.0F);
                } else {
                    targetCoord = Mth.lerp(R.nextFloat(), 26.0F, sw - 26.0F);
                }
                facingPositive = targetCoord > x;
            }
            case LEFT_WALL, RIGHT_WALL -> {
                if (allowCorner) {
                    targetCoord = R.nextBoolean() ? 4.0F : (sh - 4.0F);
                } else {
                    targetCoord = Mth.lerp(R.nextFloat(), 26.0F, sh - 26.0F);
                }
                facingPositive = targetCoord > y;
            }
            case HOTBAR_TOP -> {
                if (hotbar == null) return;
                targetCoord = Mth.lerp(R.nextFloat(), hotbar.x0 + 14.0F, hotbar.x1 - 14.0F);
                facingPositive = targetCoord > x;
            }
            case RAM_WIDGET_TOP -> {
                if (ram == null) return;
                targetCoord = Mth.lerp(R.nextFloat(), ram.x0 + 14.0F, ram.x1 - 14.0F);
                facingPositive = targetCoord > x;
            }
            case WIN_TOP -> {
                if (win == null) return;
                if (allowCorner && (win.x0 > 40.0F || sw - win.x1 > 40.0F)) {
                    targetCoord = (R.nextBoolean() && win.x0 > 40.0F) ? (win.x0 - 4.0F) : (win.x1 + 4.0F);
                } else {
                    targetCoord = Mth.lerp(R.nextFloat(), win.x0 + 14.0F, win.x1 - 14.0F);
                }
                facingPositive = targetCoord > x;
            }
            case WIN_LEFT, WIN_RIGHT -> {
                if (win == null) return;
                if (allowCorner) {
                    targetCoord = win.y0 - 4.0F; // лезет обратно на верх окна
                } else {
                    targetCoord = Mth.lerp(R.nextFloat(), win.y0 + 18.0F, win.y1 - 18.0F);
                }
                facingPositive = targetCoord > y;
            }
        }
        state = PetState.WALKING;
        stateTicksLeft = 175;
    }

    private static void jumpToRandomPerimeter(int sw, int sh) {
        int pick = R.nextInt(4);
        switch (pick) {
            case 0 -> startJump(Mth.lerp(R.nextFloat(), 30.0F, sw - 30.0F), sh - 1.0F, Surface.FLOOR, PetState.IDLE, 28.0F);
            case 1 -> startJump(1.0F, Mth.lerp(R.nextFloat(), 32.0F, sh - 32.0F), Surface.LEFT_WALL, PetState.IDLE, 26.0F);
            case 2 -> startJump(sw - 1.0F, Mth.lerp(R.nextFloat(), 32.0F, sh - 32.0F), Surface.RIGHT_WALL, PetState.IDLE, 26.0F);
            default -> startJump(Mth.lerp(R.nextFloat(), 34.0F, sw - 34.0F), 1.0F, Surface.CEILING, PetState.SITTING, 22.0F);
        }
    }

    private static void pickRandomGlitchDestination(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram, @Nullable Rect win) {
        List<Surface> options = new ArrayList<>();
        options.add(Surface.FLOOR);
        options.add(Surface.LEFT_WALL);
        options.add(Surface.RIGHT_WALL);
        options.add(Surface.CEILING);
        if (hotbar != null) options.add(Surface.HOTBAR_TOP);
        if (ram != null && ram.width() > 36.0F) options.add(Surface.RAM_WIDGET_TOP);
        if (win != null && win.width() > 40.0F) {
            options.add(Surface.WIN_TOP);
            if (win.x0 > 40.0F) options.add(Surface.WIN_LEFT);
            if (sw - win.x1 > 40.0F) options.add(Surface.WIN_RIGHT);
        }
        options.remove(surface);
        if (options.isEmpty()) return;

        Surface dest = options.get(R.nextInt(options.size()));
        float dx = x;
        float dy = y;
        PetState nextSt = PetState.IDLE;
        switch (dest) {
            case FLOOR -> { dx = Mth.lerp(R.nextFloat(), 30.0F, sw - 30.0F); dy = sh - 1.0F; }
            case CEILING -> { dx = Mth.lerp(R.nextFloat(), 34.0F, sw - 34.0F); dy = 1.0F; nextSt = PetState.SITTING; }
            case LEFT_WALL -> { dx = 1.0F; dy = Mth.lerp(R.nextFloat(), 32.0F, sh - 32.0F); }
            case RIGHT_WALL -> { dx = sw - 1.0F; dy = Mth.lerp(R.nextFloat(), 32.0F, sh - 32.0F); }
            case HOTBAR_TOP -> { dx = Mth.lerp(R.nextFloat(), hotbar.x0 + 14.0F, hotbar.x1 - 14.0F); dy = hotbar.y0; nextSt = PetState.SITTING; }
            case RAM_WIDGET_TOP -> { dx = Mth.lerp(R.nextFloat(), ram.x0 + 14.0F, ram.x1 - 14.0F); dy = ram.y0; nextSt = PetState.SITTING; }
            case WIN_TOP -> { dx = Mth.lerp(R.nextFloat(), win.x0 + 14.0F, win.x1 - 14.0F); dy = win.y0; nextSt = PetState.SITTING; }
            case WIN_LEFT -> { dx = win.x0; dy = Mth.lerp(R.nextFloat(), win.y0 + 18.0F, win.y1 - 18.0F); }
            case WIN_RIGHT -> { dx = win.x1; dy = Mth.lerp(R.nextFloat(), win.y0 + 18.0F, win.y1 - 18.0F); }
        }
        startGlitchTeleport(dx, dy, dest, nextSt);
    }

    private static void startJump(float ex, float ey, Surface targetSurf, PetState landingState, float arcH) {
        jumpStartX = x;
        jumpStartY = y;
        jumpEndX = ex;
        jumpEndY = ey;
        jumpTargetSurface = targetSurf;
        jumpLandingState = landingState;
        jumpArcHeight = arcH;
        jumpProgress = 0.0F;
        facingPositive = ex >= x;
        state = PetState.JUMPING;
    }

    private static void startGlitchTeleport(float ex, float ey, Surface destSurf, PetState destState) {
        tpDestX = ex;
        tpDestY = ey;
        tpDestSurface = destSurf;
        tpDestState = destState;
        teleportTick = 0;
        tpSwapped = false;
        state = PetState.GLITCH_TELEPORT;
    }

    private static void snapToSurface(int sw, int sh, @Nullable Rect hotbar, @Nullable Rect ram, @Nullable Rect win) {
        switch (surface) {
            case FLOOR -> { y = sh - 1.0F; x = Mth.clamp(x, 22.0F, sw - 22.0F); }
            case CEILING -> { y = 1.0F; x = Mth.clamp(x, 22.0F, sw - 22.0F); }
            case LEFT_WALL -> { x = 1.0F; y = Mth.clamp(y, 22.0F, sh - 22.0F); }
            case RIGHT_WALL -> { x = sw - 1.0F; y = Mth.clamp(y, 22.0F, sh - 22.0F); }
            case HOTBAR_TOP -> {
                if (hotbar != null) { y = hotbar.y0; x = Mth.clamp(x, hotbar.x0 + 12.0F, hotbar.x1 - 12.0F); }
            }
            case RAM_WIDGET_TOP -> {
                if (ram != null) { y = ram.y0; x = Mth.clamp(x, ram.x0 + 12.0F, ram.x1 - 12.0F); }
            }
            case WIN_TOP -> {
                if (win != null) { y = win.y0; x = Mth.clamp(x, win.x0 + 12.0F, win.x1 - 12.0F); }
            }
            case WIN_LEFT -> {
                if (win != null) { x = win.x0; y = Mth.clamp(y, win.y0 + 16.0F, win.y1 - 16.0F); }
            }
            case WIN_RIGHT -> {
                if (win != null) { x = win.x1; y = Mth.clamp(y, win.y0 + 16.0F, win.y1 - 16.0F); }
            }
        }
    }

    // ==================== РЕНДЕР (HUD + ПОВЕРХ ВСЕХ SCREEN) ====================

    private static void renderHud(GuiGraphicsExtractor g, DeltaTracker deltaTracker) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.screen() != null) return; // При открытом Screen рендер идёт строго через ScreenEvents.afterExtract!
        renderInternal(g, mc, deltaTracker.getGameTimeDeltaPartialTick(true), false);
    }

    private static void renderOverScreen(Screen screen, GuiGraphicsExtractor g, float tickDelta) {
        if (screen instanceof CapriPromptScreen) return; // В терминале Капри уже нарисована крупным портретом справа
        Minecraft mc = Minecraft.getInstance();
        renderInternal(g, mc, tickDelta, true);
    }

    private static void renderInternal(GuiGraphicsExtractor g, Minecraft mc, float partial, boolean overScreen) {
        if (com.smi7i.sandevistan.client.mech.MechShowdownClient.hideHud()) return;
        LocalPlayer player = mc.player;
        if (player == null || !CyberdeckServer.hasCapri(player)) return;
        if (CapriDialogueManager.isIntroPlaying()) return;
        if (!initializedPos) return;

        // Поднимаем слой выше всех слотов, предметов и тултипов при отрисовке поверх Screen!
        if (overScreen) {
            g.nextStratum();
        }

        long now = System.currentTimeMillis();
        float flick = HoloUi.flicker(now, 61);
        float rx = Mth.lerp(partial, prevX, x);
        float ry = Mth.lerp(partial, prevY, y);
        float rot = Mth.lerp(partial, prevAngle, angle);
        float hop = Mth.lerp(partial, prevHopOffset, hopOffset);

        float walkBounce = (state == PetState.WALKING) ? Math.abs(Mth.sin(walkPhase)) * 3.4F : 0.0F;
        float idleBreath = (state == PetState.IDLE || state == PetState.SCANNING_HACKING)
                ? Mth.sin(now * 0.0035F) * 1.3F : 0.0F;

        SpriteChoice choice = selectPetSprite(now);
        float drawRot = choice.useNativeCeilingSprite ? 0.0F : rot;

        // Нормаль от поверхности внутрь свободного пространства (куда смотрит голова Капри)
        float normalX = Mth.sin(rot);
        float normalY = -Mth.cos(rot);

        int size = PET_SIZE;
        // Смещение центра спрайта от точки опоры (для сидящей позы на грани — 0.13*size, чтобы ноги свешивались!)
        float centerDist = choice.sittingEdge ? (size * 0.13F)
                : (choice.useNativeCeilingSprite ? (size * 0.44F) : (size * 0.40F));
        float lift = centerDist + hop + walkBounce + idleBreath;

        float centerX = rx + normalX * lift;
        float centerY = ry + normalY * lift;

        // Прозрачность и глитч-эффект во время Blackwall телепорта
        float alpha = 0.96F * flick;
        boolean glitch = (state == PetState.PANIC_ALERT)
                || (state == PetState.GLITCH_TELEPORT)
                || (state == PetState.SCANNING_HACKING && scanHackColor == 0xFF1C3C);

        if (state == PetState.GLITCH_TELEPORT) {
            float half = TELEPORT_HALF_TICKS;
            float phase = teleportTick < half
                    ? (1.0F - teleportTick / half)
                    : ((teleportTick - half) / half);
            alpha *= Mth.clamp(phase, 0.12F, 1.0F);
        }

        if (glitch && ((now / 45L) % 3L == 0L)) {
            centerX += ((int) ((now * 17L) % 5L)) - 2;
            centerY += ((int) ((now * 23L) % 5L)) - 2;
        }

        // Голографическое кольцо сканирования/взлома
        if (state == PetState.SCANNING_HACKING) {
            drawScanRingUi(g, Math.round(centerX), Math.round(centerY), size / 2 + 2, scanHackColor, flick, now);
        }

        // Глитч-полосы при телепорте
        if (state == PetState.GLITCH_TELEPORT) {
            drawGlitchWarpSlices(g, Math.round(centerX), Math.round(centerY), size / 2, now, flick);
        }

        boolean flipX = shouldFlipHorizontal();

        // RGB-глитч-слои
        if (glitch) {
            int shift = (state == PetState.GLITCH_TELEPORT) ? 5 : (((now / 55L) % 2L == 0L) ? 2 : -2);
            blitRotatedSprite(g, choice.texture, centerX + shift, centerY, size, drawRot, flipX,
                    HoloUi.argb(0.48F * alpha, CapriDialogueManager.MAGENTA));
            blitRotatedSprite(g, choice.texture, centerX - shift, centerY, size, drawRot, flipX,
                    HoloUi.argb(0.42F * alpha, CapriDialogueManager.NEON_GREEN));
        }

        blitRotatedSprite(g, choice.texture, centerX, centerY, size, drawRot, flipX, HoloUi.argb(alpha, 0xFFFFFF));

        // Компактный микро-индикатор состояния при панике или активном скане/взломе
        if (state == PetState.PANIC_ALERT || state == PetState.SCANNING_HACKING) {
            String tag = state == PetState.PANIC_ALERT ? "ALERT // DANGER" : scanHackTag;
            int col = state == PetState.PANIC_ALERT
                    ? (((now / 180L) % 2L == 0L) ? 0xFF2846 : 0xF0B828)
                    : scanHackColor;
            float scale = 0.50F;
            int tw = Math.round(mc.font.width(tag) * scale) + 6;
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            int tx = Mth.clamp(Math.round(centerX - tw * 0.5F), 4, sw - tw - 4);
            int ty = Mth.clamp(Math.round(centerY - size * 0.5F - 8), 4, sh - 12);
            g.fill(tx, ty, tx + tw, ty + 8, 0xC80A050E);
            g.fill(tx, ty, tx + tw, ty + 1, HoloUi.argb(0.90F * flick, col));
            g.pose().pushMatrix();
            g.pose().translate(tx + 3, ty + 2);
            g.pose().scale(scale, scale);
            HoloUi.text(g, mc.font, tag, 0, 0, col, 0.96F * flick);
            g.pose().popMatrix();
        }
    }

    private record SpriteChoice(Identifier texture, boolean sittingEdge, boolean useNativeCeilingSprite) {}

    private static SpriteChoice selectPetSprite(long now) {
        if (state == PetState.PANIC_ALERT) {
            if (ClientSandevistanState.psychosis() || ClientSandevistanState.streak >= 2) {
                boolean ceil = surface == Surface.CEILING;
                return new SpriteChoice(
                        ((now / 420L) % 2L == 0L) ? CapriSprites.CEILING_UPSIDE : CapriSprites.SURPRISED_CLOSED,
                        false, ceil && ((now / 420L) % 2L == 0L));
            }
            return new SpriteChoice(((now / 380L) % 2L == 0L) ? CapriSprites.SURPRISED_CLOSED : CapriSprites.SAD, false, false);
        }
        if (state == PetState.GLITCH_TELEPORT) {
            return new SpriteChoice(CapriSprites.INTRO_01_SIGNAL, false, false);
        }
        if (state == PetState.SCANNING_HACKING) {
            int phase = (int) ((now / 260L) % 3L);
            Identifier tex = phase == 0 ? CapriSprites.THINKING : (phase == 1 ? CapriSprites.CROUCH : CapriSprites.LOOK_UP);
            return new SpriteChoice(tex, false, false);
        }
        if (state == PetState.NOTIFICATION_HOP) {
            return new SpriteChoice(((now / 140L) % 2L == 0L) ? CapriSprites.SURPRISED : CapriSprites.WINK_CLOSED, false, false);
        }
        if (state == PetState.JUMPING) {
            return new SpriteChoice(CapriSprites.CROUCH, false, false);
        }
        if (state == PetState.SITTING) {
            if (surface == Surface.CEILING) {
                // На потолке свешивается с верхнего края экрана (фирменный спрайт capri-ceiling.png!)
                Identifier tex = ((now / 2400L) % 3L == 0L) ? CapriSprites.CEILING_UPSIDE : CapriSprites.CEILING;
                return new SpriteChoice(tex, false, true);
            }
            return new SpriteChoice(CapriSprites.SIT_EDGE, true, false);
        }
        if (state == PetState.WALKING) {
            Identifier tex = ((int) (walkPhase / 1.35F) % 2 == 0) ? CapriSprites.IDLE_SMIRK : CapriSprites.NEUTRAL;
            return new SpriteChoice(tex, false, false);
        }
        if (surface == Surface.CEILING) {
            return new SpriteChoice(CapriSprites.CEILING, false, true);
        }
        if (CapriDialogueManager.isThinking()) {
            return new SpriteChoice(CapriSprites.THINKING, false, false);
        }
        if (CapriDialogueManager.isSpeakingNow()) {
            int mouthIdx = (int) ((now / 95L) % CapriSprites.LIPSYNC_FRAMES.length);
            return new SpriteChoice(CapriSprites.LIPSYNC_FRAMES[mouthIdx], false, false);
        }
        long blinkCycle = now % 3600L;
        if (blinkCycle >= 3380L && blinkCycle < 3440L) return new SpriteChoice(CapriSprites.WINK_HALF, false, false);
        if (blinkCycle >= 3440L && blinkCycle < 3530L) return new SpriteChoice(CapriSprites.WINK_CLOSED, false, false);
        if (blinkCycle >= 3530L) return new SpriteChoice(CapriSprites.WINK_HALF, false, false);
        return new SpriteChoice(((now / 6500L) % 3L == 0L) ? CapriSprites.LOOK_RIGHT : CapriSprites.IDLE_SMIRK, false, false);
    }

    private static boolean shouldFlipHorizontal() {
        return switch (surface) {
            case CEILING -> !facingPositive;
            case LEFT_WALL, WIN_RIGHT -> facingPositive;
            case RIGHT_WALL, WIN_LEFT -> !facingPositive;
            default -> facingPositive;
        };
    }

    private static float surfaceRotation(Surface s) {
        return switch (s) {
            case FLOOR, HOTBAR_TOP, RAM_WIDGET_TOP, WIN_TOP -> 0.0F;
            case LEFT_WALL, WIN_RIGHT -> (float) (Math.PI * 0.5);   // +90°: ноги на стене слева, голова вправо
            case RIGHT_WALL, WIN_LEFT -> (float) (-Math.PI * 0.5);  // -90°: ноги на стене справа, голова влево
            case CEILING -> (float) Math.PI;                         // 180°: ходьба по потолку вверх ногами
        };
    }

    private static float approachAngle(float current, float target, float factor) {
        float diff = target - current;
        while (diff > Math.PI) diff -= (float) (Math.PI * 2.0);
        while (diff < -Math.PI) diff += (float) (Math.PI * 2.0);
        if (Math.abs(diff) < 0.015F) return target;
        return current + diff * factor;
    }

    private static boolean isWindowSurface(Surface s) {
        return s == Surface.WIN_TOP || s == Surface.WIN_LEFT || s == Surface.WIN_RIGHT;
    }

    @Nullable
    private static Rect getContainerRect(@Nullable Screen screen, int sw, int sh) {
        if (!(screen instanceof AbstractContainerScreen<?> container)) return null;
        AbstractContainerScreenAccessor acc = (AbstractContainerScreenAccessor) container;
        int lx = acc.sandevistan$getLeftPos();
        int ty = acc.sandevistan$getTopPos();
        int w = acc.sandevistan$getImageWidth();
        int h = acc.sandevistan$getImageHeight();
        if (w <= 20 || h <= 20) return null;
        // В креативном меню верхний ряд вкладок (включая «Импланты») выступает на ~28 px выше topPos
        int topEdge = (screen instanceof CreativeModeInventoryScreen) ? Math.max(8, ty - 28) : Math.max(8, ty);
        return new Rect(
                Mth.clamp(lx, 4, sw - 24),
                topEdge,
                Mth.clamp(lx + w, 24, sw - 4),
                Mth.clamp(ty + h, topEdge + 24, sh - 4)
        );
    }

    @Nullable
    private static Rect getRamWidgetRect(Minecraft mc) {
        int[] b = SandevistanBars.getPanelBounds(mc);
        if (b == null || b.length < 4) return null;
        return new Rect(b[0], b[1], b[2], b[3]);
    }

    private static void drawScanRingUi(GuiGraphicsExtractor g, int cx, int cy, int r, int rgb, float flick, long now) {
        int scanY = cy - r + (int) ((now / 22L) % Math.max(1, r * 2));
        g.fill(cx - r, scanY, cx + r, scanY + 1, HoloUi.argb(0.75F * flick, rgb));
        int corner = HoloUi.argb(0.85F * flick, rgb);
        int len = 7;
        g.fill(cx - r, cy - r, cx - r + len, cy - r + 1, corner);
        g.fill(cx - r, cy - r, cx - r + 1, cy - r + len, corner);
        g.fill(cx + r - len, cy - r, cx + r, cy - r + 1, corner);
        g.fill(cx + r - 1, cy - r, cx + r, cy - r + len, corner);
        g.fill(cx - r, cy + r - 1, cx - r + len, cy + r, corner);
        g.fill(cx - r, cy + r - len, cx - r + 1, cy + r, corner);
        g.fill(cx + r - len, cy + r - 1, cx + r, cy + r, corner);
        g.fill(cx + r - 1, cy + r - len, cx + r, cy + r, corner);
    }

    private static void drawGlitchWarpSlices(GuiGraphicsExtractor g, int cx, int cy, int r, long now, float flick) {
        int mag = HoloUi.argb(0.75F * flick, CapriDialogueManager.MAGENTA);
        int grn = HoloUi.argb(0.70F * flick, CapriDialogueManager.NEON_GREEN);
        for (int i = -2; i <= 2; i++) {
            int sy = cy + i * 7 + (int) (((now / 35L + i * 7L) % 5L) - 2);
            int off = (int) (((now / 25L + i * 13L) % 15L) - 7);
            g.fill(cx - r + off, sy, cx + r + off, sy + 2, (i % 2 == 0) ? mag : grn);
        }
    }

    private static void blitRotatedSprite(GuiGraphicsExtractor g, Identifier tex, float centerX, float centerY,
                                          int size, float angleRad, boolean flipX, int argb) {
        g.pose().pushMatrix();
        g.pose().translate(centerX, centerY);
        if (Math.abs(angleRad) > 0.001F) {
            g.pose().rotate(angleRad);
        }
        if (flipX) {
            g.pose().scale(-1.0F, 1.0F);
        }
        int half = size / 2;
        g.blit(RenderPipelines.GUI_TEXTURED, tex, -half, -half, 0.0F, 0.0F,
                size, size, CapriSprites.TEX_W, CapriSprites.TEX_H,
                CapriSprites.TEX_W, CapriSprites.TEX_H, argb);
        g.pose().popMatrix();
    }
}
