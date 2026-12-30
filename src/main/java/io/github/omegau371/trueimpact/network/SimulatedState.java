package io.github.omegau371.trueimpact.network;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;

/** Read-only, local Simulated 1.3.0 observations. Never serialize a block entity or inspect user input. */
public final class SimulatedState {
    private SimulatedState() {}

    private static final Direction[] SIDES = Direction.values();
    private static final ResourceLocation DOCK = ResourceLocation.parse("simulated:docking_connector");

    public static DeviceData capture(ServerLevel level, BlockPos pos, BlockState material) {
        var id = BuiltInRegistries.BLOCK.getKey(material.getBlock());
        if (!id.getNamespace().equals("simulated") || !level.isLoaded(pos)) return DeviceData.EMPTY;
        BlockState state = level.getBlockState(pos);
        if (!state.is(material.getBlock())) return DeviceData.EMPTY;
        String path = id.getPath();
        boolean head = path.equals("paired_docking_connector");
        if (head) {
            // The invisible extension points back at the local base, never at the remote dock.
            Direction back = state.getValue(BlockStateProperties.FACING);
            pos = pos.relative(back);
            if (!level.isLoaded(pos)) return DeviceData.EMPTY;
            state = level.getBlockState(pos);
            if (!DOCK.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock()))
                || state.getValue(BlockStateProperties.FACING) != back.getOpposite()) return DeviceData.EMPTY;
            path = DOCK.getPath();
        }
        if (!state.hasBlockEntity()) return DeviceData.EMPTY;
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null || be.isRemoved() || !be.getBlockState().is(state.getBlock())) return DeviceData.EMPTY;
        CreateBreakState spin = CreateBreakState.rotation(level, be, state, path);
        try {
            if (path.endsWith("_portable_engine")) {
                int burn = (int) Read.BURN.of(be);
                // An externally driven engine with no remaining burn time has no hot fragments.
                return new DeviceData(burn > 0, burn > 0 && (boolean) Read.BLUE.of(be), false, burn, spin);
            }
            return switch (path) {
                case "docking_connector" -> dock(be, head);
                case "analog_transmission", "swivel_bearing" -> {
                    // The visible cog is a second kinetic node and can turn at a different rate.
                    Object cog = Read.COG.of(be);
                    boolean linked = path.equals("swivel_bearing") && (boolean) Read.LINKED.of(be);
                    CreateBreakState rim = cog instanceof BlockEntity wheel && !wheel.isRemoved()
                        ? CreateBreakState.rotation(level, wheel, state, path) : spin;
                    yield new DeviceData(rim.rpm() != 0, false, linked, 0, rim);
                }
                case "gimbal_sensor" -> {
                    int output = 0;
                    for (Direction side : SIDES) output = Math.max(output, state.getSignal(level, pos, side));
                    yield signal(output);
                }
                case "rope_connector", "rope_winch" -> {
                    Object holder = Read.HOLDER.of(be);
                    boolean attached = (boolean) Read.ATTACHED.of(holder);
                    yield new DeviceData(spin.rpm() != 0, attached, false, 0, spin);
                }
                case "redstone_accumulator", "redstone_inductor" -> {
                    int signal = state.getSignal(level, pos, state.getValue(BlockStateProperties.HORIZONTAL_FACING));
                    var inverted = state.getBlock().getStateDefinition().getProperty("inverted");
                    int charge = inverted != null && Boolean.TRUE.equals(state.getValue(inverted)) ? 15 - signal : signal;
                    yield new DeviceData(signal > 0, charge > 0, false, charge, spin);
                }
                case "throttle_lever" -> signal((int) Read.THROTTLE.of(be));
                case "laser_pointer" -> signal((int) Read.POWER.of(be));
                case "optical_sensor" -> active((boolean) Read.HIT.of(be), spin);
                case "altitude_sensor" -> signal((int) Read.SIGNAL.of(be));
                case "velocity_sensor" -> velocitySensor(be, state);
                case "physics_assembler" -> active((boolean) Read.ASSEMBLED.of(be), spin);
                case "torsion_spring" -> {
                    float angle = (float) Read.ANGLE.of(be);
                    boolean wound = Float.isFinite(angle) && Math.abs(angle) > .01f;
                    yield new DeviceData(spin.rpm() != 0, wound, false, Math.round(Math.abs(angle)), spin);
                }
                case "steering_wheel" -> {
                    // The wheel turns independently from its output shaft. The renderer uses its local up axis.
                    Direction facing = state.getValue(BlockStateProperties.HORIZONTAL_FACING);
                    float rpm = spin.rpm() == 0 ? 0 : (float) Read.STEERING.of(be);
                    yield rotor(rpm, facing.getAxis());
                }
                case "directional_gearshift" -> {
                    if (spin.rpm() == 0) yield DeviceData.EMPTY;
                    Direction input = (Direction) Read.INPUT.of(be);
                    float scale = (float) Output.MODIFIER.invoke(be, input.getOpposite());
                    yield rotor(spin.rpm() * scale, spin.axis());
                }
                default -> active(spin.rpm() != 0, spin);
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError absent) {
            return spin == CreateBreakState.EMPTY ? DeviceData.EMPTY : new DeviceData(false, false, false, 0, spin);
        }
    }

    private static DeviceData rotor(float rpm, Direction.Axis axis) {
        if (!Float.isFinite(rpm) || rpm == 0 || axis == null) return DeviceData.EMPTY;
        return active(true, new CreateBreakState(rpm, axis, null, null));
    }

    private static DeviceData velocitySensor(BlockEntity be, BlockState state) throws ReflectiveOperationException {
        float speed = (float) Read.VELOCITY.of(be);
        int maximum = (int) Read.VALUE.of(Read.MAXIMUM.of(be));
        if (maximum <= 0 || !Float.isFinite(speed) || speed == 0) return DeviceData.EMPTY;
        // Client fan target is +/- one radian per tick at full scale. Its easing runs only on the client.
        float rpm = (float) (Math.clamp(speed / maximum, -1f, 1f) * (1200 / Math.TAU));
        var axis = (Direction.Axis) Sensor.AXIS.invoke(null, state);
        return rotor(rpm, axis);
    }

    private static DeviceData active(boolean active, CreateBreakState spin) {
        return active || spin.rpm() != 0 ? new DeviceData(active, false, false, 0, spin) : DeviceData.EMPTY;
    }

    private static DeviceData signal(int value) {
        return value > 0 ? new DeviceData(true, false, false, value, CreateBreakState.EMPTY) : DeviceData.EMPTY;
    }

    private static DeviceData dock(BlockEntity be, boolean head) throws ReflectiveOperationException {
        boolean open = (boolean) Read.EXTENDED.of(be);
        boolean locked = (boolean) Read.LOCKED.of(be);
        if (head && !open && !locked) return DeviceData.EMPTY;
        Object battery = Dock.BATTERY.get(be);
        int stored = battery == null ? 0 : (int) Read.ENERGY.of(battery);
        Object tank = Dock.TANK.get(be);
        CreateBreakState contents = CreateBreakState.EMPTY;
        if (tank != null && Dock.AMOUNT.getLong(tank) > 0) {
            Object type = Dock.TYPE.get(tank);
            if (type != null && Dock.FLUID.get(type) instanceof Fluid fluid) {
                ResourceLocation id = BuiltInRegistries.FLUID.getKey(fluid);
                // Simulated can also hold gases. Unknown types are deliberately dry.
                if (id != null && !fluid.getFluidType().isLighterThanAir() && knownLiquid(id)) {
                    contents = new CreateBreakState(0, null, null, id);
                }
            }
        }
        return new DeviceData(locked, stored > 0, open, 0, contents);
    }

    private static boolean knownLiquid(ResourceLocation id) {
        return switch (id.toString()) {
            case "minecraft:water", "minecraft:flowing_water", "minecraft:lava", "minecraft:flowing_lava",
                 "create:honey", "create:flowing_honey", "create:chocolate", "create:flowing_chocolate",
                 "create:tea", "create:flowing_tea", "create:potion", "create:flowing_potion",
                 "neoforge:milk", "neoforge:flowing_milk" -> true;
            default -> false;
        };
    }

    // Resolve only the public accessors used by the encountered block. Never retain a level or entity.
    private enum Read {
        COG("getExtraKinetics"), BURN("getCurrentBurnTime"), BLUE("isSuperHeated"), HOLDER("getBehavior"), ATTACHED("isAttached"),
        THROTTLE("getState"), POWER("getPower"), HIT("hasHit"), SIGNAL("getSignal"),
        VELOCITY("getAdjustedVelocity"), MAXIMUM("getMaxSpeed"), VALUE("getValue"),
        ASSEMBLED("isPrimaryAssembler"), ANGLE("getAngle"), LINKED("isAssembled"),
        STEERING("getLogicalSpeed"), INPUT("getSourceFacing"), EXTENDED("isExtended"),
        LOCKED("isLocked"), ENERGY("getEnergy");

        private final ClassValue<Optional<Method>> methods;

        Read(String name) {
            methods = new ClassValue<>() {
                @Override protected Optional<Method> computeValue(Class<?> type) {
                    try {
                        return Optional.of(type.getMethod(name));
                    } catch (NoSuchMethodException absent) {
                        return Optional.empty();
                    }
                }
            };
        }

        Object of(Object be) throws ReflectiveOperationException {
            return methods.get(be.getClass()).orElseThrow(NoSuchMethodException::new).invoke(be);
        }
    }

    private static Class<?> type(String path) throws ClassNotFoundException {
        return Class.forName("dev.simulated_team.simulated.content.blocks." + path, false, SimulatedState.class.getClassLoader());
    }

    private static final class Output {
        static final Method MODIFIER;
        static {
            try {
                MODIFIER = type("directional_gearshift.DirectionalGearshiftBlockEntity")
                    .getMethod("getRotationSpeedModifier", Direction.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private static final class Sensor {
        static final Method AXIS;
        static {
            try {
                AXIS = type("util.AbstractDirectionalAxisBlock").getMethod("getAxis", BlockState.class);
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }

    private static final class Dock {
        static final Field TANK, BATTERY, AMOUNT, TYPE, FLUID;
        static {
            try {
                var dock = type("docking_connector.DockingConnectorBlockEntity");
                TANK = dock.getField("tank");
                BATTERY = dock.getField("battery");
                AMOUNT = TANK.getType().getField("amount");
                TYPE = TANK.getType().getField("type");
                FLUID = TYPE.getType().getField("fluid");
            } catch (ReflectiveOperationException e) {
                throw new ExceptionInInitializerError(e);
            }
        }
    }
}
