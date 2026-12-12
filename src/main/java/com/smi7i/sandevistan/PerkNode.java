package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;

/**
 * Единое древо прокачки персонажа (5 характеристик Cyberpunk 2077 2.0):
 * Сила (Body), Реакция (Reflexes), Техника (Technical Ability), Интеллект (Intelligence), Хладнокровие (Cool).
 * Объединяет все классические киберпанк-перки имплантов и новые ванильные/гибридные перки (45 узлов).
 * Координаты (relX, relY) заданы в пространстве прокручиваемого холста (ширина 336, высота 244).
 */
public enum PerkNode {
    // ================= СИЛА (BODY — 9 перков) =================
    BODY_IRON_GRIP(
            "body_iron_grip", PerkBranch.BODY, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.VANILLA, 1,
            null, 0, 88, 204, () -> new ItemStack(Items.IRON_PICKAXE)
    ),
    BODY_HYDRAULICS(
            "body_hydraulics", PerkBranch.BODY, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.CYBERPUNK, 2,
            null, 0, 196, 204, () -> new ItemStack(ModItems.GORILLA_ARMS)
    ),
    BODY_HEAVY_HAND(
            "body_heavy_hand", PerkBranch.BODY, PerkBranch.Tier.PRO, Kind.MAIN, Category.VANILLA, 1,
            "body_iron_grip", 1, 88, 148, () -> new ItemStack(Items.IRON_AXE)
    ),
    BODY_KNOCKBACK(
            "body_knockback", PerkBranch.BODY, PerkBranch.Tier.PRO, Kind.MINI, Category.CYBERPUNK, 1,
            "body_hydraulics", 2, 156, 148, () -> new ItemStack(ModItems.GORILLA_ARMS_ELECTRIC)
    ),
    BODY_TITANIUM(
            "body_titanium", PerkBranch.BODY, PerkBranch.Tier.PRO, Kind.MAIN, Category.CYBERPUNK, 2,
            "body_hydraulics", 2, 232, 148, () -> new ItemStack(ModItems.CARAPACE)
    ),
    BODY_LEAD_STOMACH(
            "body_lead_stomach", PerkBranch.BODY, PerkBranch.Tier.PHENOM, Kind.MAIN, Category.VANILLA, 1,
            "body_heavy_hand", 2, 88, 92, () -> new ItemStack(Items.GOLDEN_APPLE)
    ),
    BODY_POISE(
            "body_poise", PerkBranch.BODY, PerkBranch.Tier.PHENOM, Kind.MINI, Category.HYBRID, 1,
            "body_titanium", 4, 232, 92, () -> new ItemStack(Items.NETHERITE_CHESTPLATE)
    ),
    BODY_HARDENED_FRAME(
            "body_hardened_frame", PerkBranch.BODY, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.HYBRID, 1,
            "body_lead_stomach", 3, 88, 28, () -> new ItemStack(ModItems.PLS_MAINE)
    ),
    BODY_SEISMIC_SLAM(
            "body_seismic_slam", PerkBranch.BODY, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "body_poise", 5, 196, 28, () -> new ItemStack(ModItems.GORILLA_ARMS_THERMAL)
    ),

    // ================= РЕАКЦИЯ (REFLEXES — 10 перков) =================
    REFLEX_LIGHT_STEP(
            "reflex_light_step", PerkBranch.REFLEX, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.VANILLA, 1,
            null, 0, 68, 204, () -> new ItemStack(Items.LEATHER_BOOTS)
    ),
    REFLEX_CAT_GRACE(
            "reflex_cat_grace", PerkBranch.REFLEX, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.HYBRID, 2,
            null, 0, 148, 204, () -> new ItemStack(Items.RABBIT_FOOT)
    ),
    REFLEX_SYNAPTIC(
            "reflex_synaptic", PerkBranch.REFLEX, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.CYBERPUNK, 2,
            null, 0, 228, 204, () -> new ItemStack(ModItems.LEEROY_LIGAMENT_SYSTEM)
    ),
    REFLEX_HAWKEYE(
            "reflex_hawkeye", PerkBranch.REFLEX, PerkBranch.Tier.PRO, Kind.MAIN, Category.VANILLA, 1,
            "reflex_light_step", 1, 88, 148, () -> new ItemStack(Items.BOW)
    ),
    REFLEX_DASH_SPEED(
            "reflex_dash_speed", PerkBranch.REFLEX, PerkBranch.Tier.PRO, Kind.MINI, Category.CYBERPUNK, 1,
            "reflex_synaptic", 2, 156, 148, () -> new ItemStack(ModItems.FORTIFIED_ANKLES)
    ),
    REFLEX_SAMURAI(
            "reflex_samurai", PerkBranch.REFLEX, PerkBranch.Tier.PRO, Kind.MAIN, Category.CYBERPUNK, 2,
            "reflex_synaptic", 2, 232, 148, () -> new ItemStack(ModItems.MANTIS_BLADES)
    ),
    REFLEX_ACROBAT(
            "reflex_acrobat", PerkBranch.REFLEX, PerkBranch.Tier.PHENOM, Kind.MAIN, Category.VANILLA, 1,
            "reflex_hawkeye", 2, 88, 92, () -> new ItemStack(Items.FEATHER)
    ),
    REFLEX_DASH_MITIGATION(
            "reflex_dash_mitigation", PerkBranch.REFLEX, PerkBranch.Tier.PHENOM, Kind.MINI, Category.CYBERPUNK, 1,
            "reflex_dash_speed", 3, 156, 92, () -> new ItemStack(ModItems.NANO_PLATING)
    ),
    REFLEX_ADRENALINE_RUSH(
            "reflex_adrenaline_rush", PerkBranch.REFLEX, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.HYBRID, 1,
            "reflex_acrobat", 3, 88, 28, () -> new ItemStack(ModItems.SANDEVISTAN)
    ),
    REFLEX_BLOOD_DANCE(
            "reflex_blood_dance", PerkBranch.REFLEX, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "reflex_samurai", 4, 204, 28, () -> new ItemStack(ModItems.MANTIS_BLADES_THERMAL)
    ),

    // ================= ТЕХНИКА (TECHNICAL ABILITY — 11 перков) =================
    TECH_GEOLOGIST(
            "tech_geologist", PerkBranch.TECH, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.VANILLA, 1,
            null, 0, 64, 204, () -> new ItemStack(Items.DIAMOND_ORE)
    ),
    TECH_NEURAL_ADAPT(
            "tech_neural_adapt", PerkBranch.TECH, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.CYBERPUNK, 2,
            null, 0, 186, 204, () -> new ItemStack(ModItems.ITEM_COMPONENT_TIER5)
    ),
    TECH_THRIFTY_ENGINEER(
            "tech_thrifty_engineer", PerkBranch.TECH, PerkBranch.Tier.PRO, Kind.MAIN, Category.VANILLA, 1,
            "tech_geologist", 1, 64, 148, () -> new ItemStack(Items.ANVIL)
    ),
    TECH_ARMS_WEIGHT(
            "tech_arms_weight", PerkBranch.TECH, PerkBranch.Tier.PRO, Kind.MINI, Category.CYBERPUNK, 1,
            "tech_neural_adapt", 2, 126, 148, () -> new ItemStack(ModItems.PLS_PHYSICAL)
    ),
    TECH_SKIN_WEIGHT(
            "tech_skin_weight", PerkBranch.TECH, PerkBranch.Tier.PRO, Kind.MINI, Category.CYBERPUNK, 1,
            "tech_neural_adapt", 2, 186, 148, () -> new ItemStack(ModItems.COGNITIVE_MESH)
    ),
    TECH_MEDBLOCK(
            "tech_medblock", PerkBranch.TECH, PerkBranch.Tier.PRO, Kind.MAIN, Category.CYBERPUNK, 2,
            "tech_neural_adapt", 2, 244, 148, () -> new ItemStack(ModItems.IMMUNOBLOCKER)
    ),
    TECH_PYROMANIA(
            "tech_pyromania", PerkBranch.TECH, PerkBranch.Tier.PHENOM, Kind.MAIN, Category.HYBRID, 1,
            "tech_thrifty_engineer", 2, 64, 92, () -> new ItemStack(ModItems.PLS_THERMAL)
    ),
    TECH_FAST_CAPACITOR(
            "tech_fast_capacitor", PerkBranch.TECH, PerkBranch.Tier.PHENOM, Kind.MINI, Category.CYBERPUNK, 1,
            "tech_arms_weight", 3, 126, 92, () -> new ItemStack(ModItems.PLS_ELECTRIC)
    ),
    TECH_NEURO_REGEN(
            "tech_neuro_regen", PerkBranch.TECH, PerkBranch.Tier.PHENOM, Kind.MINI, Category.CYBERPUNK, 1,
            "tech_skin_weight", 3, 214, 92, () -> new ItemStack(ModItems.IMMUNOBLOCKER)
    ),
    TECH_DOUBLE_CHARGE(
            "tech_double_charge", PerkBranch.TECH, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "tech_pyromania", 3, 95, 28, () -> new ItemStack(ModItems.PLS_MAINE)
    ),
    TECH_EDGERUNNER(
            "tech_edgerunner", PerkBranch.TECH, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "tech_neuro_regen", 4, 214, 28, () -> new ItemStack(ModItems.SANDEVISTAN_DAVID)
    ),

    // ================= ИНТЕЛЛЕКТ (INTELLIGENCE — 8 перков) =================
    INT_ALCHEMIST(
            "int_alchemist", PerkBranch.INTELLIGENCE, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.VANILLA, 1,
            null, 0, 88, 204, () -> new ItemStack(Items.BREWING_STAND)
    ),
    INT_BUFFER(
            "int_buffer", PerkBranch.INTELLIGENCE, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.CYBERPUNK, 2,
            null, 0, 196, 204, () -> new ItemStack(ModItems.CYBERDECK_PARALINE)
    ),
    INT_ERUDITE(
            "int_erudite", PerkBranch.INTELLIGENCE, PerkBranch.Tier.PRO, Kind.MAIN, Category.VANILLA, 1,
            "int_alchemist", 1, 88, 148, () -> new ItemStack(Items.ENCHANTING_TABLE)
    ),
    INT_FAST_UPLOAD(
            "int_fast_upload", PerkBranch.INTELLIGENCE, PerkBranch.Tier.PRO, Kind.MINI, Category.CYBERPUNK, 1,
            "int_buffer", 2, 156, 148, () -> new ItemStack(ModItems.KIROSHI_SENTRY)
    ),
    INT_VIRAL_CODE(
            "int_viral_code", PerkBranch.INTELLIGENCE, PerkBranch.Tier.PRO, Kind.MAIN, Category.CYBERPUNK, 2,
            "int_buffer", 2, 232, 148, () -> new ItemStack(ModItems.MONOWIRE_ELECTRIC)
    ),
    INT_PROTOCOL_HACKER(
            "int_protocol_hacker", PerkBranch.INTELLIGENCE, PerkBranch.Tier.PHENOM, Kind.MAIN, Category.HYBRID, 1,
            "int_erudite", 2, 88, 92, () -> new ItemStack(ModItems.CYBERDECK_CAPRI)
    ),
    INT_RAM_SIPHON(
            "int_ram_siphon", PerkBranch.INTELLIGENCE, PerkBranch.Tier.PHENOM, Kind.MINI, Category.CYBERPUNK, 1,
            "int_viral_code", 4, 196, 92, () -> new ItemStack(ModItems.MONOWIRE)
    ),
    INT_NEURAL_OVERCLOCK(
            "int_neural_overclock", PerkBranch.INTELLIGENCE, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "int_ram_siphon", 5, 152, 28, () -> new ItemStack(ModItems.CYBERDECK_RIPPLER)
    ),

    // ================= ХЛАДНОКРОВИЕ (COOL — 7 перков) =================
    COOL_GHOST(
            "cool_ghost", PerkBranch.COOL, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.VANILLA, 1,
            null, 0, 96, 204, () -> new ItemStack(Items.ENDER_EYE)
    ),
    COOL_COLD_BLOOD(
            "cool_cold_blood", PerkBranch.COOL, PerkBranch.Tier.ROOKIE, Kind.MAIN, Category.HYBRID, 2,
            null, 0, 204, 204, () -> new ItemStack(ModItems.KIROSHI_OPTICS)
    ),
    COOL_BOUNTY_HUNTER(
            "cool_bounty_hunter", PerkBranch.COOL, PerkBranch.Tier.PRO, Kind.MAIN, Category.VANILLA, 1,
            "cool_ghost", 1, 96, 148, () -> new ItemStack(Items.SKELETON_SKULL)
    ),
    COOL_DEADEYE(
            "cool_deadeye", PerkBranch.COOL, PerkBranch.Tier.PRO, Kind.MAIN, Category.HYBRID, 2,
            "cool_cold_blood", 2, 204, 148, () -> new ItemStack(ModItems.KIROSHI_BASILISK)
    ),
    COOL_COLD_CALCULATION(
            "cool_cold_calculation", PerkBranch.COOL, PerkBranch.Tier.PHENOM, Kind.MAIN, Category.HYBRID, 1,
            "cool_bounty_hunter", 2, 96, 92, () -> new ItemStack(ModItems.KIROSHI_ORACLE)
    ),
    COOL_BALLISTIC_SYNC(
            "cool_ballistic_sync", PerkBranch.COOL, PerkBranch.Tier.PHENOM, Kind.MINI, Category.CYBERPUNK, 1,
            "cool_deadeye", 4, 204, 92, () -> new ItemStack(ModItems.PLS_PHYSICAL)
    ),
    COOL_ASSASSIN_PROTOCOL(
            "cool_assassin_protocol", PerkBranch.COOL, PerkBranch.Tier.LEGEND, Kind.ULTIMATE, Category.CYBERPUNK, 1,
            "cool_ballistic_sync", 5, 150, 28, () -> new ItemStack(ModItems.MANTIS_BLADES_ELECTRIC)
    );

    public enum Kind {
        MAIN,     // Квадрат со скошенными углами (26x26)
        MINI,     // Боковой малый квадрат (20x20)
        ULTIMATE  // Крупный верхний ромб (34x34)
    }

    public enum Category {
        VANILLA("perk.category.sandevistan.vanilla", 0x39E86B),
        HYBRID("perk.category.sandevistan.hybrid", 0x2CE8F5),
        CYBERPUNK("perk.category.sandevistan.cyberpunk", 0xF5C838);

        public final String tagKey;
        public final int rgb;

        Category(String tagKey, int rgb) {
            this.tagKey = tagKey;
            this.rgb = rgb;
        }

        public String localizedTag() {
            return net.minecraft.network.chat.Component.translatable(this.tagKey).getString();
        }
    }

    public final String id;
    public final PerkBranch branch;
    public final PerkBranch.Tier tier;
    public final Kind kind;
    public final Category category;
    public final int maxRank;
    public final @Nullable String parentId;
    public final int minBranchPoints;
    /** Центр узла в координатах холста PerkTreeView (x: 0..336, y: 0..244). */
    public final int relX;
    public final int relY;
    private final Supplier<ItemStack> iconSupplier;
    private ItemStack cachedIcon;

    PerkNode(
            String id,
            PerkBranch branch,
            PerkBranch.Tier tier,
            Kind kind,
            Category category,
            int maxRank,
            @Nullable String parentId,
            int minBranchPoints,
            int relX,
            int relY,
            Supplier<ItemStack> iconSupplier
    ) {
        this.id = id;
        this.branch = branch;
        this.tier = tier;
        this.kind = kind;
        this.category = category;
        this.maxRank = maxRank;
        this.parentId = parentId;
        this.minBranchPoints = minBranchPoints;
        this.relX = relX;
        this.relY = relY;
        this.iconSupplier = iconSupplier;
    }

    public ItemStack icon() {
        if (cachedIcon == null) {
            cachedIcon = iconSupplier.get();
        }
        return cachedIcon;
    }

    @Nullable
    public PerkNode parent() {
        return parentId != null ? byId(parentId) : null;
    }

    public String nameKey() {
        return "perk.sandevistan." + id;
    }

    public String descKey() {
        return "perk.sandevistan." + id + ".desc";
    }

    @Nullable
    public static PerkNode byId(@Nullable String id) {
        if (id == null) return null;
        for (PerkNode node : values()) {
            if (node.id.equals(id)) return node;
        }
        return null;
    }

    public static List<PerkNode> forBranch(PerkBranch branch) {
        List<PerkNode> list = new ArrayList<>();
        for (PerkNode node : values()) {
            if (node.branch == branch) list.add(node);
        }
        return list;
    }
}
