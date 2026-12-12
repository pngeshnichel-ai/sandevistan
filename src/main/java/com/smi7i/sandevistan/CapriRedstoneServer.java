package com.smi7i.sandevistan;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DiodeBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * Серверный модуль взаимодействия Капри с редстоуном и цепной перегрузки «Чёрного заслона»:
 * 1. Удалённый взлом механизмов под прицелом (кнопки, рычаги, железные/деревянные двери, люки,
 *    раздатчики/выбрасыватели, поршни, повторители, компараторы, лампы, ТНТ): переключение или временная перегрузка;
 * 2. Цепная перегрузка Чёрного заслона (triggerBlackwallOverload): активация ТНТ, сбой повторителей/механизмов,
 *    глушение спавнеров и дезориентация мобов вокруг с глитч-частицами и дугами Чёрного заслона.
 */
public final class CapriRedstoneServer {
    public static final double REMOTE_HACK_RANGE = 22.0;
    private static final int BLACKWALL_OVERLOAD_RADIUS = 9;
    private static final int MAX_CHAIN_BLOCKS = 28;

    private static final class OverloadedBlock {
        final ServerLevel level;
        final BlockPos pos;
        final boolean isSpawner;
        int ticksLeft;

        OverloadedBlock(ServerLevel level, BlockPos pos, boolean isSpawner, int ticksLeft) {
            this.level = level;
            this.pos = pos.immutable();
            this.isSpawner = isSpawner;
            this.ticksLeft = ticksLeft;
        }
    }

    private static final List<OverloadedBlock> OVERLOADED = new ArrayList<>();

    private CapriRedstoneServer() {}

    public static void init() {
        ServerTickEvents.END_SERVER_TICK.register(CapriRedstoneServer::tick);
    }

    /** Проверяет, может ли блок быть удалённо взломан ИИ-чипом Капри. */
    public static boolean isHackableMechanism(Block block) {
        return block instanceof LeverBlock
                || block instanceof ButtonBlock
                || block instanceof DoorBlock
                || block instanceof TrapDoorBlock
                || block instanceof FenceGateBlock
                || block instanceof DispenserBlock
                || block instanceof PistonBaseBlock
                || block instanceof RepeaterBlock
                || block instanceof ComparatorBlock
                || block instanceof RedstoneLampBlock
                || block == Blocks.TNT
                || block == Blocks.SPAWNER
                || block == Blocks.TRIAL_SPAWNER;
    }

    /** Обработка C2S-запроса на удалённый взлом редстоун-компонента под прицелом. */
    public static void handleRemoteHack(ServerPlayer player, CapriRedstoneHackPayload payload) {
        if (player == null || !CyberdeckServer.hasCapri(player) || !player.isAlive() || player.isSpectator()) return;
        ServerLevel level = player.level();
        BlockPos pos = payload.pos();
        if (!level.isLoaded(pos)) return;
        if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) > REMOTE_HACK_RANGE * REMOTE_HACK_RANGE) {
            return;
        }

        BlockState state = level.getBlockState(pos);
        if (!isHackableMechanism(state.getBlock())) return;

        boolean overload = payload.mode() == CapriRedstoneHackPayload.MODE_OVERLOAD_LOCK;
        float ramCost = overload ? 2.0F : 1.0F;
        if (!CyberdeckServer.tryConsumeRam(player, ramCost)) {
            level.playSound(null, player.getX(), player.getY(), player.getZ(),
                    ModSounds.QUICKHACK_FAIL, SoundSource.PLAYERS, 0.65F, 0.85F);
            return;
        }

        boolean acted = applyMechanismHack(player, level, pos, state, overload);
        if (!acted) return;

        // Интеллект -> «Хакер протоколов»: при взломе механизма/спавнера через Капри восстанавливается 3 RAM
        if (PerkManager.hasProtocolHacker(player)) {
            CyberdeckServer.restoreRam(player, 3.0F);
        }

        Vec3 eye = player.getEyePosition().add(0.0, -0.15, 0.0);
        double tx = pos.getX() + 0.5;
        double ty = pos.getY() + 0.5;
        double tz = pos.getZ() + 0.5;
        int fxColor = overload ? 0xFF1C3C : 0x2CE8F5;
        int fxKind = overload ? QuickhackFxPayload.KIND_BLACKWALL_ARC : QuickhackFxPayload.KIND_UPLOAD;

        CyberdeckServer.broadcastFx(level, new QuickhackFxPayload(
                fxKind, fxColor, eye.x, eye.y, eye.z, tx, ty, tz, overload ? 1.15F : 0.80F));

        level.sendParticles(ParticleTypes.ELECTRIC_SPARK, tx, ty, tz, overload ? 22 : 12, 0.35, 0.35, 0.35, 0.14);
        if (overload) {
            level.sendParticles(ParticleTypes.SMOKE, tx, ty + 0.2, tz, 12, 0.3, 0.3, 0.3, 0.04);
        }
        level.playSound(null, tx, ty, tz,
                overload ? ModSounds.BOOM_ZAP : ModSounds.QUICKHACK_COMPLETE,
                SoundSource.BLOCKS, 0.72F, overload ? 0.95F : 1.35F);
    }

    /**
     * Расширение скрипта «Врата Чёрного заслона»: цепная перегрузка всех редстоун-механизмов, ТНТ и спавнеров
     * в радиусе 9 блоков + дезориентация мобов вокруг с алыми глитч-дугами и частицами.
     */
    public static int triggerBlackwallOverload(ServerPlayer caster, ServerLevel level, Vec3 center) {
        int cx = (int) Math.floor(center.x);
        int cy = (int) Math.floor(center.y);
        int cz = (int) Math.floor(center.z);
        int r = BLACKWALL_OVERLOAD_RADIUS;
        int rSq = r * r;

        List<BlockPos> targets = new ArrayList<>();
        BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) {
            for (int dy = -4; dy <= 5; dy++) {
                int y = cy + dy;
                if (y < level.getMinY() || y >= level.getMaxY()) continue;
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dy * dy + dz * dz > rSq) continue;
                    cursor.set(cx + dx, y, cz + dz);
                    if (!level.isLoaded(cursor)) continue;
                    Block b = level.getBlockState(cursor).getBlock();
                    if (isHackableMechanism(b)) {
                        targets.add(cursor.immutable());
                        if (targets.size() >= MAX_CHAIN_BLOCKS) break;
                    }
                }
                if (targets.size() >= MAX_CHAIN_BLOCKS) break;
            }
            if (targets.size() >= MAX_CHAIN_BLOCKS) break;
        }

        int overloadedCount = 0;
        for (BlockPos pos : targets) {
            BlockState st = level.getBlockState(pos);
            if (applyMechanismHack(caster, level, pos, st, true)) {
                overloadedCount++;
                double bx = pos.getX() + 0.5;
                double by = pos.getY() + 0.5;
                double bz = pos.getZ() + 0.5;
                level.sendParticles(ParticleTypes.ELECTRIC_SPARK, bx, by, bz, 12, 0.35, 0.35, 0.35, 0.14);
                level.sendParticles(ParticleTypes.SMOKE, bx, by + 0.15, bz, 8, 0.25, 0.25, 0.25, 0.03);
                if (overloadedCount <= 10) {
                    CyberdeckServer.broadcastFx(level, new QuickhackFxPayload(
                            QuickhackFxPayload.KIND_BLACKWALL_ARC, 0xFF1C3C,
                            center.x, center.y, center.z, bx, by, bz, 0.95F));
                }
            }
        }

        // Дезориентация мобов в зоне перегрузки Чёрного заслона (слепота, тошнота, сброс цели атаки)
        AABB box = new AABB(center.x - r, center.y - 4.0, center.z - r, center.x + r, center.y + 5.0, center.z + r);
        List<LivingEntity> mobs = level.getEntitiesOfClass(LivingEntity.class, box,
                e -> e != caster && e.isAlive() && !e.isSpectator() && !caster.isAlliedTo(e));
        for (LivingEntity e : mobs) {
            if (e.distanceToSqr(center) > rSq) continue;
            e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80, 0, false, true));
            e.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 70, 1, false, true));
            if (e instanceof Mob mob) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
            level.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                    e.getX(), e.getY() + e.getBbHeight() * 0.7, e.getZ(), 8, 0.3, 0.3, 0.3, 0.10);
        }

        return overloadedCount;
    }

    private static boolean applyMechanismHack(ServerPlayer player, ServerLevel level, BlockPos pos,
                                              BlockState state, boolean overload) {
        Block block = state.getBlock();

        if (block == Blocks.TNT) {
            if (TntBlock.prime(level, pos)) {
                if (level.getBlockState(pos).is(Blocks.TNT)) {
                    level.removeBlock(pos, false);
                }
                return true;
            }
            return false;
        }

        if (block == Blocks.SPAWNER || block == Blocks.TRIAL_SPAWNER) {
            registerOverload(level, pos, true, 200); // 10 сек глушения и импульсов
            level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                    SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 0.75F, 0.65F);
            return true;
        }

        if (block instanceof LeverBlock lever) {
            lever.pull(state, level, pos, player);
            if (overload) registerOverload(level, pos, false, 120);
            return true;
        }

        if (block instanceof ButtonBlock button) {
            button.press(state, level, pos, player);
            return true;
        }

        if (block instanceof DoorBlock door) {
            door.setOpen(player, level, state, pos, !door.isOpen(state));
            if (overload) registerOverload(level, pos, false, 120);
            return true;
        }

        if (block instanceof TrapDoorBlock) {
            boolean nextOpen = !state.getValue(TrapDoorBlock.OPEN);
            level.setBlock(pos, state.setValue(TrapDoorBlock.OPEN, nextOpen), 3);
            level.playSound(null, pos, nextOpen ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE,
                    SoundSource.BLOCKS, 0.7F, 1.1F);
            if (overload) registerOverload(level, pos, false, 120);
            return true;
        }

        if (block instanceof FenceGateBlock) {
            boolean nextOpen = !state.getValue(FenceGateBlock.OPEN);
            level.setBlock(pos, state.setValue(FenceGateBlock.OPEN, nextOpen), 3);
            level.playSound(null, pos, nextOpen ? SoundEvents.FENCE_GATE_OPEN : SoundEvents.FENCE_GATE_CLOSE,
                    SoundSource.BLOCKS, 0.7F, 1.1F);
            return true;
        }

        if (block instanceof DispenserBlock) {
            state.tick(level, pos, level.getRandom());
            if (overload) registerOverload(level, pos, false, 80);
            return true;
        }

        if (block instanceof PistonBaseBlock) {
            Direction facing = state.getValue(PistonBaseBlock.FACING);
            boolean extended = state.getValue(PistonBaseBlock.EXTENDED);
            level.blockEvent(pos, block, extended ? 1 : 0, facing.get3DDataValue());
            if (overload) registerOverload(level, pos, false, 100);
            return true;
        }

        if (block instanceof RepeaterBlock) {
            if (overload) {
                int randomDelay = 1 + level.getRandom().nextInt(4);
                BlockState glitched = state
                        .setValue(RepeaterBlock.LOCKED, true)
                        .setValue(RepeaterBlock.DELAY, randomDelay)
                        .setValue(DiodeBlock.POWERED, !state.getValue(DiodeBlock.POWERED));
                level.setBlock(pos, glitched, 3);
                level.updateNeighborsAt(pos, block);
                registerOverload(level, pos, false, 120); // 6с блокировки/глитча
            } else {
                int nextDelay = (state.getValue(RepeaterBlock.DELAY) % 4) + 1;
                level.setBlock(pos, state.setValue(RepeaterBlock.DELAY, nextDelay), 3);
                level.updateNeighborsAt(pos, block);
            }
            return true;
        }

        if (block instanceof ComparatorBlock) {
            ComparatorMode next = state.getValue(ComparatorBlock.MODE) == ComparatorMode.COMPARE
                    ? ComparatorMode.SUBTRACT : ComparatorMode.COMPARE;
            level.setBlock(pos, state.setValue(ComparatorBlock.MODE, next), 3);
            level.updateNeighborsAt(pos, block);
            if (overload) registerOverload(level, pos, false, 100);
            return true;
        }

        if (block instanceof RedstoneLampBlock) {
            level.setBlock(pos, state.cycle(RedstoneLampBlock.LIT), 3);
            if (overload) registerOverload(level, pos, false, 100);
            return true;
        }

        return false;
    }

    private static void registerOverload(ServerLevel level, BlockPos pos, boolean isSpawner, int ticks) {
        OVERLOADED.removeIf(o -> o.level == level && o.pos.equals(pos));
        OVERLOADED.add(new OverloadedBlock(level, pos, isSpawner, ticks));
    }

    private static void tick(MinecraftServer server) {
        if (OVERLOADED.isEmpty()) return;
        for (Iterator<OverloadedBlock> it = OVERLOADED.iterator(); it.hasNext(); ) {
            OverloadedBlock ov = it.next();
            ov.ticksLeft--;
            if (!ov.level.isLoaded(ov.pos)) {
                it.remove();
                continue;
            }
            BlockState st = ov.level.getBlockState(ov.pos);
            double bx = ov.pos.getX() + 0.5;
            double by = ov.pos.getY() + 0.5;
            double bz = ov.pos.getZ() + 0.5;

            if (ov.ticksLeft % 10 == 0) {
                ov.level.sendParticles(ParticleTypes.ELECTRIC_SPARK, bx, by + 0.25, bz, 4, 0.28, 0.25, 0.28, 0.08);
                if (ov.isSpawner) {
                    ov.level.sendParticles(ParticleTypes.SMOKE, bx, by + 0.45, bz, 5, 0.35, 0.30, 0.35, 0.02);
                    // Глушение спавнера: дезориентация и ослабление всех мобов, появляющихся рядом
                    AABB zone = new AABB(ov.pos).inflate(4.5);
                    for (Mob mob : ov.level.getEntitiesOfClass(Mob.class, zone, Mob::isAlive)) {
                        mob.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 35, 3, false, true));
                        mob.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 40, 1, false, true));
                        mob.setTarget(null);
                    }
                } else if (st.getBlock() instanceof RepeaterBlock && ov.ticksLeft % 20 == 0) {
                    // Хаотичное мерцание сигнала перегруженного повторителя
                    ov.level.setBlock(ov.pos, st.cycle(DiodeBlock.POWERED), 3);
                    ov.level.updateNeighborsAt(ov.pos, st.getBlock());
                } else if (st.getBlock() instanceof RedstoneLampBlock && ov.ticksLeft % 20 == 0) {
                    ov.level.setBlock(ov.pos, st.cycle(RedstoneLampBlock.LIT), 3);
                }
            }

            if (ov.ticksLeft <= 0) {
                // Снимаем временную блокировку с повторителя после окончания перегрузки
                if (st.getBlock() instanceof RepeaterBlock && st.getValue(RepeaterBlock.LOCKED)) {
                    ov.level.setBlock(ov.pos, st.setValue(RepeaterBlock.LOCKED, false), 3);
                    ov.level.updateNeighborsAt(ov.pos, st.getBlock());
                }
                it.remove();
            }
        }
    }
}
