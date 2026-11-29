package com.github.tc4auto.client;

import com.github.tc4auto.TC4AutoResearch;
import com.github.tc4auto.config.SolveGoal;
import com.github.tc4auto.config.SolveMode;
import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonSyntaxException;
import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.concurrent.atomic.AtomicBoolean;
import net.minecraftforge.fml.loading.FMLPaths;

public final class ClientConfig {

   /** Gson 实例线程安全且无状态，复用避免重复创建。 */
   private static final Gson GSON = new Gson();
   private static final Path CONFIG_PATH = FMLPaths.GAMEDIR.get().resolve("config").resolve("tc4auto-client.json");
   public static final ClientConfig.ButtonPosition DEFAULT_BUTTON_POS = new ClientConfig.ButtonPosition(92, -83);
   public static final boolean DEFAULT_HIGH_CONTRAST = false;
   private static volatile ClientConfig.ButtonPosition modeButtonPosition = DEFAULT_BUTTON_POS;
   private static volatile boolean highContrast = false;
   /**
    * 1.0.8：客户端选中的档位。
    *
    * <p>1.0.7 的 UI 上写着「切换模式自动保存」，但实际上档位只存在
    * {@code TC4AutoResearch.mode} 这个 static 字段里 —— 关掉游戏就没了。
    * 现在落到客户端配置文件。</p>
    */
   private static volatile String modeId = SolveMode.DEFAULT.id();

   /**
    * 1.0.11：客户端选中的解算目标。
    *
    * <p>和档位一样持久化 —— 玩家多半会长期用同一个目标
    * （比如「省料优先」党），每次开界面重选很烦。</p>
    */
   private static volatile String goalId = SolveGoal.DEFAULT.id();

   /**
    * 1.0.8：解题建议卡的位置。
    *
    * <p><b>为什么默认在左上角</b>：JEI 的物品列表默认渲染在屏幕<b>右侧</b>，
    * 会把原本贴右上角的建议卡整个盖住。左上角是 JEI 默认不占的位置。</p>
    */
   public static final ClientConfig.OverlayPosition DEFAULT_ADVICE_POS = new ClientConfig.OverlayPosition(6, 6);
   /**
    * 1.0.8：解算结果预览面板的位置（同样避开 JEI 的右侧区域）。
    *
    * <p>默认比建议卡<b>低一点</b>（y = 6 + 56）—— 两者默认位置错开，
    * 万一同时出现（比如失败后紧接着又成功）也不会完全叠在一起。</p>
    */
   public static final ClientConfig.OverlayPosition DEFAULT_PREVIEW_POS = new ClientConfig.OverlayPosition(6, 62);
   private static volatile ClientConfig.OverlayPosition advicePanelPosition = DEFAULT_ADVICE_POS;
   private static volatile ClientConfig.OverlayPosition previewPanelPosition = DEFAULT_PREVIEW_POS;

   /** 是否已排定一次保存（防止并发创建多个保存线程）。 */
   private static final AtomicBoolean saveScheduled = new AtomicBoolean(false);
   /** 写盘进行中又来了新请求 —— 写完后补一轮。 */
   private static volatile boolean pendingDuringSave = false;

   private ClientConfig() {
   }

   public static ClientConfig.ButtonPosition modeButtonPosition() {
      return modeButtonPosition;
   }

   public static boolean highContrast() {
      return highContrast;
   }

   public static void setModeButtonPosition(int offX, int offY) {
      modeButtonPosition = clamp(offX, offY);
      saveAsync();
   }

   public static void setHighContrast(boolean v) {
      highContrast = v;
      saveAsync();
   }

   /** 1.0.8：解题建议卡位置。 */
   public static ClientConfig.OverlayPosition advicePanelPosition() {
      return advicePanelPosition;
   }

   /** 1.0.8：解算预览面板位置。 */
   public static ClientConfig.OverlayPosition previewPanelPosition() {
      return previewPanelPosition;
   }

   public static void setAdvicePanelPosition(int x, int y) {
      advicePanelPosition = new ClientConfig.OverlayPosition(x, y);
      saveAsync();
   }

   public static void setPreviewPanelPosition(int x, int y) {
      previewPanelPosition = new ClientConfig.OverlayPosition(x, y);
      saveAsync();
   }

   /**
    * 1.0.8：读取持久化的档位 id。
    *
    * <p>未知 id 会被 {@link SolveMode#byId} 归一到默认档，
    * 所以手改配置文件写错值也不会导致启动失败。</p>
    */
   public static SolveMode mode() {
      return SolveMode.byId(modeId);
   }

   /** 1.0.8：保存档位选择（UI 上承诺的「切换模式自动保存」）。 */
   public static void setMode(SolveMode mode) {
      String id = mode == null ? SolveMode.DEFAULT.id() : mode.id();
      if (!id.equals(modeId)) {
         modeId = id;
         saveAsync();
      }
   }

   /** 1.0.11：持久化选中的解算目标。 */
   public static void setGoal(SolveGoal goal) {
      String id = goal == null ? SolveGoal.DEFAULT.id() : goal.id();
      if (!id.equals(goalId)) {
         goalId = id;
         saveAsync();
      }
   }

   /** 1.0.11：读出持久化的目标。 */
   public static SolveGoal goal() {
      return SolveGoal.byId(goalId);
   }

   public static void load() {
      Path f = CONFIG_PATH;
      if (Files.isRegularFile(f)) {
         try (Reader r = Files.newBufferedReader(f, StandardCharsets.UTF_8)) {
            JsonObject obj = (JsonObject)GSON.fromJson(r, JsonObject.class);
            if (obj != null) {
               if (obj.has("modeButton")) {
                  JsonObject mb = obj.getAsJsonObject("modeButton");
                  int x = mb.has("offX") ? mb.get("offX").getAsInt() : DEFAULT_BUTTON_POS.offX();
                  int y = mb.has("offY") ? mb.get("offY").getAsInt() : DEFAULT_BUTTON_POS.offY();
                  modeButtonPosition = clamp(x, y);
               }

               if (obj.has("highContrast")) {
                  highContrast = obj.get("highContrast").getAsBoolean();
               }

               // 1.0.8：加载持久化的档位。
               if (obj.has("mode")) {
                  String id = obj.get("mode").getAsString();
                  // 未知 id → byId 归一到默认档，不会导致启动失败。
                  modeId = SolveMode.byId(id).id();
               }

               // 1.0.11：加载持久化的目标。
               if (obj.has("goal")) {
                  String id = obj.get("goal").getAsString();
                  goalId = SolveGoal.byId(id).id();
               }

               // 1.0.8：加载浮层面板位置（建议卡 / 预览面板）。
               readOverlayPosition(obj, "advicePanel", DEFAULT_ADVICE_POS, p -> advicePanelPosition = p);
               readOverlayPosition(obj, "previewPanel", DEFAULT_PREVIEW_POS, p -> previewPanelPosition = p);
            }
         } catch (IOException | JsonSyntaxException e) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 客户端 UI 配置读取失败，使用默认值", e);
         }
      }
   }

   /** 读取一个浮层面板的位置配置。 */
   private static void readOverlayPosition(
      JsonObject obj, String key, ClientConfig.OverlayPosition fallback, java.util.function.Consumer<ClientConfig.OverlayPosition> setter
   ) {
      if (!obj.has(key)) {
         setter.accept(fallback);
         return;
      }

      try {
         JsonObject o = obj.getAsJsonObject(key);
         int x = o.has("x") ? o.get("x").getAsInt() : fallback.x();
         int y = o.has("y") ? o.get("y").getAsInt() : fallback.y();
         setter.accept(new ClientConfig.OverlayPosition(x, y));
      } catch (RuntimeException e) {
         // 配置写坏了 → 用默认值，不要因此让客户端配置整体读失败。
         setter.accept(fallback);
      }
   }

   private static ClientConfig.ButtonPosition clamp(int offX, int offY) {
      int max = 16384;
      return new ClientConfig.ButtonPosition(Math.max(-max, Math.min(max, offX)), Math.max(-max, Math.min(max, offY)));
   }

   /**
    * 异步落盘配置。
    *
    * <p>修复点：原实现每次调用都 {@code new Thread(...).start()}，存在两个问题——
    * <ol>
    *   <li><b>线程爆炸</b>：拖动按钮时 {@code setModeButtonPosition} 会被反复调用，
    *       每次都新建一个线程。</li>
    *   <li><b>.tmp 文件竞争</b>：所有线程写同一个 {@code tc4auto-client.json.tmp}，
    *       先完成的线程把 tmp 移走后，后完成的线程 {@code Files.move} 会抛
    *       {@code NoSuchFileException}（被外层 catch 吞掉，导致这次保存静默丢失）。</li>
    * </ol>
    *
    * <p>现在改为：单一守护线程 + {@code saveScheduled} 标志合并请求。
    * 排队中的多次调用只保留最后一次的状态（线程内读取的是最新的 volatile 字段）。</p>
    */
   private static void saveAsync() {
      if (!saveScheduled.compareAndSet(false, true)) {
         // 已有待执行的保存 —— 那一轮会读到最新的字段值，无需再排一次
         return;
      }
      Thread t = new Thread(() -> {
         try {
            writeConfig();
         } catch (IOException e) {
            TC4AutoResearch.LOGGER.warn("[TC4Auto] 客户端 UI 配置写入失败（位置仅当前会话保留）", e);
         } finally {
            saveScheduled.set(false);
            // 写盘期间又来了新请求 → 补一轮
            if (pendingDuringSave) {
               pendingDuringSave = false;
               saveAsync();
            }
         }
      }, "TC4Auto-ClientConfig-Save");
      t.setDaemon(true);
      t.start();
   }

   /** 实际写盘（只在唯一的保存线程里跑，不会有 .tmp 竞争）。 */
   private static void writeConfig() throws IOException {
      Files.createDirectories(CONFIG_PATH.getParent());
      JsonObject root = new JsonObject();
      JsonObject mb = new JsonObject();
      mb.addProperty("offX", modeButtonPosition.offX());
      mb.addProperty("offY", modeButtonPosition.offY());
      root.add("modeButton", mb);
      root.addProperty("highContrast", highContrast);
      // 1.0.8：持久化档位选择。
      root.addProperty("mode", modeId);
      // 1.0.11：持久化目标选择。
      root.addProperty("goal", goalId);
      // 1.0.8：持久化浮层面板位置（玩家拖过就记住）。
      JsonObject adv = new JsonObject();
      adv.addProperty("x", advicePanelPosition.x());
      adv.addProperty("y", advicePanelPosition.y());
      root.add("advicePanel", adv);
      JsonObject prev = new JsonObject();
      prev.addProperty("x", previewPanelPosition.x());
      prev.addProperty("y", previewPanelPosition.y());
      root.add("previewPanel", prev);
      String json = GSON.toJson(root);
      Path tmp = CONFIG_PATH.resolveSibling(CONFIG_PATH.getFileName() + ".tmp");

      try (Writer w = Files.newBufferedWriter(tmp, StandardCharsets.UTF_8)) {
         w.write(json);
      }

      try {
         Files.move(tmp, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException atomicUnsupported) {
         Files.move(tmp, CONFIG_PATH, StandardCopyOption.REPLACE_EXISTING);
      }
   }

   public record ButtonPosition(int offX, int offY) {
   }

   /**
    * 1.0.8：浮层面板的绝对屏幕位置。
    *
    * @param x 左上角 X（屏幕像素）
    * @param y 左上角 Y（屏幕像素）
    */
   public record OverlayPosition(int x, int y) {
   }
}
