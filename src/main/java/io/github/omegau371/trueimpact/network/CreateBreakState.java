package io.github.omegau371.trueimpact.network;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.fluids.IFluidTank;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;

/** Local Create motion and contents immediately before removal. Never query a client or a neighbouring fluid source. */
public record CreateBreakState(float rpm, Direction.Axis axis, Direction flow, ResourceLocation fluid) {
    public static final CreateBreakState EMPTY = new CreateBreakState(0, null, null, null);

    public static CreateBreakState capture(ServerLevel level, BlockPos absolute, BlockState material) {
        var id = BuiltInRegistries.BLOCK.getKey(material.getBlock());
        if (!id.getNamespace().equals("create")) return EMPTY;
        String path = id.getPath();
        if (!material.hasBlockEntity() && !path.equals("water_wheel_structure")) return EMPTY;
        if (!level.isLoaded(absolute)) return EMPTY;
        BlockState state = level.getBlockState(absolute);
        if (!state.is(material.getBlock())) return EMPTY; // A cover has no machine behind it.
        if (path.equals("water_wheel_structure")) {
            // A large wheel's outer cells point towards its centre, sometimes via one more cell.
            for (int i = 0; i < 2 && state.is(material.getBlock()); i++) {
                absolute = absolute.relative(state.getValue(BlockStateProperties.FACING));
                if (!level.isLoaded(absolute)) return EMPTY;
                state = level.getBlockState(absolute);
            }
            if (!BuiltInRegistries.BLOCK.getKey(state.getBlock()).equals(WHEEL)) return EMPTY;
            path = WHEEL.getPath();
        }
        BlockEntity entity = level.getBlockEntity(absolute);
        if (entity == null || entity.isRemoved() || !entity.getBlockState().is(state.getBlock())) return EMPTY;
        CreateBreakState spin = rotation(level, entity, state, path);
        try {
            return switch (path) {
                case "mechanical_pump" -> spin.rpm == 0 ? spin : Pipes.read(entity, state, spin);
                case "fluid_pipe", "glass_fluid_pipe", "encased_fluid_pipe",
                     "smart_fluid_pipe" -> Pipes.read(entity, state, spin);
                case "fluid_valve" -> {
                    var enabled = state.getBlock().getStateDefinition().getProperty("enabled");
                    yield enabled != null && Boolean.TRUE.equals(state.getValue(enabled))
                        ? Pipes.read(entity, state, spin) : spin;
                }
                case "fluid_tank", "creative_fluid_tank" -> spin.withFluid(tank(level, entity), null);
                case "item_drain", "spout", "basin", "hose_pulley" ->
                    spin.withFluid(reservoir(level, absolute, path), null);
                default -> spin;
            };
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return spin;
        }
    }

    private static final ResourceLocation WHEEL = ResourceLocation.parse("create:large_water_wheel");
    private static final ResourceLocation BELT = ResourceLocation.parse("create:belt");

    // Bind public methods only, once when the corresponding optional feature is first used.
    private static Class<?> type(String name) throws ClassNotFoundException {
        return Class.forName("com.simibubi.create." + name, false, CreateBreakState.class.getClassLoader());
    }

    private static Method method(String name, String member, Class<?>... args) {
        try {
            return type("content." + name).getMethod(member, args);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return null;
        }
    }

    private static final class Kinetics {
        static final Method SPEED = method("kinetics.base.KineticBlockEntity", "getSpeed");
        static final Method AXIS = method("kinetics.base.IRotate", "getRotationAxis", BlockState.class);
        static final Method HEAD = method("kinetics.mixer.MechanicalMixerBlockEntity", "getRenderedHeadRotationSpeed", float.class);
        static final Method INPUT = method("kinetics.base.DirectionalShaftHalvesBlockEntity", "getSourceFacing");
        static final Method SHAFT = method("kinetics.steamEngine.SteamEngineBlock", "getShaftPos", BlockState.class, BlockPos.class);
        static final Method DRIVEN = method("kinetics.steamEngine.PoweredShaftBlockEntity", "isPoweredBy", BlockPos.class);
    }

    private static CreateBreakState rotation(ServerLevel level, BlockEntity entity, BlockState state, String path) {
        try {
            if (path.equals("steam_engine")) {
                if (Kinetics.SHAFT == null || Kinetics.DRIVEN == null) return EMPTY;
                BlockPos pos = (BlockPos) Kinetics.SHAFT.invoke(null, state, entity.getBlockPos());
                if (!level.isLoaded(pos)) return EMPTY;
                BlockEntity shaft = level.getBlockEntity(pos);
                if (shaft == null || shaft.isRemoved() || !Kinetics.DRIVEN.getDeclaringClass().isInstance(shaft)
                    || !(boolean) Kinetics.DRIVEN.invoke(shaft, entity.getBlockPos())) return EMPTY;
                entity = shaft;
                state = shaft.getBlockState();
            }
            if (Kinetics.SPEED == null || !Kinetics.SPEED.getDeclaringClass().isInstance(entity)
                || Kinetics.AXIS == null || !Kinetics.AXIS.getDeclaringClass().isInstance(state.getBlock())) return EMPTY;
            // getSpeed already handles stopped and overstressed networks. RPM is signed about the positive axis.
            float speed = (float) Kinetics.SPEED.invoke(entity);
            if (!Float.isFinite(speed) || speed == 0) return EMPTY;
            Direction.Axis axis = (Direction.Axis) Kinetics.AXIS.invoke(state.getBlock(), state);
            if (path.equals("gearbox") && Kinetics.INPUT != null) {
                // A gearbox has several shafts. Its block axis is the one with no shafts.
                axis = ((Direction) Kinetics.INPUT.invoke(entity)).getAxis();
            } else if (path.equals("mechanical_saw") && axis.isHorizontal()
                && state.getValue(BlockStateProperties.FACING).getAxis().isHorizontal()) {
                axis = Direction.Axis.Y; // Flat blade, horizontal drive shaft.
            } else if (path.equals("mechanical_mixer") && Kinetics.HEAD != null) {
                // Both MixerVisual and MechanicalMixerRenderer apply twice the normal RPM conversion.
                speed = 2 * (float) Kinetics.HEAD.invoke(entity, 0f);
            } else if (path.equals("encased_fan")) {
                speed = CreateMachineRules.fanSpeed(speed);
            }
            return axis == null || speed == 0 || !Float.isFinite(speed) ? EMPTY
                : new CreateBreakState(speed, axis, null, null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return EMPTY;
        }
    }

    private static final class Belt {
        static final Method SPEED = method("kinetics.belt.BeltBlockEntity", "getBeltMovementSpeed");
        static final Method DIRECTION = method("kinetics.belt.BeltBlockEntity", "getBeltChainDirection");
        static final Method TRANSPORT = method("kinetics.belt.BeltBlock", "canTransportObjects", BlockState.class);
    }

    /** Top run velocity, in local blocks per tick. Vertical and sideways belts only transmit rotation. */
    public static Vec3 beltVelocity(ServerLevel level, BlockPos absolute, BlockState material) {
        if (!BELT.equals(BuiltInRegistries.BLOCK.getKey(material.getBlock())) || !level.isLoaded(absolute)) return Vec3.ZERO;
        try {
            BlockEntity entity = level.getBlockEntity(absolute);
            if (entity == null || entity.isRemoved() || !entity.getBlockState().is(material.getBlock())
                || Belt.SPEED == null || Belt.DIRECTION == null || Belt.TRANSPORT == null
                || !(boolean) Belt.TRANSPORT.invoke(null, entity.getBlockState())) return Vec3.ZERO;
            float speed = (float) Belt.SPEED.invoke(entity);
            if (speed == 0 || !Float.isFinite(speed)) return Vec3.ZERO;
            // Direction includes the sign already. A slope climbs one block per horizontal block.
            return Vec3.atLowerCornerOf((Vec3i) Belt.DIRECTION.invoke(entity)).scale(Math.abs(speed));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
            return Vec3.ZERO;
        }
    }

    private CreateBreakState withFluid(FluidStack stack, Direction direction) {
        if (stack == null || stack.isEmpty()) return this;
        var id = BuiltInRegistries.FLUID.getKey(stack.getFluid());
        return id == null ? this : new CreateBreakState(rpm, axis, direction, id);
    }

    private static final class Tanks {
        static final Method CONTROLLER = method("fluids.tank.FluidTankBlockEntity", "getController");
        static final Method HEIGHT = method("fluids.tank.FluidTankBlockEntity", "getHeight");
        static final Method INVENTORY = method("fluids.tank.FluidTankBlockEntity", "getTankInventory");
        static final Method INTERNAL = method("fluids.hosePulley.HosePulleyFluidHandler", "getInternalTank");
    }

    private static FluidStack tank(ServerLevel level, BlockEntity entity) throws ReflectiveOperationException {
        if (Tanks.CONTROLLER == null || Tanks.HEIGHT == null || Tanks.INVENTORY == null) return null;
        var pos = (BlockPos) Tanks.CONTROLLER.invoke(entity);
        if (pos == null || !level.isLoaded(pos)) return null;
        var controller = level.getBlockEntity(pos);
        if (controller == null || controller.isRemoved() || !controller.getBlockState().is(entity.getBlockState().getBlock())
            || !pos.equals(Tanks.CONTROLLER.invoke(controller))) return null;
        var tank = (IFluidTank) Tanks.INVENTORY.invoke(controller);
        FluidStack stack = tank.getFluid();
        if (stack.isEmpty()) return null;
        int height = (int) Tanks.HEIGHT.invoke(controller);
        int layer = entity.getBlockPos().getY() - pos.getY();
        return CreateMachineRules.wetLayer(tank.getFluidAmount(), tank.getCapacity(), height, layer, stack.getFluidType().isLighterThanAir())
            ? stack : null;
    }

    private static FluidStack reservoir(ServerLevel level, BlockPos pos, String path) throws ReflectiveOperationException {
        IFluidHandler handler = level.getCapability(Capabilities.FluidHandler.BLOCK, pos, null);
        if (handler == null) return null;
        if (path.equals("hose_pulley")) {
            // The ordinary getter may report an entire lake under the hose, even with an empty buffer.
            if (Tanks.INTERNAL == null || !Tanks.INTERNAL.getDeclaringClass().isInstance(handler)) return null;
            return ((IFluidTank) Tanks.INTERNAL.invoke(handler)).getFluid();
        }
        FluidStack largest = FluidStack.EMPTY;
        for (int i = 0, count = handler.getTanks(); i < count; i++) {
            var stack = handler.getFluidInTank(i);
            if (stack.getAmount() > largest.getAmount()) largest = stack;
        }
        return largest;
    }

    private static final class Pipes {
        static final Direction[] SIDES = Direction.values();
        static final Pipes API = resolve();

        private final Object transportType;
        private final Method behaviour, canFlow, getFlow, comparePressure, getValue;
        private final Field interfaces, phase, fluid, inbound, progress;

        private static Pipes resolve() {
            try {
                return new Pipes();
            } catch (ReflectiveOperationException | RuntimeException | LinkageError unavailable) {
                return null;
            }
        }

        private Pipes() throws ReflectiveOperationException {
            var transport = type("content.fluids.FluidTransportBehaviour");
            var connection = type("content.fluids.PipeConnection");
            var flow = type("content.fluids.PipeConnection$Flow");
            var token = transport.getField("TYPE");
            transportType = token.get(null);
            behaviour = type("foundation.blockEntity.SmartBlockEntity").getMethod("getBehaviour", token.getType());
            interfaces = transport.getField("interfaces");
            phase = transport.getField("phase");
            canFlow = transport.getMethod("canHaveFlowToward", BlockState.class, Direction.class);
            getFlow = transport.getMethod("getFlow", Direction.class);
            comparePressure = connection.getMethod("comparePressure");
            fluid = flow.getField("fluid");
            inbound = flow.getField("inbound");
            progress = flow.getField("progress");
            getValue = progress.getType().getMethod("getValue");
        }

        static CreateBreakState read(BlockEntity entity, BlockState state, CreateBreakState spin)
            throws ReflectiveOperationException {
            return API == null ? spin : API.snapshot(entity, state, spin);
        }

        private CreateBreakState snapshot(BlockEntity entity, BlockState state, CreateBreakState spin)
            throws ReflectiveOperationException {
            Object pipe = behaviour.invoke(entity, transportType);
            // getFlow creates connection data when interfaces == null. Don't mutate a new pipe.
            // During a pressure reset Create retains old flows until the next two ticks.
            if (pipe == null || !(interfaces.get(pipe) instanceof Map<?, ?> ports)
                || !(phase.get(pipe) instanceof Enum<?> current) || !current.name().equals("IDLE")) return spin;
            FluidStack selected = null;
            Direction direction = null;
            float bestPressure = 0;
            for (Direction side : SIDES) {
                Object port = ports.get(side);
                if (port == null || !(boolean) canFlow.invoke(pipe, state, side)) continue;
                Object flow = getFlow.invoke(pipe, side);
                if (flow == null || !(fluid.get(flow) instanceof FluidStack stack) || stack.isEmpty()) continue;
                boolean in = inbound.getBoolean(flow);
                float pressure = (float) comparePressure.invoke(port);
                float fraction = (float) getValue.invoke(progress.get(flow));
                if (!CreateMachineRules.flowing(pressure, in, fraction, stack.getAmount()) || !CreateMachineRules.preferred(pressure, bestPressure)) continue;
                bestPressure = pressure;
                selected = stack;
                direction = in ? side.getOpposite() : side;
            }
            return spin.withFluid(selected, direction);
        }
    }
}
