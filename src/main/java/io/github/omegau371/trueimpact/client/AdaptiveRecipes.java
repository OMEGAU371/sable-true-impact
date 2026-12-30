package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.Function;

/** Reverse index by output identity. Ingredient expansion happens only for a block that actually broke. */
final class AdaptiveRecipes<K, R> {
   private static final int MAX_ROUTES = 16;
   private final IdentityHashMap<K, List<R>> routes = new IdentityHashMap<>();
   private final IdentityHashMap<K, Family> answers = new IdentityHashMap<>();

   void add(K output, R recipe) {
      var recipes = routes.computeIfAbsent(output, key -> new ArrayList<>(1));
      // Keep one overflow marker. Never infer a material from an arbitrary prefix of a large recipe set.
      if (recipes.size() <= MAX_ROUTES) recipes.add(recipe);
   }

   void invalidate() {
      answers.clear();
   }

   void clear() {
      routes.clear();
      invalidate();
   }

   Family resolve(K output, Function<R, Family> inspect, Function<K, Family> fallback) {
      Family cached = answers.get(output);
      if (cached != null) return cached;
      Family result = consensus(routes.get(output), inspect);
      if (result == Family.DEFAULT) result = fallback.apply(output);
      answers.put(output, result);
      return result;
   }

   private Family consensus(List<R> recipes, Function<R, Family> inspect) {
      if (recipes == null || recipes.size() > MAX_ROUTES) return Family.DEFAULT;
      Family result = Family.DEFAULT;
      for (var recipe : recipes) {
         Family family = inspect.apply(recipe);
         if (family == Family.DEFAULT) continue;
         if (result != Family.DEFAULT && result != family) return Family.DEFAULT;
         result = family;
      }
      return result;
   }

   /** Every accepted item for a slot must imply the same material. A large tag gets no extra votes. */
   static final class Slot {
      static final int MAX_CHOICES = 128;
      private Family selected;
      private int choices;

      boolean accept(Family option) {
         if (++choices > MAX_CHOICES || selected != null && option != selected) selected = Family.DEFAULT;
         else selected = option;
         return selected != Family.DEFAULT;
      }

      Family material() {
         return selected == null ? Family.DEFAULT : selected;
      }
   }

   /** Null slots are holes in a shaped recipe. Unknown ingredients still count toward the total. */
   static Family dominant(Family[] slots) {
      int total = 0, balance = 0;
      Family candidate = Family.DEFAULT;
      for (Family slot : slots) {
         if (slot == null) continue;
         total++;
         if (balance == 0) candidate = slot;
         balance += slot == candidate ? 1 : -1;
      }
      if (candidate == Family.DEFAULT) return Family.DEFAULT;
      int supporting = 0;
      for (Family slot : slots) if (slot == candidate) supporting++;
      return 3 * supporting >= 2 * total ? candidate : Family.DEFAULT;
   }
}
