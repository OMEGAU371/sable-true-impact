package io.github.omegau371.trueimpact.client;

/** Canonical block-state values, plus the limited observations made just before removal. */
@FunctionalInterface
interface DeviceState {
   DeviceState EMPTY = key -> "";

   String value(String property);

   default boolean on(String property) {
      return "true".equals(value(property));
   }

   default int number(String property) {
      String text = value(property);
      if (text.isEmpty()) return 0;
      try {
         return Integer.parseInt(text);
      } catch (NumberFormatException absent) {
         return 0;
      }
   }
}
