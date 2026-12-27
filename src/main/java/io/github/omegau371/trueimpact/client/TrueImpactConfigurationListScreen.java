package io.github.omegau371.trueimpact.client;

import java.util.List;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractContainerWidget;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationListScreen;
import net.neoforged.neoforge.client.gui.ConfigurationScreen.ConfigurationSectionScreen.Context;
import net.neoforged.neoforge.common.ModConfigSpec.ConfigValue;
import net.neoforged.neoforge.common.ModConfigSpec.ListValueSpec;
import net.neoforged.neoforge.common.ModConfigSpec.Range;
import net.neoforged.neoforge.common.ModConfigSpec.RestartType;

public class TrueImpactConfigurationListScreen<T> extends ConfigurationListScreen<T> {
   private Button cancelButton;

   public TrueImpactConfigurationListScreen(Context context, String key, Component title, ListValueSpec spec, ConfigValue<List<T>> valueList) {
      super(context, key, title, spec, valueList);
   }

   public TrueImpactConfigurationListScreen<T> rebuild() {
      this.setFocused(null);
      super.rebuild();
      return this;
   }

   protected AbstractWidget createListLabel(int idx) {
      return new TrueImpactConfigurationListScreen.GrowingListLabelWidget(
         0, 0, 150, 20, Component.translatable("neoforge.configuration.uitext.listelement", new Object[]{idx}), idx
      );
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

   public class GrowingListLabelWidget extends AbstractContainerWidget {
      protected final Button upButton = Button.builder(ConfigurationScreen.MOVE_LIST_ELEMENT_UP, this::up).build();
      protected final Button downButton = Button.builder(ConfigurationScreen.MOVE_LIST_ELEMENT_DOWN, this::down).build();
      protected final Button delButton = Button.builder(ConfigurationScreen.REMOVE_LIST_ELEMENT, this::rem).build();
      protected final StringWidget label = new StringWidget(0, 0, 0, 0, Component.empty(), TrueImpactConfigurationListScreen.this.font).alignLeft();
      protected final int idx;
      protected final boolean isFirst;
      protected final boolean isLast;

      public GrowingListLabelWidget(int x, int y, int width, int height, Component labelText, int idx) {
         super(x, y, width, height, labelText);
         this.idx = idx;
         this.isFirst = idx == 0;
         this.isLast = idx + 1 == TrueImpactConfigurationListScreen.this.cfgList.size();
         this.label.setMessage(labelText);
         this.checkButtons();
         this.updateLayout();
      }

      public void setX(int pX) {
         super.setX(pX);
         this.updateLayout();
      }

      public void setY(int pY) {
         super.setY(pY);
         this.updateLayout();
      }

      public void setHeight(int pHeight) {
         super.setHeight(pHeight);
         this.updateLayout();
      }

      public void setWidth(int pWidth) {
         super.setWidth(pWidth);
         this.updateLayout();
      }

      public void setSize(int pWidth, int pHeight) {
         super.setSize(pWidth, pHeight);
         this.updateLayout();
      }

      protected void updateLayout() {
         int h = this.getHeight();
         int doubleSlot = 2 * h + 2;
         if (this.isFirst && this.isLast) {
            this.label.setX(this.getX());
            this.label.setWidth(this.getWidth() - h - 2);
         } else if (this.isFirst) {
            this.downButton.setX(this.getX());
            this.downButton.setWidth(doubleSlot);
            this.label.setX(this.getX() + doubleSlot + 2);
            this.label.setWidth(this.getWidth() - doubleSlot - 2 - (h + 2));
         } else if (this.isLast) {
            this.upButton.setX(this.getX());
            this.upButton.setWidth(doubleSlot);
            this.label.setX(this.getX() + doubleSlot + 2);
            this.label.setWidth(this.getWidth() - doubleSlot - 2 - (h + 2));
         } else {
            this.upButton.setX(this.getX());
            this.upButton.setWidth(h);
            this.downButton.setX(this.getX() + h + 2);
            this.downButton.setWidth(h);
            this.label.setX(this.getX() + 44);
            this.label.setWidth(this.getWidth() - 3 * (h + 2));
         }

         this.delButton.setX(this.getX() + this.getWidth() - h);
         this.delButton.setWidth(h);
         this.upButton.setY(this.getY());
         this.downButton.setY(this.getY());
         this.delButton.setY(this.getY());
         this.label.setY(this.getY());
         this.upButton.setHeight(h);
         this.downButton.setHeight(h);
         this.delButton.setHeight(h);
         this.label.setHeight(h);
      }

      void up(Button button) {
         TrueImpactConfigurationListScreen.this.swap(this.idx - 1, false);
      }

      void down(Button button) {
         TrueImpactConfigurationListScreen.this.swap(this.idx, false);
      }

      void rem(Button button) {
         TrueImpactConfigurationListScreen.this.del(this.idx, false);
      }

      public List<? extends GuiEventListener> children() {
         return List.of(this.upButton, this.label, this.downButton, this.delButton);
      }

      protected void renderWidget(GuiGraphics guiGraphics, int mouseX, int mouseY, float partialTick) {
         this.checkButtons();
         this.label.render(guiGraphics, mouseX, mouseY, partialTick);
         if (!this.isFirst) {
            this.upButton.render(guiGraphics, mouseX, mouseY, partialTick);
         }

         if (!this.isLast) {
            this.downButton.render(guiGraphics, mouseX, mouseY, partialTick);
         }

         this.delButton.render(guiGraphics, mouseX, mouseY, partialTick);
      }

      protected void checkButtons() {
         this.upButton.visible = !this.isFirst;
         this.upButton.active = !this.isFirst && TrueImpactConfigurationListScreen.this.swap(this.idx - 1, true);
         this.downButton.visible = !this.isLast;
         this.downButton.active = !this.isLast && TrueImpactConfigurationListScreen.this.swap(this.idx, true);
         Range<Integer> sizeRange = TrueImpactConfigurationListScreen.this.spec.getSizeRange();
         this.delButton.active = !TrueImpactConfigurationListScreen.this.cfgList.isEmpty()
            && (sizeRange == null || sizeRange.test(TrueImpactConfigurationListScreen.this.cfgList.size() - 1))
            && TrueImpactConfigurationListScreen.this.del(this.idx, true);
      }

      protected void updateWidgetNarration(NarrationElementOutput narrationElementOutput) {
      }
   }
}
