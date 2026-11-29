package com.github.tc4auto.service;

import java.util.Optional;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import tc4revival.content.ResearchTableMenu;
import tc4revival.content.TCItems;

public final class LegacyNote {
   private LegacyNote() {
   }

   public static boolean isLegacyKey(String key) {
      return key == null ? false : ResourceLocation.tryParse(key) == null;
   }

   public static Optional<Slot> findNoteSlot(ResearchTableMenu menu) {
      if (menu == null) {
         return Optional.empty();
      }

      for (Slot s : menu.slots) {
         ItemStack stack = s.getItem();
         if (!stack.isEmpty() && isNoteItem(stack)) {
            return Optional.of(s);
         }
      }

      return Optional.empty();
   }

   @Deprecated
   public static boolean consumeIfLegacy(ResearchTableMenu menu, String key) {
      if (menu != null && isLegacyKey(key)) {
         Optional<Slot> noteSlot = findNoteSlot(menu);
         if (noteSlot.isEmpty()) {
            return false;
         }

         noteSlot.get().set(ItemStack.EMPTY);
         return true;
      } else {
         return false;
      }
   }

   public static Optional<Slot> consumeNoteSlot(ResearchTableMenu menu) {
      Optional<Slot> slot = findNoteSlot(menu);
      slot.ifPresent(s -> s.set(ItemStack.EMPTY));
      return slot;
   }

   private static boolean isNoteItem(ItemStack stack) {
      if (stack.isEmpty()) {
         return false;
      }

      Item item = stack.getItem();
      return item == TCItems.RESEARCH_NOTES.get() || item == TCItems.UNKNOWN_RESEARCH_NOTES.get();
   }
}
