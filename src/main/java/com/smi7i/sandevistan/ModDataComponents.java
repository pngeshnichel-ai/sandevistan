package com.smi7i.sandevistan;

import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;

/**
 * Регистрация Data Components мода (Fabric 26.2).
 */
public final class ModDataComponents {
    public static final DataComponentType<CyberwareUpgradeData> CYBERWARE_UPGRADE = Registry.register(
            BuiltInRegistries.DATA_COMPONENT_TYPE,
            Sandevistan.id("cyberware_upgrade"),
            DataComponentType.<CyberwareUpgradeData>builder()
                    .persistent(CyberwareUpgradeData.CODEC)
                    .networkSynchronized(CyberwareUpgradeData.STREAM_CODEC)
                    .build()
    );

    private ModDataComponents() {}

    public static void init() {
        // Триггерит статическую регистрацию DataComponentType до создания предметов
    }
}
