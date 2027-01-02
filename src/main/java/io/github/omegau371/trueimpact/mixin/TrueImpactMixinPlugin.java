package io.github.omegau371.trueimpact.mixin;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.FMLLoader;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

public final class TrueImpactMixinPlugin implements IMixinConfigPlugin {
   private static final String MOD_ID_SABLE = "sable";
   private static final String MOD_ID_SIMULATED = "simulated";
   private static final Set<String> SABLE_MIXINS = Set.of(
      "io.github.omegau371.trueimpact.mixin.AdaptiveSubstepsMixin",
      "io.github.omegau371.trueimpact.mixin.DiagnosticCallbackWrapperMixin",
      "io.github.omegau371.trueimpact.mixin.PlotColliderMixin",
      "io.github.omegau371.trueimpact.mixin.DiagnosticContactCaptureMixin",
      "io.github.omegau371.trueimpact.mixin.DamageMoveMixin"
   );
   private static final Set<String> SIMULATED_MIXINS = Set.of("io.github.omegau371.trueimpact.mixin.SimulatedHandleMassMixin");

   public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
      if (mixinClassName.equals("io.github.omegau371.trueimpact.mixin.DiagramScreenMixin")) {
         // The screen has no public extension API. Only attach to the version with
         // the verified two-viewport renderArrows contract.
         var simulated = FMLLoader.getLoadingModList().getModFileById(MOD_ID_SIMULATED);
         return simulated != null && isModLoaded(MOD_ID_SABLE) && simulated.getMods().stream()
            .anyMatch(mod -> MOD_ID_SIMULATED.equals(mod.getModId()) && "1.3.3".equals(mod.getVersion().toString()));
      }
      if (SABLE_MIXINS.contains(mixinClassName)) {
         return isModLoaded(MOD_ID_SABLE);
      } else {
         return SIMULATED_MIXINS.contains(mixinClassName) ? isModLoaded(MOD_ID_SIMULATED) : true;
      }
   }

   private static boolean isModLoaded(String modId) {
      try {
         return FMLLoader.getLoadingModList().getModFileById(modId) != null;
      } catch (Throwable var2) {
         return false;
      }
   }

   public void onLoad(String mixinPackage) {
   }

   public String getRefMapperConfig() {
      return null;
   }

   public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
   }

   public List<String> getMixins() {
      if (Boolean.getBoolean("neoforge.gameTestServer") && System.getProperty("tiTestOrigin") != null
            && getClass().getResource("TestOriginMixin.class") != null) return List.of("TestOriginMixin");
      return null;
   }

   public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }

   public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
   }
}
