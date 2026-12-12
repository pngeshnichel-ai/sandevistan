package com.smi7i.sandevistan.client.mob;

import com.smi7i.sandevistan.client.mob.smasher.AdamSmasherRenderer;
import com.smi7i.sandevistan.client.mob.smasher.SmasherMissileRenderer;
import com.smi7i.sandevistan.mob.ModEntities;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;

/**
 * Регистрация клиентских рендереров мобов Cyberpunk 2077, финального босса Адама Смэшера и снарядов.
 */
public final class ModEntitiesClient {
    private ModEntitiesClient() {}

    public static void init() {
        EntityRendererRegistry.register(ModEntities.MAELSTROM_GANGER, MaelstromGangerRenderer::new);
        EntityRendererRegistry.register(ModEntities.ARASAKA_OPERATIVE, ArasakaOperativeRenderer::new);
        EntityRendererRegistry.register(ModEntities.CYBERPSYCHO, CyberpsychoRenderer::new);
        EntityRendererRegistry.register(ModEntities.RIPPERDOC_NPC, RipperdocNpcRenderer::new);
        EntityRendererRegistry.register(ModEntities.ARASAKA_BOLT, ArasakaBoltRenderer::new);
        EntityRendererRegistry.register(ModEntities.ADAM_SMASHER, AdamSmasherRenderer::new);
        EntityRendererRegistry.register(ModEntities.SMASHER_MISSILE, SmasherMissileRenderer::new);

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            CyberpsychoRenderer.clearTrails();
            ArasakaOperativeRenderer.clearTrails();
            AdamSmasherRenderer.clearTrails();
            MobPlsArmLayer.clearAnims();
        });
    }
}
