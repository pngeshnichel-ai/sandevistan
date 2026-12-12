package com.smi7i.sandevistan;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

public class ModAttachments {
    public static final AttachmentType<ItemStack> IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    // Видно всем игрокам рядом: имплант рисуется у владельца на спине.
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );
    public static final AttachmentType<ItemStack> HEAD_IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "head_implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    public static final AttachmentType<ItemStack> ARMS_IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "arms_implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    public static final AttachmentType<ItemStack> LEGS_IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "legs_implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    public static final AttachmentType<ItemStack> SKIN_IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "skin_implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    public static final AttachmentType<ItemStack> SKELETON_IMPLANT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "skeleton_implant"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    /** Быстрый слот расходников на клавишу [X] (Иммуноблокатор, Максдок, Отскок). */
    public static final AttachmentType<ItemStack> CONSUMABLE_SLOT = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "consumable_slot"),
            builder -> builder
                    .persistent(ItemStack.OPTIONAL_CODEC)
                    .initializer(() -> ItemStack.EMPTY)
                    .copyOnDeath()
                    .syncWith(ItemStack.OPTIONAL_STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    /** Общий кулдаун быстрого слота расходников [X] в тиках. */
    public static final AttachmentType<Integer> CONSUMABLE_COOLDOWN = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "consumable_cooldown"),
            builder -> builder
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static int consumableCooldown(net.minecraft.world.entity.Entity entity) {
        if (entity == null) return 0;
        Integer v = entity.getAttached(CONSUMABLE_COOLDOWN);
        return v != null ? v : 0;
    }

    /** Постоянный бонус к базовому лимиту вместимости киберпрограмм от «Ядра киберскелета Смэшера». */
    public static final AttachmentType<Integer> SMASHER_CORE_BONUS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "smasher_core_bonus"),
            builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .initializer(() -> 0)
                    .copyOnDeath()
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static int smasherCoreBonus(net.minecraft.world.entity.Entity entity) {
        if (entity == null) return 0;
        Integer v = entity.getAttached(SMASHER_CORE_BONUS);
        return v != null ? Math.max(0, v) : 0;
    }

    /** Активен ли энергощит «Когнитивной сетки» (Кибердека + RAM < 50%). */
    public static final AttachmentType<Boolean> COGNITIVE_SHIELD_ACTIVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "cognitive_shield_active"),
            builder -> builder
                    .initializer(() -> false)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    public static boolean isCognitiveShieldActive(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(COGNITIVE_SHIELD_ACTIVE));
    }

    /** Остаток времени действия баффа Иммуноблокатора в тиках (до 1200 = 60с). */
    public static final AttachmentType<Integer> IMMUNOBLOCKER_TICKS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "immunoblocker_ticks"),
            builder -> builder
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    /** Критическая перегрузка Экспериментального Сандевистана Дэвида (кровотечение из носа и помехи). */
    public static final AttachmentType<Boolean> DAVID_OVERLOAD = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "david_overload"),
            builder -> builder
                    .initializer(() -> false)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    public static int immunoblockerTicks(net.minecraft.world.entity.Entity entity) {
        Integer v = entity.getAttached(IMMUNOBLOCKER_TICKS);
        return v != null ? v : 0;
    }

    public static boolean isDavidOverload(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(DAVID_OVERLOAD));
    }

    /** Прогрессия навыков игрока (Street Cred, очки навыков и прокачанные узлы древа). */
    public static final AttachmentType<PerkData> PERKS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "perks"),
            builder -> builder
                    .persistent(PerkData.CODEC)
                    .initializer(() -> PerkData.EMPTY)
                    .copyOnDeath()
                    .syncWith(PerkData.STREAM_CODEC, AttachmentSyncPredicate.all())
    );

    /** Оставшиеся тики боевой ярости ульты «Бегущий по краю» (Edgerunner Fury). */
    public static final AttachmentType<Integer> EDGERUNNER_FURY_TICKS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "edgerunner_fury_ticks"),
            builder -> builder
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static int edgerunnerFuryTicks(net.minecraft.world.entity.Entity entity) {
        Integer v = entity.getAttached(EDGERUNNER_FURY_TICKS);
        return v != null ? v : 0;
    }

    /** Игрок «стал» костюмом-мехом (сел в него по ПКМ). Видно всем — по этому флагу рисуется костюм и прячутся руки/ноги. */
    public static final AttachmentType<Boolean> MECH = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech"),
            builder -> builder
                    .persistent(com.mojang.serialization.Codec.BOOL)
                    .initializer(() -> false)
                    // Без copyOnDeath: смерть снимает костюм.
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    /** Сколько тиков ещё может прожить игрок в костюме (20 = 1 секунда); 0 — медленно умирает. Не синхронизируется — владельцу шлём MechStatePayload. */
    public static final AttachmentType<Integer> MECH_TICKS = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_ticks"),
            builder -> builder.persistent(com.mojang.serialization.Codec.INT).initializer(() -> 0)
    );

    /** Сколько уколов жидкости осталось в шприцах костюма (из 5). Видно всем — по нему рисуется уровень жидкости. */
    public static final AttachmentType<Integer> MECH_DOSES = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_doses"),
            builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    /** Сколько «стадий» повреждений костюм уже прошёл (0..6): от него отваливаются куски и конечности. Видно всем. */
    public static final AttachmentType<Integer> MECH_LOST = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_lost"),
            builder -> builder
                    .persistent(com.mojang.serialization.Codec.INT)
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    /** Игровое время начала атаки костюма (0 — не атакует). Видно всем — по нему все проигрывают анимацию атаки. */
    public static final AttachmentType<Long> MECH_ATTACK_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_attack_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** Скорость текущей атаки костюма: 1 — обычная, 2 — с Сандевистаном (в 2 раза быстрее). Видно всем. */
    public static final AttachmentType<Integer> MECH_ATTACK_SPEED = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_attack_speed"),
            builder -> builder
                    .initializer(() -> 1)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    /** Игровое время посадки в костюм (0 — не садится). Видно всем — по нему проигрывается анимация посадки. */
    public static final AttachmentType<Long> MECH_EQUIP_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_equip_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** Игровое время начала кат-сцены посадки (0 — нет). Видно всем — по нему рисуется анимация подхода и стука. */
    public static final AttachmentType<Long> MECH_BOARD_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_board_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** Игровое время начала способности «вихрь» (0 — нет). Видно всем — по нему рисуются анимация и эффекты. */
    public static final AttachmentType<Long> MECH_SKILL_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_skill_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** «Метеор»: время нажатия (0 — нет) и время появления в воздухе (0 — ещё летит невидимым). Видно всем. */
    public static final AttachmentType<Long> MECH_METEOR_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_meteor_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );
    /** Гибель в костюме (не «Последний бой»): время начала кат-сцены гибели (0 — нет). Видно всем. */
    public static final AttachmentType<Long> MECH_DEATH_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_death_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** «Магнит»: время начала (0 — нет). Видно всем. */
    public static final AttachmentType<Long> MECH_PUSH_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_push_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** «Сингулярность»: время начала и время выстрела (0 — ещё наводится). Видно всем. */
    public static final AttachmentType<Long> MECH_SING_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_sing_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );
    public static final AttachmentType<Long> MECH_SING_FIRE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_sing_fire"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );
    public static final AttachmentType<Long> MECH_METEOR_DROP = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_meteor_drop"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** «Последний бой»: игровое время начала (0 — нет). Видно всем — по нему кат-сцена, глитчи со стороны, клоны. */
    public static final AttachmentType<Long> MECH_SHOWDOWN_START = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_showdown_start"),
            builder -> builder
                    .initializer(() -> 0L)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_LONG, AttachmentSyncPredicate.all())
    );

    /** «Последний бой» уже использован в этом костюме (сбрасывается при посадке). */
    public static final AttachmentType<Boolean> MECH_SHOWDOWN_DONE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mech_showdown_done"),
            builder -> builder
                    .initializer(() -> false)
                    .persistent(com.mojang.serialization.Codec.BOOL)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    /** Клинки Богомола разложены (активны). Видно всем игрокам для анимации в 3-м лице. */
    public static final AttachmentType<Boolean> MANTIS_ACTIVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "mantis_active"),
            builder -> builder
                    .initializer(() -> false)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    public static boolean isMantisActive(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(MANTIS_ACTIVE));
    }

    /** Заряд гидравлики Рук гориллы (0..100). Видно всем — по нему усиливается свечение костяшек в 3-м лице. */
    public static final AttachmentType<Integer> GORILLA_CHARGE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "gorilla_charge"),
            builder -> builder
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static int gorillaCharge(net.minecraft.world.entity.Entity entity) {
        Integer v = entity.getAttached(GORILLA_CHARGE);
        return v != null ? v : 0;
    }

    /** Моноструна активирована (нить выпущена из катушек-эмиттеров). Видно всем в 3-м лице. */
    public static final AttachmentType<Boolean> MONOWIRE_ACTIVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_active"),
            builder -> builder
                    .initializer(() -> false)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    /** Заряд энергонити Моноструны (0..100). Пассивно восстанавливается и расходуется при взмахах. */
    public static final AttachmentType<Integer> MONOWIRE_CHARGE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "monowire_charge"),
            builder -> builder
                    .initializer(() -> 100)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static boolean isMonowireActive(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(MONOWIRE_ACTIVE));
    }

    public static int monowireCharge(net.minecraft.world.entity.Entity entity) {
        Integer v = entity.getAttached(MONOWIRE_CHARGE);
        return v != null ? v : 100;
    }

    /** Система запуска снарядов (PLS) открыта (ствол выдвинут из предплечья). Видно всем в 3-м лице. */
    public static final AttachmentType<Boolean> PLS_ACTIVE = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "pls_active"),
            builder -> builder
                    .initializer(() -> false)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.BOOL, AttachmentSyncPredicate.all())
    );

    public static boolean isPlsActive(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(PLS_ACTIVE));
    }

    /** Текущий запас оперативной памяти RAM Кибердеки (-1 — не инициализировано, синхронизируется для HUD и 3D-свечения). */
    public static final AttachmentType<Float> CYBERDECK_RAM = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "cyberdeck_ram"),
            builder -> builder
                    .initializer(() -> -1.0F)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.FLOAT, AttachmentSyncPredicate.all())
    );

    /** Выбранный в Кибердеке быстрый скрипт (ordinal из QuickhackType). */
    public static final AttachmentType<Integer> SELECTED_QUICKHACK = AttachmentRegistry.create(
            Identifier.fromNamespaceAndPath("sandevistan", "selected_quickhack"),
            builder -> builder
                    .initializer(() -> 0)
                    .syncWith(net.minecraft.network.codec.ByteBufCodecs.VAR_INT, AttachmentSyncPredicate.all())
    );

    public static float cyberdeckRam(net.minecraft.world.entity.Entity entity) {
        Float v = entity.getAttached(CYBERDECK_RAM);
        return v != null ? v : -1.0F;
    }

    public static int selectedQuickhack(net.minecraft.world.entity.Entity entity) {
        Integer v = entity.getAttached(SELECTED_QUICKHACK);
        return v != null ? v : 0;
    }

    public static boolean hasMech(net.minecraft.world.entity.Entity entity) {
        return Boolean.TRUE.equals(entity.getAttached(MECH));
    }

    public static void init() {
    }
}
