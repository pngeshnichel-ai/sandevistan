package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.smi7i.sandevistan.ActionPayload;
import com.smi7i.sandevistan.CyberwareMenu;
import com.smi7i.sandevistan.ModAttachments;
import com.smi7i.sandevistan.ModItems;
import com.smi7i.sandevistan.OpenCyberwarePayload;
import com.smi7i.sandevistan.StatePayload;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

public class SandevistanInputClient implements ClientModInitializer {
    public static KeyMapping TOGGLE;
    /** Клавиша «Дефрагментации памяти» (очистка ячейки киберпсихоза), по умолчанию N. */
    public static KeyMapping DEFRAG;
    /** Открыть меню Кибердеки (установка и просмотр имплантов), по умолчанию K. */
    public static KeyMapping OPEN_CYBERWARE;
    /** Открыть настройки мода (по умолчанию не назначена; ещё есть кнопка в ModMenu). */
    public static KeyMapping SETTINGS;
    /** Быстрый слот расходников (ингалятор Максдок / Отскок / Иммуноблокатор), по умолчанию X. */
    public static KeyMapping USE_CONSUMABLE;
    private boolean prevDown;
    private boolean prevAcrobatJump;
    private int acrobatDashCd;

    @Override
    public void onInitializeClient() {
        KeyMapping.Category category =
                KeyMapping.Category.register(Identifier.fromNamespaceAndPath("sandevistan", "main"));
        TOGGLE = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.toggle", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_V, category));
        DEFRAG = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.defrag", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_N, category));
        OPEN_CYBERWARE = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.open_cyberware", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_K, category));
        USE_CONSUMABLE = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.use_consumable", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, category));
        MenuScreens.register(CyberwareMenu.TYPE, CyberwareScreen::new);
        net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
                com.smi7i.sandevistan.ModBlocks.ARASAKA_CASE_BE, ArasakaCaseRenderer::new);
        KiroshiClient.init(category);
        CyberdeckClient.init(category);
        CapriDialogueManager.init();
        CapriCommandsClient.init(category);
        CapriHoloRenderer.init();
        com.smi7i.sandevistan.client.mech.MechClient.init(category); // костюм-мех: клавиша B, отрисовка, подсказка
        com.smi7i.sandevistan.client.mob.ModEntitiesClient.init(); // рендереры мобов Cyberpunk 2077 (Мальстрём, Арасака, Киберпсих, Рипердок)
        SETTINGS = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.settings", InputConstants.Type.KEYSYM, InputConstants.UNKNOWN.getValue(), category));

        ClientPlayNetworking.registerGlobalReceiver(StatePayload.TYPE,
                (payload, context) -> ClientSandevistanState.update(payload.active(), payload.ticksLeft(), payload.streak(),
                        payload.overheatTicks(), payload.psychosisTicks(), payload.defragTicks()));
        ClientPlayNetworking.registerGlobalReceiver(com.smi7i.sandevistan.PerkSyncPayload.TYPE, (payload, context) -> {
            var player = Minecraft.getInstance().player;
            if (player != null) {
                player.setAttached(ModAttachments.PERKS, payload.data());
            }
            switch (payload.eventKind()) {
                case com.smi7i.sandevistan.PerkSyncPayload.EVENT_CRED_LEVEL_UP ->
                        HoloToast.show(Component.translatable("hud.sandevistan.toast.rep_up.title").getString(),
                                () -> Component.translatable("hud.sandevistan.toast.rep_up.sub").getString(), 0x2CE8F5);
                case com.smi7i.sandevistan.PerkSyncPayload.EVENT_BLOOD_DANCE_RESET -> {
                    MantisBladesClient.resetLungeCooldown();
                    HoloToast.show(Component.translatable("hud.sandevistan.toast.blood_dance.title").getString(),
                            () -> Component.translatable("hud.sandevistan.toast.blood_dance.sub").getString(), 0xFF3548);
                }
                case com.smi7i.sandevistan.PerkSyncPayload.EVENT_OVERCLOCK_FLASH ->
                        SandevistanGlitchHud.triggerOverclockFlash(18);
                case com.smi7i.sandevistan.PerkSyncPayload.EVENT_EDGERUNNER_FURY ->
                        HoloToast.show(Component.translatable("hud.sandevistan.toast.edgerunner_fury.title").getString(),
                                () -> Component.translatable("hud.sandevistan.toast.edgerunner_fury.sub").getString(), 0xF5C838);
                default -> {}
            }
        });

        ClientPlayNetworking.registerGlobalReceiver(com.smi7i.sandevistan.OpenRipperdocPayload.TYPE,
                (payload, context) -> Minecraft.getInstance().gui.setScreen(new RipperdocScreen()));
        CyberwareTooltipClient.init();
        SandevistanHud.init();
        PsychosisController.init();
        ImplantBackLayer.init();
        MantisBladesLayer.init();
        GorillaArmsLayer.init();
        MonowireLayer.init();
        PlsArmsLayer.init();
        SandevistanBars.init();
        ImplantSlotsHud.init();
        SlowMotionClient.init();
        ClientZones.init();
        PlayerFreeze.init();
        PsychosisSoul.init();
        SandevistanSounds.init();
        SandevistanFlash.init();
        SandevistanCooldownPopup.init();
        Holo3D.init();
        HitBurst.init();
        com.smi7i.sandevistan.client.compat.EmfCompat.init();
        SandevistanAfterimages.init();
        SandevistanGlitchHud.init();
        FortifiedAnklesClient.init();
        LeeroyLigamentClient.init(category);
        MantisBladesClient.init(category);
        GorillaArmsClient.init();
        MonowireClient.init();
        PlsClient.init(category);
        SandevistanHudDistortion.init();
        SandevWelcomeScreen.register();

        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> ClientSandevistanState.reset());
    }

    private void tick(Minecraft client) {
        if (client.player == null) {
            ClientSandevistanState.holdTicks = 0;
            prevDown = false;
            ClientSandevistanState.tickVisuals();
            return;
        }

        boolean hasImplant = com.smi7i.sandevistan.SandevistanManager.hasAnySandevistan(client.player);
        boolean isDavid = com.smi7i.sandevistan.SandevistanManager.hasDavidSandevistan(client.player);
        boolean down = TOGGLE.isDown() && client.gui.screen() == null;

        if (ClientSandevistanState.psychosis()) {
            // Во время приступа имплант не слушается.
            ClientSandevistanState.holdTicks = 0;
        } else if (isDavid) {
            // Экспериментальный «Сандевистан» Дэвида: мгновенный переключаемый режим по нажатию V (без удержания)
            ClientSandevistanState.holdTicks = 0;
            if (down && !prevDown) {
                if (ClientSandevistanState.active) {
                    ClientPlayNetworking.send(new ActionPayload(1));
                } else if (!ClientSandevistanState.recharging()) {
                    ClientPlayNetworking.send(new ActionPayload(0));
                }
            }
        } else if (!ClientSandevistanState.active && ClientSandevistanState.recharging()) {
            // Остывает: ничего не заряжается и не зеленеет — только окошко ошибки при нажатии.
            ClientSandevistanState.holdTicks = 0;
            if (down && !prevDown && hasImplant) {
                SandevistanCooldownPopup.show();
            }
        } else if (ClientSandevistanState.active) {
            // Уже работает: новое нажатие V выключает имплант.
            ClientSandevistanState.holdTicks = 0;
            if (down && !prevDown) {
                ClientPlayNetworking.send(new ActionPayload(1));
            }
        } else if (down && hasImplant) {
            ClientSandevistanState.holdTicks++;
            if (ClientSandevistanState.holdTicks == ClientSandevistanState.HOLD_TICKS) {
                ClientPlayNetworking.send(new ActionPayload(0));
            }
        } else {
            ClientSandevistanState.holdTicks = 0;
        }
        prevDown = down;

        while (SETTINGS.consumeClick()) {
            client.gui.setScreen(new SandevistanConfigScreen(null));
        }
        while (OPEN_CYBERWARE.consumeClick()) {
            if (client.gui.screen() == null && !client.player.isSpectator()) {
                ClientPlayNetworking.send(new OpenCyberwarePayload());
            }
        }
        while (USE_CONSUMABLE.consumeClick()) {
            if (client.gui.screen() == null && !client.player.isSpectator()
                    && ModAttachments.consumableCooldown(client.player) <= 0) {
                var cons = client.player.getAttachedOrCreate(ModAttachments.CONSUMABLE_SLOT);
                if (!cons.isEmpty() && com.smi7i.sandevistan.QuickConsumableSlot.isQuickConsumable(cons)) {
                    ClientPlayNetworking.send(com.smi7i.sandevistan.UseConsumablePayload.INSTANCE);
                    CapriContextObserver.onQuickConsumableTriggered();
                }
            }
        }
        while (DEFRAG.consumeClick()) {
            if (ClientSandevistanState.defragReady()) {
                client.gui.setScreen(new MemoryDefragScreen());
            } else if (ClientSandevistanState.streak <= 0) {
                HoloToast.show(Component.translatable("hud.sandevistan.toast.memory_ok.title").getString(),
                        () -> Component.translatable("hud.sandevistan.toast.memory_ok.sub").getString(), 0x2AE0C0);
            } else {
                HoloToast.show(Component.translatable("hud.sandevistan.toast.defrag_locked.title").getString(), () -> {
                    int s = (ClientSandevistanState.defragTicks + 19) / 20;
                    return Component.translatable("hud.sandevistan.toast.defrag_locked.sub",
                            String.format(java.util.Locale.ROOT, "%d:%02d", s / 60, s % 60)).getString();
                }, 0xFF3A4A);
            }
        }

        ClientSandevistanState.tickVisuals();

        // Перк Реакции «Акробат»: воздушный рывок (Air Dash, КД 4с) при нажатии пробела или клавиши рывка в полёте
        if (acrobatDashCd > 0) acrobatDashCd--;
        boolean jumpDown = client.options.keyJump.isDown() && client.gui.screen() == null;
        if (jumpDown && !prevAcrobatJump && acrobatDashCd <= 0
                && !client.player.onGround() && !client.player.isInWater() && !client.player.getAbilities().flying
                && !ModAttachments.hasMech(client.player)
                && com.smi7i.sandevistan.PerkManager.has(client.player, com.smi7i.sandevistan.PerkNode.REFLEX_ACROBAT)) {
            acrobatDashCd = 80;
            ClientPlayNetworking.send(new com.smi7i.sandevistan.AcrobatDashPayload());
        }
        prevAcrobatJump = jumpDown;
    }
}