package com.github.tc4auto.service;

import com.github.tc4auto.TC4AutoResearch;
import java.util.Optional;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import tc4revival.aspect.AspectCatalog;
import tc4revival.content.ResearchTableBlockEntity;
import tc4revival.content.TCItems;
import tc4revival.research.ResearchNote;
import tc4revival.research.ResearchNoteNbt;
import tc4revival.research.ResearchNoteNbt.ReadResult;

public final class NoteReader {
   private NoteReader() {
   }

   public static Optional<ResearchNote> readFrom(ResearchTableBlockEntity table, AspectCatalog catalog) {
      if (table == null) {
         return Optional.empty();
      }

      for (int i = 0; i < table.items.getSlots(); i++) {
         ItemStack stack = table.items.getStackInSlot(i);
         if (!stack.isEmpty() && stack.hasTag() && isResearchNote(stack)) {
            try {
               ReadResult rr = ResearchNoteNbt.read(stack.getTag(), catalog);
               if (rr.note().isPresent() && !((ResearchNote)rr.note().get()).grid().isEmpty()) {
                  return rr.note();
               }
            } catch (RuntimeException e) {
               TC4AutoResearch.LOGGER.warn("[TC4Auto] 笔记 NBT 解析失败（slot={}）：{}", i, e.toString());
            }
         }
      }

      return Optional.empty();
   }

   private static boolean isResearchNote(ItemStack stack) {
      return stack.is((Item)TCItems.RESEARCH_NOTES.get()) || stack.is((Item)TCItems.UNKNOWN_RESEARCH_NOTES.get());
   }
}
