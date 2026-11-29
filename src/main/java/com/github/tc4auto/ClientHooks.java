package com.github.tc4auto;

import com.github.tc4auto.client.ClientConfig;
import com.github.tc4auto.client.KeyHandler;
import com.github.tc4auto.client.SolveAdviceOverlay;
import com.github.tc4auto.client.SolvePreviewOverlay;
import com.github.tc4auto.client.SolveTraceReplay;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.eventbus.api.IEventBus;

public final class ClientHooks {
   private ClientHooks() {
   }

   /**
    * 1.0.11：<b>删除了「前置一览 / 前置搜索」整套功能</b>。
    *
    * <p>原因：本体（TC4Continuation）最新版<b>已经内置了前置搜索</b> ——
    * 手册里能直接搜研究名、能看前置关系。我们自己再做一套是重复劳动，
    * 而且用的是反射去啃本体的私有字段/方法，本体一改版本就碎
    * （历史上为躲这个坑写过 {@code BookPrereqReflectionSupport} 326 行
    * 的 fail-open 兜底）。功能重复 + 维护成本高，不如直接删掉。</p>
    *
    * <p>连带删除的文件（1,688 行）：</p>
    * <ul>
    *   <li>{@code BookPrereqBridge} — 前置清单构造（635 行）</li>
    *   <li>{@code BookPrereqReflectionSupport} — 反射兜底（326 行）</li>
    *   <li>{@code PrereqInfoScreen} — 前置一览界面（428 行）</li>
    *   <li>{@code BookPrereqCreativeTab} — 创造模式 Tab（108 行）</li>
    *   <li>{@code BookPrereqInterceptor} — 点击拦截（57 行）</li>
    *   <li>{@code BookPrereqRenderOverlay} — 渲染叠加层（80 行）</li>
    *   <li>{@code BookPrereqHighlight} — 跳转高亮（54 行）</li>
    * </ul>
    */
   public static void register() {
      KeyHandler.register();
      // 1.0.8：把持久化的档位恢复到运行时状态。
      // ClientConfig.load() 在 KeyHandler.register() 里已经跑过，
      // 所以这里可以直接读。
      TC4AutoResearch.setModeId(ClientConfig.mode().id());
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onKeyPressed);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onCharTyped);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onScreenRender);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onMousePress);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onMouseDrag);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onMouseRelease);
      // 1.0.8: 解算结果可视化叠加层
      MinecraftForge.EVENT_BUS.addListener(SolvePreviewOverlay::onScreenRender);
      // 1.0.8: 解题建议卡（失败时的结构化建议）
      MinecraftForge.EVENT_BUS.addListener(SolveAdviceOverlay::onScreenRender);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onPreviewToggle);
      // 1.0.11: 解算轨迹回放（功能 A）
      MinecraftForge.EVENT_BUS.addListener(SolveTraceReplay::onScreenRender);
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onTraceToggle);
      // 1.0.11b: 轨迹回放控制条可拖动 —— 需要在本体处理之前接管鼠标事件。
      MinecraftForge.EVENT_BUS.addListener(SolveTraceReplay::onMouseButtonPressed);
      MinecraftForge.EVENT_BUS.addListener(SolveTraceReplay::onMouseDragged);
      MinecraftForge.EVENT_BUS.addListener(SolveTraceReplay::onMouseButtonReleased);
      // 1.0.11b: H 键切换轨迹图上的 hex 坐标标注。
      MinecraftForge.EVENT_BUS.addListener(KeyHandler::onHexLabelToggle);
      // 1.0.11: 登出时清掉门禁状态 —— 否则换账号/重连后会残留上一位玩家的解锁状态。
      MinecraftForge.EVENT_BUS.addListener(ClientHooks::onClientLogout);
   }

   /**
    * 1.0.11：客户端断开连接 → 重置门禁状态。
    *
    * <p>门禁状态是<b>按玩家</b>的（服务端按 UUID 判定），所以换人 / 重连时
    * 必须清空 —— 否则上一个玩家解锁了，新玩家会看到"求解模式"按钮，
    * 而服务端其实会拒绝他的解算请求。</p>
    */
   private static void onClientLogout(net.minecraftforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
      com.github.tc4auto.client.GateState.reset();
   }

   /**
    * 在 mod 事件总线（不是 MinecraftForge.EVENT_BUS）上注册。
    *
    * <p>1.0.11：原来的「创造模式 Tab 注册」属于前置一览功能，已随该功能一起删除。</p>
    */
   public static void onModBus(IEventBus modBus) {
      // 注册按键映射（V = 自动研究）。
      // RegisterKeyMappingsEvent 是 IModBusEvent，必须挂在【模组事件总线】上，
      // 挂到 MinecraftForge.EVENT_BUS 永远不会触发。
      // 漏掉这一步 -> SOLVE_KEY 永远是 null -> V 键完全无响应。
      modBus.addListener(ClientHooks::onRegisterKeyMappings);
   }

   public static void onRegisterKeyMappings(RegisterKeyMappingsEvent event) {
      KeyHandler.onRegisterKeyMappings(event);
   }
}
