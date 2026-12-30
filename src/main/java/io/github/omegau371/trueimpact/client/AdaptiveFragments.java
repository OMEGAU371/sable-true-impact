package io.github.omegau371.trueimpact.client;

import io.github.omegau371.trueimpact.client.DebrisKind.Family;
import java.lang.ref.WeakReference;
import java.util.IdentityHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.StonecutterRecipe;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RecipesUpdatedEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.TagsUpdatedEvent;

/** Client-only visual hints for unmapped blocks or an explicit adaptive override. */
@EventBusSubscriber(modid = "true_impact", value = Dist.CLIENT)
public final class AdaptiveFragments {
   private static final AdaptiveRecipes<Block, Recipe<?>> RECIPES = new AdaptiveRecipes<>();
   private static final IdentityHashMap<Holder<Item>, Family> MATERIALS = new IdentityHashMap<>();
   private static WeakReference<ClientLevel> owner = new WeakReference<>(null);

   private AdaptiveFragments() {}

   @SubscribeEvent
   static void recipes(RecipesUpdatedEvent event) {
      var level = Minecraft.getInstance().level;
      if (level != null && level.getRecipeManager() == event.getRecipeManager()) index(level);
      else clear();
   }

   @SubscribeEvent
   static void tags(TagsUpdatedEvent event) {
      if (event.getUpdateCause() == TagsUpdatedEvent.UpdateCause.CLIENT_PACKET_RECEIVED) {
         MATERIALS.clear();
         RECIPES.invalidate();
      }
   }

   @SubscribeEvent
   static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
      clear();
   }

   private static void clear() {
      owner.clear();
      MATERIALS.clear();
      RECIPES.clear();
   }

   private static void index(ClientLevel level) {
      clear();
      owner = new WeakReference<>(level);
      // Do this once at recipe sync, when the game's own recipe book is rebuilt. Never assemble an item.
      for (var holder : level.getRecipeManager().getRecipes()) {
         var recipe = holder.value();
         if (!(recipe instanceof CraftingRecipe || recipe instanceof StonecutterRecipe)) continue;
         try {
            if (recipe.isSpecial()) continue;
            var output = recipe.getResultItem(level.registryAccess());
            if (!output.isEmpty() && output.getItem() instanceof BlockItem item) RECIPES.add(item.getBlock(), recipe);
         } catch (RuntimeException | LinkageError incompatible) {
            // Some modded recipe previews require a live crafting context.
         }
      }
   }

   static Family resolve(ClientLevel level, BlockState state) {
      if (owner.get() != level) index(level);
      return RECIPES.resolve(state.getBlock(), AdaptiveFragments::infer, AdaptiveFragments::fallback);
   }

   private static Family infer(Recipe<?> recipe) {
      try {
         var ingredients = recipe.getIngredients();
         if (ingredients.isEmpty() || ingredients.size() > 16) return Family.DEFAULT;
         Family[] slots = new Family[ingredients.size()];
         for (int i = 0; i < slots.length; i++) {
            Ingredient ingredient = ingredients.get(i);
            if (!ingredient.isEmpty()) slots[i] = slotMaterial(ingredient);
         }
         return AdaptiveRecipes.dominant(slots);
      } catch (RuntimeException | LinkageError incompatible) {
         return Family.DEFAULT;
      }
   }

   // A tag with 60 accepted planks is still one slot. Do not expand arbitrary custom predicates or
   // recursively walk a recipe graph (conversion cycles are common in decorative building sets).
   private static Family slotMaterial(Ingredient ingredient) {
      if (ingredient.isCustom()) return Family.DEFAULT;
      var values = ingredient.getValues();
      if (values.length > AdaptiveRecipes.Slot.MAX_CHOICES) return Family.DEFAULT;
      var slot = new AdaptiveRecipes.Slot();
      for (var value : values) {
         if (value instanceof Ingredient.ItemValue item) {
            if (!slot.accept(MATERIALS.computeIfAbsent(item.item().getItemHolder(), AdaptiveFragments::material))) {
               return Family.DEFAULT;
            }
         } else if (value instanceof Ingredient.TagValue tag) {
            for (var candidate : BuiltInRegistries.ITEM.getTagOrEmpty(tag.tag())) {
               if (!slot.accept(MATERIALS.computeIfAbsent(candidate, AdaptiveFragments::material))) return Family.DEFAULT;
            }
         } else return Family.DEFAULT;
      }
      return slot.material();
   }

   private static Family material(Holder<Item> item) {
      if (item.is(Tags.Items.INGOTS) || item.is(Tags.Items.NUGGETS)) return Family.METAL;
      if (item.is(ItemTags.PLANKS) || item.is(ItemTags.LOGS) || item.is(Tags.Items.RODS_WOODEN)) return Family.BOARD;
      if (item.is(ItemTags.WOOL) || item.is(ItemTags.WOOL_CARPETS) || item.is(Tags.Items.STRINGS)) return Family.CLOTH;
      if (item.is(Tags.Items.GLASS_BLOCKS) || item.is(Tags.Items.GLASS_PANES)) return Family.GLASS;
      if (item.is(Tags.Items.STONES) || item.is(Tags.Items.COBBLESTONES) || item.is(ItemTags.STONE_BRICKS)
         || item.is(Tags.Items.BRICKS)) return Family.ROCK;
      return item.value() instanceof BlockItem block ? fallback(block.getBlock()) : Family.DEFAULT;
   }

   private static Family fallback(Block block) {
      var state = block.defaultBlockState();
      if (state.is(BlockTags.PLANKS) || state.is(BlockTags.LOGS) || state.is(BlockTags.WOODEN_STAIRS)
         || state.is(BlockTags.WOODEN_SLABS)) return Family.BOARD;
      if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS)) return Family.CLOTH;
      if (state.is(Tags.Blocks.GLASS_BLOCKS) || state.is(Tags.Blocks.GLASS_PANES)) return Family.GLASS;
      if (state.is(Tags.Blocks.STONES) || state.is(Tags.Blocks.COBBLESTONES) || state.is(BlockTags.STONE_BRICKS)
         || state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.TERRACOTTA)) return Family.ROCK;
      if (state.is(Tags.Blocks.STORAGE_BLOCKS_IRON) || state.is(Tags.Blocks.STORAGE_BLOCKS_COPPER)
         || state.is(Tags.Blocks.STORAGE_BLOCKS_GOLD) || state.is(Tags.Blocks.STORAGE_BLOCKS_NETHERITE)) return Family.METAL;
      // STONE is the default for unconfigured blocks, including many unrelated mod machines.
      SoundType sound;
      try {
         sound = state.getSoundType();
      } catch (RuntimeException | LinkageError needsWorld) {
         return Family.DEFAULT;
      }
      if (sound == SoundType.WOOD || sound == SoundType.BAMBOO_WOOD || sound == SoundType.NETHER_WOOD
         || sound == SoundType.CHERRY_WOOD) return Family.BOARD;
      if (sound == SoundType.METAL || sound == SoundType.ANVIL || sound == SoundType.CHAIN
         || sound == SoundType.COPPER || sound == SoundType.NETHERITE_BLOCK) return Family.METAL;
      if (sound == SoundType.GLASS) return Family.GLASS;
      if (sound == SoundType.WOOL) return Family.CLOTH;
      return Family.DEFAULT;
   }
}
