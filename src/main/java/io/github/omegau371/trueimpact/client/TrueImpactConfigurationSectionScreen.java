package io.github.omegau371.trueimpact.client;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig.Entry;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfig.Type;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen.Context;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen.Element;
import net.neoforged.neoforge.common.ModConfigSpec.BooleanValue;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.DoubleValue;
import net.neoforged.neoforge.common.ModConfigSpec.EnumValue;
import net.neoforged.neoforge.common.ModConfigSpec.IntValue;
import net.neoforged.neoforge.common.ModConfigSpec.ListValueSpec;
import net.neoforged.neoforge.common.ModConfigSpec.LongValue;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;
import net.neoforged.neoforge.common.ModConfigSpec.ValueSpec;

public class TrueImpactConfigurationSectionScreen extends ConfigurationSectionScreen {
   private Button cancelButton;

   public TrueImpactConfigurationSectionScreen(Screen parent, Type type, ModConfig modConfig, Component title) {
      super(parent, type, modConfig, title);
   }

   public TrueImpactConfigurationSectionScreen(
      Context parentContext, Screen parent, Map<String, Object> valueSpecs, String key, Set<? extends Entry> entrySet, Component title
   ) {
      super(parentContext, parent, valueSpecs, key, entrySet, title);
   }

   protected Element createSection(String key, UnmodifiableConfig subconfig, UnmodifiableConfig subsection) {
      if (subconfig.isEmpty()) {
         return null;
      } else {
         Component name = this.getTranslationComponent(key);
         Button button = Button.builder(
               name,
               btn -> this.minecraft
                     .setScreen(
                        (Screen)this.sectionCache
                           .computeIfAbsent(
                              key,
                              k -> new TrueImpactConfigurationSectionScreen(this.context, this, subconfig.valueMap(), key, subsection.entrySet(), name)
                                    .rebuild()
                           )
                     )
            )
            .tooltip(Tooltip.create(this.getTooltipComponent(key, null)))
            .width(150)
            .build();
         return new Element(null, this.getTooltipComponent(key, null), button, false);
      }
   }

   protected TrueImpactConfigurationSectionScreen rebuild() {
      if (this.list == null) {
         return this;
      } else {
         this.list.children().clear();
         boolean hasUndoableElements = false;
         List<Element> elements = new ArrayList<>();

         label130:
         for (Entry entry : this.context.entries()) {
            String key = entry.getKey();
            Object rawValue = entry.getRawValue();
            Objects.requireNonNull(rawValue);
            switch (rawValue) {
               case ConfigValue cv:
                  ValueSpec valueSpec = this.getValueSpec(key);
                  Element var10000;
                  if (valueSpec instanceof ListValueSpec listValueSpec) {
                     var10000 = this.createList(key, listValueSpec, cv);
                  } else if (cv.getClass() == ConfigValue.class && valueSpec.getDefault() instanceof String) {
                     var10000 = this.createStringValue(key, valueSpec::test, () -> (String)cv.getRaw(), cv::set);
                  } else if (cv.getClass() == ConfigValue.class && valueSpec.getDefault() instanceof Integer) {
                     var10000 = this.createIntegerValue(key, valueSpec, () -> (Integer)cv.getRaw(), cv::set);
                  } else if (cv.getClass() == ConfigValue.class && valueSpec.getDefault() instanceof Long) {
                     var10000 = this.createLongValue(key, valueSpec, () -> (Long)cv.getRaw(), cv::set);
                  } else if (cv.getClass() == ConfigValue.class && valueSpec.getDefault() instanceof Double) {
                     var10000 = this.createDoubleValue(key, valueSpec, () -> (Double)cv.getRaw(), cv::set);
                  } else if (cv.getClass() == ConfigValue.class && valueSpec.getDefault() instanceof Enum) {
                     var10000 = this.createEnumValue(key, valueSpec, (Supplier)cv::getRaw, (Consumer)cv::set);
                  } else {
                     Objects.requireNonNull(cv);
                     switch (cv) {
                        case BooleanValue value:
                           var10000 = this.createBooleanValue(key, valueSpec, value::getRaw, value::set);
                           break;
                        case IntValue valuex:
                           var10000 = this.createIntegerValue(key, valueSpec, valuex::getRaw, valuex::set);
                           break;
                        case LongValue valuexx:
                           var10000 = this.createLongValue(key, valueSpec, valuexx::getRaw, valuexx::set);
                           break;
                        case DoubleValue valuexxx:
                           var10000 = this.createDoubleValue(key, valueSpec, valuexxx::getRaw, valuexxx::set);
                           break;
                        case EnumValue valuexxxx:
                           var10000 = this.createEnumValue(key, valueSpec, (Supplier)valuexxxx::getRaw, (Consumer)valuexxxx::set);
                           break;
                        default:
                           var10000 = this.createOtherValue(key, cv);
                     }
                  }

                  Element element = var10000;
                  elements.add(this.context.filter().filterEntry(this.context, key, element));
                  continue label130;
               case UnmodifiableConfig subsection when this.context.valueSpecs().get(key) instanceof UnmodifiableConfig subconfig:
                  elements.add(this.createSection(key, subconfig, subsection));
                  break;
               default:
                  elements.add(this.context.filter().filterEntry(this.context, key, this.createOtherSection(key, rawValue)));
            }
         }

         elements.addAll(this.createSyntheticValues());
         boolean rootScreen = this.context.keylist().isEmpty();
         AbstractWidget pendingSection = null;

         for (Element element : elements) {
            if (element != null) {
               if (element.name() == null) {
                  AbstractWidget widget = element.getWidget(this.options);
                  if (rootScreen) {
                     widget.setWidth(310);
                     this.list.addSmall(widget, null);
                  } else if (pendingSection == null) {
                     pendingSection = widget;
                  } else {
                     this.list.addSmall(pendingSection, widget);
                     pendingSection = null;
                  }
               } else {
                  if (pendingSection != null) {
                     pendingSection.setWidth(310);
                     this.list.addSmall(pendingSection, null);
                     pendingSection = null;
                  }

                  StringWidget label = new StringWidget(150, 20, element.name(), this.font).alignLeft();
                  label.setTooltip(Tooltip.create(element.tooltip()));
                  this.list.addSmall(label, element.getWidget(this.options));
               }

               hasUndoableElements |= element.undoable();
            }
         }

         if (pendingSection != null) {
            pendingSection.setWidth(310);
            this.list.addSmall(pendingSection, null);
         }

         if (hasUndoableElements && this.resetButton == null) {
            this.createResetButton();
         }

         return this;
      }
   }

   protected <E> Element createList(String key, ListValueSpec spec, ConfigValue<List<E>> valueList) {
      Component name = this.getTranslationComponent(key);
      Button button = Button.builder(
            name,
            btn -> this.minecraft
                  .setScreen(
                     (Screen)this.sectionCache
                        .computeIfAbsent(
                           key,
                           k -> new TrueImpactConfigurationListScreen(
                                    Context.list(this.context, this),
                                    key,
                                    Component.translatable(
                                       "neoforge.configuration.uitext.breadcrumb.order",
                                       new Object[]{this.getTitle(), ConfigurationScreen.CRUMB_SEPARATOR, name}
                                    ),
                                    spec,
                                    valueList
                                 )
                                 .rebuild()
                        )
                  )
         )
         .tooltip(Tooltip.create(this.getTooltipComponent(key, null)))
         .width(150)
         .build();
      return new Element(name, this.getTooltipComponent(key, null), button, false);
   }

   private void createCancelButton() {
      this.cancelButton = Button.builder(Component.translatable("true_impact.cancelButton"), button -> {
         while (this.undoManager.canUndo()) {
            this.undoManager.undo();
         }

         this.changed = false;
         this.needsRestart = RestartType.NONE;
         this.onClose();
      }).tooltip(Tooltip.create(Component.translatable("true_impact.cancelButton.tooltip"))).width(120).build();
   }

   protected void addFooter() {
      if (this.resetButton != null) {
         if (this.cancelButton == null) {
            this.createCancelButton();
         }

         LinearLayout linearlayout = (LinearLayout)this.layout.addToFooter(LinearLayout.horizontal().spacing(8));
         linearlayout.addChild(this.resetButton);
         linearlayout.addChild(this.cancelButton);
         linearlayout.addChild(this.doneButton);
      } else {
         super.addFooter();
      }
   }
}
