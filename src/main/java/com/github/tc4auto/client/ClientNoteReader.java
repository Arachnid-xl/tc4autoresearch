package com.github.tc4auto.client;

import com.github.tc4auto.solver.NoteStats;
import com.github.tc4auto.solver.adapter.Tc4CatalogAdapter;
import com.github.tc4auto.solver.adapter.Tc4NoteAdapter;
import com.github.tc4auto.solver.domain.NoteView;
import java.util.Optional;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.client.ResearchTableScreen;
import tc4revival.content.ResearchTableMenu;
import tc4revival.research.ResearchNote;
import tc4revival.research.ResearchNoteNbt;

/**
 * 1.0.8：客户端侧的笔记读取。
 *
 * <p>客户端拿得到研究台里的笔记（槽位 1 的 NBT），因此可以在<b>本地</b>
 * 算出棋盘统计，用于档位推荐 / 徽章展示 —— 不必等服务端回包。</p>
 *
 * <p><b>容错原则</b>：客户端只是「锦上添花」，任何读不到的情况都返回
 * {@link Optional#empty()}，绝不抛异常打断 UI 渲染。</p>
 */
public final class ClientNoteReader {
   /** 研究台菜单里笔记所在的槽位索引（本体固定放在 index 1）。 */
   private static final int NOTE_SLOT = 1;

   private ClientNoteReader() {
   }

   /**
    * 读取当前研究台里的笔记。
    *
    * @return 笔记；读不到时为空
    */
   public static Optional<ResearchNote> currentNote() {
      try {
         Screen screen = net.minecraft.client.Minecraft.getInstance().screen;
         if (!(screen instanceof ResearchTableScreen tableScreen)) {
            return Optional.empty();
         }

         // 注意：ResearchTableScreen 是 AbstractContainerScreen<ResearchTableMenu>，
         // 所以 getMenu() 的静态返回类型已经是 ResearchTableMenu —— 不需要再 instanceof。
         ResearchTableMenu tableMenu = tableScreen.getMenu();
         if (tableMenu == null) {
            return Optional.empty();
         }

         return noteOf(tableMenu);
      } catch (RuntimeException e) {
         return Optional.empty();
      }
   }

   /**
    * 从研究台菜单里读笔记。
    */
   public static Optional<ResearchNote> noteOf(ResearchTableMenu menu) {
      if (menu == null) {
         return Optional.empty();
      }

      try {
         AspectCatalog catalog = TCAspects.catalog();
         ItemStack stack = stackOf(menu, NOTE_SLOT);

         if (stack != null && !stack.isEmpty() && stack.hasTag()) {
            ResearchNoteNbt.ReadResult rr = ResearchNoteNbt.read(stack.getTag(), catalog);
            if (rr.note().isPresent()) {
               return rr.note();
            }
         }
      } catch (RuntimeException e) {
         // 读不到就当没有笔记 —— 客户端是可选功能，不能因此崩游戏。
         return Optional.empty();
      }

      return Optional.empty();
   }
   /**
    * 读取当前棋盘统计。
    *
    * @return 统计；没有笔记时为空
    */
   public static Optional<NoteStats.Board> currentStats() {
      Optional<ResearchNote> note = currentNote();
      if (note.isEmpty()) {
         return Optional.empty();
      }

      try {
         AspectCatalog catalog = TCAspects.catalog();
         NoteView view = new Tc4NoteAdapter(note.get());
         return Optional.of(NoteStats.of(view, new Tc4CatalogAdapter(catalog)));
      } catch (RuntimeException e) {
         return Optional.empty();
      }
   }

   private static ItemStack stackOf(ResearchTableMenu menu, int index) {
      try {
         if (index >= menu.slots.size()) {
            return null;
         }

         Slot slot = menu.slots.get(index);
         return slot == null ? null : slot.getItem();
      } catch (RuntimeException e) {
         return null;
      }
   }
}
