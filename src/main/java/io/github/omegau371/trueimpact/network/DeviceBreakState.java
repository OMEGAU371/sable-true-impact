package io.github.omegau371.trueimpact.network;

import java.lang.reflect.Field;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/** Observe the machine before its block entity and neighbours are torn down. Never unpack loot. */
final class DeviceBreakState {
    private DeviceBreakState() {}

    static DeviceData capture(ServerLevel level, BlockPos pos, BlockState state, String namespace, String path) {
        if ((!state.hasBlockEntity() && !path.equals("paired_docking_connector")) || !level.isLoaded(pos)) return DeviceData.EMPTY;
        try {
            if (!level.getBlockState(pos).is(state.getBlock())) return DeviceData.EMPTY;
            if (namespace.equals("simulated")) return SimulatedState.capture(level, pos, state);
            if (namespace.equals("offroad") && (path.equals("borehead_bearing") || path.equals("wheel_mount"))
                    || namespace.equals("aeronautics") && path.equals("mounted_potato_cannon")) {
                var entity = level.getBlockEntity(pos);
                if (entity == null || entity.isRemoved() || !entity.getBlockState().is(state.getBlock())) return DeviceData.EMPTY;
                return new DeviceData(false, false, false, 0, CreateBreakState.rotation(level, entity, state, path));
            }
            if (namespace.equals("create")) return CreateSignals.read(level, pos, path);
            if (namespace.equals("aeronautics") && path.equals("adjustable_burner")) {
                var burner = level.getBlockEntity(pos);
                if (burner == null || burner.isRemoved() || !burner.getBlockState().is(state.getBlock())) {
                    return DeviceData.EMPTY;
                }
                return signal(AdjustableBurner.strength(burner));
            }
            if (!namespace.equals("minecraft")) return DeviceData.EMPTY;
            return switch (path) {
                case "chest", "trapped_chest" -> opened(ChestBlockEntity.getOpenCount(level, pos) > 0);
                case "ender_chest" -> {
                    if (level.getBlockEntity(pos) instanceof EnderChestBlockEntity chest) {
                        for (var player : level.players()) {
                            if (player.getEnderChestInventory().isActiveChest(chest)) yield opened(true);
                        }
                    }
                    yield DeviceData.EMPTY;
                }
                case "spawner" -> active(level.getBlockEntity(pos) instanceof SpawnerBlockEntity spawner
                    && Spawner.NEAR != null && (boolean)Spawner.NEAR.invoke(spawner.getSpawner(), level, pos));
                case "bell" -> active(level.getBlockEntity(pos) instanceof BellBlockEntity bell && bell.shaking);
                case "beacon" -> active(level.getBlockEntity(pos) instanceof BeaconBlockEntity beacon && !beacon.getBeamSections().isEmpty());
                case "conduit" -> active(level.getBlockEntity(pos) instanceof ConduitBlockEntity conduit && conduit.isActive());
                case "jukebox" -> active(level.getBlockEntity(pos) instanceof JukeboxBlockEntity box && box.getSongPlayer().isPlaying());
                case "comparator" -> level.getBlockEntity(pos) instanceof ComparatorBlockEntity comparator
                    ? signal(comparator.getOutputSignal()) : DeviceData.EMPTY;
                case "brewing_stand" -> active(level.getBlockEntity(pos) instanceof BrewingStandBlockEntity stand
                    && Brew.TICKS != null && Brew.TICKS.getInt(stand) > 0);
                case "dispenser", "dropper", "hopper", "crafter" -> {
                    BlockEntity entity = level.getBlockEntity(pos);
                    if (entity instanceof RandomizableContainer random && random.getLootTable() != null) yield DeviceData.EMPTY;
                    yield entity instanceof Container contents && !contents.isEmpty()
                        ? new DeviceData(false, true, false, 0, CreateBreakState.EMPTY) : DeviceData.EMPTY;
                }
                default -> path.endsWith("shulker_box") && level.getBlockEntity(pos) instanceof ShulkerBoxBlockEntity box
                    ? opened(box.getAnimationStatus() != ShulkerBoxBlockEntity.AnimationStatus.CLOSED) : DeviceData.EMPTY;
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return DeviceData.EMPTY;
        }
    }

    static Vec3 direction(BlockState state, String path) {
        if (!state.hasProperty(BlockStateProperties.FACING)) return Vec3.ZERO;
        boolean directional = switch (path) {
            case "piston", "sticky_piston", "piston_head" -> !state.hasProperty(BlockStateProperties.EXTENDED)
                || state.getValue(BlockStateProperties.EXTENDED);
            case "dispenser", "dropper" -> state.getValue(BlockStateProperties.TRIGGERED);
            case "observer", "lightning_rod" -> state.getValue(BlockStateProperties.POWERED);
            default -> false;
        };
        if (!directional) return Vec3.ZERO;
        var facing = state.getValue(BlockStateProperties.FACING);
        return Vec3.atLowerCornerOf((path.equals("observer") ? facing.getOpposite() : facing).getNormal());
    }

    private static DeviceData active(boolean value) {
        return value ? new DeviceData(true, false, false, 0, CreateBreakState.EMPTY) : DeviceData.EMPTY;
    }

    private static DeviceData opened(boolean value) {
        return value ? new DeviceData(false, false, true, 0, CreateBreakState.EMPTY) : DeviceData.EMPTY;
    }

    private static DeviceData signal(int value) {
        return value > 0 ? new DeviceData(true, false, false, value, CreateBreakState.EMPTY) : DeviceData.EMPTY;
    }

    // Aeronautics renders the flame from this stored signal. The powered property alone can be stale.
    static final class AdjustableBurner {
        static int strength(Object burner) {
            try {
                Object value = burner.getClass().getMethod("getSignalStrength").invoke(burner);
                return value instanceof Integer strength && strength > 0 && strength <= 15 ? strength : 0;
            } catch (ReflectiveOperationException unavailable) {
                return 0;
            }
        }
    }

    private static final class Spawner {
        static final java.lang.reflect.Method NEAR = near();

        private static java.lang.reflect.Method near() {
            try {
                var method = net.minecraft.world.level.BaseSpawner.class.getDeclaredMethod("isNearPlayer",
                    net.minecraft.world.level.Level.class, BlockPos.class);
                return method.trySetAccessible() ? method : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }
    }

    private static final class Brew {
        static final Field TICKS = ticks();

        private static Field ticks() {
            try {
                Field field = BrewingStandBlockEntity.class.getDeclaredField("brewTime");
                return field.trySetAccessible() ? field : null;
            } catch (ReflectiveOperationException | RuntimeException ignored) {
                return null;
            }
        }
    }

    /** Only query public numeric/boolean device state. No display text, frequencies or inventories. */
    private static final class CreateSignals {
        static DeviceData read(ServerLevel level, BlockPos pos, String path) throws ReflectiveOperationException {
            if (path.endsWith("_toolbox")) path = "toolbox";
            if (path.endsWith("nixie_tube")) path = "nixie_tube";
            switch (path) {
                case "analog_lever", "stockpile_switch", "nixie_tube", "display_board", "redstone_link", "toolbox" -> {}
                default -> { return DeviceData.EMPTY; }
            }
            var entity = level.getBlockEntity(pos);
            if (entity == null || entity.isRemoved()) return DeviceData.EMPTY;
            var type = entity.getClass();
            return switch (path) {
                case "analog_lever" -> signal((int)type.getMethod("getState").invoke(entity));
                case "stockpile_switch" -> {
                    boolean powered = (boolean)type.getMethod("isPowered").invoke(entity);
                    float fill = (float)type.getMethod("getLevelForDisplay").invoke(entity);
                    yield new DeviceData(powered, false, false, Math.clamp(Math.round(fill * 15), 0, 15), CreateBreakState.EMPTY);
                }
                case "redstone_link" -> signal(Math.max((int)type.getMethod("getSignal").invoke(entity),
                    (int)type.getMethod("getReceivedSignal").invoke(entity)));
                case "nixie_tube" -> {
                    if (type.getField("signalState").get(entity) != null) yield active(true);
                    yield (boolean)type.getMethod("reactsToRedstone").invoke(entity)
                        ? signal((int)type.getMethod("getRedstoneStrength").invoke(entity)) : DeviceData.EMPTY;
                }
                case "display_board" -> {
                    var controller = type.getMethod("getController").invoke(entity);
                    yield active(controller != null && type.getField("isRunning").getBoolean(controller));
                }
                case "toolbox" -> {
                    var field = type.getDeclaredField("openTracker");
                    if (!field.trySetAccessible()) yield DeviceData.EMPTY;
                    Object tracker = field.get(entity);
                    yield opened(tracker != null && tracker.getClass().getField("openCount").getInt(tracker) > 0);
                }
                default -> DeviceData.EMPTY;
            };
        }
    }
}
