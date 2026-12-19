package com.smi7i.sandevistan.client;

import com.smi7i.sandevistan.CapriEmotion;
import com.smi7i.sandevistan.CyberdeckServer;
import com.smi7i.sandevistan.CyberwareCapacity;
import com.smi7i.sandevistan.CyberwareUpgradeHelper;
import com.smi7i.sandevistan.ImplantSlot;
import com.smi7i.sandevistan.InhalerItem;
import com.smi7i.sandevistan.KatanaItem;
import com.smi7i.sandevistan.ModBlocks;
import com.smi7i.sandevistan.NightCityFoodItem;
import com.smi7i.sandevistan.mob.AdamSmasherEntity;
import com.smi7i.sandevistan.mob.ArasakaOperativeEntity;
import com.smi7i.sandevistan.mob.CyberpsychoEntity;
import com.smi7i.sandevistan.mob.MaelstromGangerEntity;
import com.smi7i.sandevistan.mob.RipperdocNpcEntity;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.animal.bee.Bee;
import net.minecraft.world.entity.animal.chicken.Chicken;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Guardian;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.entity.monster.Witch;
import net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Расширенный контекстный наблюдатель «живой» Капри:
 * - Отслеживает 40+ типов игровых событий (фракции SandevCraft, киберпсихоз 50%/75%/90%+, импланты,
 *   все основные враждебные и мирные мобы ваниллы, шахта/руды/крафт/прочность, время суток, погода,
 *   измерения, биомы, голод, падения, бег, база, возрождение, AFK > 60с);
 * - Выводит все реакции строго в существующий чат/панель {@link CapriDialogueManager} с цифровым пингом
 *   и записью в историю терминала [H];
 * - Хранит кольцевую историю последних 10 реплик (антиповтор) + гибридный онлайн-движок через API /capri.
 */
public final class CapriContextObserver {
    private static final int POLL_INTERVAL_TICKS = 45; // ~2.25 секунды
    private static final long NORMAL_GLOBAL_CD_MS = 18_000L;
    private static final long URGENT_GLOBAL_CD_MS = 5_000L;
    private static final int RECENT_HISTORY_LIMIT = 10;
    private static final int POOL_SIZE = 10;

    private static final Random RNG = new Random();
    private static final Map<String, Long> CATEGORY_CD = new HashMap<>();
    private static final Deque<String> RECENT_KEYS = new ArrayDeque<>(RECENT_HISTORY_LIMIT + 2);

    private static int tickCounter = 0;
    private static long lastGlobalRemarkMs = 0L;
    private static boolean onlineInFlight = false;

    // Отслеживание переходов состояния игрока
    private static boolean prevSandevistanSignal = false;
    private static int lastPsychosisBand = 0; // 0: <50, 1: 50-74, 2: 75-89, 3: 90+/psychosis
    private static final Item[] lastSlotItems = new Item[ImplantSlot.Kind.values().length];
    private static final int[] lastSlotTiers = new int[ImplantSlot.Kind.values().length];
    private static boolean implantsSnapshotReady = false;

    private static ResourceKey<Level> lastDimension = null;
    private static boolean wasDead = false;
    private static boolean prevOnGround = true;
    private static double fallPeakY = Double.NaN;
    private static float prevHealth = -1.0F;
    private static int sprintTicks = 0;

    private static double lastMoveX = Double.NaN;
    private static double lastMoveY = Double.NaN;
    private static double lastMoveZ = Double.NaN;
    private static float lastMoveYaw = Float.NaN;
    private static long lastMovedMs = 0L;
    private static boolean afkTriggeredForPause = false;

    private static Screen lastObservedScreen = null;
    private static Item prevHeldItem = null;
    private static Item prevUsingItem = null;
    private static int prevUseTicksLeft = 0;

    // Отслеживание стадий боя с финальным боссом Адамом Смэшером
    private static final java.util.Set<Integer> SEEN_SMASHER_IDS = new java.util.HashSet<>();
    private static final java.util.Set<Integer> BROKEN_SMASHER_IDS = new java.util.HashSet<>();
    private static final java.util.Set<Integer> DEFEATED_SMASHER_IDS = new java.util.HashSet<>();
    private static boolean prevSmasherCounterSandy = false;

    private CapriContextObserver() {}

    public static void init() {
        ClientTickEvents.END_CLIENT_TICK.register(CapriContextObserver::tick);
    }

    /** Вызывается при нажатии клавиши быстрого расходника [X] (ингалятор или иммуноблокатор). */
    public static void onQuickConsumableTriggered() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null || !player.isAlive() || !CyberdeckServer.hasCapri(player)) return;
        long now = System.currentTimeMillis();
        tryTrigger("inhaler_used", CapriEmotion.SMIRK, true, true, false, 22_000L, now,
                "Игрок только что затянулся ингалятором (Максдок / Отскок) или иммуноблокатором из быстрого слота [X]!",
                "The player just huffed a combat inhaler (MaxDoc / Bounce Back) or immunoblocker from quick slot [X]!");
    }

    public static void reset() {
        tickCounter = 0;
        lastGlobalRemarkMs = 0L;
        onlineInFlight = false;
        prevSandevistanSignal = false;
        lastPsychosisBand = 0;
        implantsSnapshotReady = false;
        for (int i = 0; i < lastSlotItems.length; i++) {
            lastSlotItems[i] = null;
            lastSlotTiers[i] = -1;
        }
        lastDimension = null;
        wasDead = false;
        prevOnGround = true;
        fallPeakY = Double.NaN;
        prevHealth = -1.0F;
        sprintTicks = 0;
        lastMoveX = Double.NaN;
        lastMoveY = Double.NaN;
        lastMoveZ = Double.NaN;
        lastMoveYaw = Float.NaN;
        lastMovedMs = 0L;
        afkTriggeredForPause = false;
        lastObservedScreen = null;
        prevHeldItem = null;
        prevUsingItem = null;
        prevUseTicksLeft = 0;
        SEEN_SMASHER_IDS.clear();
        BROKEN_SMASHER_IDS.clear();
        DEFEATED_SMASHER_IDS.clear();
        prevSmasherCounterSandy = false;
        CATEGORY_CD.clear();
        RECENT_KEYS.clear();
    }

    private static void tick(Minecraft mc) {
        LocalPlayer player = mc.player;
        Level level = mc.level;
        if (player == null || level == null) {
            return;
        }

        // Отслеживание смерти -> возрождения (даже если во время смерти чип не активен)
        if (!player.isAlive()) {
            wasDead = true;
            return;
        }
        if (player.isSpectator()) return;

        if (!CyberdeckServer.hasCapri(player)) {
            prevSandevistanSignal = false;
            implantsSnapshotReady = false;
            return;
        }

        long now = System.currentTimeMillis();
        tickCounter++;

        // 1. Возрождение после смерти
        if (wasDead) {
            wasDead = false;
            lastMovedMs = now;
            if (tryTrigger("respawn_death", CapriEmotion.SMIRK, true, true, false, 30_000L, now,
                    "Игрок только что погиб и возродился — подколи его про перезагрузку биочипа.",
                    "The player just flatlined and respawned — roast them about rebooting the biochip.")) {
                return;
            }
        }

        // 2. Смена измерений (Незер / Энд)
        ResourceKey<Level> curDim = level.dimension();
        if (lastDimension != null && !lastDimension.equals(curDim)) {
            lastDimension = curDim;
            if (curDim.equals(Level.NETHER)) {
                if (tryTrigger("dim_nether", CapriEmotion.EXCITED, true, true, true, 45_000L, now,
                        "Игрок только что зашёл в Нижний мир (Незер), кругом огонь и лава.",
                        "The player just stepped into the Nether — fire, brimstone, and lava everywhere.")) {
                    return;
                }
            } else if (curDim.equals(Level.END)) {
                if (tryTrigger("dim_end", CapriEmotion.GLITCH, true, true, true, 45_000L, now,
                        "Игрок перенёсся в измерение Энд — пустота, обсидиан и эндермены.",
                        "The player just warped into The End — void, obsidian, and endermen.")) {
                    return;
                }
            }
        } else {
            lastDimension = curDim;
        }

        // 3. Установка нового импланта или апгрейд тира у рипердока
        if (checkImplantChanges(player, now)) {
            return;
        }

        // 4. Использование верстака или печки (открытие экрана)
        Screen curScreen = mc.gui.screen();
        if (curScreen != lastObservedScreen) {
            lastObservedScreen = curScreen;
            if (curScreen instanceof CraftingScreen || curScreen instanceof AbstractFurnaceScreen<?>) {
                if (tryTrigger("crafting_station", CapriEmotion.SMIRK, false, false, false, 65_000L, now, null, null)) {
                    return;
                }
            }
        }

        // 5. Трекинг падения (сильный урон от падения)
        if (checkHardFall(player, now)) {
            return;
        }

        // 6. Трекинг бега и AFK (> 60с на месте)
        updateMovementAndAfk(player, now);

        // 6.5. Отслеживание еды/напитков Найт-Сити и экипировки/взмаха катаны
        if (checkFoodAndKatana(player, now)) {
            return;
        }

        // Если открыто полноэкранное меню (кроме верстака/печки выше), дальше мир не сканируем
        if (curScreen != null || CapriDialogueManager.isThinking()) {
            return;
        }

        // 7. Мгновенная реакция на Сандевистан
        boolean sandyNow = ClientSandevistanState.active || ClientZones.anyZone();
        if (sandyNow != prevSandevistanSignal) {
            prevSandevistanSignal = sandyNow;
            if (sandyNow) {
                if (tryTrigger("sandevistan_on", CapriEmotion.EXCITED, false, false, false, 35_000L, now, null, null)) {
                    return;
                }
            } else {
                if (tryTrigger("sandevistan_off", CapriEmotion.SMIRK, false, false, false, 35_000L, now, null, null)) {
                    return;
                }
            }
        }

        // 8. Быстрая проверка острых/экстренных событий каждые 10 тиков (~0.5с)
        if (tickCounter % 10 == 0) {
            if (checkSmasherEvents(player, level, now)) {
                return;
            }
            if (checkUrgentEvents(mc, player, level, now)) {
                return;
            }
        }

        // 9. Полное контекстное сканирование мира каждые ~2.25с
        if (tickCounter % POLL_INTERVAL_TICKS == 0) {
            checkAmbientEvents(mc, player, level, now);
        }
    }

    private static boolean checkImplantChanges(LocalPlayer player, long now) {
        ImplantSlot.Kind[] kinds = ImplantSlot.Kind.values();
        if (!implantsSnapshotReady) {
            for (int i = 0; i < kinds.length; i++) {
                ItemStack st = CyberwareCapacity.getSlotItem(player, kinds[i]);
                lastSlotItems[i] = st.isEmpty() ? null : st.getItem();
                lastSlotTiers[i] = st.isEmpty() ? -1 : CyberwareUpgradeHelper.getTier(st).ordinal();
            }
            implantsSnapshotReady = true;
            return false;
        }

        boolean upgraded = false;
        boolean installed = false;
        String changedName = "";

        for (int i = 0; i < kinds.length; i++) {
            ItemStack st = CyberwareCapacity.getSlotItem(player, kinds[i]);
            Item curItem = st.isEmpty() ? null : st.getItem();
            int curTier = st.isEmpty() ? -1 : CyberwareUpgradeHelper.getTier(st).ordinal();

            if (curItem != null) {
                if (curItem == lastSlotItems[i] && lastSlotTiers[i] >= 0 && curTier > lastSlotTiers[i]) {
                    upgraded = true;
                    changedName = st.getHoverName().getString();
                } else if (curItem != lastSlotItems[i] && curItem != com.smi7i.sandevistan.ModItems.CYBERDECK_CAPRI) {
                    installed = true;
                    changedName = st.getHoverName().getString();
                }
            }
            lastSlotItems[i] = curItem;
            lastSlotTiers[i] = curTier;
        }

        if (upgraded) {
            return tryTrigger("implant_upgraded", CapriEmotion.EXCITED, true, true, false, 18_000L, now,
                    "Игрок только что улучшил киберимплант («" + changedName + "») на новый тир у рипердока!",
                    "The player just upgraded their cyberware (" + changedName + ") to a higher tier at a Ripperdoc!");
        }
        if (installed) {
            return tryTrigger("implant_installed", CapriEmotion.EXCITED, false, true, false, 20_000L, now,
                    "Игрок установил себе новый киберимплант: «" + changedName + "»!",
                    "The player just slotted fresh cyberware: " + changedName + "!");
        }
        return false;
    }

    private static boolean checkHardFall(LocalPlayer player, long now) {
        float hp = player.getHealth();
        if (!player.onGround() && !player.isInWater() && !player.getAbilities().flying) {
            if (Double.isNaN(fallPeakY) || player.getY() > fallPeakY) {
                fallPeakY = player.getY();
            }
        } else {
            if (!prevOnGround && !Double.isNaN(fallPeakY)) {
                double drop = fallPeakY - player.getY();
                if (drop >= 5.5 && prevHealth > 0.0F && hp < prevHealth - 2.5F) {
                    fallPeakY = Double.NaN;
                    prevOnGround = true;
                    prevHealth = hp;
                    return tryTrigger("hard_fall", CapriEmotion.SHOCK, true, false, false, 30_000L, now, null, null);
                }
            }
            fallPeakY = Double.NaN;
        }
        prevOnGround = player.onGround();
        prevHealth = hp;
        return false;
    }

    private static void updateMovementAndAfk(LocalPlayer player, long now) {
        if (player.isSprinting() && !player.isPassenger()) {
            sprintTicks++;
        } else {
            sprintTicks = Math.max(0, sprintTicks - 2);
        }

        double x = player.getX();
        double y = player.getY();
        double z = player.getZ();
        float yaw = player.getYRot();
        if (Double.isNaN(lastMoveX)) {
            lastMoveX = x;
            lastMoveY = y;
            lastMoveZ = z;
            lastMoveYaw = yaw;
            lastMovedMs = now;
            return;
        }
        double dist2 = (x - lastMoveX) * (x - lastMoveX)
                + (y - lastMoveY) * (y - lastMoveY)
                + (z - lastMoveZ) * (z - lastMoveZ);
        if (dist2 > 0.015 || Math.abs(yaw - lastMoveYaw) > 1.5F) {
            lastMoveX = x;
            lastMoveY = y;
            lastMoveZ = z;
            lastMoveYaw = yaw;
            lastMovedMs = now;
            afkTriggeredForPause = false;
        }
    }

    private static boolean checkUrgentEvents(Minecraft mc, LocalPlayer player, Level level, long now) {
        if (now - lastGlobalRemarkMs < URGENT_GLOBAL_CD_MS) return false;

        // 1. Варден рядом (максимальная тревога)
        if (!level.getEntitiesOfClass(Warden.class, player.getBoundingBox().inflate(24.0), Entity::isAlive).isEmpty()) {
            return tryTrigger("mob_warden", CapriEmotion.GLITCH, true, true, true, 50_000L, now,
                    "Прямо рядом с игроком пробудился Варден — смертельный монстр глубин!",
                    "A Warden just emerged near the player — lethal deep-dark apex predator!");
        }

        // 2. Крипер за спиной или совсем вплотную
        List<Creeper> creepers = level.getEntitiesOfClass(Creeper.class,
                player.getBoundingBox().inflate(9.5), e -> e.isAlive() && !e.isInvisible());
        if (!creepers.isEmpty()) {
            Vec3 look = player.getLookAngle().multiply(1.0, 0.0, 1.0).normalize();
            for (Creeper c : creepers) {
                double d2 = c.distanceToSqr(player);
                Vec3 toC = c.position().subtract(player.position()).multiply(1.0, 0.0, 1.0);
                boolean behind = toC.lengthSqr() > 0.04 && look.dot(toC.normalize()) < -0.15;
                if (behind || d2 < 28.0) {
                    return tryTrigger("creeper_behind", CapriEmotion.SHOCK, true, true, false, 28_000L, now,
                            "Прямо за спиной игрока подкрадывается крипер!",
                            "A Creeper is sneaking right behind the player's back!");
                }
            }
        }

        // 3. Подожжённый ТНТ рядом
        if (!level.getEntitiesOfClass(PrimedTnt.class, player.getBoundingBox().inflate(12.0)).isEmpty()) {
            return tryTrigger("primed_tnt", CapriEmotion.SHOCK, true, false, false, 22_000L, now, null, null);
        }

        // 4. Киберпсихоз: 3 отдельные ступени (50%, 75%, 90%+)
        int loadPct = (CyberwareCapacity.totalLoad(player) * 100) / Math.max(1, CyberwareCapacity.maxCapacity(player));
        int band = 0;
        if (ClientSandevistanState.psychosis() || ClientSandevistanState.streak >= 3 || loadPct >= 90) {
            band = 3;
        } else if (ClientSandevistanState.streak >= 2 || loadPct >= 75) {
            band = 2;
        } else if (ClientSandevistanState.streak >= 1 || loadPct >= 50) {
            band = 1;
        }
        if (band > lastPsychosisBand || (band == 3 && now - lastGlobalRemarkMs >= 45_000L)) {
            lastPsychosisBand = band;
            if (band == 3) {
                return tryTrigger("psychosis_90", CapriEmotion.GLITCH, true, true, true, 50_000L, now,
                        "Киберпсихоз игрока зашкалил за 90% — нейросеть рвётся, критическая перегрузка!",
                        "Player's cyberpsychosis exceeded 90% — neural link tearing, critical meltdown!");
            } else if (band == 2) {
                return tryTrigger("psychosis_75", CapriEmotion.SHOCK, true, false, false, 60_000L, now, null, null);
            } else if (band == 1) {
                return tryTrigger("psychosis_50", CapriEmotion.SKEPTICAL, false, false, false, 75_000L, now, null, null);
            }
        } else if (band < lastPsychosisBand) {
            lastPsychosisBand = band;
        }

        // 5. Здоровье ниже 3 сердец (< 6 HP)
        if (!player.getAbilities().instabuild && player.getHealth() < 6.0F) {
            return tryTrigger("low_hp", CapriEmotion.SHOCK, true, true, false, 38_000L, now,
                    "У игрока меньше 3 сердец здоровья, он почти на грани обнуления!",
                    "Player is below 3 hearts of HP and seconds from flatlining!");
        }

        // 6. Игрок горит или в лаве
        if (player.isOnFire() || player.isInLava() || isNearLava(level, player.blockPosition())) {
            return tryTrigger("burning_lava", CapriEmotion.SHOCK, true, false, false, 38_000L, now, null, null);
        }

        // 7. Киберпсих (босс) рядом
        if (!level.getEntitiesOfClass(CyberpsychoEntity.class, player.getBoundingBox().inflate(18.0), Entity::isAlive).isEmpty()) {
            return tryTrigger("mob_cyberpsycho", CapriEmotion.SHOCK, true, true, true, 55_000L, now,
                    "Рядом с игроком опаснейший Киберпсих с боевым хромом!",
                    "A deadly Cyberpsycho miniboss is closing in on the player!");
        }

        // 8. Эндермен: игрок смотрит ему в глаза / в прицеле
        if (isLookingAtEnderman(mc, player, level)) {
            return tryTrigger("mob_enderman", CapriEmotion.SHOCK, true, true, false, 45_000L, now,
                    "Игрок прямо сейчас пялится в глаза Эндермену!",
                    "The player just made direct eye contact with an Enderman!");
        }

        // 9. Удар молнии рядом
        if (!level.getEntitiesOfClass(LightningBolt.class, player.getBoundingBox().inflate(32.0)).isEmpty()) {
            return tryTrigger("lightning_strike", CapriEmotion.SHOCK, true, false, false, 30_000L, now, null, null);
        }

        // 10. Фантомы в небе / Стражи под водой
        if (!level.getEntitiesOfClass(Phantom.class, player.getBoundingBox().inflate(22.0), Entity::isAlive).isEmpty()) {
            return tryTrigger("mob_phantom", CapriEmotion.SMIRK, true, false, false, 55_000L, now, null, null);
        }
        if (!level.getEntitiesOfClass(Guardian.class, player.getBoundingBox().inflate(18.0), Entity::isAlive).isEmpty()) {
            return tryTrigger("mob_guardian", CapriEmotion.SHOCK, true, false, false, 55_000L, now, null, null);
        }

        // 11. Поломка инструмента/оружия (прочность <= 15%)
        ItemStack held = player.getMainHandItem();
        if (!held.isEmpty() && held.isDamageableItem()) {
            int max = held.getMaxDamage();
            int rem = max - held.getDamageValue();
            if (max > 0 && (rem <= 12 || rem <= max * 0.15F)) {
                return tryTrigger("tool_low_durability", CapriEmotion.SHOCK, true, false, false, 65_000L, now, null, null);
            }
        }

        return false;
    }

    private static void checkAmbientEvents(Minecraft mc, LocalPlayer player, Level level, long now) {
        if (now - lastGlobalRemarkMs < NORMAL_GLOBAL_CD_MS) return;

        // 1. AFK > 60 секунд без движения
        if (!afkTriggeredForPause && lastMovedMs > 0L && now - lastMovedMs >= 60_000L) {
            afkTriggeredForPause = true;
            if (tryTrigger("afk_idle", CapriEmotion.SKEPTICAL, false, false, false, 90_000L, now, null, null)) return;
        }

        // 2. Сущность в прицеле (самый точный контекст)
        Entity aimed = mc.crosshairPickEntity;
        if (aimed == null && mc.hitResult instanceof EntityHitResult ehr) {
            aimed = ehr.getEntity();
        }
        if (aimed != null && aimed.isAlive() && aimed != player) {
            if (reactToEntity(aimed, now)) return;
        }

        // 3. Блок в прицеле (Кейс Арасаки или ценная руда)
        if (mc.hitResult instanceof BlockHitResult bhr && bhr.getType() == HitResult.Type.BLOCK) {
            Block b = level.getBlockState(bhr.getBlockPos()).getBlock();
            if (b == ModBlocks.ARASAKA_CASE) {
                if (tryTrigger("arasaka_case", CapriEmotion.EXCITED, false, true, false, 60_000L, now,
                        "Игрок нашёл запечатанный корпоративный Кейс Арасаки!",
                        "The player just spotted a sealed Arasaka corporate loot case!")) return;
            }
            if (isValuableOre(b)) {
                if (tryTrigger("ore_spotted", CapriEmotion.EXCITED, false, false, false, 55_000L, now, null, null)) return;
            }
        }

        // 4. Корпоративная структура Арасаки (Аванпост / Подземная лаборатория) или Кейс Арасаки рядом
        BlockPos pos = player.blockPosition();
        if (isInsideArasakaStructure(level, pos)) {
            if (tryTrigger("arasaka_structure", CapriEmotion.STEALTH, true, true, true, 90_000L, now,
                    "Игрок обнаружил секретный объект корпорации Арасака (аванпост или подземную лабораторию)!",
                    "The player just infiltrated an Arasaka corporate outpost or underground sub-lab!")) return;
        }
        if (hasBlockNearby(level, pos, 7, 3, ModBlocks.ARASAKA_CASE)) {
            if (tryTrigger("arasaka_case", CapriEmotion.EXCITED, false, true, false, 75_000L, now,
                    "Игрок нашёл запечатанный корпоративный Кейс Арасаки!",
                    "The player just spotted a sealed Arasaka corporate loot case!")) return;
        }

        // 5. Фракции SandevCraft и ванильные мобы поблизости
        AABB near15 = player.getBoundingBox().inflate(15.0);
        if (!level.getEntitiesOfClass(MaelstromGangerEntity.class, near15, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_maelstrom", CapriEmotion.SMIRK, false, false, false, 55_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(ArasakaOperativeEntity.class, near15, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_arasaka", CapriEmotion.STEALTH, false, false, false, 55_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(RipperdocNpcEntity.class, player.getBoundingBox().inflate(10.0), Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_ripperdoc", CapriEmotion.WINK, false, false, false, 70_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(Witch.class, near15, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_witch", CapriEmotion.SKEPTICAL, false, false, false, 65_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(IronGolem.class, player.getBoundingBox().inflate(12.0), Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_iron_golem", CapriEmotion.EXCITED, false, false, false, 75_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(10.0), Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_villager", CapriEmotion.SKEPTICAL, false, false, false, 80_000L, now, null, null)) return;
        }
        AABB near10 = player.getBoundingBox().inflate(10.0);
        if (!level.getEntitiesOfClass(Zombie.class, near10, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_zombie", CapriEmotion.SMIRK, false, false, false, 70_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(AbstractSkeleton.class, near10, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_skeleton", CapriEmotion.SKEPTICAL, false, false, false, 70_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(Spider.class, near10, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_spider", CapriEmotion.SHOCK, false, false, false, 70_000L, now, null, null)) return;
        }

        // 6. Сильный голод
        if (!player.getAbilities().instabuild && player.getFoodData().getFoodLevel() <= 6) {
            if (tryTrigger("low_hunger", CapriEmotion.SAD, false, false, false, 85_000L, now, null, null)) return;
        }

        // 7. Погружение в воду (жалобы на герметичность чипа)
        if (player.isUnderWater() || (player.isInWater() && player.getAirSupply() < player.getMaxAirSupply() - 25)) {
            if (tryTrigger("underwater", CapriEmotion.SHOCK, false, false, false, 70_000L, now, null, null)) return;
        }

        // 8. Долгий бег / прыжки (> 12 секунд подряд)
        if (sprintTicks >= 240) {
            sprintTicks = 0;
            if (tryTrigger("long_sprint", CapriEmotion.SMIRK, false, false, false, 95_000L, now, null, null)) return;
        }

        // 9. Обустройство дома / логова нетраннера
        if (isNetrunnerHideout(level, pos)) {
            if (tryTrigger("base_building", CapriEmotion.WINK, false, true, false, 130_000L, now,
                    "Игрок обустроил уютную базу с кроватью, сундуками, верстаком и печкой.",
                    "The player set up a cozy hideout with a bed, chests, furnace, and crafting table.")) return;
        }

        // 10. Полная темнота под землёй / Спуск ниже Y=0 (глубинный сланец) / Руды рядом
        if (!level.canSeeSky(pos) && level.getMaxLocalRawBrightness(pos) <= 2) {
            if (tryTrigger("pitch_dark", CapriEmotion.SKEPTICAL, false, false, false, 85_000L, now, null, null)) return;
        }
        if (pos.getY() < 0 && !level.canSeeSky(pos)) {
            if (tryTrigger("deep_slate", CapriEmotion.STEALTH, false, false, false, 95_000L, now, null, null)) return;
        }
        if (hasValuableOreNearby(level, pos)) {
            if (tryTrigger("ore_spotted", CapriEmotion.EXCITED, false, false, false, 75_000L, now, null, null)) return;
        }

        // 11. Дождь и гроза
        if ((level.isThundering() || level.isRaining()) && level.canSeeSky(pos)) {
            if (tryTrigger("rain_storm", CapriEmotion.SMIRK, false, false, false, 95_000L, now, null, null)) return;
        }

        // 12. Время суток на поверхности (рассвет, закат, глубокая ночь)
        if (level.dimension().equals(Level.OVERWORLD) && level.canSeeSky(pos)) {
            long dayTicks = level.getOverworldClockTime() % 24000L;
            if (dayTicks >= 23000L || dayTicks < 900L) {
                if (tryTrigger("time_dawn", CapriEmotion.WINK, false, false, false, 160_000L, now, null, null)) return;
            } else if (dayTicks >= 12000L && dayTicks < 13600L) {
                if (tryTrigger("time_dusk", CapriEmotion.SMIRK, false, false, false, 160_000L, now, null, null)) return;
            } else if (dayTicks >= 14500L && dayTicks < 22000L) {
                if (tryTrigger("time_night", CapriEmotion.STEALTH, false, false, false, 150_000L, now, null, null)) return;
            }
        }

        // 13. Биомы (пустыня, зима, джунгли, океан)
        String biomePath = resolveBiomePath(level, pos);
        if (!biomePath.isEmpty()) {
            if (biomePath.contains("desert") || biomePath.contains("badlands")) {
                if (tryTrigger("biome_desert", CapriEmotion.SMIRK, false, false, false, 140_000L, now, null, null)) return;
            } else if (biomePath.contains("snow") || biomePath.contains("ice") || biomePath.contains("frozen") || biomePath.contains("grove") || biomePath.contains("peaks")) {
                if (tryTrigger("biome_snow", CapriEmotion.SMIRK, false, false, false, 140_000L, now, null, null)) return;
            } else if (biomePath.contains("jungle") || biomePath.contains("bamboo")) {
                if (tryTrigger("biome_jungle", CapriEmotion.EXCITED, false, false, false, 140_000L, now, null, null)) return;
            } else if (biomePath.contains("ocean")) {
                if (tryTrigger("biome_ocean", CapriEmotion.SMIRK, false, false, false, 140_000L, now, null, null)) return;
            }
        }

        // 14. Мирные мобы рядом (питомцы, пчёлы, фермерские животные)
        AABB near7 = player.getBoundingBox().inflate(7.0);
        if (!level.getEntitiesOfClass(Bee.class, near7, Entity::isAlive).isEmpty()) {
            if (tryTrigger("mob_bee", CapriEmotion.WINK, false, false, false, 85_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(Entity.class, near7, e -> e.isAlive() && isPetMob(e)).isEmpty()) {
            if (tryTrigger("mob_pet", CapriEmotion.WINK, false, false, false, 85_000L, now, null, null)) return;
        }
        if (!level.getEntitiesOfClass(Entity.class, near7, e -> e.isAlive() && isFarmMob(e)).isEmpty()) {
            tryTrigger("mob_farm_animal", CapriEmotion.SMIRK, false, false, false, 85_000L, now, null, null);
        }
    }

    private static boolean reactToEntity(Entity e, long now) {
        if (e instanceof MaelstromGangerEntity) {
            return tryTrigger("mob_maelstrom", CapriEmotion.SMIRK, false, false, false, 45_000L, now, null, null);
        }
        if (e instanceof ArasakaOperativeEntity) {
            return tryTrigger("mob_arasaka", CapriEmotion.STEALTH, false, false, false, 45_000L, now, null, null);
        }
        if (e instanceof RipperdocNpcEntity) {
            return tryTrigger("mob_ripperdoc", CapriEmotion.WINK, false, false, false, 55_000L, now, null, null);
        }
        if (e instanceof IronGolem) {
            return tryTrigger("mob_iron_golem", CapriEmotion.EXCITED, false, false, false, 65_000L, now, null, null);
        }
        if (e instanceof Villager) {
            return tryTrigger("mob_villager", CapriEmotion.SKEPTICAL, false, false, false, 65_000L, now, null, null);
        }
        if (e instanceof Witch) {
            return tryTrigger("mob_witch", CapriEmotion.SKEPTICAL, false, false, false, 55_000L, now, null, null);
        }
        if (e instanceof Zombie) {
            return tryTrigger("mob_zombie", CapriEmotion.SMIRK, false, false, false, 55_000L, now, null, null);
        }
        if (e instanceof AbstractSkeleton) {
            return tryTrigger("mob_skeleton", CapriEmotion.SKEPTICAL, false, false, false, 55_000L, now, null, null);
        }
        if (e instanceof Spider) {
            return tryTrigger("mob_spider", CapriEmotion.SHOCK, false, false, false, 55_000L, now, null, null);
        }
        if (e instanceof Bee) {
            return tryTrigger("mob_bee", CapriEmotion.WINK, false, false, false, 70_000L, now, null, null);
        }
        if (isPetMob(e)) {
            return tryTrigger("mob_pet", CapriEmotion.WINK, false, false, false, 70_000L, now, null, null);
        }
        if (isFarmMob(e)) {
            return tryTrigger("mob_farm_animal", CapriEmotion.SMIRK, false, false, false, 70_000L, now, null, null);
        }
        return false;
    }

    private static boolean tryTrigger(String category, CapriEmotion emotion, boolean urgent,
                                      boolean onlineEligible, boolean spawnHolo, long categoryCooldownMs, long now,
                                      String onlinePromptRu, String onlinePromptEn) {
        long minGlobal = urgent ? URGENT_GLOBAL_CD_MS : NORMAL_GLOBAL_CD_MS;
        if (now - lastGlobalRemarkMs < minGlobal) return false;
        Long catUntil = CATEGORY_CD.get(category);
        if (catUntil != null && now < catUntil) return false;

        lastGlobalRemarkMs = now;
        CATEGORY_CD.put(category, now + categoryCooldownMs);

        if (onlineEligible && !onlineInFlight && CapriConfig.get().shouldUseLlm()
                && onlinePromptRu != null && onlinePromptEn != null) {
            onlineInFlight = true;
            CapriAiBrain.askAmbientQuipAsync(
                    onlinePromptRu,
                    onlinePromptEn,
                    line -> {
                        onlineInFlight = false;
                        rememberLine(line);
                        CapriDialogueManager.showReactiveLine("live:" + category, line, emotion, urgent, spawnHolo);
                    },
                    () -> {
                        onlineInFlight = false;
                        String offline = pickUniqueOfflineLine(category);
                        CapriDialogueManager.showReactiveLine("live:" + category, offline, emotion, urgent, spawnHolo);
                    });
            return true;
        }

        String line = pickUniqueOfflineLine(category);
        CapriDialogueManager.showReactiveLine("live:" + category, line, emotion, urgent, spawnHolo);
        return true;
    }

    private static int poolSizeFor(String category) {
        return switch (category) {
            case "inhaler_used", "nc_food_drink", "katana_wield", "arasaka_structure",
                    "smasher_spawn", "smasher_counter_sandy", "smasher_breakdown", "smasher_defeated" -> 12;
            default -> POOL_SIZE;
        };
    }

    private static boolean checkSmasherEvents(LocalPlayer player, Level level, long now) {
        List<AdamSmasherEntity> smashers = level.getEntitiesOfClass(
                AdamSmasherEntity.class, player.getBoundingBox().inflate(52.0));
        if (smashers.isEmpty()) {
            prevSmasherCounterSandy = false;
            return false;
        }

        boolean anyCounterSandy = false;
        boolean anySlaughtering = false;
        for (AdamSmasherEntity s : smashers) {
            int id = s.getId();
            // 1) Победа над Адамом Смэшером
            if (!s.isAlive() || s.getHealth() <= 0.0F || s.deathTime > 0) {
                if (SEEN_SMASHER_IDS.contains(id) && DEFEATED_SMASHER_IDS.add(id)) {
                    prevSmasherCounterSandy = false;
                    return tryTrigger("smasher_defeated", CapriEmotion.EXCITED, true, true, true, 15_000L, now,
                            "Игрок только что победил финального босса Адама Смэшера — легенда Найт-Сити повержена!",
                            "The player just defeated the final boss Adam Smasher — Night City's boogeyman is flatlined!");
                }
                continue;
            }
            // 2) Первое появление Смэшера
            if (SEEN_SMASHER_IDS.add(id)) {
                return tryTrigger("smasher_spawn", CapriEmotion.SHOCK, true, true, true, 20_000L, now,
                        "Прямо перед игроком появился сам Адам Смэшер — легендарный киборг Арасаки!",
                        "Adam Smasher himself — Arasaka's legendary full-borg nightmare — just dropped right in front of the player!");
            }
            // 3) Поломка брони (breakdown < 45% HP)
            if ((s.isBreakdownActive() || s.isPhase2Model()) && BROKEN_SMASHER_IDS.add(id)) {
                return tryTrigger("smasher_breakdown", CapriEmotion.EXCITED, true, true, true, 20_000L, now,
                        "Броня Адама Смэшера только что треснула и разлетелась (breakdown)! Он переходит в яростную вторую фазу!",
                        "Adam Smasher's armor just shattered in a breakdown! He's entering his berserk phase two!");
            }
            // 4) Срабатывание Контр-Сандевистана Смэшера
            if (s.isCounterSandevistanActive()) {
                anyCounterSandy = true;
            }
            // 5) Тотальная резня окружающих мобов/жителей
            if (s.isSlaughteringOthers()) {
                anySlaughtering = true;
            }
        }

        if (anyCounterSandy && !prevSmasherCounterSandy) {
            prevSmasherCounterSandy = true;
            return tryTrigger("smasher_counter_sandy", CapriEmotion.GLITCH, true, true, true, 22_000L, now,
                    "Адам Смэшер активировал свой военный красный Сандевистан — оставляет алые силуэты и делает мгновенные рывки!",
                    "Adam Smasher just activated his military red Sandevistan — leaving crimson afterimages and blitzing at insane speed!");
        }
        if (!anyCounterSandy) {
            prevSmasherCounterSandy = false;
        }
        if (anySlaughtering) {
            return tryTrigger("smasher_slaughter", CapriEmotion.SHOCK, true, true, false, 35_000L, now,
                    "Адам Смэшер устроил тотальную резню вокруг — крушит всех жителей, животных и мобов подряд!",
                    "Adam Smasher is going on an indiscriminate massacre — tearing through every villager, animal, and mob in sight!");
        }
        return false;
    }

    /** Выбирает реплику из пула категории, гарантируя отсутствие повторов среди последних 10 сказанных фраз. */
    private static String pickUniqueOfflineLine(String category) {
        int pool = poolSizeFor(category);
        String pickedKey = null;
        for (int attempt = 0; attempt < 18; attempt++) {
            int idx = 1 + RNG.nextInt(pool);
            String candidateKey = "capri.sandevistan.live." + category + "." + idx;
            if (!RECENT_KEYS.contains(candidateKey)) {
                pickedKey = candidateKey;
                break;
            }
        }
        if (pickedKey == null) {
            pickedKey = "capri.sandevistan.live." + category + "." + (1 + RNG.nextInt(pool));
        }
        rememberLine(pickedKey);
        return Component.translatable(pickedKey).getString();
    }

    private static boolean checkFoodAndKatana(LocalPlayer player, long now) {
        // 1) Детект завершения приёма еды/напитка Найт-Сити
        if (player.isUsingItem()) {
            ItemStack using = player.getUseItem();
            prevUsingItem = using.isEmpty() ? null : using.getItem();
            prevUseTicksLeft = player.getUseItemRemainingTicks();
        } else if (prevUsingItem != null) {
            Item finished = prevUsingItem;
            int ticksLeft = prevUseTicksLeft;
            prevUsingItem = null;
            prevUseTicksLeft = 0;
            if (ticksLeft <= 2) {
                if (finished instanceof NightCityFoodItem) {
                    String itemName = finished.getName(new ItemStack(finished)).getString();
                    if (tryTrigger("nc_food_drink", CapriEmotion.WINK, false, true, false, 35_000L, now,
                            "Игрок только что съел или выпил уличную еду/напиток Найт-Сити: «" + itemName + "».",
                            "The player just consumed Night City street food or drink: " + itemName + ".")) {
                        return true;
                    }
                } else if (finished instanceof InhalerItem) {
                    if (tryTrigger("inhaler_used", CapriEmotion.SMIRK, true, true, false, 22_000L, now,
                            "Игрок использовал боевой ингалятор (Максдок или Отскок)!",
                            "The player just used a combat inhaler (MaxDoc or Bounce Back)!")) {
                        return true;
                    }
                }
            }
        }

        // 2) Детект взятия катаны в руки или взмаха катаной
        ItemStack main = player.getMainHandItem();
        Item curHeld = main.isEmpty() ? null : main.getItem();
        boolean justEquippedKatana = curHeld instanceof KatanaItem && curHeld != prevHeldItem;
        boolean swungKatana = curHeld instanceof KatanaItem && player.swinging && player.swingTime == 1;
        prevHeldItem = curHeld;

        if (justEquippedKatana || swungKatana) {
            String katanaName = main.getHoverName().getString();
            if (tryTrigger("katana_wield", CapriEmotion.EXCITED, false, true, false, 45_000L, now,
                    "Игрок достал или взмахнул катаной «" + katanaName + "» — пошути про самураев и соло Найт-Сити.",
                    "The player just drew or swung the katana \"" + katanaName + "\" — quip about Night City solos and samurai.")) {
                return true;
            }
        }
        return false;
    }

    private static boolean isInsideArasakaStructure(Level level, BlockPos center) {
        int darkConcrete = 0;
        int arasakaNeon = 0;
        boolean hasCaseOrBars = false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -6; dx <= 6; dx += 2) {
            for (int dy = -2; dy <= 4; dy += 2) {
                for (int dz = -6; dz <= 6; dz += 2) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    Block b = level.getBlockState(cursor).getBlock();
                    if (b == Blocks.CONCRETE.black() || b == Blocks.POLISHED_BLACKSTONE_BRICKS) {
                        darkConcrete++;
                    } else if (b == Blocks.STAINED_GLASS.red() || b == Blocks.CONCRETE.red() || b == Blocks.SEA_LANTERN) {
                        arasakaNeon++;
                    } else if (b == ModBlocks.ARASAKA_CASE || b == Blocks.IRON_BARS || b == Blocks.IRON_DOOR) {
                        hasCaseOrBars = true;
                    }
                }
            }
        }
        return darkConcrete >= 8 && arasakaNeon >= 2 && hasCaseOrBars;
    }

    private static void rememberLine(String token) {
        if (token == null || token.isBlank()) return;
        RECENT_KEYS.addLast(token);
        while (RECENT_KEYS.size() > RECENT_HISTORY_LIMIT) {
            RECENT_KEYS.removeFirst();
        }
    }

    private static boolean isLookingAtEnderman(Minecraft mc, LocalPlayer player, Level level) {
        if (mc.crosshairPickEntity instanceof EnderMan em && em.isAlive()) {
            return true;
        }
        List<EnderMan> endermen = level.getEntitiesOfClass(EnderMan.class,
                player.getBoundingBox().inflate(20.0), Entity::isAlive);
        if (endermen.isEmpty()) return false;
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle().normalize();
        for (EnderMan em : endermen) {
            if (em.isCreepy()) return true;
            Vec3 toEyes = new Vec3(em.getX() - eye.x, em.getEyeY() - eye.y, em.getZ() - eye.z);
            double dist = toEyes.length();
            if (dist > 0.5 && dist < 20.0) {
                double dot = look.dot(toEyes.normalize());
                if (dot > 0.965 && player.hasLineOfSight(em)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isFarmMob(Entity e) {
        return e instanceof Chicken || e instanceof Cow || e instanceof Pig || e instanceof Sheep;
    }

    private static boolean isPetMob(Entity e) {
        return e instanceof Wolf || e instanceof Cat || e instanceof AbstractHorse;
    }

    private static boolean isValuableOre(Block b) {
        return b == Blocks.DIAMOND_ORE || b == Blocks.DEEPSLATE_DIAMOND_ORE
                || b == Blocks.GOLD_ORE || b == Blocks.DEEPSLATE_GOLD_ORE || b == Blocks.NETHER_GOLD_ORE
                || b == Blocks.IRON_ORE || b == Blocks.DEEPSLATE_IRON_ORE
                || b == Blocks.REDSTONE_ORE || b == Blocks.DEEPSLATE_REDSTONE_ORE
                || b == Blocks.ANCIENT_DEBRIS;
    }

    private static boolean hasValuableOreNearby(Level level, BlockPos center) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -3; dx <= 3; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -3; dz <= 3; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (isValuableOre(level.getBlockState(cursor).getBlock())) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean hasBlockNearby(Level level, BlockPos center, int rXZ, int rY, Block target) {
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -rXZ; dx <= rXZ; dx++) {
            for (int dy = -rY; dy <= rY; dy++) {
                for (int dz = -rXZ; dz <= rXZ; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    if (level.getBlockState(cursor).is(target)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static boolean isNearLava(Level level, BlockPos center) {
        return hasBlockNearby(level, center, 2, 1, Blocks.LAVA);
    }

    private static boolean isNetrunnerHideout(Level level, BlockPos center) {
        boolean hasBed = false;
        boolean hasCraft = false;
        boolean hasFurnace = false;
        boolean hasStorage = false;
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -5; dx <= 5; dx++) {
            for (int dy = -2; dy <= 2; dy++) {
                for (int dz = -5; dz <= 5; dz++) {
                    cursor.set(center.getX() + dx, center.getY() + dy, center.getZ() + dz);
                    Block b = level.getBlockState(cursor).getBlock();
                    if (b instanceof BedBlock) hasBed = true;
                    else if (b instanceof CraftingTableBlock) hasCraft = true;
                    else if (b instanceof AbstractFurnaceBlock) hasFurnace = true;
                    else if (b instanceof ChestBlock || b instanceof BarrelBlock) hasStorage = true;
                    if (hasBed && hasStorage && (hasCraft || hasFurnace)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static String resolveBiomePath(Level level, BlockPos pos) {
        try {
            return level.getBiome(pos).unwrapKey()
                    .map(k -> k.identifier().getPath().toLowerCase(Locale.ROOT))
                    .orElse("");
        } catch (Exception ignored) {
            return "";
        }
    }
}
