package com.smi7i.sandevistan.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.smi7i.sandevistan.Sandevistan;
import java.io.Reader;
import java.io.Writer;
import java.nio.file.Files;
import java.nio.file.Path;
import net.fabricmc.loader.api.FabricLoader;

/**
 * Конфиг ИИ-чипа «Капри»: файл config/sandevistan-capri.json.
 * Поддерживает любой OpenAI-compatible endpoint (локальный Ollama, Groq, OpenRouter и др.).
 * Если apiConfigured == false (или нет подключения), автоматически работает умный офлайн-режим.
 */
public final class CapriConfig {
    public String apiUrl = "http://localhost:11434/v1/chat/completions";
    public String apiKey = "";
    public String model = "llama3.2";
    /** Включается автоматически при задании url/key через /capri config или при непустом apiKey в файле. */
    public boolean apiConfigured = false;
    public int timeoutSeconds = 12;

    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static CapriConfig instance;

    public static CapriConfig get() {
        if (instance == null) load();
        return instance;
    }

    public static Path path() {
        return FabricLoader.getInstance().getConfigDir().resolve("sandevistan-capri.json");
    }

    public boolean shouldUseLlm() {
        if (apiUrl == null || apiUrl.isBlank()) return false;
        if (apiKey != null && !apiKey.isBlank()) return true;
        return apiConfigured;
    }

    public static void load() {
        try {
            Path p = path();
            if (Files.exists(p)) {
                try (Reader r = Files.newBufferedReader(p)) {
                    instance = GSON.fromJson(r, CapriConfig.class);
                }
            } else {
                instance = new CapriConfig();
                save();
            }
        } catch (Exception e) {
            Sandevistan.LOGGER.warn("Capri: failed to read sandevistan-capri.json, using defaults", e);
        }
        if (instance == null) instance = new CapriConfig();
        if (instance.apiUrl == null) instance.apiUrl = "http://localhost:11434/v1/chat/completions";
        if (instance.apiKey == null) instance.apiKey = "";
        if (instance.model == null || instance.model.isBlank()) instance.model = "llama3.2";
        if (instance.timeoutSeconds < 3 || instance.timeoutSeconds > 45) instance.timeoutSeconds = 12;
    }

    public static void save() {
        try {
            Path p = path();
            if (p.getParent() != null) Files.createDirectories(p.getParent());
            try (Writer w = Files.newBufferedWriter(p)) {
                GSON.toJson(get(), w);
            }
        } catch (Exception e) {
            Sandevistan.LOGGER.warn("Capri: failed to save sandevistan-capri.json", e);
        }
    }
}
