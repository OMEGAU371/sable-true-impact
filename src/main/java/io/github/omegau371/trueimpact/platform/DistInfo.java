package io.github.omegau371.trueimpact.platform;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.loading.FMLEnvironment;

public final class DistInfo {
   private DistInfo() {
   }

   public static boolean isDedicatedServer() {
      return FMLEnvironment.dist == Dist.DEDICATED_SERVER;
   }

   public static boolean isSableLoaded() {
      return ModList.get().isLoaded("sable");
   }

   public static boolean isDiagramLoaded() {
      return isSableLoaded() && "1.3.3".equals(modVersion("simulated"));
   }

   public static String modVersion(String modId) {
      return ModList.get().getModContainerById(modId).map(c -> c.getModInfo().getVersion().toString()).orElse(null);
   }

   public static String distLabel() {
      return isDedicatedServer() ? "Dedicated Server" : "Client / Integrated Server";
   }
}
