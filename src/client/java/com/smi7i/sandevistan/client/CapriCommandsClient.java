package com.smi7i.sandevistan.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CyberdeckServer;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

/**
 * Интерактивный ввод и клиентские команды для общения с Капри:
 * 1. Клавиша [H] — открывает компактное поле ввода прямо под спрайтом Капри;
 * 2. Перехват «@капри ...» и «@capri ...» в чате строго на клиенте (не уходит в общий чат);
 * 3. Клиентские команды /capri ask <вопрос>, /capri test и /capri config url|key|model|offline|status.
 */
public final class CapriCommandsClient {
    public static KeyMapping CHAT_KEY;
    public static KeyMapping RADIAL_KEY;

    private CapriCommandsClient() {}

    public static void init(KeyMapping.Category category) {
        CapriConfig.load();

        CHAT_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.capri_chat", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));
        RADIAL_KEY = KeyMappingHelper.registerKeyMapping(
                new KeyMapping("key.sandevistan.capri_radial", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, category));

        ClientTickEvents.END_CLIENT_TICK.register(mc -> {
            if (mc.player == null) return;
            if (CHAT_KEY != null) {
                while (CHAT_KEY.consumeClick()) {
                    if (mc.gui.screen() == null && !mc.player.isSpectator()
                            && CyberdeckServer.hasCapri(mc.player)
                            && !ClientSandevistanState.psychosis()) {
                        // Строго ДО открытия окна ввода захватываем чистый кадр экрана (без перекрытия окном диалога)
                        CompletableFuture<String> screenshotFuture = CapriAiBrain.captureScreenAsync(mc);
                        mc.gui.setScreen(new CapriPromptScreen(screenshotFuture));
                    }
                }
            }
            if (RADIAL_KEY != null) {
                while (RADIAL_KEY.consumeClick()) {
                    if (mc.gui.screen() == null && !mc.player.isSpectator()
                            && CyberdeckServer.hasCapri(mc.player)
                            && !ClientSandevistanState.psychosis()) {
                        mc.gui.setScreen(new CapriRadialMenuScreen());
                    }
                }
            }
        });

        ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player == null || !CyberdeckServer.hasCapri(mc.player)) return true;
            String trimmed = message == null ? "" : message.trim();
            String lower = trimmed.toLowerCase(Locale.ROOT);
            String question = null;
            if (lower.startsWith("@капри ")) {
                question = trimmed.substring(7).trim();
            } else if (lower.startsWith("@capri ")) {
                question = trimmed.substring(7).trim();
            } else if (lower.equals("@капри") || lower.equals("@capri")) {
                question = lower.equals("@капри") ? "привет" : "hey";
            }
            if (question != null) {
                CapriDialogueManager.askCapri(question);
                return false;
            }
            return true;
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) -> {
            dispatcher.register(
                    ClientCommands.literal("capri")
                            .then(ClientCommands.literal("ask")
                                    .then(ClientCommands.argument("question", StringArgumentType.greedyString())
                                            .executes(ctx -> {
                                                String q = StringArgumentType.getString(ctx, "question");
                                                CapriDialogueManager.askCapri(q);
                                                return 1;
                                            })))
                            .then(ClientCommands.literal("scan")
                                    .then(ClientCommands.literal("clear")
                                            .executes(ctx -> {
                                                CapriRadarClient.clear();
                                                sendLocalChat("§d[CAPRI RADAR]§r " + Component.translatable("capri.sandevistan.cmd.scan_cleared").getString());
                                                return 1;
                                            }))
                                    .then(ClientCommands.argument("target", StringArgumentType.word())
                                            .executes(ctx -> {
                                                String target = StringArgumentType.getString(ctx, "target");
                                                CapriRadarClient.requestScan(target, 32);
                                                return 1;
                                            })
                                            .then(ClientCommands.argument("radius", IntegerArgumentType.integer(12, 44))
                                                    .executes(ctx -> {
                                                        String target = StringArgumentType.getString(ctx, "target");
                                                        int r = IntegerArgumentType.getInteger(ctx, "radius");
                                                        CapriRadarClient.requestScan(target, r);
                                                        return 1;
                                                    }))))
                            .then(ClientCommands.literal("test")
                                    .executes(ctx -> {
                                        CapriAiBrain.runDiagnosticTest(CapriCommandsClient::sendLocalChat);
                                        return 1;
                                    }))
                            .then(ClientCommands.literal("clear")
                                    .executes(ctx -> {
                                        CapriAiBrain.clearHistory();
                                        String notice = Component.translatable("capri.sandevistan.cmd.memory_cleared").getString();
                                        sendLocalChat("§d[CAPRI]§r " + notice);
                                        CapriDialogueManager.showConfigNotice(notice, CapriEmotion.WINK);
                                        return 1;
                                    }))
                            .then(ClientCommands.literal("url")
                                    .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                            .executes(ctx -> setApiUrl(StringArgumentType.getString(ctx, "value")))))
                            .then(ClientCommands.literal("key")
                                    .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                            .executes(ctx -> setApiKey(StringArgumentType.getString(ctx, "value")))))
                            .then(ClientCommands.literal("model")
                                    .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                            .executes(ctx -> setApiModel(StringArgumentType.getString(ctx, "value")))))
                            .then(ClientCommands.literal("config")
                                    .then(ClientCommands.literal("url")
                                            .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                                    .executes(ctx -> setApiUrl(StringArgumentType.getString(ctx, "value")))))
                                    .then(ClientCommands.literal("key")
                                            .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                                    .executes(ctx -> setApiKey(StringArgumentType.getString(ctx, "value")))))
                                    .then(ClientCommands.literal("model")
                                            .then(ClientCommands.argument("value", StringArgumentType.greedyString())
                                                    .executes(ctx -> setApiModel(StringArgumentType.getString(ctx, "value")))))
                                    .then(ClientCommands.literal("offline")
                                            .executes(ctx -> {
                                                CapriConfig cfg = CapriConfig.get();
                                                cfg.apiConfigured = false;
                                                cfg.apiKey = "";
                                                CapriConfig.save();
                                                String notice = Component.translatable("capri.sandevistan.cmd.offline").getString();
                                                sendLocalChat("§d[CAPRI]§r " + notice);
                                                CapriDialogueManager.showConfigNotice(notice, CapriEmotion.WINK);
                                                return 1;
                                            }))
                                    .then(ClientCommands.literal("status")
                                            .executes(ctx -> {
                                                CapriConfig cfg = CapriConfig.get();
                                                String mode = cfg.shouldUseLlm() ? ("LLM: " + cfg.model) : "OFFLINE";
                                                String notice = Component.translatable("capri.sandevistan.cmd.status", mode).getString();
                                                sendLocalChat("§d[CAPRI]§r " + notice + " §7| URL: " + cfg.apiUrl
                                                        + " | Key: " + CapriAiBrain.maskApiKey(cfg.apiKey));
                                                CapriDialogueManager.showConfigNotice(notice, CapriEmotion.SMIRK);
                                                return 1;
                                            })))
            );
        });
    }

    private static int setApiUrl(String raw) {
        String v = CapriAiBrain.normalizeEndpointUrl(raw);
        CapriConfig cfg = CapriConfig.get();
        cfg.apiUrl = v;
        cfg.apiConfigured = !v.isBlank();
        CapriConfig.save();
        String notice = Component.translatable("capri.sandevistan.cmd.url_set", v).getString();
        sendLocalChat("§d[CAPRI]§r " + notice);
        CapriDialogueManager.showConfigNotice(notice, CapriEmotion.WINK);
        return 1;
    }

    private static int setApiKey(String raw) {
        String v = raw.trim();
        CapriConfig cfg = CapriConfig.get();
        cfg.apiKey = (v.equalsIgnoreCase("none") || v.equalsIgnoreCase("clear")) ? "" : v;
        cfg.apiConfigured = !cfg.apiKey.isBlank()
                || (cfg.apiUrl != null && (cfg.apiUrl.contains("localhost") || cfg.apiUrl.contains("127.0.0.1")));
        CapriConfig.save();
        String notice = Component.translatable("capri.sandevistan.cmd.key_set").getString();
        sendLocalChat("§d[CAPRI]§r " + notice + " §7(" + CapriAiBrain.maskApiKey(cfg.apiKey) + ")");
        CapriDialogueManager.showConfigNotice(notice, CapriEmotion.STEALTH);
        return 1;
    }

    private static int setApiModel(String raw) {
        String v = raw.trim();
        CapriConfig cfg = CapriConfig.get();
        cfg.model = v;
        CapriConfig.save();
        String notice = Component.translatable("capri.sandevistan.cmd.model_set", v).getString();
        sendLocalChat("§d[CAPRI]§r " + notice);
        CapriDialogueManager.showConfigNotice(notice, CapriEmotion.SMIRK);
        return 1;
    }

    private static void sendLocalChat(String message) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.sendSystemMessage(Component.literal(message));
        }
    }
}
