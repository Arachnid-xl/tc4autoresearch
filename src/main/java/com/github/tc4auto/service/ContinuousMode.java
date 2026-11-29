package com.github.tc4auto.service;

import com.github.tc4auto.AutoResearchService;
import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.client.ContinuousDecision;
import com.github.tc4auto.config.SolveMode;
import com.github.tc4auto.network.Msg;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.server.level.ServerPlayer;
import tc4revival.aspect.AspectCatalog;
import tc4revival.aspect.TCAspects;
import tc4revival.content.ResearchTableMenu;
import tc4revival.research.ResearchNote;

/**
 * 1.0.9：<b>持续研究</b>模式。
 *
 * <p><b>它解决什么问题</b>：普通解算（按 V）是「一次性」的 ——
 * 解完这一张就没了，玩家得手动再按一次 V。批量队列（{@code /tc4auto batch}）
 * 是「自动换笔记」的 —— 但它会自己把笔记塞进研究台，玩家没有插手余地。</p>
 *
 * <p><b>持续研究</b>是介于两者之间的第三种：<b>玩家自己换笔记</b>，
 * 模组在旁边<b>待命</b>，一检测到新笔记就自动开始解。</p>
 *
 * <p><b>工作方式</b>：</p>
 * <ol>
 *   <li>玩家按 <b>Shift+V</b> → 开启/关闭持续模式（服务端权威状态）；</li>
 *   <li>服务端每 tick 检查研究台上的笔记；</li>
 *   <li>检测到<b>新</b>笔记（与上次处理的不是同一张）→ 自动起解；</li>
 *   <li>解完继续待命，等玩家换下一张。</li>
 * </ol>
 *
 * <p><b>为什么用「笔记指纹」而不是「笔记对象」做判据</b>：本体的
 * {@code ResearchNote} 在玩家放新笔记时是<b>新对象</b>，但「同一张笔记」
 * 在解算过程中会被反复读取。用 {@code SolveScheduler.digestOf(note)}
 * （棋盘内容的 FNV 指纹）能可靠区分「换了一张」和「还是那张」。</p>
 *
 * <p><b>为什么不在客户端做</b>：解算状态（进行中/已完成）权威在服务端，
 * 客户端看不到。客户端只知道「我按了 Shift+V」，
 * 但「现在能不能起解」必须由服务端判断（可能正在解、可能台子关了）。
 * 所以本类是<b>纯服务端</b>的，客户端只发一个「切换」的包。</p>
 */
public final class ContinuousMode {
   /** 每个玩家的持续模式状态。 */
   private static final Map<UUID, ContinuousMode.State> STATES = new ConcurrentHashMap<>();

   /** 检测笔记变化的间隔（tick）。太频繁会浪费 CPU，太慢会显得迟钝。 */
   private static final int POLL_INTERVAL_TICKS = 4;

   private ContinuousMode() {
   }

   /**
    * 切换持续模式。
    *
    * @param player 玩家
    * @return 切换后的状态（true = 持续模式已开启）
    */
   public static boolean toggle(ServerPlayer player) {
      UUID id = player.getUUID();
      ContinuousMode.State s = STATES.get(id);

      if (s != null) {
         // 已开启 → 关闭
         STATES.remove(id);
         player.sendSystemMessage(Msg.translatable("tc4auto.msg.cont.off"));
         TC4AutoResearch.LOGGER.info("[TC4Auto] 持续研究已关闭（player={}）", id);
         return false;
      }

      // 未开启 → 开启
      ContinuousMode.State fresh = new ContinuousMode.State(id, TC4AutoResearch.mode());
      STATES.put(id, fresh);
      player.sendSystemMessage(Msg.translatable("tc4auto.msg.cont.on"));
      TC4AutoResearch.LOGGER.info("[TC4Auto] 持续研究已开启（player={}）", id);

      // 立刻检查一次当前台子上的笔记 —— 玩家可能已经放好笔记了，
      // 不该让他再等一个轮询周期。
      try {
         pollOnce(player, fresh);
      } catch (RuntimeException e) {
         TC4AutoResearch.LOGGER.debug("[TC4Auto] 持续研究首次检查失败（不影响功能）", e);
      }

      return true;
   }

   /** 持续模式是否开启。 */
   public static boolean isActive(ServerPlayer player) {
      return player != null && STATES.containsKey(player.getUUID());
   }

   /** 玩家登出时清理状态。 */
   public static void onPlayerLogout(ServerPlayer player) {
      STATES.remove(player.getUUID());
   }

   /**
    * 每 tick 调用：轮询每个开启持续模式的玩家。
    */
   public static void tick() {
      if (STATES.isEmpty()) {
         return;
      }

      for (ContinuousMode.State s : STATES.values()) {
         ServerPlayer player = serverPlayerOf(s.uuid);
         if (player == null || player.hasDisconnected()) {
            continue;
         }

         // 1.0.9：玩家关掉研究台 → 退出持续模式（需求：关台即停）。
         //
         // 注意「上次在台子上 → 现在不在」这个判据：
         // 只在<b>明确从台子退出去</b>时才停，避免「刚开持续模式还没进台子」
         // 被误判成「关台了」。
         if (!(player.containerMenu instanceof ResearchTableMenu)) {
            if (s.wasOnTable) {
               STATES.remove(s.uuid);
               player.sendSystemMessage(Msg.translatable("tc4auto.msg.cont.stopped_table_closed"));
               TC4AutoResearch.LOGGER.info("[TC4Auto] 持续研究已停止（研究台关闭，player={}）", s.uuid);
            }

            continue;
         }

         s.wasOnTable = true;

         if (s.pollCounter-- > 0) {
            continue;
         }

         s.pollCounter = POLL_INTERVAL_TICKS;

         try {
            pollOnce(player, s);
         } catch (RuntimeException e) {
            TC4AutoResearch.LOGGER.debug("[TC4Auto] 持续研究轮询失败（不影响功能）", e);
         }
      }
   }

   /**
    * 检查一次：台子上的笔记变了就起解。
    */
   private static void pollOnce(ServerPlayer player, ContinuousMode.State s) {
      if (!(player.containerMenu instanceof ResearchTableMenu menu)) {
         return;
      }

      AspectCatalog catalog = TCAspects.catalog();
      java.util.Optional<ResearchNote> noteOpt = NoteReader.readFrom(menu.table(), catalog);

      if (noteOpt.isEmpty()) {
         // 没有笔记 —— 玩家可能在清空台子/换笔记。这不算「换了一张」。
         return;
      }

      ResearchNote note = noteOpt.get();
      long digest = digestOf(note);

      // 1.0.9：起解判据抽到 ContinuousDecision（纯逻辑，可被自检覆盖）。
      ContinuousDecision.State decision = new ContinuousDecision.State(s.lastDigest);
      boolean shouldStart = ContinuousDecision.shouldStart(
         decision, digest, note.complete(), false, AutoResearchService.isSolving(player)
      );

      if (!shouldStart) {
         return;
      }

      // 新笔记 → 起解。
      s.lastDigest = digest;

      SolveMode mode = s.mode != null ? s.mode : TC4AutoResearch.mode();
      player.sendSystemMessage(Msg.translatable("tc4auto.msg.cont.detected", Msg.translatable(mode.shortNameKey()).getString()));
      TC4AutoResearch.LOGGER.info("[TC4Auto] 持续研究：检测到新笔记，自动起解（player={}, mode={}）", player.getUUID(), mode);

      AutoResearchService.start(player, mode);
   }

   /**
    * 笔记指纹 —— 用来判断「玩家是不是换了一张新笔记」。
    *
    * <p><b>为什么不能直接用 {@code SolveScheduler.digestOf(note)}</b>：
    * 那个方法只哈希<b>棋盘内容</b>（给解算缓存用）。但两个<b>不同的研究</b>
    * 完全可能画出<b>相同的棋盘布局</b> —— 此时指纹相同，持续研究会以为
    * 「还是那张」，从而跳过新笔记。</p>
    *
    * <p>所以这里额外把笔记的<b>研究目标 key</b> 混进去。</p>
    */
   private static long digestOf(ResearchNote note) {
      long h = SolveScheduler.digestOf(note);
      String key = note.key();

      if (key == null || key.isEmpty()) {
         return h;
      }

      for (int i = 0; i < key.length(); i++) {
         h = (h ^ key.charAt(i)) * 1099511628211L;
      }

      return h ^ (h >>> 32);
   }

   /**
    * 解算终态回调 —— 允许下一次自动接力。
    *
    * <p>1.0.9：<b>成功与失败走同一条路</b>，都不清 {@code lastDigest}。</p>
    *
    * <p>{@code lastDigest} 记录的是「这张已经处理过」，用来识别
    * 「玩家还没换笔记，别重复起解」。清掉会导致同一张笔记被反复起解
    * （解算 → 终态 → 又看到同一张 → 又起解 → 死循环）。</p>
    *
    * <p><b>失败不自动重试</b>：一张解不出来的笔记（缺原色 / 几何无解）
    * 每 1.5 秒重试一次会烧 CPU 并刷爆聊天框。玩家补了要素想再试，
    * 可以<b>手动按 V</b>（手动解算不受这个指纹限制），或换一张新笔记。</p>
    */
   public static void onSolveFinished(ServerPlayer player) {
      // 终态后不需要额外动作 —— 指纹已经记在 lastDigest 上，
      // 下一次轮询看到不同的指纹就会自动接力。
   }

   /**
    * 解算<b>失败</b>终态回调。
    *
    * <p>1.0.9：<b>与成功走同一条路</b>（见 {@link #onSolveFinished}）——
    * 失败也不清 {@code lastDigest}，所以同一张笔记不会被自动重试。</p>
    */
   public static void onSolveFailed(ServerPlayer player) {
      // 故意不做任何事 —— 见 onSolveFinished 的说明。
      // 保留这个方法是为了让调用点表达清楚「这里是一次失败终态」。
   }

   private static ServerPlayer serverPlayerOf(UUID id) {
      net.minecraft.server.MinecraftServer server = TC4AutoResearch.serverOrNull();
      return server == null ? null : server.getPlayerList().getPlayer(id);
   }

   /**
    * 单个玩家的持续模式状态。
    */
   private static final class State {
      final UUID uuid;
      /** 持续模式锁定的档位（开启时取当前档位）。 */
      final SolveMode mode;
      /** 上一次处理的笔记指纹。 */
      long lastDigest;
      /** 上一次轮询时玩家是否在研究台上。 */
      boolean wasOnTable;
      /** 轮询倒计时。 */
      int pollCounter;

      State(UUID uuid, SolveMode mode) {
         this.uuid = uuid;
         this.mode = mode;
      }
   }
}
