package io.github.omegau371.trueimpact.client;

import dev.ryanhcode.sable.mixinterface.block_properties.BlockStateExtension;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyHelper;
import dev.ryanhcode.sable.physics.config.block_properties.PhysicsBlockPropertyTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

/** Read Sable's synced properties from the original state, even after the source block is gone. */
final class SableFragmentProperties {
   private static final ResourceLocation MASS = ResourceLocation.fromNamespaceAndPath("sable", "mass");

   private SableFragmentProperties() {}

   static FragmentPhysics read(BlockState state, FragmentPhysics base) {
      try {
         if (!(state instanceof BlockStateExtension properties) || state.isAir()) return base;
         // getMass also checks the collision shape. Debris only needs the material property.
         Object mass = properties.sable$getProperty(PhysicsBlockPropertyTypes.getPropertyType(MASS));
         if (!(mass instanceof Number value)) return base;
         return base.withSable(value.doubleValue(), PhysicsBlockPropertyHelper.getVolume(state),
            PhysicsBlockPropertyHelper.getFriction(state), PhysicsBlockPropertyHelper.getRestitution(state));
      } catch (RuntimeException | LinkageError unavailable) {
         return base;
      }
   }
}
