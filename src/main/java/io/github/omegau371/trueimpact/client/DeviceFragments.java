package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.network.ImpactBurst;
import java.util.HashMap;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.state.properties.Property;

/** One short-lived selector per matching source. Use the pre-removal state, never the replacement block. */
final class DeviceFragments implements DeviceState {
   private enum Group { REDSTONE, UTILITY, SIMULATED }
   private final ImpactBurst burst;
   private final String path;
   private final Group group;
   private final Map<String, String> values = new HashMap<>(4);

   private DeviceFragments(ImpactBurst burst, String path, Group group) {
      this.burst = burst;
      this.path = path;
      this.group = group;
   }

   static DeviceFragments at(ResourceLocation id, ImpactBurst burst) {
      String namespace = id.getNamespace(), path = id.getPath();
      if (SimulatedFragments.matches(namespace, path)) return new DeviceFragments(burst, path, Group.SIMULATED);
      if (RedstoneFragments.matches(namespace, path)) return new DeviceFragments(burst, path, Group.REDSTONE);
      if (UtilityFragments.matches(namespace, path)) return new DeviceFragments(burst, path, Group.UTILITY);
      return null;
   }

   @Override public String value(String property) {
      String existing = values.get(property);
      if (existing != null) return existing;
      String text = read(burst, property);
      values.put(property, text);
      return text;
   }

   static String read(ImpactBurst burst, String property) {
      int bits = burst.machine().device();
      return switch (property) {
         case "ti_active" -> Boolean.toString((bits & 1) != 0);
         case "ti_stored" -> Boolean.toString((bits & 2) != 0);
         case "ti_open" -> Boolean.toString((bits & 4) != 0);
         case "ti_level" -> Integer.toString(bits >>> 3);
         case "ti_rope" -> Boolean.toString((burst.flags() & ImpactBurst.ROPE) != 0);
         default -> canonical(burst, burst.state().getBlock().getStateDefinition().getProperty(property));
      };
   }

   private static <T extends Comparable<T>> String canonical(ImpactBurst burst, Property<T> prop) {
      return prop == null ? "" : prop.getName(burst.state().getValue(prop));
   }

   DebrisKind piece(int index) {
      return switch (group) {
         case REDSTONE -> RedstoneFragments.piece(path, this, index);
         case UTILITY -> UtilityFragments.piece(path, this, index);
         case SIMULATED -> SimulatedFragments.piece(path, this, index);
      };
   }

   boolean turns(DebrisKind kind) {
      return kind != null && group == Group.SIMULATED && SimulatedFragments.turns(path, kind);
   }

   int tint(DebrisKind kind, int base) {
      if (group == Group.SIMULATED) return SimulatedFragments.tint(path, kind, base);
      if (group == Group.REDSTONE) return RedstoneFragments.tint(path, kind, this, RedStoneWireBlock::getColorForPower);
      return switch (kind) {
         case UTIL_LID, UTIL_STAVE -> path.equals("barrel") ? 0xc5c5c5 : 0xffffff;
         case FIBRE, UTIL_THREAD -> UtilityFragments.tint(path, 0xffffff);
         case UTIL_SHULKER, UTIL_LINEN, UTIL_WAX, UTIL_ENAMEL, UTIL_CANVAS -> UtilityFragments.tint(path, base);
         default -> 0xffffff;
      };
   }

   static boolean directed(DebrisKind kind) {
      if (kind == null) return false;
      return switch (kind) {
         case RED_PISTON_ROD, RED_PISTON_PAD, RED_NOZZLE, RED_STRIKER, RED_ARC -> true;
         default -> false;
      };
   }
}
