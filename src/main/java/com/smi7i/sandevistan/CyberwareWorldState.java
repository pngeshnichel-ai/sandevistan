package com.smi7i.sandevistan;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import org.jetbrains.annotations.Nullable;

/**
 * Глобальное сохраняемое состояние мира (PersistentState / SavedData в MC 26.2):
 * 1) Хранит список уже сгенерированных/найденных уникальных культовых имплантов Edgerunners
 *    («Сандевистан Дэвида», «Ручная пушка Мейна») — каждый может появиться в мире ТОЛЬКО ОДИН РАЗ;
 * 2) Отдельно отслеживает уникальный спавн ИИ-чипа «Капри» (capriSpawned, capriFound, координаты кейса Арасаки).
 */
public final class CyberwareWorldState extends SavedData {
    public static final String ID_SANDEVISTAN_DAVID = "sandevistan_david";
    public static final String ID_PLS_MAINE = "pls_maine";
    public static final List<String> ALL_UNIQUE_EDGERUNNERS = List.of(
            ID_SANDEVISTAN_DAVID,
            ID_PLS_MAINE
    );

    public static final Codec<CyberwareWorldState> CODEC = RecordCodecBuilder.create(inst -> inst.group(
            Codec.STRING.listOf().optionalFieldOf("claimed_unique_implants", List.of())
                    .forGetter(s -> new ArrayList<>(s.claimedUniqueImplants)),
            Codec.BOOL.optionalFieldOf("capri_spawned", false)
                    .forGetter(s -> s.capriSpawned),
            Codec.BOOL.optionalFieldOf("capri_found", false)
                    .forGetter(s -> s.capriFound),
            BlockPos.CODEC.optionalFieldOf("capri_stash_pos")
                    .forGetter(s -> Optional.ofNullable(s.capriStashPos))
    ).apply(inst, CyberwareWorldState::new));

    public static final SavedDataType<CyberwareWorldState> TYPE = new SavedDataType<>(
            Sandevistan.id("cyberware_world_state"),
            CyberwareWorldState::new,
            CODEC,
            null
    );

    private final Set<String> claimedUniqueImplants;
    private boolean capriSpawned;
    private boolean capriFound;
    @Nullable
    private BlockPos capriStashPos;

    public CyberwareWorldState() {
        this.claimedUniqueImplants = new HashSet<>();
        this.capriSpawned = false;
        this.capriFound = false;
        this.capriStashPos = null;
    }

    private CyberwareWorldState(List<String> claimed, boolean capriSpawned, boolean capriFound, Optional<BlockPos> capriPos) {
        this.claimedUniqueImplants = new HashSet<>(claimed);
        this.capriSpawned = capriSpawned;
        this.capriFound = capriFound;
        this.capriStashPos = capriPos.orElse(null);
    }

    public static CyberwareWorldState get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean isUniqueClaimed(String id) {
        return claimedUniqueImplants.contains(id);
    }

    /** Атомарно резервирует уникальный культовый имплант Edgerunners. Возвращает false, если уже выдан в мире. */
    public boolean tryClaimUniqueImplant(String id) {
        if (claimedUniqueImplants.add(id)) {
            setDirty();
            return true;
        }
        return false;
    }

    /** Помечает уникальный имплант как уже существующий в мире (например, если взят игроком). */
    public void markUniqueClaimed(String id) {
        if (claimedUniqueImplants.add(id)) {
            setDirty();
        }
    }

    /**
     * Выбирает случайный ещё НЕ заспавненный культовый имплант Edgerunners, атомарно резервирует его
     * в World PersistentState и возвращает готовый ItemStack (Ур. 5++ / Культовое).
     * Если все культовые импланты уже выданы в этом мире — возвращает ItemStack.EMPTY.
     */
    public ItemStack claimNextUniqueEdgerunner(RandomSource random) {
        List<String> available = new ArrayList<>();
        for (String id : ALL_UNIQUE_EDGERUNNERS) {
            if (!claimedUniqueImplants.contains(id)) {
                available.add(id);
            }
        }
        if (available.isEmpty()) return ItemStack.EMPTY;

        String chosen = available.get(random.nextInt(available.size()));
        if (!tryClaimUniqueImplant(chosen)) return ItemStack.EMPTY;

        return createUniqueStack(chosen);
    }

    public static ItemStack createUniqueStack(String id) {
        ItemStack stack = switch (id) {
            case ID_SANDEVISTAN_DAVID -> new ItemStack(ModItems.SANDEVISTAN_DAVID);
            case ID_PLS_MAINE -> new ItemStack(ModItems.PLS_MAINE);
            default -> ItemStack.EMPTY;
        };
        if (!stack.isEmpty()) {
            CyberwareUpgradeData data = CyberwareUpgradeHelper.buildData(stack, CyberwareTier.TIER_5_PLUS_PLUS, true);
            stack.set(ModDataComponents.CYBERWARE_UPGRADE, data);
        }
        return stack;
    }

    @Nullable
    public static String uniqueIdOf(ItemStack stack) {
        if (stack == null || stack.isEmpty()) return null;
        if (stack.is(ModItems.SANDEVISTAN_DAVID)) return ID_SANDEVISTAN_DAVID;
        if (stack.is(ModItems.PLS_MAINE)) return ID_PLS_MAINE;
        return null;
    }

    public boolean isCapriSpawned() {
        return capriSpawned;
    }

    public boolean isCapriFound() {
        return capriFound;
    }

    @Nullable
    public BlockPos getCapriStashPos() {
        return capriStashPos;
    }

    public void markCapriSpawned(BlockPos pos) {
        this.capriSpawned = true;
        this.capriStashPos = pos.immutable();
        setDirty();
    }

    public void markCapriFound() {
        if (!this.capriFound || !this.capriSpawned) {
            this.capriFound = true;
            this.capriSpawned = true;
            setDirty();
        }
    }
}
