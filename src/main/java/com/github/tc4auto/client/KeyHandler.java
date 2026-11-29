package com.github.tc4auto.client;

import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.network.Network;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.RequestAutoSolvePacket;
import com.github.tc4auto.network.ToggleContinuousPacket;
import com.mojang.blaze3d.platform.InputConstants.Type;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.ScreenEvent.KeyPressed.Pre;
import net.minecraftforge.client.event.ScreenEvent.Render.Post;
import net.minecraftforge.client.settings.KeyConflictContext;
import org.lwjgl.glfw.GLFW;
import tc4revival.client.ResearchTableScreen;

public final class KeyHandler {
   public static KeyMapping SOLVE_KEY;
   /** 1.0.8：切换「轻量面板 / 完整叠加层」。 */
   public static KeyMapping PREVIEW_KEY;
   /** 1.0.11：解算轨迹回放 —— 前进 / 后退 / 重播。 */
   public static KeyMapping TRACE_KEY;
   /** 1.0.11b：H 键 —— 切换轨迹视觉效果；<b>Shift+H</b> 切换 hex 坐标标注。 */
   public static KeyMapping HEX_LABEL_KEY;
   /** 1.0.9：GLFW 的 Shift 修饰键位（MC 的 InputConstants 没有对应常量）。 */
   private static final int GLFW_MOD_SHIFT = GLFW.GLFW_MOD_SHIFT;
   private static DraggableButton modeButton;
   private static volatile long consumeCharUntilMs;

   private KeyHandler() {
   }

   public static void register() {
      ClientConfig.load();
      // 1.0.11：把持久化的目标读回运行时状态。
      TC4AutoResearch.setGoalId(ClientConfig.goal().id());
      if (modeButton == null) {
         modeButton = new DraggableButton(92, -83);
         modeButton.loadPosition();
      }
   }

   public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
      SOLVE_KEY = new KeyMapping("key.tc4auto.solve", KeyConflictContext.UNIVERSAL, Type.KEYSYM, 86, "自动研究 (TC4AutoResearch)");
      event.register(SOLVE_KEY);
      // 1.0.8：G 键切换预览形态。默认 G（86 是 V）。
      PREVIEW_KEY = new KeyMapping("key.tc4auto.preview", KeyConflictContext.UNIVERSAL, Type.KEYSYM, 71, "切换解算预览 (TC4AutoResearch)");
      event.register(PREVIEW_KEY);
      // 1.0.11：T 键控制轨迹回放（无 Shift = 前进一步，Shift = 后退一步）。
      TRACE_KEY = new KeyMapping("key.tc4auto.trace", KeyConflictContext.UNIVERSAL, Type.KEYSYM, 84, "解算轨迹回放 (TC4AutoResearch)");
      event.register(TRACE_KEY);
      // 1.0.11b：H 键切换「轨迹视觉效果」；Shift+H 切换「hex 坐标标注」。
      // 用 H 而不是 G —— G 已经被「切换解算预览」占用了。
      HEX_LABEL_KEY = new KeyMapping("key.tc4auto.hexlabel", KeyConflictContext.UNIVERSAL, Type.KEYSYM, 72, "轨迹视觉效果 / hex 坐标标注 (TC4AutoResearch)");
      event.register(HEX_LABEL_KEY);
   }

   /**
    * 1.0.11b：H 键 —— 切换<b>轨迹视觉效果</b>。
    *
    * <p><b>无 Shift</b> = 开关整个棋盘视觉效果（格子高亮 / 连线 / 步号）。
    * 关掉后棋盘上什么都不画，只保留下方的文字控制条 ——
    * 玩家可以在专心摆要素时把视觉干扰去掉。</p>
    *
    * <p><b>Shift+H</b> = 开关 hex 坐标标注（只在视觉效果开启时才有意义）。
    * 玩家报告「轨迹图往右下角偏」时，光看图很难判断到底偏了多少；
    * 把 hex 标出来后一眼就能核对。</p>
    */
   public static void onHexLabelToggle(Pre event) {
      if (event.getScreen() instanceof ResearchTableScreen) {
         if (pressedMatches(HEX_LABEL_KEY, event.getKeyCode(), event.getModifiers())) {
            if (isShiftDown(event.getModifiers())) {
               boolean on = SolveTraceReplay.toggleHexLabels();
               Minecraft.getInstance().player.sendSystemMessage(
                  Msg.translatable(on ? "tc4auto.trace.hex_on" : "tc4auto.trace.hex_off")
               );

               // 1.0.11b：<b>视觉关着的时候提示一下</b> ——
               // 否则玩家按了 Shift+H 看到聊天栏说「已显示 hex 坐标」，
               // 但棋盘上什么都没变，会以为功能坏了。
               if (!SolveTraceReplay.isBoardVisualsEnabled()) {
                  Minecraft.getInstance().player.sendSystemMessage(
                     Msg.translatable("tc4auto.trace.hex_hidden_with_visual")
                  );
               }
            } else {
               boolean on = SolveTraceReplay.toggleBoardVisuals();
               Minecraft.getInstance().player.sendSystemMessage(
                  Msg.translatable(on ? "tc4auto.trace.visual_on" : "tc4auto.trace.visual_off")
               );
            }

            armCharConsume();
            event.setCanceled(true);
         }
      }
   }
   /**
    * 1.0.11：T 键 —— 解算轨迹回放控制。
    *
    * <p>无 Shift = 前进一步；Shift = 后退一步。
    * 没有轨迹时给玩家一个提示，而不是静默无反应。</p>
    */
   public static void onTraceToggle(Pre event) {
      if (event.getScreen() instanceof ResearchTableScreen) {
         if (pressedMatches(TRACE_KEY, event.getKeyCode(), event.getModifiers())) {
            if (SolveTraceReplay.isActive()) {
               if (isShiftDown(event.getModifiers())) {
                  SolveTraceReplay.stepBack();
               } else {
                  SolveTraceReplay.stepForward();
               }
            } else {
               Minecraft.getInstance().player.sendSystemMessage(Msg.translatable("tc4auto.trace.no_trace"));
            }

            armCharConsume();
            event.setCanceled(true);
         }
      }
   }

   /**
    * 1.0.8：G 键切换解算预览的形态（轻量面板 ↔ 完整叠加层）。
    *
    * <p>只在研究台界面生效 —— 别的地方按 G 不该弹提示。</p>
    */
   public static void onPreviewToggle(Pre event) {
      if (event.getScreen() instanceof ResearchTableScreen) {
         if (pressedMatches(PREVIEW_KEY, event.getKeyCode(), event.getModifiers())) {
            if (SolvePreviewOverlay.hasPlan()) {
               SolvePreviewOverlay.toggleFullOverlay();
               Minecraft.getInstance().player.sendSystemMessage(
                  Msg.translatable(SolvePreviewOverlay.isFullOverlay() ? "tc4auto.preview.mode_full" : "tc4auto.preview.mode_mini")
               );
            } else {
               Minecraft.getInstance().player.sendSystemMessage(Msg.translatable("tc4auto.preview.no_plan"));
            }

            armCharConsume();
            event.setCanceled(true);
         }
      }
   }

   private static boolean pressedMatches(KeyMapping km, int keyCode, int mods) {
      return km != null && km.getKey().getType() == Type.KEYSYM && km.getKey().getValue() == keyCode;
   }
   public static void onKeyPressed(Pre event) {
      if (event.getScreen() instanceof ResearchTableScreen screen) {
         if (pressedMatches(SOLVE_KEY, event.getKeyCode(), event.getModifiers())) {
            // 1.0.9：<b>Shift+V</b> = 切换持续研究模式。
            //
            // 判据见 {@link #isShiftDown(int)}：事件快照 + 物理键状态取「或」，
            // 两条路径互相兜底 —— 只信其中一条都可能让功能静默失效。
            if (isShiftDown(event.getModifiers())) {
               Network.CHANNEL.sendToServer(new ToggleContinuousPacket());
               armCharConsume();
               event.setCanceled(true);
               return;
            }

            if (isBaseAutoConnectDragging(screen)) {
               Minecraft mc = Minecraft.getInstance();
               if (mc.player != null) {
                  mc.player.sendSystemMessage(com.github.tc4auto.network.Msg.translatable("tc4auto.msg.drag_busy"));
               }
            } else {
               // 1.0.8：把客户端当前选中的档位一起发往服务端。
               // 之前包里只有 protocolVersion，服务端读自己的全局状态 ——
               // 联机时玩家选的档位永远不生效。
               // 1.0.11：目标（goal）同样带上 —— 理由相同。
               Network.CHANNEL.sendToServer(
                  new RequestAutoSolvePacket(TC4AutoResearch.mode().id(), TC4AutoResearch.getGoalId())
               );
            }

            armCharConsume();
            event.setCanceled(true);
         }
      }
   }

   /**
    * 1.0.9：判断本次按键是否带着 Shift。
    *
    * <p><b>两个来源取「或」</b>，任一为真即认为按下了 Shift：</p>
    * <ul>
    *   <li><b>事件快照</b>（{@code event.getModifiers()}）：这是按键发生<b>那一刻</b>
    *       的修饰键状态，语义最准确。用 GLFW 的 {@code GLFW_MOD_SHIFT}（值 0x0001）
    *       判断 —— MC 的 {@code InputConstants} 只定义了 {@code MOD_CONTROL}，
    *       没有对应的 SHIFT 常量。</li>
    *   <li><b>物理键状态</b>（{@code Screen.hasShiftDown()}）：轮询 LShift/RShift
    *       当前是否被按住。按 Shift+V 时 Shift 必然仍被按住，所以这个值也应为真。</li>
    * </ul>
    *
    * <p><b>为什么要两个都看</b>：只信事件快照，万一某个输入后端（或其他模组
    * 改写了按键流程）没有填 modifiers，Shift+V 就会退化成普通 V ——
    * 功能静默失效，且很难察觉。只信物理状态则相反：万一事件回调时机与
    * 物理查询错位，也会误判。取「或」让两条路径互相兜底。</p>
    */
   private static boolean isShiftDown(int modifiers) {
      if ((modifiers & GLFW_MOD_SHIFT) != 0) {
         return true;
      }

      return Screen.hasShiftDown();
   }

   // 与本体自动连线（0.4.75+，中键拖动预览+依次填入）的触发互斥：
   // 本体拖拽进行中按 V 会让客户端依次填入与服务端批量放置撞在同一格。
   // 反射读取本体界面的拖拽状态字段；任何反射失败按未拖拽处理（fail-open），
   // 本体界面字段变动时绝不因此阻断解算。
   private static boolean isBaseAutoConnectDragging(ResearchTableScreen screen) {
      String[] fields = new String[]{"middleGesture", "dragSolver", "dragPlan"};

      for (String name : fields) {
         try {
            java.lang.reflect.Field f = ResearchTableScreen.class.getDeclaredField(name);
            f.setAccessible(true);
            if (f.get(screen) != null) {
               return true;
            }
         } catch (ReflectiveOperationException | RuntimeException e) {
            // 单个字段读不到（本体改名/字段类型变了）→ 继续检查其余字段。
            // 注意：这里必须 continue 而不是 return false —— 否则第一个字段失败
            // 就会跳过后面两个，互斥保护形同虚设。
            continue;
         }
      }

      return false;
   }

   // MC 按键处理中 keyPressed 与 charTyped 是两条独立事件链：
   // 取消 KeyPressed.Pre 并不能阻止随后的 CharacterTyped.Pre，
   // 于是按 V 触发解算时，字符会漏进研究台的搜索框。
   // 这里在按键被消费后短暂武装一个标志，吃掉紧随其后的字符事件。
   private static void armCharConsume() {
      consumeCharUntilMs = System.currentTimeMillis() + 500L;
   }

   public static void onCharTyped(net.minecraftforge.client.event.ScreenEvent.CharacterTyped.Pre event) {
      long deadline = consumeCharUntilMs;
      if (deadline == 0L) {
         return;
      }
      if (System.currentTimeMillis() <= deadline) {
         // 吃掉这个字符，并继续武装 —— 某些 IME/键盘布局会在一次按键后
         // 连发多个 CharacterTyped 事件，只清一次会漏进搜索框。
         event.setCanceled(true);
      } else {
         // 已超时 —— 解除武装
         consumeCharUntilMs = 0L;
      }
   }

   public static void onScreenRender(Post event) {
      if (event.getScreen() instanceof ResearchTableScreen) {
         // 1.0.11：门禁未解锁 → <b>完全不画</b>「求解模式」按钮。
         //
         // 用户报过的 bug：「没有研究出来之前研究台为什么还会有更换等级的按键」。
         // 门禁的意义就是"研究出来之前不该让你看到这个功能"，
         // 所以这里不是禁用/灰化，而是彻底不显示。
         if (modeButton != null && GateState.canShowModeButton()) {
            Minecraft mc = Minecraft.getInstance();
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();
            modeButton.render(
               event.getGuiGraphics(),
               sw,
               sh,
               event.getMouseX(),
               event.getMouseY(),
               Msg.translatable("tc4auto.gui.button_label").getString(),
               Msg.translatable("tc4auto.gui.button_hint").getString(),
               mc
            );
         }
      }
   }

   public static void onMousePress(net.minecraftforge.client.event.ScreenEvent.MouseButtonPressed.Pre event) {
      if (event.getScreen() instanceof ResearchTableScreen) {
         if (event.getButton() == 0) {
            Minecraft mc = Minecraft.getInstance();
            int sw = mc.getWindow().getGuiScaledWidth();
            int sh = mc.getWindow().getGuiScaledHeight();

            // 1.0.8：先给浮层面板（解题建议卡 / 解算预览）处理拖动 ——
            // 它们画在研究台之上，抢在本体界面之前拿到鼠标事件。
            if (SolveAdviceOverlay.onMousePress(event.getMouseX(), event.getMouseY())) {
               event.setCanceled(true);
               return;
            }

            if (SolvePreviewOverlay.onMousePress(event.getMouseX(), event.getMouseY())) {
               event.setCanceled(true);
               return;
            }

            if (modeButton != null && GateState.canShowModeButton()) {
               if (modeButton.onMousePress(event.getMouseX(), event.getMouseY(), sw, sh)) {
                  event.setCanceled(true);
               }
            }
         }
      }
   }

   public static void onMouseDrag(net.minecraftforge.client.event.ScreenEvent.MouseDragged.Pre event) {
      if (!(event.getScreen() instanceof ResearchTableScreen)) {
         return;
      }

      Minecraft mc = Minecraft.getInstance();
      int sw = mc.getWindow().getGuiScaledWidth();
      int sh = mc.getWindow().getGuiScaledHeight();

      // 1.0.8：浮层面板的拖动优先。
      if (SolveAdviceOverlay.onMouseDrag(event.getMouseX(), event.getMouseY(), sw, sh)) {
         event.setCanceled(true);
         return;
      }

      if (SolvePreviewOverlay.onMouseDrag(event.getMouseX(), event.getMouseY(), sw, sh)) {
         event.setCanceled(true);
         return;
      }

      if (modeButton != null) {
         // 1.0.11：门禁未解锁 → 按钮不可见也不可拖 —— 直接把按压状态收掉。
         if (GateState.canShowModeButton()) {
            if (modeButton.onMouseDrag(event.getMouseX(), event.getMouseY(), sw, sh)) {
               event.setCanceled(true);
            }
         } else {
            modeButton.abortPress();
         }
      }
   }

   public static void onMouseRelease(net.minecraftforge.client.event.ScreenEvent.MouseButtonReleased.Pre event) {
      if (event.getButton() == 0) {
         Minecraft mc = Minecraft.getInstance();
         int sw = mc.getWindow().getGuiScaledWidth();
         int sh = mc.getWindow().getGuiScaledHeight();

         // 1.0.8：浮层面板松手 → 落盘位置。
         // 注意：即使已经关掉研究台也要收尾，否则「按下 → 关界面 → 松手」
         // 会让面板停在半路（而且不落盘）。
         boolean adviceConsumed = SolveAdviceOverlay.onMouseRelease();
         boolean previewConsumed = SolvePreviewOverlay.onMouseRelease();

         if (adviceConsumed || previewConsumed) {
            event.setCanceled(true);
         }

         if (modeButton != null) {
            boolean consumed = false;

            // 1.0.11：门禁未解锁 → 按钮不存在，<b>也不能</b>因为"松手时恰好在按钮上"
            // 就把模式界面弹出来。同理，拖拽中门禁被撤销（比如数据重载）也要
            // 把拖拽状态收掉，不能让按钮停在半路。
            if (GateState.canShowModeButton()) {
               consumed = modeButton.onMouseRelease(
                  event.getMouseX(), event.getMouseY(), sw, sh, () -> mc.setScreen(new ModeSelectScreen(event.getScreen()))
               );
            } else {
               modeButton.abortPress();
            }

            if (modeButton.justDragged()) {
               modeButton.savePosition();
            }

            if (consumed) {
               event.setCanceled(true);
            }
         }
      }
   }
}
