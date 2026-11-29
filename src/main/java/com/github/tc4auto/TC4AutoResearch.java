package com.github.tc4auto;

import com.github.tc4auto.bootstrap.AddonResearchBootstrap;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.config.Tc4Config;
import com.github.tc4auto.network.Msg;
import com.github.tc4auto.network.Network;
import com.github.tc4auto.service.BatchQueue;
import com.github.tc4auto.service.ContinuousMode;
import com.github.tc4auto.service.OneClickResearch;
import com.github.tc4auto.service.ResearchGate;
import com.github.tc4auto.service.SolveStats;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent.Phase;
import net.minecraftforge.event.TickEvent.ServerTickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

@Mod("tc4auto")
public final class TC4AutoResearch {
   public static final String MOD_ID = "tc4auto";
   public static final Logger LOGGER = LogManager.getLogger();
   private static volatile SolveMode mode = SolveMode.DEFAULT;
   /** 1.0.11：服务端默认的解算目标。 */
   private static volatile SolveGoal goal = SolveGoal.DEFAULT;

   public static String getModeId() {
      return mode.id();
   }

   public static void setModeId(String id) {
      mode = SolveMode.byId(id);
   }

   public static SolveMode mode() {
      return mode;
   }

   public static void mode(SolveMode m) {
      mode = m;
   }

   /** 1.0.11：当前解算目标。 */
   public static SolveGoal goal() {
      return goal;
   }

   public static void goal(SolveGoal g) {
      goal = g == null ? SolveGoal.DEFAULT : g;
   }

   /** 1.0.11：当前解算目标的 id。 */
   public static String getGoalId() {
      return goal.id();
   }

   /** 1.0.11：按 id 设置解算目标。 */
   public static void setGoalId(String id) {
      goal = SolveGoal.byId(id);
   }

   public TC4AutoResearch(FMLJavaModLoadingContext context) {
      IEventBus bus = context.getModEventBus();
      LOGGER.info("[TC4Auto] 自动研究 · TC4AutoResearch v{} 启动中（modId={}）", ModVersion.display(), "tc4auto");
      Network.register();
      DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> () -> {
         ClientHooks.register();
         // 1.0.5fix: ClientHooks::onModBus 不是事件 listener（继承自 IEventBus），必须直接调用。
         // 之前用 bus.addListener(ClientHooks::onModBus) 会让 Forge 把方法引用当成 Object，
         // 抛 IllegalArgumentException: Listener for event class java.lang.Object takes an
         // argument that is not a subtype of the base type interface IModBusEvent。
         ClientHooks.onModBus(bus);
      });
      MinecraftForge.EVENT_BUS.addListener(this::onServerTick);
      MinecraftForge.EVENT_BUS.addListener(this::onCommands);
      MinecraftForge.EVENT_BUS.addListener(this::onPlayerLoggedOut);
      // 1.0.11：解算统计的持久化。
      MinecraftForge.EVENT_BUS.addListener(this::onServerStarted);
      MinecraftForge.EVENT_BUS.addListener(this::onServerStopping);

      try {
         Tc4Config.load();
      } catch (Throwable t) {
         LOGGER.warn("[TC4Auto] 配置加载异常，使用默认？", t);
      }

      // 1.0.9：原版资源探测降级为「可选」—— 找不到旧 jar 只是没有兼容资源，
      // 绝不影响本模组工作（算法层是我们自己的实现）。
      AddonResearchBootstrap.ensure();
      AddonResearchBootstrap.probeOnce();
   }

   public static MinecraftServer serverOrNull() {
      return ServerLifecycleHooks.getCurrentServer();
   }

   private void onPlayerLoggedOut(PlayerLoggedOutEvent event) {
      if (event.getEntity() instanceof ServerPlayer sp) {
         AutoResearchService.evictPlayer(sp.getUUID());
         BatchQueue.onPlayerLogout(sp);
         // 1.0.9：持续研究状态也要清理 —— 否则玩家重连后会莫名其妙处于持续模式。
         ContinuousMode.onPlayerLogout(sp);
         // 1.0.11：门禁同步缓存也要清 —— 否则玩家重连后状态不会重发。
         com.github.tc4auto.service.GateSync.onPlayerLogout(sp.getUUID());
      }
   }

   private void onServerTick(ServerTickEvent event) {
      if (event.phase == Phase.END) {
         AutoResearchService.tick();
         // 1.0.11：门禁状态同步（低频 + 仅变化才发包）。
         com.github.tc4auto.service.GateSync.tick(event.getServer());
      }
   }

   /**
    * 1.0.11：服务器启动 → 读回解算统计。
    *
    * <p>统计写在 {@code config/tc4auto/solve_stats.json}，
    * 不读回来的话每次重启都归零，「成功率」这种跨会话的指标就没意义了。</p>
    */
   private void onServerStarted(ServerStartedEvent event) {
      try {
         SolveStats.Save.load();
      } catch (Throwable t) {
         LOGGER.warn("[TC4Auto] 载入解算统计失败（按空统计处理）", t);
      }
   }

   /**
    * 1.0.11：服务器停止 → 落盘解算统计。
    */
   private void onServerStopping(ServerStoppingEvent event) {
      try {
         SolveStats.Save.flush();
      } catch (Throwable t) {
         LOGGER.warn("[TC4Auto] 保存解算统计失败（不影响关服）", t);
      }
   }

   // 1.0.11：辅助方法 —— 一键研究（给指定玩家或命令执行者本人发门槛研究）。
   private static int grantResearch(CommandSourceStack source, String targetName) {
      ServerPlayer player = targetName == null ? source.getPlayer() : resolvePlayer(source, targetName);

      if (player == null) {
         return 0;
      }

      java.util.List<String> granted = OneClickResearch.grant(player);
      source.sendSystemMessage(
         granted.isEmpty()
            ? Msg.translatable("tc4auto.msg.cmd.research_already", player.getGameProfile().getName())
            : Msg.translatable("tc4auto.msg.cmd.research_granted", player.getGameProfile().getName(), String.join(", ", granted))
      );
      return granted.isEmpty() ? 0 : 1;
   }

   // 1.0.11：辅助方法 —— 收回门槛研究。
   private static int revokeResearch(CommandSourceStack source, String targetName) {
      ServerPlayer player = targetName == null ? source.getPlayer() : resolvePlayer(source, targetName);

      if (player == null) {
         return 0;
      }

      java.util.List<String> revoked = OneClickResearch.revoke(player);
      source.sendSystemMessage(
         revoked.isEmpty()
            ? Msg.translatable("tc4auto.msg.cmd.research_none", player.getGameProfile().getName())
            : Msg.translatable("tc4auto.msg.cmd.research_revoked", player.getGameProfile().getName(), String.join(", ", revoked))
      );
      return revoked.isEmpty() ? 0 : 1;
   }

   // 1.0.11：按名字找在线玩家。找不到就报错（而不是静默失败）。
   private static ServerPlayer resolvePlayer(CommandSourceStack source, String name) {
      for (ServerPlayer p : source.getServer().getPlayerList().getPlayers()) {
         if (p.getGameProfile().getName().equalsIgnoreCase(name)) {
            return p;
         }
      }

      source.sendFailure(Msg.translatable("tc4auto.msg.cmd.research_no_player", name));
      return null;
   }

   private void onCommands(RegisterCommandsEvent event) {
      LiteralArgumentBuilder<CommandSourceStack> root = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("tc4auto").executes(ctx -> {
         CommandSourceStack source = (CommandSourceStack)ctx.getSource();
         ServerPlayer player = source.getPlayer();
         if (player == null) {
            source.sendFailure(Msg.playerOnly());
            return 0;
         } else {
            AutoResearchService.start(player);
            return 1;
         }
      });
      LiteralArgumentBuilder<CommandSourceStack> modeNode = Commands.literal("mode");

      for (SolveMode m : SolveMode.values()) {
         modeNode = (LiteralArgumentBuilder<CommandSourceStack>)modeNode.then(Commands.literal(m.id()).executes(ctx -> {
            // 1.0.8：切档位立刻落盘 —— 之前只改内存，重启就丢。
            Tc4Config.setServerMode(m);
            ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.modeChanged(m.id(), m.descriptionOneLine()));
            return 1;
         }));
      }

      // 1.0.11：解算目标（连通优先 / 平衡 / 省料优先）。
      // 与档位正交 —— 可以任意组合。
      LiteralArgumentBuilder<CommandSourceStack> goalNode = Commands.literal("goal");

      for (SolveGoal g : SolveGoal.values()) {
         goalNode = (LiteralArgumentBuilder<CommandSourceStack>)goalNode.then(Commands.literal(g.id()).executes(ctx -> {
            // 1.0.11：切目标立刻落盘 —— 与档位一致。
            Tc4Config.setServerGoal(g);
            ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.goalChanged(g.id(), g.descriptionOneLine()));
            return 1;
         }));
      }

      // 1.0.11：解算历史与统计（功能 B）。
      LiteralArgumentBuilder<CommandSourceStack> statsNode = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("stats")         .executes(ctx -> {
            SolveStats.Stats s = SolveStats.snapshot();
            ((CommandSourceStack)ctx.getSource()).sendSystemMessage(
               Msg.translatable(
                  "tc4auto.msg.cmd.stats",
                  s.total(),
                  s.successes(),
                  String.format("%.1f", s.successRate()),
                  s.avgMs(),
                  s.avgPlacements(),
                  s.avgCombines()
               )
            );
            return 1;
         })
         .then(Commands.literal("history").executes(ctx -> {
            CommandSourceStack source = (CommandSourceStack)ctx.getSource();
            java.util.List<SolveStats.Entry> history = SolveStats.history();

            if (history.isEmpty()) {
               source.sendSystemMessage(Msg.translatable("tc4auto.msg.cmd.stats_empty"));
               return 1;
            }

            source.sendSystemMessage(Msg.translatable("tc4auto.msg.cmd.stats_history_header", history.size()));

            for (SolveStats.Entry e : history) {
               source.sendSystemMessage(
                  Msg.translatable(
                     "tc4auto.msg.cmd.stats_history_row",
                     e.playerName(),
                     e.noteKey(),
                     e.modeId(),
                     e.goalId(),
                     e.success() ? "✔" : "✘",
                     e.elapsedMs(),
                     e.placements(),
                     e.combines()
                  )
               );
            }

            return 1;
         }))
         .then(Commands.literal("reset").requires(s -> s.hasPermission(2)).executes(ctx -> {
            SolveStats.reset();
            ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.translatable("tc4auto.msg.cmd.stats_reset"));
            return 1;
         }));

      // 1.0.11：一键研究（功能 C）—— 管理员给玩家发门槛研究。
      // 支持两种用法：
      //   /tc4auto research grant <玩家>   —— 指定目标
      //   /tc4auto research grant           —— 对自己（自己已有则提示）
      LiteralArgumentBuilder<CommandSourceStack> researchNode = (LiteralArgumentBuilder<CommandSourceStack>)Commands.literal("research")
         .requires(s -> s.hasPermission(2))
         .then(Commands.literal("grant")
            .executes(ctx -> grantResearch((CommandSourceStack)ctx.getSource(), null))
            .then(Commands.argument("player", com.mojang.brigadier.arguments.StringArgumentType.word())
               .executes(ctx -> grantResearch(
                  (CommandSourceStack)ctx.getSource(),
                  com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "player")
               ))))
         .then(Commands.literal("revoke")
            .executes(ctx -> revokeResearch((CommandSourceStack)ctx.getSource(), null))
            .then(Commands.argument("player", com.mojang.brigadier.arguments.StringArgumentType.word())
               .executes(ctx -> revokeResearch(
                  (CommandSourceStack)ctx.getSource(),
                  com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "player")
               ))))
         .then(Commands.literal("status").executes(ctx -> {
            CommandSourceStack source = (CommandSourceStack)ctx.getSource();
            ServerPlayer player = source.getPlayer();

            if (player == null) {
               source.sendFailure(Msg.playerOnly());
               return 0;
            }

            source.sendSystemMessage(
               Msg.translatable(
                  "tc4auto.msg.cmd.research_status",
                  String.join(", ", ResearchGate.requiredAny()),
                  String.join(", ", OneClickResearch.doneKeys(player)),
                  String.join(", ", ResearchGate.missing(player))
               )
            );
            return 1;
         }));

      LiteralArgumentBuilder<CommandSourceStack> debugNode = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)((LiteralArgumentBuilder)Commands.literal(
                        "debug"
                     )
                     .then(((LiteralArgumentBuilder)Commands.literal("clear-cache").requires(s -> s.hasPermission(2))).executes(ctx -> {
                        AutoResearchService.debugClearCache();
                        ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.translatable("tc4auto.msg.cmd.cache_cleared"));
                        return 1;
                     })))
                  .then(
                     Commands.literal("status")
                        .executes(
                           ctx -> {
                              ((CommandSourceStack)ctx.getSource())
                                 .sendSystemMessage(
                                    Msg.translatable(
                                       "tc4auto.msg.cmd.status",
                                       AutoResearchService.debugPendingCount(),
                                       AutoResearchService.debugJobCount(),
                                       AutoResearchService.debugCacheSize()
                                    )
                                 );
                              return 1;
                           }
                        )
                  ))
               .then(
                  ((LiteralArgumentBuilder)Commands.literal("reload-config").requires(s -> s.hasPermission(2)))
                     .executes(
                        ctx -> {
                           boolean ok = Tc4Config.reload();
                           ((CommandSourceStack)ctx.getSource())
                              .sendSystemMessage(ok ? Msg.translatable("tc4auto.msg.cmd.config_reloaded") : Msg.translatable("tc4auto.msg.cmd.config_reload_failed"));
                           return ok ? 1 : 0;
                        }
                     )
               ))
            .then(((LiteralArgumentBuilder)Commands.literal("show-config").requires(s -> s.hasPermission(2))).executes(ctx -> {
               ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.literal(Tc4Config.get().toString()));
               return 1;
            })))
         .then(Commands.literal("version").executes(ctx -> {
            ((CommandSourceStack)ctx.getSource()).sendSystemMessage(Msg.translatable("tc4auto.msg.cmd.version", ModVersion.display()));
            return 1;
         }));
      // 1.0.11：研究门禁状态查询。
      // 玩家用它确认「我现在还差哪条研究」，不用去翻手册目录。
      LiteralArgumentBuilder<CommandSourceStack> gateNode = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("gate")
         .executes(ctx -> {
            CommandSourceStack source = (CommandSourceStack)ctx.getSource();
            ServerPlayer player = source.getPlayer();
            if (player == null) {
               source.sendFailure(Msg.playerOnly());
               return 0;
            }

            boolean unlocked = ResearchGate.isUnlocked(player);
            java.util.List<String> missing = ResearchGate.missing(player);
            source.sendSystemMessage(
               Msg.translatable(
                  unlocked ? "tc4auto.msg.cmd.gate_unlocked" : "tc4auto.msg.cmd.gate_locked",
                  String.join(" / ", missing.isEmpty() ? ResearchGate.requiredAny() : missing)
               )
            );
            return unlocked ? 1 : 0;
         }));
      LiteralArgumentBuilder<CommandSourceStack> batchNode = (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("batch")
            .executes(ctx -> {
               CommandSourceStack source = (CommandSourceStack)ctx.getSource();
               ServerPlayer player = source.getPlayer();
               if (player == null) {
                  source.sendFailure(Msg.playerOnly());
                  return 0;
               } else {
                  return BatchQueue.start(player) > 0 ? 1 : 0;
               }
            }))
         .then(Commands.literal("stop").executes(ctx -> {
            CommandSourceStack source = (CommandSourceStack)ctx.getSource();
            ServerPlayer player = source.getPlayer();
            if (player == null) {
               source.sendFailure(Msg.playerOnly());
               return 0;
            } else {
               boolean was = BatchQueue.isRunning(player);
               BatchQueue.stop(player);
               source.sendSystemMessage(Msg.translatable(was ? "tc4auto.msg.batch.stopped" : "tc4auto.msg.batch.not_running"));
               return was ? 1 : 0;
            }
         }));
      // 1.0.9：持续研究开关（Shift+V 的命令版）。
      // 命令版和按键版走的是同一个服务端状态机 —— 两种方式可以混用。
      LiteralArgumentBuilder<CommandSourceStack> continuousNode =
         (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("continuous")
            .executes(ctx -> {
               CommandSourceStack source = (CommandSourceStack)ctx.getSource();
               ServerPlayer player = source.getPlayer();
               if (player == null) {
                  source.sendFailure(Msg.playerOnly());
                  return 0;
               } else {
                  boolean on = ContinuousMode.toggle(player);
                  return on ? 1 : 0;
               }
            }));
      // 1.0.11：把新节点挂到 root 上。
      // 用链式调用而不是嵌套的强制类型转换 —— 那种写法括号很容易数错。
      root.then(modeNode)
         .then(goalNode)
         .then(statsNode)
         .then(researchNode)
         .then(debugNode)
         .then(batchNode)
         .then(continuousNode)
         .then(gateNode)
         // 1.0.11b：客户端轨迹诊断 —— 玩家在研究台界面敲一下，
         // 就能知道轨迹包到没到、坐标算到哪了，不用翻日志。
         .then(traceInfoNode());
      event.getDispatcher().register(root);
   }

   /**
    * 1.0.11b：{@code /tc4auto traceinfo} —— 客户端轨迹自检。
    *
    * <p>玩家报告「轨迹面板不出现、棋盘上一点显示都没有」，
    * 静态分析猜不出来 —— 这个命令直接把运行时状态摊开给玩家看：</p>
    * <ul>
    *   <li>轨迹包到没到客户端（步数 / 游标）；</li>
    *   <li>本体渲染原点读到了没；</li>
    *   <li>当前步算出来的屏幕坐标是多少（在不在屏幕里）。</li>
    * </ul>
    */
   private static LiteralArgumentBuilder<CommandSourceStack> traceInfoNode() {
      return (LiteralArgumentBuilder<CommandSourceStack>)((LiteralArgumentBuilder)Commands.literal("traceinfo").executes(ctx -> {
         CommandSourceStack source = (CommandSourceStack)ctx.getSource();
         String report = com.github.tc4auto.client.SolveTraceReplay.diagnosticReport();
         source.sendSystemMessage(Msg.literal(report));
         return 1;
      }));
   }
}
