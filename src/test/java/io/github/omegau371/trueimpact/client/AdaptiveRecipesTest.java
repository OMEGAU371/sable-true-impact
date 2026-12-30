package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

import static io.github.omegau371.trueimpact.client.DebrisKind.Family.*;
import static org.junit.jupiter.api.Assertions.*;

class AdaptiveRecipesTest {
   private static Family recipe(Family... slots) {
      return AdaptiveRecipes.dominant(slots);
   }

   @Test void aStrongMajorityWinsRegardlessOfGridOrder() {
      assertSame(METAL, recipe(METAL, METAL, GLASS, METAL, GLASS, METAL));
      assertSame(BOARD, recipe(null, CLOTH, BOARD, null, BOARD, null));
      assertSame(ROCK, recipe(ROCK));
      assertSame(GLASS, recipe(GLASS, DEFAULT, GLASS));
   }

   @Test void alternativesAreOneVoteAndNeverOutweighTheRestOfTheGrid() {
      var planks = new AdaptiveRecipes.Slot();
      assertSame(DEFAULT, planks.material());
      for (int i = 0; i < 40; i++) assertTrue(planks.accept(BOARD));
      assertSame(METAL, recipe(planks.material(), METAL, METAL));
      assertFalse(planks.accept(GLASS));
      assertSame(DEFAULT, planks.material());
      var largeTag = new AdaptiveRecipes.Slot();
      for (int i = 0; i < AdaptiveRecipes.Slot.MAX_CHOICES; i++) assertTrue(largeTag.accept(ROCK));
      assertFalse(largeTag.accept(ROCK));
      assertSame(DEFAULT, largeTag.material());
   }

   @Test void countUnknownIngredientsButIgnoreEmptySlots() {
      assertSame(DEFAULT, recipe());
      assertSame(DEFAULT, recipe(null, null, null));
      assertSame(DEFAULT, recipe(BOARD, DEFAULT, DEFAULT));
      assertSame(DEFAULT, recipe(CLOTH, GLASS));
      assertSame(DEFAULT, recipe(BOARD, BOARD, METAL, BOARD, METAL));
      assertSame(DEFAULT, recipe(METAL, GLASS, BOARD));
   }

   @Test void onlyTheRequestedOutputIsReadAndTheRecipeOverridesBlockHints() {
      var routes = new AdaptiveRecipes<String, Family>();
      routes.add("cabinet", BOARD);
      routes.add("cabinet", BOARD);
      routes.add("other", GLASS);
      int[] reads = {0};
      Function<Family, Family> inspect = route -> {
         assertSame(BOARD, route);
         reads[0]++;
         return route;
      };
      assertSame(BOARD, routes.resolve("cabinet", inspect, id -> METAL));
      assertSame(BOARD, routes.resolve("cabinet", inspect, id -> fail()));
      assertEquals(2, reads[0]);
   }

   @Test void inconsistentAndOversizedSetsUseFallbackWithoutTakingTheFirstRecipe() {
      var routes = new AdaptiveRecipes<String, Family>();
      routes.add("mixed", BOARD);
      routes.add("mixed", METAL);
      routes.add("painted", DEFAULT);
      routes.add("painted", CLOTH);
      for (int i = 0; i < 100; i++) routes.add("many", GLASS);
      assertSame(DEFAULT, routes.resolve("mixed", route -> route, id -> DEFAULT));
      assertSame(CLOTH, routes.resolve("painted", route -> route, id -> DEFAULT));
      assertSame(ROCK, routes.resolve("many", route -> fail(), id -> ROCK));
   }

   @Test void unknownsAreCachedUntilTagsChangeAndWorldChangesDropOldRoutes() {
      var routes = new AdaptiveRecipes<String, Family>();
      routes.add("pipe", METAL);
      assertSame(DEFAULT, routes.resolve("pipe", route -> DEFAULT, id -> DEFAULT));
      assertSame(DEFAULT, routes.resolve("pipe", route -> fail(), id -> fail()));
      routes.invalidate();
      assertSame(METAL, routes.resolve("pipe", route -> route, id -> DEFAULT));
      routes.clear();
      assertSame(DEFAULT, routes.resolve("pipe", route -> fail(), id -> DEFAULT));
      routes.clear();
      routes.add("pipe", GLASS);
      assertSame(GLASS, routes.resolve("pipe", route -> route, id -> DEFAULT));
   }
}
