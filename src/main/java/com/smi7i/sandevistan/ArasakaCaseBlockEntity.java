package com.smi7i.sandevistan;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.entity.ContainerUser;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.ChestLidController;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.LidBlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * BlockEntity «Кейса Арасаки» (9 слотов, плавная анимация открывания крышки, металлический замок
 * и отложенная генерация лута с глобально уникальной проверкой культовых имплантов Edgerunners).
 */
public class ArasakaCaseBlockEntity extends RandomizableContainerBlockEntity implements LidBlockEntity {
    public static final int SLOT_COUNT = 9;
    private static final int EVENT_SET_OPEN_COUNT = 1;

    private NonNullList<ItemStack> items = NonNullList.withSize(SLOT_COUNT, ItemStack.EMPTY);
    private int pendingLootTier = 0;

    private final ChestLidController lidController = new ChestLidController();
    private final ContainerOpenersCounter openersCounter = new ContainerOpenersCounter() {
        @Override
        protected void onOpen(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                    SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.55F, 1.35F);
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                    SoundEvents.PISTON_EXTEND, SoundSource.BLOCKS, 0.25F, 1.70F);
        }

        @Override
        protected void onClose(Level level, BlockPos pos, BlockState state) {
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.35, pos.getZ() + 0.5,
                    SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 0.55F, 1.25F);
        }

        @Override
        protected void openerCountChanged(Level level, BlockPos pos, BlockState state, int prevCount, int newCount) {
            level.blockEvent(pos, state.getBlock(), EVENT_SET_OPEN_COUNT, newCount);
        }

        @Override
        public boolean isOwnContainer(Player player) {
            if (player.containerMenu instanceof ChestMenu menu) {
                Container container = menu.getContainer();
                return container == ArasakaCaseBlockEntity.this;
            }
            return false;
        }
    };

    public ArasakaCaseBlockEntity(BlockPos pos, BlockState state) {
        super(ModBlocks.ARASAKA_CASE_BE, pos, state);
    }

    public void setPendingLootTier(int tier) {
        this.pendingLootTier = tier;
        this.setChanged();
    }

    /** Заполняет запечатанный кейс при первом открытии с проверкой World PersistentState для уникальных Edgerunners. */
    public void generatePendingLootIfNeeded(ServerLevel level, @org.jetbrains.annotations.Nullable net.minecraft.server.level.ServerPlayer opener) {
        if (this.pendingLootTier <= 0) return;
        int tier = this.pendingLootTier;
        this.pendingLootTier = 0;

        if (opener != null) {
            PerkManager.addReputation(opener, tier >= 3 ? 10 : (tier == 2 ? 6 : 4));
            PerkManager.addStreetCred(opener, tier >= 3 ? 25 : (tier == 2 ? 15 : 10));
        }

        RandomSource rand = level.getRandom();
        switch (tier) {
            case 1 -> {
                setItem(0, rollNightCityFood(rand));
                setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER1, 3 + rand.nextInt(4)));
                setItem(4, new ItemStack(ModItems.ITEM_COMPONENT_TIER2, 1 + rand.nextInt(3)));
                if (rand.nextFloat() < 0.25F) {
                    setItem(5, rollSkeletonLoot(rand, CyberwareTier.TIER_1, CyberwareTier.TIER_2));
                }
                setItem(6, rollInhaler(rand, 1));
                if (rand.nextFloat() < 0.45F) {
                    setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 1));
                }
                if (rand.nextFloat() < 0.14F) {
                    setItem(8, rollRegularKatana(rand, CyberwareTier.TIER_1, CyberwareTier.TIER_2));
                }
            }
            case 2 -> {
                setItem(0, rollNightCityFood(rand));
                setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER3, 2 + rand.nextInt(3)));
                setItem(4, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, 1 + rand.nextInt(2)));
                if (rand.nextFloat() < 0.35F) {
                    setItem(5, rollSkeletonLoot(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_4));
                }
                setItem(6, rollInhaler(rand, 2));
                setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 1 + rand.nextInt(2)));
                if (rand.nextFloat() < 0.18F) {
                    setItem(8, rollIconicKatana(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_3));
                } else if (rand.nextFloat() < 0.30F) {
                    setItem(8, rollRegularKatana(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_3));
                }
            }
            case 3 -> {
                // Эндгейм-кейс (Ancient City / End City / Trial Chambers): компоненты Ур. 5 + шанс уникального Edgerunners
                setItem(0, rollNightCityFood(rand));
                setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, 2 + rand.nextInt(3)));
                setItem(2, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, 2 + rand.nextInt(3)));
                if (rand.nextFloat() < 0.45F) {
                    setItem(5, rollSkeletonLoot(rand, CyberwareTier.TIER_4, CyberwareTier.TIER_5));
                }
                setItem(6, rollInhaler(rand, 3));
                setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 2));
                if (rand.nextFloat() < 0.35F) {
                    setItem(8, rollIconicKatana(rand, CyberwareTier.TIER_3, CyberwareTier.TIER_4));
                }

                CyberwareWorldState state = CyberwareWorldState.get(level.getServer());
                // 60% шанс выпадения ещё не найденного уникального культового импланта Edgerunners
                if (rand.nextFloat() < 0.60F) {
                    ItemStack unique = state.claimNextUniqueEdgerunner(rand);
                    if (!unique.isEmpty()) {
                        setItem(4, unique);
                        level.playSound(null, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5,
                                this.worldPosition.getZ() + 0.5, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                                SoundSource.BLOCKS, 0.70F, 1.15F);
                    } else {
                        setItem(4, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, 3 + rand.nextInt(3)));
                    }
                } else {
                    setItem(4, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, 2 + rand.nextInt(3)));
                }
            }
            case 4 -> {
                // Кейс Аванпоста Арасаки (поверхностная структура)
                setItem(0, rollNightCityFood(rand));
                setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER3, 3 + rand.nextInt(4)));
                setItem(2, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, 2 + rand.nextInt(3)));
                setItem(3, rollInhaler(rand, 2));
                if (rand.nextFloat() < 0.40F) {
                    setItem(4, rollIconicKatana(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_4));
                    level.playSound(null, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5,
                            this.worldPosition.getZ() + 0.5, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                            SoundSource.BLOCKS, 0.60F, 1.25F);
                } else {
                    setItem(4, rollRegularKatana(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_4));
                }
                if (rand.nextFloat() < 0.45F) {
                    setItem(5, rollSkeletonLoot(rand, CyberwareTier.TIER_2, CyberwareTier.TIER_4));
                }
                setItem(6, rollNightCityFood(rand));
                setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 1 + rand.nextInt(2)));
                setItem(8, rand.nextFloat() < 0.30F
                        ? new ItemStack(ModItems.ARASAKA_DISTRESS_BEACON, 1)
                        : rollInhaler(rand, 3));
            }
            case 5 -> {
                // Кейс Подземной лаборатории Арасаки (элитная оружейная)
                setItem(0, rollNightCityFood(rand));
                setItem(1, new ItemStack(ModItems.ITEM_COMPONENT_TIER4, 3 + rand.nextInt(4)));
                setItem(2, new ItemStack(ModItems.ITEM_COMPONENT_TIER5, 2 + rand.nextInt(4)));
                setItem(3, rollInhaler(rand, 3));
                if (rand.nextFloat() < 0.65F) {
                    setItem(4, rollIconicKatana(rand, CyberwareTier.TIER_3, CyberwareTier.TIER_5));
                    level.playSound(null, this.worldPosition.getX() + 0.5, this.worldPosition.getY() + 0.5,
                            this.worldPosition.getZ() + 0.5, SoundEvents.UI_TOAST_CHALLENGE_COMPLETE,
                            SoundSource.BLOCKS, 0.75F, 1.18F);
                } else {
                    setItem(4, rollRegularKatana(rand, CyberwareTier.TIER_3, CyberwareTier.TIER_5));
                }
                if (rand.nextFloat() < 0.60F) {
                    setItem(5, rollSkeletonLoot(rand, CyberwareTier.TIER_3, CyberwareTier.TIER_5));
                }
                setItem(6, rollNightCityFood(rand));
                setItem(7, new ItemStack(ModItems.IMMUNOBLOCKER, 2 + rand.nextInt(2)));
                setItem(8, rand.nextFloat() < 0.60F
                        ? new ItemStack(ModItems.ARASAKA_DISTRESS_BEACON, 1)
                        : rollInhaler(rand, 3));
            }
            default -> {}
        }
        this.setChanged();
    }

    private static ItemStack rollInhaler(RandomSource rand, int tier) {
        boolean maxDoc = rand.nextBoolean();
        net.minecraft.world.item.Item item = switch (tier) {
            case 1 -> maxDoc ? ModItems.MAXDOC_T1 : ModItems.BOUNCE_BACK_T1;
            case 2 -> maxDoc ? ModItems.MAXDOC_T2 : ModItems.BOUNCE_BACK_T2;
            default -> maxDoc ? ModItems.MAXDOC_T3 : ModItems.BOUNCE_BACK_T3;
        };
        return new ItemStack(item, 1 + rand.nextInt(2));
    }

    private static ItemStack rollNightCityFood(RandomSource rand) {
        net.minecraft.world.item.Item[] pool = {
                ModItems.NICOLA,
                ModItems.BROSEPH,
                ModItems.REAL_WATER,
                ModItems.EEZYBEEF,
                ModItems.SCOP_BURGER,
                ModItems.NIGHT_CITY_RAMEN
        };
        return new ItemStack(pool[rand.nextInt(pool.length)], 1 + rand.nextInt(3));
    }

    private static ItemStack rollRegularKatana(RandomSource rand, CyberwareTier minTier, CyberwareTier maxTier) {
        ItemStack stack = new ItemStack(ModItems.KATANA);
        int span = Math.max(0, maxTier.ordinal() - minTier.ordinal());
        CyberwareTier rolled = CyberwareTier.byOrdinal(minTier.ordinal() + (span > 0 ? rand.nextInt(span + 1) : 0));
        stack.set(ModDataComponents.CYBERWARE_UPGRADE, CyberwareUpgradeHelper.buildData(stack, rolled, false));
        return stack;
    }

    private static ItemStack rollIconicKatana(RandomSource rand, CyberwareTier minTier, CyberwareTier maxTier) {
        net.minecraft.world.item.Item[] pool = {
                ModItems.KATANA_SATORI,
                ModItems.KATANA_BYAKKO,
                ModItems.KATANA_THERMAL
        };
        ItemStack stack = new ItemStack(pool[rand.nextInt(pool.length)]);
        int span = Math.max(0, maxTier.ordinal() - minTier.ordinal());
        CyberwareTier rolled = CyberwareTier.byOrdinal(minTier.ordinal() + (span > 0 ? rand.nextInt(span + 1) : 0));
        stack.set(ModDataComponents.CYBERWARE_UPGRADE, CyberwareUpgradeHelper.buildData(stack, rolled, true));
        return stack;
    }

    private static ItemStack rollSkeletonLoot(RandomSource rand, CyberwareTier minTier, CyberwareTier maxTier) {
        net.minecraft.world.item.Item[] pool = {
                ModItems.RAM_RECOUP,
                ModItems.DENSE_MARROW,
                ModItems.EPIMORPHIC_SKELETON
        };
        ItemStack stack = new ItemStack(pool[rand.nextInt(pool.length)]);
        int span = Math.max(0, maxTier.ordinal() - minTier.ordinal());
        CyberwareTier rolled = CyberwareTier.byOrdinal(minTier.ordinal() + (span > 0 ? rand.nextInt(span + 1) : 0));
        stack.set(ModDataComponents.CYBERWARE_UPGRADE, CyberwareUpgradeHelper.buildData(stack, rolled, false));
        return stack;
    }

    @Override
    public int getContainerSize() {
        return SLOT_COUNT;
    }

    @Override
    protected Component getDefaultName() {
        return Component.translatable("container.sandevistan.arasaka_case");
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        this.items = NonNullList.withSize(this.getContainerSize(), ItemStack.EMPTY);
        if (!this.tryLoadLootTable(input)) {
            ContainerHelper.loadAllItems(input, this.items);
        }
        this.pendingLootTier = input.getIntOr("PendingLootTier", 0);
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!this.trySaveLootTable(output)) {
            ContainerHelper.saveAllItems(output, this.items);
        }
        if (this.pendingLootTier > 0) {
            output.putInt("PendingLootTier", this.pendingLootTier);
        }
    }

    public static void lidAnimateTick(Level level, BlockPos pos, BlockState state, ArasakaCaseBlockEntity be) {
        be.lidController.tickLid();
    }

    @Override
    public boolean triggerEvent(int id, int type) {
        if (id == EVENT_SET_OPEN_COUNT) {
            this.lidController.shouldBeOpen(type > 0);
            return true;
        }
        return super.triggerEvent(id, type);
    }

    @Override
    public void startOpen(ContainerUser user) {
        if (!this.remove && !user.getLivingEntity().isSpectator()) {
            this.openersCounter.incrementOpeners(user.getLivingEntity(), this.getLevel(),
                    this.getBlockPos(), this.getBlockState(), user.getContainerInteractionRange());
        }
    }

    @Override
    public void stopOpen(ContainerUser user) {
        if (!this.remove && !user.getLivingEntity().isSpectator()) {
            this.openersCounter.decrementOpeners(user.getLivingEntity(), this.getLevel(),
                    this.getBlockPos(), this.getBlockState());
        }
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return this.items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    public float getOpenNess(float partialTick) {
        return this.lidController.getOpenness(partialTick);
    }

    @Override
    protected AbstractContainerMenu createMenu(int syncId, Inventory playerInventory) {
        return new ChestMenu(MenuType.GENERIC_9x1, syncId, playerInventory, this, 1);
    }
}
